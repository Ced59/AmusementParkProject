#!/usr/bin/env bash
# Explicitly disposable fixture on GitHub-hosted CI; never use production URLs or credentials.
set -euo pipefail
if [[ "${GITHUB_ACTIONS:-}" != true || "${RUNNER_ENVIRONMENT:-}" != github-hosted ]]; then
  echo "This fixture is restricted to the isolated GitHub Actions runner." >&2
  exit 1
fi
mongo_id=""
minio_id=""
fixture_dir="$(mktemp -d)"
minio_data="$fixture_dir/minio-data"
cleanup() {
  if [[ -n "$minio_id" ]]; then docker rm -f "$minio_id" >/dev/null 2>&1 || true; fi
  if [[ -n "$mongo_id" ]]; then docker rm -f "$mongo_id" >/dev/null 2>&1 || true; fi
  if mountpoint -q "$minio_data"; then
    sudo -n umount "$minio_data" || {
      echo "::error::Failed to unmount dedicated fixture disk; leaving directory for runner disposal."
      return 1
    }
  fi
  rm -rf -- "$fixture_dir"
}
trap cleanup EXIT
export MONGO_INITDB_ROOT_USERNAME=apf-fixture-admin
export MONGO_INITDB_ROOT_PASSWORD="$(openssl rand -hex 24)"
export APF_OFFLINE_FIXTURE_MONGO_PASSWORD="$MONGO_INITDB_ROOT_PASSWORD"
export MINIO_ROOT_USER=apf-fixture
export MINIO_ROOT_PASSWORD="$(openssl rand -hex 24)"
# Official historical images are no longer reliably available (Quay 401).
# Compile the corresponding upstream release via the Go module checksum database.
# Test images come from the private GHCR mirror pinned by digest in
# tools/ci/ci-images.env (pre-pulled by the workflow); the floating-tag
# defaults below only serve manual runs outside CI.
minio_pinned_version='v0.0.0-20250723155402-7ced9663e6a7'
mc_pinned_version='v0.0.0-20250721052808-ee72571936f1'
golang_image="${CI_IMAGE_GOLANG:-golang:1.24.2}"
# Q5: the workflow restores the previously compiled binaries into
# APF_OFFLINE_FIXTURE_BIN_DIR (actions/cache, keyed on this script, which
# carries the pinned commits). They are only reused after the exact pinned
# versions verify; any doubt falls back to the full source compilation, and
# a fresh compilation refreshes the cache directory for the next run.
fixture_bin_dir="${APF_OFFLINE_FIXTURE_BIN_DIR:-}"
fixture_binaries_ready=false
if [[ -n "$fixture_bin_dir" && -x "$fixture_bin_dir/minio" && -x "$fixture_bin_dir/mc" ]]; then
  if docker run --rm -v "$fixture_bin_dir:/fixture:ro" "$golang_image" go version -m /fixture/minio | grep -Fq "$minio_pinned_version" \
    && docker run --rm -v "$fixture_bin_dir:/fixture:ro" "$golang_image" go version -m /fixture/mc | grep -Fq "$mc_pinned_version"; then
    fixture_binaries_ready=true
    echo "Reusing cached MinIO and mc binaries matching the pinned upstream commits."
  else
    echo "Cached MinIO/mc binaries do not match the pinned upstream commits; rebuilding them from source."
  fi
fi
if [[ "$fixture_binaries_ready" == true ]]; then
  install -m 0755 "$fixture_bin_dir/minio" "$fixture_dir/minio"
  install -m 0755 "$fixture_bin_dir/mc" "$fixture_dir/mc"
else
  docker run --rm --cpus 2 --memory 4g \
    -e CGO_ENABLED=0 -e GOMAXPROCS=2 -e GOGC=50 -e GOBIN=/out \
    -e GOPROXY=https://proxy.golang.org -e GOSUMDB=sum.golang.org -e GOTOOLCHAIN=local \
    -v "$fixture_dir:/out" "$golang_image" \
    sh -ec 'go install -p 2 github.com/minio/minio@v0.0.0-20250723155402-7ced9663e6a7; go install -p 2 github.com/minio/mc@v0.0.0-20250721052808-ee72571936f1'
  test -x "$fixture_dir/minio"
  test -x "$fixture_dir/mc"
  docker run --rm -v "$fixture_dir:/fixture:ro" "$golang_image" go version -m /fixture/minio | grep -F "$minio_pinned_version"
  docker run --rm -v "$fixture_dir:/fixture:ro" "$golang_image" go version -m /fixture/mc | grep -F "$mc_pinned_version"
  if [[ -n "$fixture_bin_dir" ]]; then
    mkdir -p "$fixture_bin_dir"
    install -m 0755 "$fixture_dir/minio" "$fixture_bin_dir/minio"
    install -m 0755 "$fixture_dir/mc" "$fixture_bin_dir/mc"
  fi
fi
# Constrain generation, not compilation: both services and test process share
# two CPUs from the actual runner affinity, plus separate service memory ceilings.
cpu_set="$(python3 -c 'import os; cpus=sorted(os.sched_getaffinity(0)); assert len(cpus)>=2; print(",".join(map(str,cpus[:2])))')"
# A dedicated, bounded physical filesystem for MinIO data, independent of the
# bucket quota and Docker root filesystem. Sparse image: at most 2 GiB.
mkdir "$minio_data"
truncate -s 2G "$fixture_dir/minio-disk.img"
sudo -n mkfs.ext4 -q -F -m 0 "$fixture_dir/minio-disk.img"
sudo -n mount -o loop,nodev,nosuid,noexec "$fixture_dir/minio-disk.img" "$minio_data"
mountpoint -q "$minio_data"
# The server owns this subdirectory only; the runner never deletes mounted files.
sudo -n mkdir "$minio_data/objects"
capacity="$(df -B1 --output=size "$minio_data" | tail -1 | tr -d ' ')"
[[ "$capacity" =~ ^[0-9]+$ && "$capacity" -ge 1073741824 && "$capacity" -le 2147483648 ]]
echo "APF_OFFLINE_RESOURCE fixture_shared_cpus=$cpu_set minio_fs_capacity_bytes=$capacity service_memory_limit_bytes=805306368"
mongo_id="$(docker run --rm -d --memory 768m --memory-swap 768m --cpus 1 --cpuset-cpus "$cpu_set" -e MONGO_INITDB_ROOT_USERNAME -e MONGO_INITDB_ROOT_PASSWORD -p 127.0.0.1::27017 "${CI_IMAGE_MONGO:-mongo:8.0}")"
minio_id="$(docker run --rm -d --memory 768m --memory-swap 768m --cpus 1 --cpuset-cpus "$cpu_set" -e MINIO_ROOT_USER -e MINIO_ROOT_PASSWORD -p 127.0.0.1::9000 -v "$fixture_dir/minio:/fixture/minio:ro" -v "$minio_data/objects:/data" --entrypoint /fixture/minio "${CI_IMAGE_GOLANG:-golang:1.24.2}" server /data --address :9000 --console-address :9001)"
export APF_OFFLINE_FIXTURE_MONGO_PORT="$(docker port "$mongo_id" 27017/tcp | sed 's/.*://')"
export APF_OFFLINE_FIXTURE_MINIO_PORT="$(docker port "$minio_id" 9000/tcp | sed 's/.*://')"
export APF_OFFLINE_FIXTURE_MINIO_PASSWORD="$MINIO_ROOT_PASSWORD"
ready=false
for attempt in $(seq 1 60); do
  if docker exec "$mongo_id" sh -c 'test "$(cat /proc/1/comm)" = mongod' >/dev/null 2>&1 \
    && docker exec "$mongo_id" mongosh --quiet --username "$MONGO_INITDB_ROOT_USERNAME" --password "$MONGO_INITDB_ROOT_PASSWORD" --authenticationDatabase admin --eval 'if (!db.adminCommand({ping:1}).ok) quit(1)' >/dev/null 2>&1 \
    && curl --fail --silent --max-time 2 "http://127.0.0.1:${APF_OFFLINE_FIXTURE_MINIO_PORT}/minio/health/ready" >/dev/null; then
    ready=true
    break
  fi
  sleep 1
done
if [[ "$ready" != true ]]; then
  echo "Offline fixture did not become ready" >&2
  exit 1
fi
# Provision separate MinIO identities before measuring the signed E2E scenarios.
# The administration credential is used only for fixture setup and independent root tests.
export APF_OFFLINE_FIXTURE_WRITER_PASSWORD="$(openssl rand -hex 24)"
export APF_OFFLINE_FIXTURE_READER_PASSWORD="$(openssl rand -hex 24)"
export APF_OFFLINE_FIXTURE_MAINTENANCE_PASSWORD="$(openssl rand -hex 24)"
export APF_OFFLINE_FIXTURE_MEDIA_PASSWORD="$(openssl rand -hex 24)"
for secret in "$MINIO_ROOT_PASSWORD" "$MONGO_INITDB_ROOT_PASSWORD" \
  "$APF_OFFLINE_FIXTURE_WRITER_PASSWORD" "$APF_OFFLINE_FIXTURE_READER_PASSWORD" "$APF_OFFLINE_FIXTURE_MEDIA_PASSWORD" \
  "$APF_OFFLINE_FIXTURE_MAINTENANCE_PASSWORD"; do
  echo "::add-mask::$secret"
done
fixture_mc() {
  timeout 20s "$fixture_dir/mc" --config-dir "$fixture_dir/mc-config" "$@"
}
fixture_mc alias set fixture "http://127.0.0.1:$APF_OFFLINE_FIXTURE_MINIO_PORT" \
  "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD" --api S3v4 --path on >/dev/null
for bucket in apf-offline-e2e-100 apf-offline-e2e-900 apf-offline-e2e-complete apf-offline-e2e-source; do
  fixture_mc mb "fixture/$bucket" >/dev/null
done
fixture_e2e_policy() {
  local user="$1" password="$2" actions="$3"
  jq -n --argjson actions "$actions" \
    '{Version:"2012-10-17",Statement:[
      {Effect:"Allow",Action:(["s3:ListBucket","s3:GetBucketLocation"] + (if ($actions | index("s3:DeleteObject")) != null then ["s3:GetBucketVersioning"] else [] end)),Resource:["arn:aws:s3:::apf-offline-e2e-100","arn:aws:s3:::apf-offline-e2e-900","arn:aws:s3:::apf-offline-e2e-complete"]},
      {Effect:"Allow",Action:$actions,Resource:["arn:aws:s3:::apf-offline-e2e-100/v1/sha256/*","arn:aws:s3:::apf-offline-e2e-900/v1/sha256/*","arn:aws:s3:::apf-offline-e2e-complete/v1/sha256/*"]}
    ]}' > "$fixture_dir/$user.json"
  fixture_mc admin user add fixture "$user" "$password" >/dev/null
  fixture_mc admin policy create fixture "$user" "$fixture_dir/$user.json" >/dev/null
  fixture_mc admin policy attach fixture "$user" --user "$user" >/dev/null
}
fixture_e2e_policy e2ewriter "$APF_OFFLINE_FIXTURE_WRITER_PASSWORD" '["s3:PutObject","s3:GetObject"]'
fixture_e2e_policy e2ereader "$APF_OFFLINE_FIXTURE_READER_PASSWORD" '["s3:GetObject"]'
fixture_e2e_policy e2emaintenance "$APF_OFFLINE_FIXTURE_MAINTENANCE_PASSWORD" '["s3:GetObject","s3:DeleteObject"]'
# Complete fixture: a separate source bucket, dedicated read-only identity; pack writers
# are deliberately not authorized on this source.
jq -n '{Version:"2012-10-17",Statement:[
  {Effect:"Allow",Action:["s3:ListBucket","s3:GetBucketLocation"],Resource:["arn:aws:s3:::apf-offline-e2e-source"]},
  {Effect:"Allow",Action:["s3:GetObject"],Resource:["arn:aws:s3:::apf-offline-e2e-source/*"]}
]}' > "$fixture_dir/e2emedia.json"
fixture_mc admin user add fixture e2emedia "$APF_OFFLINE_FIXTURE_MEDIA_PASSWORD" >/dev/null
fixture_mc admin policy create fixture e2emedia "$fixture_dir/e2emedia.json" >/dev/null
fixture_mc admin policy attach fixture e2emedia --user e2emedia >/dev/null


# Record cumulative fixture-only resource observations. Missing cgroup fields are explicitly
# unavailable; never substitute zero. These are not measurements of the production VPS.
fixture_snapshot() {
  local phase="$1" service id data_path
  for service in mongo minio; do
    if [[ "$service" == mongo ]]; then
      id="$mongo_id"; data_path=/data/db
    else
      id="$minio_id"; data_path=/data
    fi
    echo "APF_OFFLINE_RESOURCE phase=$phase service=$service"
    timeout 15s docker stats --no-stream --format '{{.CPUPerc}} {{.MemUsage}} {{.BlockIO}}' "$id" \
      || echo "APF_OFFLINE_RESOURCE docker_stats=unavailable"
    timeout 15s docker exec "$id" sh -c 'for f in cpu.stat memory.current memory.peak io.stat; do printf "%s\n" "$f"; if [ -r "/sys/fs/cgroup/$f" ]; then cat "/sys/fs/cgroup/$f"; else echo unavailable; fi; done' \
      || echo "APF_OFFLINE_RESOURCE cgroup=unavailable"
    timeout 15s docker exec "$id" du -sk "$data_path" \
      || echo "APF_OFFLINE_RESOURCE data_kib=unavailable"
  done
  df -B1 "$minio_data"
}
fixture_snapshot before
export APF_OFFLINE_FIXTURE_ENABLED=1
taskset -c "$cpu_set" dotnet test API/AmusementPark.Infrastructure.Tests/AmusementPark.Infrastructure.Tests.csproj \
  --configuration "${BACKEND_BUILD_CONFIGURATION:-Debug}" --no-build \
  --filter FullyQualifiedName~OfflinePackIntegrationTests \
  --logger "console;verbosity=detailed" --logger "trx;LogFileName=offline-pack-integration.trx" --results-directory TestResults
fixture_snapshot after
# Separate ACL/quota probes from the pack-generation resource observations.
bash tools/ci/test-offline-pack-minio-acl.sh "$fixture_dir/mc"

# Physical low-space refusal: exclusively the disposable dedicated loop filesystem.
# Never fill the Docker root filesystem, a shared mount, a user's PC or the VPS.
(
  set -euo pipefail
  umask 077
  [[ "${GITHUB_ACTIONS:-}" == true && "${RUNNER_ENVIRONMENT:-}" == github-hosted ]]
  [[ "$minio_data" == "$fixture_dir/minio-data" ]]
  mountpoint -q "$minio_data"
  device="$(findmnt -rn -o SOURCE --mountpoint "$minio_data")"
  [[ "$device" =~ ^/dev/loop[0-9]+$ ]]
  backing="$(sudo -n losetup -n -O BACK-FILE "$device")"
  [[ "$(realpath "$backing")" == "$(realpath "$fixture_dir/minio-disk.img")" ]]
  capacity="$(df -B1 --output=size "$minio_data" | tail -1 | tr -d ' ')"
  [[ "$capacity" =~ ^[0-9]+$ && "$capacity" -ge 1073741824 && "$capacity" -le 2147483648 ]]
  host_free="$(df -B1 --output=avail "$fixture_dir" | tail -1 | tr -d ' ')"
  [[ "$host_free" =~ ^[0-9]+$ && "$host_free" -ge 3221225472 ]]
  filler="$minio_data/fixture-low-space-reservation"
  [[ ! -e "$filler" ]]
  trap 'sudo -n rm -f -- "$filler"' EXIT

  probe="$fixture_dir/physical-probe"
  mkdir "$probe"
  printf 'apf fixture retained %s' "$(openssl rand -hex 12)" > "$probe/retained"
  # A non-compressible pack-sized object must actually exceed the available blocks.
  dd if=/dev/urandom of="$probe/new" bs=262144 count=1 status=none
  retained_hash="$(sha256sum "$probe/retained" | cut -d' ' -f1)"
  new_hash="$(sha256sum "$probe/new" | cut -d' ' -f1)"
  bucket=apf-offline-e2e-complete
  retained_key="v1/sha256/${retained_hash:0:2}/$retained_hash"
  new_key="v1/sha256/${new_hash:0:2}/$new_hash"

  physical_request() {
    local method="$1" key="$2" user="$3" password="$4" file="${5:-}" status
    local args=()
    if [[ -n "$file" ]]; then
      args+=(--data-binary "@$file" -H "Content-Type: application/json" \
        -H "x-amz-content-sha256: $(sha256sum "$file" | cut -d' ' -f1)")
    fi
    status="$(curl --noproxy '*' --proto '=http' --silent --show-error --max-time 15 \
      --aws-sigv4 'aws:amz:us-east-1:s3' --user "$user:$password" \
      --output "$probe/response" --write-out '%{http_code}' --request "$method" \
      "${args[@]}" "http://127.0.0.1:$APF_OFFLINE_FIXTURE_MINIO_PORT/$bucket/$key")"
    printf '%s' "$status"
  }
  [[ "$(physical_request PUT "$retained_key" e2ewriter "$APF_OFFLINE_FIXTURE_WRITER_PASSWORD" "$probe/retained")" == 200 ]]
  [[ "$(physical_request GET "$retained_key" e2ereader "$APF_OFFLINE_FIXTURE_READER_PASSWORD")" == 200 ]]
  cmp "$probe/retained" "$probe/response"

  # Positive control at the exact same payload size and with the same signing path.
  # Use a distinct digest so the low-space probe cannot hit a preexisting object.
  dd if=/dev/urandom of="$probe/control" bs=262144 count=1 status=none
  control_hash="$(sha256sum "$probe/control" | cut -d' ' -f1)"
  control_key="v1/sha256/${control_hash:0:2}/$control_hash"
  [[ "$control_key" != "$new_key" ]]
  [[ "$(physical_request PUT "$control_key" e2ewriter "$APF_OFFLINE_FIXTURE_WRITER_PASSWORD" "$probe/control")" == 200 ]]
  [[ "$(physical_request GET "$control_key" e2ereader "$APF_OFFLINE_FIXTURE_READER_PASSWORD")" == 200 ]]
  cmp "$probe/control" "$probe/response"
  echo "APF_OFFLINE_PHYSICAL same-size signed PUT/GET control passed before saturation"

  available="$(df -B1 --output=avail "$minio_data" | tail -1 | tr -d ' ')"
  [[ "$available" =~ ^[0-9]+$ && "$available" -gt 67108864 && "$available" -le "$capacity" ]]
  sudo -n fallocate -l "$((available - 65536))" "$filler"
  remaining="$(df -B1 --output=avail "$minio_data" | tail -1 | tr -d ' ')"
  [[ "$remaining" =~ ^[0-9]+$ && "$remaining" -le 131072 ]]
  payload_bytes="$(stat -c %s "$probe/new")"
  [[ "$payload_bytes" == 262144 && "$payload_bytes" -gt "$remaining" ]]
  # Prove ENOSPC independently on this same guarded filesystem, not merely df.
  # posix_fallocate does not write into the host root or a MinIO object directory.
  sudo -n python3 - "$minio_data/fixture-enospc-probe" "$payload_bytes" <<'PY'
import errno
import os
import sys
path, size = sys.argv[1], int(sys.argv[2])
fd = os.open(path, os.O_CREAT | os.O_EXCL | os.O_WRONLY, 0o600)
try:
    try:
        os.posix_fallocate(fd, 0, size)
    except OSError as exc:
        if exc.errno != errno.ENOSPC:
            raise
        print("APF_OFFLINE_PHYSICAL independent filesystem allocation returned ENOSPC")
    else:
        raise RuntimeError("expected ENOSPC on dedicated fixture filesystem")
finally:
    os.close(fd)
    os.unlink(path)
PY
  remaining="$(df -B1 --output=avail "$minio_data" | tail -1 | tr -d ' ')"
  [[ "$remaining" =~ ^[0-9]+$ && "$remaining" -le 131072 && "$remaining" -lt "$payload_bytes" ]]
  echo "APF_OFFLINE_PHYSICAL fixture_capacity_bytes=$capacity remaining_bytes=$remaining payload_bytes=$payload_bytes"
  status="$(physical_request PUT "$new_key" e2ewriter "$APF_OFFLINE_FIXTURE_WRITER_PASSWORD" "$probe/new")"
  # Pinned MinIO 7ced9663e6a7 may report IncompleteBody when its temporary
  # object is absent at rename (cmd/erasure-object.go), rather than StorageFull.
  # This is NOT a generic 400 allowance: exact S3 code, same-size positive control,
  # independent ENOSPC, retained bytes, absent partial object and exact retry
  # are all required. Do not treat IncompleteBody as ENOSPC in application code.
  s3_code="$(LC_ALL=C grep -oE '<Code>[A-Za-z0-9_]{1,80}</Code>' "$probe/response" | head -1 | sed -e 's/<Code>//' -e 's#</Code>##' || true)"
  if [[ "$status" == 507 && "$s3_code" == XMinioStorageFull ]]; then
    echo "APF_OFFLINE_PHYSICAL explicit storage-full refusal"
  elif [[ "$status" == 400 && "$s3_code" == IncompleteBody ]]; then
    echo "APF_OFFLINE_PHYSICAL pinned MinIO incomplete-body refusal under independently proven ENOSPC (not HTTP 507)"
  else
    echo "APF_OFFLINE_PHYSICAL unexpected refusal, actual_status=$status s3_code=${s3_code:-unavailable}" >&2
    exit 1
  fi
  [[ "$(physical_request GET "$retained_key" e2ereader "$APF_OFFLINE_FIXTURE_READER_PASSWORD")" == 200 ]]
  cmp "$probe/retained" "$probe/response"
  sudo -n rm -f -- "$filler"
  [[ "$(physical_request GET "$new_key" e2ereader "$APF_OFFLINE_FIXTURE_READER_PASSWORD")" == 404 ]]
  [[ "$(physical_request PUT "$new_key" e2ewriter "$APF_OFFLINE_FIXTURE_WRITER_PASSWORD" "$probe/new")" == 200 ]]
  [[ "$(physical_request GET "$new_key" e2ereader "$APF_OFFLINE_FIXTURE_READER_PASSWORD")" == 200 ]]
  cmp "$probe/new" "$probe/response"
  echo "APF_OFFLINE_PHYSICAL low-space PUT denied, retained bytes preserved, no partial new object, recovery verified (fixture only)"
)
