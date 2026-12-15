#!/usr/bin/env bash
# Builds the ten Make the Grade images with Cloud Native Buildpacks (the pack CLI and the Paketo
# base builder). The host needs only a Docker daemon and pack: no JDK, Maven or Node, because the
# Java buildpack compiles each Maven module inside the builder and the web servers buildpack
# builds each React UI and serves it with nginx. There are no Dockerfiles.
#
# Environment:
#   REGISTRY   registry prefix, for example ghcr.io/oreilly-aac or localhost:5001 (unset: local)
#   IMAGE_TAG  image tag (default: latest)
#   PUSH       1 pushes each image after building it
#   BUILDER    builder image (default: paketobuildpacks/ubuntu-noble-builder:latest)
#
# Usage:
#   scripts/build-images.sh                 build all ten images
#   scripts/build-images.sh --list          print the ten image names, one per line; build nothing
#   scripts/build-images.sh NAME [NAME...]  build only those images (names as printed by --list)
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
REGISTRY="${REGISTRY:-local}"
REGISTRY="${REGISTRY%/}"
IMAGE_TAG="${IMAGE_TAG:-latest}"
PUSH="${PUSH:-0}"
BUILDER="${BUILDER:-paketobuildpacks/ubuntu-noble-builder:latest}"
JAVA_VERSION="$(tr -d '[:space:]' < "$ROOT/.java-version")"

# image name -> source directory (a Maven module, or a gateway with its UI)
declare -A SOURCES=(
  [mtg-admin-signin-service]=admin/admin-signin-service
  [mtg-test-admin-service]=admin/test-admin-service
  [mtg-reporting-service]=admin/reporting-service
  [mtg-student-signin-service]=testing/student-signin-service
  [mtg-test-publisher-service]=testing/test-publisher-service
  [mtg-test-taker-service]=testing/test-taker-service
  [mtg-auto-grader-service]=testing/auto-grader-service
  [mtg-answer-recorder-service]=testing/answer-recorder-service
  [mtg-admin-gateway]=gateways/admin-gateway
  [mtg-testing-gateway]=gateways/testing-gateway
)
ORDER=(
  mtg-admin-signin-service mtg-test-admin-service mtg-reporting-service
  mtg-student-signin-service mtg-test-publisher-service mtg-test-taker-service
  mtg-auto-grader-service mtg-answer-recorder-service
  mtg-admin-gateway mtg-testing-gateway
)

if [[ "${1:-}" == "--list" ]]; then
  printf '%s\n' "${ORDER[@]}"
  exit 0
fi

selected=("$@")
if [[ ${#selected[@]} -eq 0 ]]; then
  selected=("${ORDER[@]}")
fi
for name in "${selected[@]}"; do
  if [[ -z "${SOURCES[$name]+x}" ]]; then
    echo "build-images: unknown image '$name'. Known images (scripts/build-images.sh --list):" >&2
    printf '  %s\n' "${ORDER[@]}" >&2
    exit 2
  fi
done

command -v pack >/dev/null || { echo "build-images: the pack CLI is not on PATH (https://buildpacks.io/docs/for-platform-operators/how-to/integrate-ci/pack/)" >&2; exit 1; }
docker info >/dev/null 2>&1 || { echo "build-images: no running Docker daemon" >&2; exit 1; }

build_java() {
  local image="$1" module="$2"
  pack build "$image" \
    --builder "$BUILDER" \
    --path "$ROOT" \
    --descriptor "$ROOT/scripts/buildpacks/java-project.toml" \
    --env BP_JVM_VERSION="$JAVA_VERSION" \
    --env BP_MAVEN_BUILT_MODULE="$module" \
    --env BP_MAVEN_BUILT_ARTIFACT="$module/target/*-exec.jar" \
    --env BP_MAVEN_BUILD_ARGUMENTS="-B --no-transfer-progress -Dmaven.test.skip=true -Dpmd.skip=true package -pl $module" \
    --pull-policy if-not-present \
    --trust-builder
}

build_gateway() {
  local image="$1" dir="$2"
  # gateways/<name>/project.toml sets BP_NODE_RUN_SCRIPTS=build, BP_WEB_SERVER=nginx and the Node version.
  pack build "$image" \
    --builder "$BUILDER" \
    --path "$ROOT/$dir" \
    --pull-policy if-not-present \
    --trust-builder
}

for name in "${selected[@]}"; do
  ref="$REGISTRY/$name:$IMAGE_TAG"
  dir="${SOURCES[$name]}"
  echo "==> building $ref from $dir"
  if [[ "$dir" == gateways/* ]]; then
    build_gateway "$ref" "$dir"
  else
    build_java "$ref" "$dir"
  fi
  if [[ "$PUSH" == "1" ]]; then
    echo "==> pushing $ref"
    docker push "$ref"
  fi
done
echo "Built ${#selected[@]} image(s) tagged $IMAGE_TAG under $REGISTRY/."
