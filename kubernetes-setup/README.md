# Kubernetes setup

Everything Make the Grade needs on the cluster that its own Helm chart does not install,
in the order to install it. The app installs and runs on a bare cluster with none of this;
each layer exists for the fitness functions that read it. Install a layer when a fitness
function calls for it, and no earlier.

The app's chart carries what belongs to the app: the two PostgreSQL instances, the Valkey
cache, the RabbitMQ broker and the two gateways. `helm install` alone brings the system up.
The layers below are cluster-wide and shared by anything else that runs on it.

| Layer | What it gives the fitness functions | Which ones need it |
|---|---|---|
| A local Kubernetes | the deployed configuration, the pods, the databases, the queues | data ownership, consistency, the connection limit, queue depth, the scale-up action |
| Istio | which service actually talked to which, over the wire; fault injection | communication style, the quantum boundary, the fault-injection runs |
| kube-prometheus-stack | the latency histograms, the queue-depth and pool metrics, the mesh telemetry, the Grafana dashboard | responsiveness, scalability, queue depth, connection waits, NDQMS traffic |
| Tempo | one answer's journey as a trace across two broker hops | responsiveness per hop, end-to-end tracing |

The fitness functions, their ADL files and the MCP server that reads these layers live in
the companion repository `aac-make-the-grade-fitness`; its README holds the exact command
for each. The versions below are the ones these instructions were exercised against, on
Docker Desktop Kubernetes and on kind.

## New to Kubernetes?

You do not need to know Kubernetes, Helm or Istio to read the book, but running this system
uses all three. If they are new to you, start here:

- *Kubernetes: Up and Running*, the O'Reilly book, is a good first read on what Kubernetes is
  and how `kubectl` works with it:
  https://learning.oreilly.com/library/view/kubernetes-up-and/9781098110192/
- Interactive O'Reilly labs that run in your browser, with nothing to install:
  - Kubernetes basics (clusters, pods, deployments, services, `kubectl`): https://www.dijure.com/labs/lab_basics/
  - Helm, the package manager this system installs with: https://www.dijure.com/labs/lab_helm/
  - Istio, the service mesh the fitness functions read and inject faults through: https://www.dijure.com/labs/lab_istio-intro/
  - Prometheus and Grafana, the metrics and dashboard layer: https://www.dijure.com/labs/lab_prometheus-grafana/
  - The full collection: https://www.dijure.com/labs/

## Words used here

- **Cluster layers**: software installed once on a cluster and shared by every app on it.
  This system's fitness functions read three: a service mesh, a metrics stack and a trace
  store.
- **Service mesh** (Istio): runs a small proxy, the **sidecar**, beside every container in a
  pod. Every request in or out goes through it, so the mesh can count, time and delay traffic
  without changing the app.
- **Prometheus**: collects numbers from every pod at a fixed **scrape interval** (15 seconds
  with this directory's values), so a metric is always up to one interval old.
- **PodMonitor**: a small Kubernetes object that tells the Prometheus Operator which pods to
  scrape. The app's chart ships one per service.
- **Tempo**: stores traces, the record of one request's path through several services.
- **Grafana**: draws dashboards from Prometheus and Tempo.

## Versions

The one place that names versions. `install.sh` pins each of them, and the book points here
rather than printing them, because releases move faster than books. Override any pin with
`ISTIO_VERSION`, `KPS_VERSION` or `TEMPO_VERSION`.

| Layer | Pinned release | Where newer releases are announced |
|---|---|---|
| Istio | 1.31.4 | https://istio.io/latest/news/releases/ |
| kube-prometheus-stack (Prometheus Operator, Prometheus, Grafana) | chart 93.1.0 | https://github.com/prometheus-community/helm-charts/releases |
| Tempo | chart 3.2.1, from `grafana-community/helm-charts` | https://github.com/grafana-community/helm-charts/releases |

A newer release usually works. When one does not, the pinned one is what these steps were
exercised against.

## Check first, then install

Every command in this README runs from the app repository's root and acts on kubectl's
current context; point `KUBECONFIG` or the current context at the cluster you mean first.

Nothing here has to be typed by hand. Before installing anything, ask the cluster what it
has; the check only observes and names what each missing layer would disable:

```bash
make-the-grade/scripts/check-prerequisites.sh
```

Then install the layers, all three in order or one at a time. The script runs exactly the
steps in sections 2 to 4 below and is safe to run again:

```bash
kubernetes-setup/install.sh              # istio, then prometheus and grafana, then tempo
kubernetes-setup/install.sh tempo        # one layer
```

The Grafana dashboard needs no step of its own: the app chart ships it as a ConfigMap and
the Grafana sidecar imports it once the stack is up.

## Where each tool comes from

This repository installs none of these; the links are the upstream install pages the
sections below assume.

| Tool | Install page |
|---|---|
| kubectl | https://kubernetes.io/docs/tasks/tools/ |
| Helm | https://helm.sh/docs/intro/install/ |
| kind | https://kind.sigs.k8s.io/docs/user/quick-start/ |
| minikube | https://minikube.sigs.k8s.io/docs/start/ |
| Docker Desktop with Kubernetes | https://docs.docker.com/desktop/features/kubernetes/ |
| Istio and istioctl | https://istio.io/latest/docs/setup/getting-started/#install |
| kube-prometheus-stack (Prometheus Operator, Prometheus, Grafana) | https://github.com/prometheus-community/helm-charts/tree/main/charts/kube-prometheus-stack |
| Tempo | https://grafana.com/docs/helm-charts/tempo/latest/ |
| Grafana dashboard provisioning by sidecar | https://github.com/grafana/helm-charts/tree/main/charts/grafana#sidecar-for-dashboards |

## On a shared or existing cluster

The steps below assume a cluster you control, such as a local one, with nothing else on it.
A shared cluster may already run some of these layers, under its own rules. Check these five
things before you install, because each one fails quietly:

1. **Pod Security.** Istio's sidecar starts with an init container that needs the `NET_ADMIN`
   and `NET_RAW` capabilities. A cluster that enforces the `baseline` or `restricted` Pod
   Security standard rejects it, and every Deployment in `mtg` stays at zero pods; the cause
   shows only in `kubectl -n mtg get events` ("violates PodSecurity"). Either label the one
   namespace to allow it, `kubectl label namespace mtg pod-security.kubernetes.io/enforce=privileged`,
   or ask the cluster's owner for Istio's CNI plugin, which removes the need cluster-wide.
2. **A scoped mesh.** Istio can be limited to labeled namespaces (`discoverySelectors`). If
   yours is, add the label it expects to `mtg` as well as `istio-injection=enabled`; without
   it the pods start with no sidecar, and the fitness functions that read the mesh go blind.
3. **The CNI's load balancing.** Some network plugins, Cilium with its socket-level load
   balancing for example, translate a Service address to a pod address before the sidecar
   sees the connection. HTTP still reports correctly, but database, cache and broker
   connections then show in the mesh as `PassthroughCluster`, so the observed half of the
   data-ownership and cache-ownership fitness functions is blind and fails. Their
   configuration half, and the deterministic `check_data_boundaries.py`, still work. The fix
   is a cluster-wide setting (for Cilium, `socketLB.hostNamespaceOnly=true`) and the
   cluster owner's call.
4. **An existing Prometheus.** It must select the chart's PodMonitors (see the table below).
   If it also scrapes pods by annotation (a `kubernetes-pods` job), it scrapes every sidecar a
   second time and the mesh's request counts double; shares and percentiles are unaffected.
5. **The scrape interval.** The fitness repository's waits ("two scrapes, 30 seconds") assume
   15 seconds. On a Prometheus that scrapes every 30 seconds, double them.

## What the app chart assumes

The chart under `make-the-grade/charts/mtg/` is written against these names. Keep them, or
override the matching chart value.

| Assumption | Value | Chart value if you change it |
|---|---|---|
| Namespace of Prometheus, Grafana and Tempo | `observability` | `global.tracing.endpoint` |
| Tempo Service and OTLP HTTP port | `tempo`, `4318` | `global.tracing.endpoint` |
| Tempo query API, for the MCP server and Grafana | port `3200` | `TEMPO_URL` on the MCP server |
| Prometheus selects the chart's PodMonitors | each carries `release: kube-prometheus-stack`, which a default kube-prometheus-stack install named `kube-prometheus-stack` selects; `podMonitorSelectorNilUsesHelmValues: false` in this directory's values selects them under any release name | none: if your Prometheus selects on another label, the scrape targets never appear |
| Grafana sidecar imports dashboards from every namespace, filed by folder | `searchNamespace: ALL`, `folderAnnotation: grafana_folder` | none: the dashboard does not appear otherwise |
| Istio profile | `demo` (`default` also works) | none |
| Namespace label for sidecar injection | `istio-injection=enabled` on `mtg` | none |

## 1. A local Kubernetes

kind, minikube, or Docker Desktop's Kubernetes, with `kubectl` and `helm` on the path. The
generated `make-the-grade/README.md` opens with a Prerequisites section that links each
install page. The published images on GHCR mean nothing has to be built to install; anyone
building their own images needs an explicit image-load step afterwards, and
`make-the-grade/scripts/load-images.sh` does it.

## 2. Istio

Istio 1.31.4 with the `demo` profile (see [Versions](#versions)); `install.sh` pins that
release, and uses an `istioctl` already on your PATH only when it is that version.

```bash
curl -L https://istio.io/downloadIstio | ISTIO_VERSION=1.31.4 sh -   # then put istio-*/bin on your PATH
istioctl install --set profile=demo -y
kubectl get namespace mtg >/dev/null 2>&1 || kubectl create namespace mtg
kubectl label namespace mtg istio-injection=enabled --overwrite
```

Label the namespace before `helm install`. If the app is already running, upgrade it once
after the layers are in (so the chart creates its `PodMonitor`s) and restart it (so the
sidecars are injected):

```bash
helm upgrade mtg make-the-grade/charts/mtg -n mtg --reuse-values
kubectl -n mtg rollout restart deployment
```

Verify: every pod in `mtg` reads `2/2` READY.

The fault-injection runs in the fitness repository apply Istio `VirtualService` resources
to the `mtg` namespace; they need the mesh, and nothing else does.

## 3. Prometheus and Grafana

kube-prometheus-stack 93.1.0 (see [Versions](#versions)); `install.sh` pins that chart version.

```bash
helm repo add prometheus-community https://prometheus-community.github.io/helm-charts
helm repo update
helm install kube-prometheus-stack prometheus-community/kube-prometheus-stack \
  --version 93.1.0 -n observability --create-namespace -f kubernetes-setup/values-kube-prometheus-stack.yaml
```

[`values-kube-prometheus-stack.yaml`](values-kube-prometheus-stack.yaml) holds the four
settings from the table above. Verify after the app is deployed and a test day has run
(`make-the-grade/scripts/walk-test-day.sh`):

```bash
kubectl -n observability port-forward svc/kube-prometheus-stack-prometheus 9090:9090 &
# in http://localhost:9090
count(up{job=~"mtg/.*",job!~".*istio-proxy"})              # 10: one per Java service, plus the two brokers
rabbitmq_queue_messages_ready{queue="student-answer"}      # the queue depth the chapter graphs
count(up{job=~".*istio-proxy.*"})                          # non-zero: the sidecar PodMonitor scrapes
sum(istio_requests_total{destination_workload_namespace="mtg"})   # non-zero
```

If the first query is empty, `kubectl -n mtg get podmonitor` most likely lists nothing:
the system was installed before these layers, and the chart creates its `PodMonitor`s only
when the Prometheus Operator's CRDs exist at install time. Run
`helm upgrade mtg make-the-grade/charts/mtg -n mtg --reuse-values`; a restart does not help.
If the third or fourth query is empty, the sidecar PodMonitor is not scraping or the
namespace is not injected; `make-the-grade/README.md`, under Observability, explains why
the chart builds that PodMonitor's address from the pod IP.

Grafana: the user is `admin`, and the chart generates the password into a Secret:

```bash
kubectl -n observability get secret -l app.kubernetes.io/component=admin-secret \
  -o jsonpath='{.items[0].data.admin-password}' | base64 -d; echo
kubectl -n observability port-forward svc/kube-prometheus-stack-grafana 3000:80 &
```

Then open http://localhost:3000/d/mtg-test-day, the dashboard `Make the Grade: test day` in
the folder `Make the Grade`. It is shipped by the app chart
as a ConfigMap and imported by the Grafana sidecar.

## 4. Tempo

The `tempo` chart 3.2.1 from the `grafana-community/helm-charts` repository, where Grafana moved
it (see [Versions](#versions)); `install.sh` pins that chart version.

```bash
helm repo add grafana-community https://grafana-community.github.io/helm-charts
helm repo update
helm install tempo grafana-community/tempo --version 3.2.1 -n observability -f kubernetes-setup/values-tempo.yaml
kubectl apply -f kubernetes-setup/grafana-tempo-datasource.yaml
```

[`values-tempo.yaml`](values-tempo.yaml) opens the OTLP receivers the services export to.
[`grafana-tempo-datasource.yaml`](grafana-tempo-datasource.yaml) is the Grafana datasource
that makes traces queryable. It is a cluster resource, applied once, and the app chart
deliberately does not ship it: two deployments would each try to create a `Tempo`
datasource and collide. The kube-prometheus-stack datasource sidecar picks it up from the
`grafana_datasource: "1"` label.

Verify: walk a test day, then in Grafana, Explore with the Tempo datasource and search
`{resource.service.name="test-taker-service" && name="http post /answer"}`. One trace spanning
`test-taker-service`, `auto-grader-service` and `answer-recorder-service` across the two
broker hops.

## 5. Reaching Prometheus and Tempo from the fitness functions

The MCP server in the fitness repository reads both over port-forwards in a second
terminal:

```bash
kubectl -n observability port-forward svc/kube-prometheus-stack-prometheus 9090:9090 &
kubectl -n observability port-forward svc/tempo 3200:3200 &
```

`PROM_URL` and `TEMPO_URL` on the server default to those two addresses; the fitness
repository's README holds every setting.

## 6. Clean up

Remove the system first (the Clean up section of `make-the-grade/README.md`), then these
layers in the reverse order of installing them. Skip any layer that something else on your
cluster uses.

```bash
ps -eo pid,args | awk '$2 ~ /(^|\/)kubectl$/ && /port-forward svc\/(kube-prometheus-stack|tempo)/ {print $1}' | xargs -r kill
kubectl delete -f kubernetes-setup/grafana-tempo-datasource.yaml --ignore-not-found
helm uninstall tempo -n observability
helm uninstall kube-prometheus-stack -n observability
kubectl delete namespace observability
kubectl get crd -o name | grep monitoring.coreos.com | xargs kubectl delete   # Helm leaves these
istioctl uninstall --purge -y
kubectl delete namespace istio-system
helm repo remove prometheus-community grafana   # optional: the chart repositories on your machine
```

Verify: `kubectl get namespace` lists neither `observability` nor `istio-system`, and
`kubectl get crd | grep -c 'monitoring.coreos.com\|istio.io'` prints 0. A local cluster made
only for this chapter can go entirely instead: `kind delete cluster`, `minikube delete`, or
Reset Kubernetes Cluster in Docker Desktop's settings.
