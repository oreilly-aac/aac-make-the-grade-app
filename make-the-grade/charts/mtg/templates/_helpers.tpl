{{/*
Shared templates of the umbrella chart. Named templates are global across the chart and its
subcharts, so every service and gateway subchart renders through these.
*/}}

{{- define "mtg.image" -}}
{{- $g := .Values.global.image -}}
{{- printf "%s/%s:%s" (trimSuffix "/" $g.registry) .Values.image (toString (.Values.imageTag | default $g.tag)) -}}
{{- end -}}

{{- define "mtg.labels" -}}
app: {{ .Values.name }}
version: {{ .Values.version | default "v1" | quote }}
app.kubernetes.io/name: {{ .Values.name }}
app.kubernetes.io/part-of: mtg
app.kubernetes.io/instance: {{ .Release.Name }}
app.kubernetes.io/managed-by: {{ .Release.Service }}
mtg/quantum: {{ .Values.quantum }}
{{- with .Values.domain }}
mtg/domain: {{ . }}
{{- end }}
{{- end -}}

{{- define "mtg.podAnnotations" -}}
{{- if .Values.global.istio.holdApplicationUntilProxyStarts }}
proxy.istio.io/config: '{"holdApplicationUntilProxyStarts": true}'
{{- end }}
{{- if .Values.global.observability.prometheusAnnotations }}
prometheus.io/scrape: "true"
prometheus.io/port: {{ .scrapePort | default "8080" | quote }}
prometheus.io/path: {{ .scrapePath | default "/actuator/prometheus" | quote }}
{{- end }}
{{- end -}}

{{- define "mtg.pullSecrets" -}}
{{- with .Values.global.image.pullSecret }}
imagePullSecrets:
  - name: {{ . }}
{{- end }}
{{- end -}}

{{/* A generated secret value that survives upgrades: reuse the live Secret's value if present. */}}
{{- define "mtg.secretValue" -}}
{{- $existing := lookup "v1" "Secret" .namespace .secret -}}
{{- if and $existing $existing.data (hasKey $existing.data .key) -}}
{{- index $existing.data .key | b64dec -}}
{{- else if .value -}}
{{- .value -}}
{{- else -}}
{{- randAlphaNum 24 -}}
{{- end -}}
{{- end -}}

{{/* PodMonitor for a pod's own metrics port, with the pod's app label as the `service` label. */}}
{{- define "mtg.podMonitor" -}}
{{- if and .ctx.Values.global.observability.podMonitors (.ctx.Capabilities.APIVersions.Has "monitoring.coreos.com/v1/PodMonitor") }}
---
apiVersion: monitoring.coreos.com/v1
kind: PodMonitor
metadata:
  name: {{ .ctx.Values.name }}
  labels:
    {{- include "mtg.labels" .ctx | nindent 4 }}
    {{- with .ctx.Values.global.observability.podMonitorLabels }}
    {{- toYaml . | nindent 4 }}
    {{- end }}
spec:
  selector:
    matchLabels:
      app: {{ .ctx.Values.name }}
  podMetricsEndpoints:
    - port: {{ .port }}
      path: {{ .path }}
      interval: {{ .ctx.Values.global.observability.scrapeInterval }}
      relabelings:
        - sourceLabels: [__meta_kubernetes_pod_label_app]
          targetLabel: {{ .label }}
        - sourceLabels: [__meta_kubernetes_pod_label_version]
          targetLabel: version
        - sourceLabels: [__meta_kubernetes_pod_label_mtg_quantum]
          targetLabel: quantum
{{- end }}
{{- end -}}

{{/*
One application service: Deployment, Service, PodMonitor. Its database, cache and broker are
published in the uniform env vars DB_URL, CACHE_URL and BROKER_URL, set only when the service
reaches that resource, so the boundaries are machine-checkable.
*/}}
{{- define "mtg.appService" -}}
{{- $v := .Values -}}
{{- $g := .Values.global -}}
apiVersion: apps/v1
kind: Deployment
metadata:
  name: {{ $v.name }}
  labels:
    {{- include "mtg.labels" . | nindent 4 }}
spec:
  replicas: {{ $v.replicas }}
  revisionHistoryLimit: 3
  strategy:
    type: {{ $v.strategy | default "RollingUpdate" }}
  selector:
    matchLabels:
      app: {{ $v.name }}
  template:
    metadata:
      labels:
        {{- include "mtg.labels" . | nindent 8 }}
      annotations:
        {{- include "mtg.podAnnotations" . | nindent 8 }}
    spec:
      {{- include "mtg.pullSecrets" . | nindent 6 }}
      terminationGracePeriodSeconds: 30
      containers:
        - name: {{ $v.name }}
          image: {{ include "mtg.image" . }}
          imagePullPolicy: {{ $g.image.pullPolicy }}
          ports:
            - name: http
              containerPort: 8080
              protocol: TCP
          env:
            - name: TZ
              value: {{ $g.timeZone | quote }}
            - name: SERVER_PORT
              value: "8080"
            - name: BPL_JVM_THREAD_COUNT
              value: "60"
            {{- with $v.javaToolOptions }}
            - name: JAVA_TOOL_OPTIONS
              value: {{ . | quote }}
            {{- end }}
            {{- if $v.database }}
            {{- $db := index $g.databases $v.database }}
            - name: DB_URL
              value: {{ printf "postgresql://%s:5432/%s" $v.database $db.database | quote }}
            - name: DB_USER
              value: {{ $db.user | quote }}
            - name: DB_PASSWORD
              valueFrom:
                secretKeyRef:
                  name: {{ $v.database }}-credentials
                  key: password
            - name: DB_POOL_MAX
              value: {{ $v.dbPoolMax | quote }}
            {{- end }}
            {{- if $v.cache }}
            - name: CACHE_URL
              value: {{ printf "redis://%s:6379" $v.cache | quote }}
            {{- end }}
            {{- if $v.broker }}
            - name: BROKER_URL
              value: {{ printf "amqp://%s:5672" $v.broker | quote }}
            - name: BROKER_USER
              value: {{ $g.brokerUser | quote }}
            - name: BROKER_PASSWORD
              valueFrom:
                secretKeyRef:
                  name: {{ $v.broker }}-credentials
                  key: password
            {{- end }}
            {{- if eq (toString $v.tokenSecret) "admin" }}
            - name: ADMIN_TOKEN_SECRET
              valueFrom:
                secretKeyRef:
                  name: mtg-admin-session
                  key: secret
            {{- else if eq (toString $v.tokenSecret) "student" }}
            - name: STUDENT_TOKEN_SECRET
              valueFrom:
                secretKeyRef:
                  name: mtg-student-session
                  key: secret
            {{- end }}
            {{- if hasKey $v "gradeDelayMs" }}
            - name: GRADE_DELAY_MS
              value: {{ $v.gradeDelayMs | quote }}
            {{- end }}
            {{- with $g.tracing.endpoint }}
            - name: MANAGEMENT_OPENTELEMETRY_TRACING_EXPORT_OTLP_ENDPOINT
              value: {{ . | quote }}
            {{- end }}
            - name: TRACING_SAMPLING_PROBABILITY
              value: {{ $g.tracing.samplingProbability | quote }}
          startupProbe:
            httpGet:
              path: /actuator/health/liveness
              port: http
            periodSeconds: 2
            failureThreshold: 90
            timeoutSeconds: 2
          readinessProbe:
            httpGet:
              path: /actuator/health/readiness
              port: http
            periodSeconds: 5
            timeoutSeconds: 3
            failureThreshold: 3
          livenessProbe:
            httpGet:
              path: /actuator/health/liveness
              port: http
            periodSeconds: 10
            timeoutSeconds: 3
            failureThreshold: 6
          resources:
            {{- toYaml $v.resources | nindent 12 }}
---
apiVersion: v1
kind: Service
metadata:
  name: {{ $v.name }}
  labels:
    {{- include "mtg.labels" . | nindent 4 }}
spec:
  selector:
    app: {{ $v.name }}
  ports:
    - name: http
      port: 8080
      targetPort: http
      appProtocol: http
{{ include "mtg.podMonitor" (dict "ctx" . "port" "http" "path" "/actuator/prometheus" "label" "service") }}
{{- end -}}

{{/* A gateway: nginx serving one UI and forwarding /svc/<service>/ to services in its quantum. */}}
{{- define "mtg.gateway" -}}
{{- $v := .Values -}}
{{- $g := .Values.global -}}
apiVersion: apps/v1
kind: Deployment
metadata:
  name: {{ $v.name }}
  labels:
    {{- include "mtg.labels" . | nindent 4 }}
spec:
  replicas: {{ $v.replicas }}
  revisionHistoryLimit: 3
  selector:
    matchLabels:
      app: {{ $v.name }}
  template:
    metadata:
      labels:
        {{- include "mtg.labels" . | nindent 8 }}
      annotations:
        {{- include "mtg.podAnnotations" (merge (dict "scrapePort" "8080" "scrapePath" "/healthz") .) | nindent 8 }}
    spec:
      {{- include "mtg.pullSecrets" . | nindent 6 }}
      containers:
        - name: {{ $v.name }}
          image: {{ include "mtg.image" . }}
          imagePullPolicy: {{ $g.image.pullPolicy }}
          ports:
            - name: http
              containerPort: 8080
              protocol: TCP
          env:
            - name: PORT
              value: "8080"
            - name: UI_THEME
              value: {{ $g.ui.theme | quote }}
            - name: TZ
              value: {{ $g.timeZone | quote }}
          readinessProbe:
            httpGet:
              path: /healthz
              port: http
            periodSeconds: 5
          livenessProbe:
            httpGet:
              path: /healthz
              port: http
            periodSeconds: 10
            timeoutSeconds: 3
          resources:
            {{- toYaml $v.resources | nindent 12 }}
---
apiVersion: v1
kind: Service
metadata:
  name: {{ $v.name }}
  labels:
    {{- include "mtg.labels" . | nindent 4 }}
spec:
  selector:
    app: {{ $v.name }}
  ports:
    - name: http
      port: 8080
      targetPort: http
      appProtocol: http
{{- end -}}
