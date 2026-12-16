#!/usr/bin/env bash
# Pre-pull third-party CI test images from the private GHCR mirror,
# pinned by the digests recorded in ci-images.env next to this script.
#
# Usage: ci-images.sh prepull <image> [<image> ...]
#        ci-images.sh list
#
# For each image, exports CI_IMAGE_<NAME> (and appends it to GITHUB_ENV
# when set) with the exact reference later steps must use. The mirror is
# tried first with a short bounded retry. If the mirror does not hold the
# digest yet (first synchronization, or a digest-update PR), the same
# digest is pulled directly from upstream with a loud warning and tagged
# locally under the mirror name: content is identical because the digest
# is identical, only availability differs. There is no silent fallback
# and no floating tag is ever pulled in CI.
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
# shellcheck source=tools/ci/ci-images.env
source "${script_dir}/ci-images.env"

known_images=(nginx node alpine golang mongo)

image_var() {
  local name="$1" suffix="$2"
  local var="CI_IMAGE_${name^^}_${suffix}"
  printf '%s' "${!var:-}"
}

validate_image() {
  local name="$1" known
  for known in "${known_images[@]}"; do
    if [[ "${name}" == "${known}" ]]; then
      local digest
      digest="$(image_var "${name}" DIGEST)"
      if [[ ! "${digest}" =~ ^sha256:[0-9a-f]{64}$ ]]; then
        echo "::error::Invalid digest recorded for ${name}: '${digest}'" >&2
        return 1
      fi
      return 0
    fi
  done
  echo "::error::Unknown CI image '${name}'. Known: ${known_images[*]}" >&2
  return 1
}

pull_with_retry() {
  local reference="$1" attempt
  for attempt in 1 2 3; do
    if docker pull "${reference}"; then
      return 0
    fi
    if [[ "${attempt}" -lt 3 ]]; then
      echo "Pull of ${reference} failed (attempt ${attempt}/3), retrying..." >&2
      sleep $((attempt * ${CI_IMAGES_RETRY_DELAY_SECONDS:-10}))
    fi
  done
  return 1
}

export_reference() {
  local name="$1" reference="$2"
  local var="CI_IMAGE_${name^^}"
  export "${var}=${reference}"
  if [[ -n "${GITHUB_ENV:-}" ]]; then
    echo "${var}=${reference}" >> "${GITHUB_ENV}"
  fi
  echo "${var}=${reference}"
}

prepull_image() {
  local name="$1"
  validate_image "${name}"
  local upstream tag digest
  upstream="$(image_var "${name}" UPSTREAM)"
  tag="$(image_var "${name}" TAG)"
  digest="$(image_var "${name}" DIGEST)"
  local upstream_reference="${upstream}:${tag}@${digest}"

  if [[ -z "${GITHUB_REPOSITORY_OWNER:-}" ]]; then
    # Outside GitHub Actions there is no mirror identity; pull the exact
    # pinned upstream digest instead of any floating tag.
    pull_with_retry "${upstream_reference}"
    export_reference "${name}" "${upstream_reference}"
    return 0
  fi

  local owner="${GITHUB_REPOSITORY_OWNER,,}"
  local mirror="ghcr.io/${owner}/ci-mirror/${name}:${tag}"
  local mirror_reference="${mirror}@${digest}"

  if pull_with_retry "${mirror_reference}"; then
    export_reference "${name}" "${mirror_reference}"
    return 0
  fi

  echo "::warning::GHCR mirror does not serve ${mirror_reference} yet; pulling the identical digest from upstream. Run the ci-images-sync workflow on master to populate the mirror."
  pull_with_retry "${upstream_reference}"
  docker tag "${upstream_reference}" "${mirror}"
  export_reference "${name}" "${mirror}"
}

main() {
  local command="${1:-}"
  case "${command}" in
    list)
      local name
      for name in "${known_images[@]}"; do
        validate_image "${name}"
        echo "${name} $(image_var "${name}" UPSTREAM):$(image_var "${name}" TAG)@$(image_var "${name}" DIGEST)"
      done
      ;;
    prepull)
      shift
      if [[ "$#" -eq 0 ]]; then
        echo "::error::prepull requires at least one image name" >&2
        return 1
      fi
      local name
      for name in "$@"; do
        prepull_image "${name}"
      done
      ;;
    *)
      echo "Usage: $0 prepull <image> [<image> ...] | list" >&2
      return 1
      ;;
  esac
}

main "$@"
