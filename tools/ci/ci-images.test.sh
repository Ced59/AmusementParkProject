#!/usr/bin/env bash
# Unit tests for ci-images.sh with a stubbed docker CLI: no registry,
# no network, no real pull. Run: bash tools/ci/ci-images.test.sh
set -euo pipefail

script_dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
work_dir="$(mktemp -d)"
trap 'rm -rf "${work_dir}"' EXIT
mkdir -p "${work_dir}/bin"
export DOCKER_STUB_LOG="${work_dir}/docker.log"
export GITHUB_ENV="${work_dir}/github-env"
export GITHUB_REPOSITORY_OWNER="Ced59"
export CI_IMAGES_RETRY_DELAY_SECONDS=0

cat > "${work_dir}/bin/docker" <<'STUB'
#!/usr/bin/env bash
echo "$*" >> "${DOCKER_STUB_LOG}"
if [[ "$1" == "pull" && "${DOCKER_STUB_FAIL_MIRROR:-}" == "1" && "$2" == ghcr.io/* ]]; then
  exit 1
fi
exit 0
STUB
chmod +x "${work_dir}/bin/docker"
export PATH="${work_dir}/bin:${PATH}"

fail() {
  echo "FAIL: $1" >&2
  exit 1
}

# Mirror hit: exports the digest-pinned mirror reference, owner lowercased.
: > "${DOCKER_STUB_LOG}"; : > "${GITHUB_ENV}"
output="$(bash "${script_dir}/ci-images.sh" prepull nginx)"
grep -q '^CI_IMAGE_NGINX=ghcr.io/ced59/ci-mirror/nginx:1.29-alpine@sha256:[0-9a-f]\{64\}$' <<< "${output}" \
  || fail "mirror reference not exported: ${output}"
grep -q '^CI_IMAGE_NGINX=ghcr.io/ced59/ci-mirror/nginx:' "${GITHUB_ENV}" \
  || fail "mirror reference not appended to GITHUB_ENV"
grep -q 'docker.io' "${DOCKER_STUB_LOG}" && fail "upstream pulled despite mirror hit"

# Mirror miss: loud fallback to the identical upstream digest, tagged
# locally under the mirror name, mirror tag reference exported.
: > "${DOCKER_STUB_LOG}"; : > "${GITHUB_ENV}"
output="$(DOCKER_STUB_FAIL_MIRROR=1 bash "${script_dir}/ci-images.sh" prepull alpine 2>&1)"
grep -q '::warning::GHCR mirror does not serve' <<< "${output}" \
  || fail "fallback was not loud: ${output}"
grep -q '^CI_IMAGE_ALPINE=ghcr.io/ced59/ci-mirror/alpine:3.22$' <<< "${output}" \
  || fail "fallback reference not exported: ${output}"
grep -q '^pull docker.io/library/alpine:3.22@sha256:[0-9a-f]\{64\}$' "${DOCKER_STUB_LOG}" \
  || fail "upstream digest not pulled on fallback"
grep -q '^tag docker.io/library/alpine:3.22@sha256:[0-9a-f]\{64\} ghcr.io/ced59/ci-mirror/alpine:3.22$' "${DOCKER_STUB_LOG}" \
  || fail "fallback image not tagged under mirror name"

# Unknown image: explicit failure, nothing pulled.
: > "${DOCKER_STUB_LOG}"
if bash "${script_dir}/ci-images.sh" prepull redis >/dev/null 2>&1; then
  fail "unknown image accepted"
fi
[[ ! -s "${DOCKER_STUB_LOG}" ]] || fail "docker called for unknown image"

# List: every recorded image with a well-formed digest.
listed="$(bash "${script_dir}/ci-images.sh" list)"
[[ "$(wc -l <<< "${listed}")" -eq 5 ]] || fail "list must print 5 images"
grep -qvE '^[a-z]+ docker\.io/library/[a-z]+:[^@]+@sha256:[0-9a-f]{64}$' <<< "${listed}" \
  && fail "malformed list line: ${listed}"

echo "ci-images.test.sh: all tests passed"
