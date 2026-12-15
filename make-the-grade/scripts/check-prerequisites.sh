#!/usr/bin/env bash
# Will Make the Grade work on this cluster? This script only observes: it installs nothing and
# changes nothing. It reports three tiers, matching the README's prerequisites:
#   1. Required to install and run         (a failure here exits 1)
#   2. Required to build your own images   (warns only)
#   3. Needed by the dashboard and the runtime fitness functions (warns only)
# Every line is ok, missing, not responding or skipped, with the reason.
#
# Usage: scripts/check-prerequisites.sh [--quiet]     --quiet prints only the failures
# Environment: NAMESPACE (default mtg), OBSERVABILITY_NAMESPACE (default observability),
#              ISTIO_NAMESPACE (default istio-system)
# Portable: bash 4, kubectl, helm, curl. No jq.

NAMESPACE="${NAMESPACE:-mtg}"
OBS_NS="${OBSERVABILITY_NAMESPACE:-observability}"
ISTIO_NS="${ISTIO_NAMESPACE:-istio-system}"
QUIET=0
[[ "${1:-}" == "--quiet" ]] && QUIET=1
SETUP="kubernetes-setup/README.md"
MIN_K8S_MINOR=29

TIER1_FAILED=()
TIER3_FAILED=()
TIER2_FAILED=()
CURRENT_TIER=1

line() { # status message
  local status="$1"; shift
  if [[ "$status" != ok && "$status" != skipped ]]; then
    case "$CURRENT_TIER" in
      1) TIER1_FAILED+=("$*") ;;
      2) TIER2_FAILED+=("$*") ;;
      3) TIER3_FAILED+=("$*") ;;
    esac
  fi
  if [[ $QUIET -eq 1 && ( "$status" == ok || "$status" == skipped ) ]]; then return; fi
  printf '  %-15s %s\n' "$status" "$*"
}
header() { CURRENT_TIER="$1"; [[ $QUIET -eq 1 ]] || printf '\n%s\n' "$2"; }
have() { command -v "$1" >/dev/null 2>&1; }

# ready_deploy NAMESPACE NAME: prints "ready/desired"
ready_deploy() {
  kubectl -n "$1" get deploy "$2" -o jsonpath='{.status.readyReplicas}/{.spec.replicas}' 2>/dev/null
}
pod_ready() { # namespace selector: true when at least one pod matching is Ready
  kubectl -n "$1" get pods -l "$2" -o jsonpath='{range .items[*]}{.status.conditions[?(@.type=="Ready")].status}{"\n"}{end}' 2>/dev/null | grep -q True
}

[[ $QUIET -eq 1 ]] || echo "Make the Grade prerequisite check (observes only; installs and changes nothing)."

# ---- Tier 1 ----------------------------------------------------------------------------------
header 1 "1. Required to install and run"
CLUSTER_OK=0
if have kubectl; then
  line ok "kubectl $(kubectl version --client -o yaml 2>/dev/null | sed -n 's/^ *gitVersion: //p' | head -1) on PATH"
  context="$(kubectl config current-context 2>/dev/null)"
  if [[ -z "$context" ]]; then
    line missing "a current kubectl context: point KUBECONFIG or the current context at your cluster"
  elif kubectl get --raw /readyz >/dev/null 2>&1 || kubectl get namespaces >/dev/null 2>&1; then
    line ok "cluster reachable: current context '$context' (everything acts on this cluster)"
    CLUSTER_OK=1
  else
    line "not responding" "the cluster of current context '$context' does not answer"
  fi
else
  line missing "kubectl: https://kubernetes.io/docs/tasks/tools/"
fi
if have helm; then
  line ok "helm $(helm version --short 2>/dev/null) on PATH"
else
  line missing "helm: https://helm.sh/docs/intro/install/"
fi
if have python3; then
  line ok "python3 $(python3 -c 'import platform; print(platform.python_version())') on PATH (the walk script and the simulator)"
else
  line missing "python3: the walk script and the student simulator need it (https://www.python.org/downloads/)"
fi
if have curl; then
  line ok "curl on PATH (the walk script)"
else
  line missing "curl: the walk script needs it (https://curl.se/download.html)"
fi
if [[ $CLUSTER_OK -eq 1 ]]; then
  server="$(kubectl version -o yaml 2>/dev/null | sed -n '/serverVersion:/,$p' | sed -n 's/^ *gitVersion: //p' | head -1)"
  minor="$(kubectl version -o yaml 2>/dev/null | sed -n '/serverVersion:/,$p' | sed -n 's/^ *minor: //p' | head -1 | tr -dc '0-9')"
  if [[ -n "$minor" && "$minor" -ge $MIN_K8S_MINOR ]]; then
    line ok "Kubernetes $server (the chart needs 1.$MIN_K8S_MINOR or later)"
  else
    line missing "Kubernetes 1.$MIN_K8S_MINOR or later (the server reports ${server:-an unknown version})"
  fi
  if kubectl get namespace "$NAMESPACE" >/dev/null 2>&1; then
    for d in admin-signin-service test-admin-service reporting-service student-signin-service \
             test-publisher-service test-taker-service auto-grader-service answer-recorder-service \
             admin-gateway testing-gateway test-db answers-db qa-cache admin-broker testing-broker; do
      state="$(ready_deploy "$NAMESPACE" "$d")"
      if [[ -z "$state" ]]; then
        line missing "Deployment $NAMESPACE/$d: not installed"
      elif [[ "${state%/*}" == "${state#*/}" && "${state#*/}" != 0 ]]; then
        line ok "Deployment $NAMESPACE/$d ready ($state)"
      else
        line "not responding" "Deployment $NAMESPACE/$d is not ready (${state/#\//0/})"
      fi
    done
  else
    line skipped "Deployments: namespace $NAMESPACE does not exist yet (nothing installed, nothing to check)"
  fi
else
  line skipped "Kubernetes version and Deployments: no reachable cluster"
fi

# ---- Tier 2 ----------------------------------------------------------------------------------
header 2 "2. Required to build your own images (optional: the published images make building unnecessary)"
if have docker; then
  if docker info >/dev/null 2>&1; then
    line ok "docker with a running daemon"
  else
    line "not responding" "docker is installed but its daemon is not running"
  fi
else
  line missing "docker: https://docs.docker.com/get-started/get-docker/"
fi
if have pack; then
  line ok "pack $(pack version 2>/dev/null) on PATH"
else
  line missing "pack: https://buildpacks.io/docs/for-platform-operators/how-to/integrate-ci/pack/"
fi

# ---- Tier 3 ----------------------------------------------------------------------------------
header 3 "3. Needed by the dashboard and the runtime fitness functions (see $SETUP)"
if [[ $CLUSTER_OK -eq 1 ]]; then
  if [[ "$(kubectl get namespace "$NAMESPACE" -o jsonpath='{.metadata.labels.istio-injection}' 2>/dev/null)" == enabled ]]; then
    line ok "namespace $NAMESPACE labeled istio-injection=enabled"
  elif kubectl get namespace "$NAMESPACE" >/dev/null 2>&1; then
    line missing "the istio-injection label on namespace $NAMESPACE: no sidecars, so no mesh telemetry and no fault injection (see $SETUP)"
  else
    line missing "namespace $NAMESPACE with the istio-injection label: create and label it before installing, or the services run without sidecars (see $SETUP)"
  fi
  state="$(ready_deploy "$ISTIO_NS" istiod)"
  if [[ -n "$state" && "${state%/*}" == "${state#*/}" ]]; then
    line ok "istiod ready in $ISTIO_NS ($state)"
  elif [[ -n "$state" ]]; then
    line "not responding" "istiod is not ready in $ISTIO_NS: sidecars are not injected, mesh fitness functions will not run (see $SETUP)"
  else
    line missing "Istio (istiod in $ISTIO_NS): no mesh, so no mesh telemetry and no fault injection (see $SETUP)"
  fi
  if kubectl get crd podmonitors.monitoring.coreos.com >/dev/null 2>&1; then
    line ok "Prometheus Operator CRDs (podmonitors.monitoring.coreos.com)"
  else
    line missing "the Prometheus Operator CRDs: the chart renders no PodMonitors, so nothing is scraped (see $SETUP)"
  fi
  if pod_ready "$OBS_NS" "app.kubernetes.io/name=prometheus"; then
    line ok "a Prometheus pod ready in $OBS_NS"
  else
    line missing "Prometheus is not running in $OBS_NS: no metrics, no dashboard data, no runtime fitness functions (see $SETUP)"
  fi
  if pod_ready "$OBS_NS" "app.kubernetes.io/name=grafana"; then
    line ok "a Grafana pod ready in $OBS_NS"
  else
    line missing "Grafana is not running in $OBS_NS: the Make the Grade: test day dashboard will not be shown (see $SETUP)"
  fi
  if ! kubectl -n "$OBS_NS" get service tempo >/dev/null 2>&1; then
    line missing "Tempo (Service tempo in $OBS_NS): end-to-end traces and per-hop latency will not be available (see $SETUP)"
  elif kubectl -n "$OBS_NS" get --raw "/api/v1/namespaces/$OBS_NS/services/tempo:3200/proxy/ready" >/dev/null 2>&1; then
    line ok "Tempo answering on its query port (3200) in $OBS_NS"
  else
    line "not responding" "Tempo is not responding: end-to-end traces and per-hop latency will not be available (see $SETUP)"
  fi
else
  line skipped "mesh and observability: no reachable cluster"
fi

# ---- Verdict ---------------------------------------------------------------------------------
pieces() { # the part of each failure before its first colon, joined with "; "
  local out="" item
  for item in "$@"; do out+="${out:+; }${item%%:*}"; done
  printf '%s' "$out"
}
echo
if [[ ${#TIER1_FAILED[@]} -gt 0 ]]; then
  echo "The demonstration may not work correctly. The cause: $(pieces "${TIER1_FAILED[@]}")."
  exit 1
fi
if [[ ${#TIER3_FAILED[@]} -gt 0 ]]; then
  echo "The demonstration should work, but the dashboard and the runtime fitness functions may not work correctly. The cause: $(pieces "${TIER3_FAILED[@]}") (see $SETUP)."
else
  echo "The demonstration should work: everything it needs is in place."
fi
exit 0
