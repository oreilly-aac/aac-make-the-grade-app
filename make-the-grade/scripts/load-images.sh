#!/usr/bin/env bash
# Loads the locally built Make the Grade images into a local Kubernetes cluster.
#
# Every local distribution needs an explicit step: a cluster runs its own container runtime and
# does not see the images in your Docker daemon by magic. This script detects the distribution
# from kubectl's current context and loads the ten images built by scripts/build-images.sh.
#
# Environment (match what you gave build-images.sh):
#   REGISTRY   registry prefix the images were built under (unset: local)
#   IMAGE_TAG  image tag (default: latest)
#   CLUSTER    override the detected distribution: kind, minikube, k3d, docker-desktop
#
# Docker Desktop: its Kubernetes runs its own containerd and keeps serving a stale copy of an image
# tag it has already pulled when pullPolicy is IfNotPresent. So build under a FRESH tag every time
# and push it to a local registry, then install with that registry and tag:
#   docker run -d --restart=always -p 127.0.0.1:5001:5000 --name mtg-registry registry:2
#   export REGISTRY=localhost:5001 IMAGE_TAG=dev-$(date +%Y%m%d%H%M%S) PUSH=1
#   scripts/build-images.sh && scripts/load-images.sh
#   helm upgrade --install mtg charts/mtg -n mtg --set global.image.registry=$REGISTRY \
#     --set global.image.tag=$IMAGE_TAG --set global.image.pullPolicy=IfNotPresent
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
REGISTRY="${REGISTRY:-local}"
REGISTRY="${REGISTRY%/}"
IMAGE_TAG="${IMAGE_TAG:-latest}"

mapfile -t NAMES < <("$ROOT/scripts/build-images.sh" --list)
IMAGES=()
for name in "${NAMES[@]}"; do
  IMAGES+=("$REGISTRY/$name:$IMAGE_TAG")
done

for image in "${IMAGES[@]}"; do
  docker image inspect "$image" >/dev/null 2>&1 || {
    echo "load-images: $image is not in the Docker daemon; run scripts/build-images.sh first" >&2
    exit 1
  }
done

context="$(kubectl config current-context 2>/dev/null || true)"
detect() {
  if [[ -n "${CLUSTER:-}" ]]; then echo "$CLUSTER"; return; fi
  case "$context" in
    kind-*) echo kind ;;
    minikube) echo minikube ;;
    k3d-*) echo k3d ;;
    docker-desktop) echo docker-desktop ;;
    *) echo unknown ;;
  esac
}

kind_of="$(detect)"
echo "Loading ${#IMAGES[@]} images tagged $IMAGE_TAG into the '$context' cluster ($kind_of)."
case "$kind_of" in
  kind)
    kind load docker-image --name "${context#kind-}" "${IMAGES[@]}"
    ;;
  minikube)
    for image in "${IMAGES[@]}"; do minikube image load "$image"; done
    ;;
  k3d)
    k3d image import --cluster "${context#k3d-}" "${IMAGES[@]}"
    ;;
  docker-desktop)
    if [[ "$REGISTRY" == "local" ]]; then
      echo "Docker Desktop: push to a local registry under a fresh tag instead (see the top of this script)." >&2
      exit 1
    fi
    for image in "${IMAGES[@]}"; do docker push "$image"; done
    echo "Pushed. Install with --set global.image.registry=$REGISTRY --set global.image.tag=$IMAGE_TAG"
    ;;
  *)
    echo "load-images: cannot tell how to load images into context '$context'." >&2
    echo "Push them to a registry the cluster can pull from (REGISTRY=... PUSH=1 scripts/build-images.sh)," >&2
    echo "or set CLUSTER=kind|minikube|k3d|docker-desktop." >&2
    exit 1
    ;;
esac
echo "Done. Install or upgrade with: --set global.image.registry=$REGISTRY --set global.image.tag=$IMAGE_TAG --set global.image.pullPolicy=IfNotPresent"
