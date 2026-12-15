#!/usr/bin/env bash
# Installs the cluster layers that Make the Grade's dashboard and runtime fitness functions
# read, in the order README.md documents them, and nothing else. The app itself installs
# from its Helm chart and needs none of this. Safe to run again: every step is an
# upgrade-or-install or an apply.
#
#   kubernetes-setup/install.sh              # all three layers, in order
#   kubernetes-setup/install.sh istio        # one layer: istio | prometheus | tempo
#
# Needs kubectl and helm on the path with the cluster as the current context, and curl.
# istioctl is downloaded into kubernetes-setup/.istio/ when it is not already on the path.
# The versions are pinned to the ones README.md was exercised against; override with
# ISTIO_VERSION, KPS_VERSION or TEMPO_VERSION.
# The app chart assumes the namespace names below; change them only together with the
# chart values the README table lists.
set -euo pipefail
cd "$(dirname "$0")"

NAMESPACE="${NAMESPACE:-mtg}"
OBS_NS="${OBS_NS:-observability}"
ISTIO_VERSION="${ISTIO_VERSION:-1.31.4}"
KPS_VERSION="${KPS_VERSION:-93.1.0}"
TEMPO_VERSION="${TEMPO_VERSION:-3.2.1}"

need() {
  command -v "$1" >/dev/null 2>&1 || { echo "missing: $1 (README.md links its install page)"; exit 1; }
}
need kubectl
need helm
need curl
kubectl cluster-info >/dev/null 2>&1 || { echo "kubectl cannot reach a cluster; check the current context"; exit 1; }

install_istio() {
  if ! command -v istioctl >/dev/null 2>&1 || \
     [ "$(istioctl version --remote=false 2>/dev/null | sed -n "s/^client version: //p" | head -1)" != "$ISTIO_VERSION" ]; then
    mkdir -p .istio
    local dir
    dir=$(ls -d ".istio/istio-$ISTIO_VERSION" 2>/dev/null || true)
    if [ -z "$dir" ]; then
      (cd .istio && curl -sL https://istio.io/downloadIstio | ISTIO_VERSION="$ISTIO_VERSION" sh -)
      dir=".istio/istio-$ISTIO_VERSION"
    fi
    export PATH="$PWD/$dir/bin:$PATH"
  fi
  istioctl install --set profile=demo -y
  kubectl get namespace "$NAMESPACE" >/dev/null 2>&1 || kubectl create namespace "$NAMESPACE"
  kubectl label namespace "$NAMESPACE" istio-injection=enabled --overwrite
  echo "istio: installed with the demo profile; namespace $NAMESPACE labeled for injection"
  echo "       if the app is already running: kubectl -n $NAMESPACE rollout restart deployment"
}

install_prometheus() {
  helm repo add prometheus-community https://prometheus-community.github.io/helm-charts >/dev/null 2>&1 || true
  helm repo update >/dev/null
  helm upgrade --install kube-prometheus-stack prometheus-community/kube-prometheus-stack \
    --version "$KPS_VERSION" -n "$OBS_NS" --create-namespace -f values-kube-prometheus-stack.yaml --wait --timeout 10m
  echo "prometheus and grafana: installed in $OBS_NS"
}

install_tempo() {
  helm repo add grafana-community https://grafana-community.github.io/helm-charts >/dev/null 2>&1 || true
  helm repo update >/dev/null
  helm upgrade --install tempo grafana-community/tempo \
    --version "$TEMPO_VERSION" -n "$OBS_NS" --create-namespace -f values-tempo.yaml --wait --timeout 5m
  kubectl apply -f grafana-tempo-datasource.yaml
  echo "tempo: installed in $OBS_NS; the Grafana datasource is applied"
}

case "${1:-all}" in
  istio) install_istio ;;
  prometheus) install_prometheus ;;
  tempo) install_tempo ;;
  all) install_istio; install_prometheus; install_tempo ;;
  *) echo "usage: $0 [all|istio|prometheus|tempo]"; exit 2 ;;
esac

echo "done. Confirm every layer responds: make-the-grade/scripts/check-prerequisites.sh"
