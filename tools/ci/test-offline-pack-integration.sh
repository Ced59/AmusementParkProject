#!/usr/bin/env bash
# Explicitly disposable fixture on GitHub-hosted CI; never use production URLs or credentials.
set -euo pipefail
if [[ "${GITHUB_ACTIONS:-}" != true ]]; then
  echo "This fixture is restricted to the isolated GitHub Actions runner." >&2
  exit 1
fi
mongo_id=""
minio_id=""
fixture_dir="$(mktemp -d)"
cleanup() {
  if [[ -n "$minio_id" ]]; then docker rm -f "$minio_id" >/dev/null 2>&1 || true; fi
  if [[ -n "$mongo_id" ]]; then docker rm -f "$mongo_id" >/dev/null 2>&1 || true; fi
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
# No production registry, credential or third-party mirror is involved.
docker run --rm --cpus 2 --memory 4g \
  -e CGO_ENABLED=0 -e GOMAXPROCS=2 -e GOGC=50 -e GOBIN=/out \
  -e GOPROXY=https://proxy.golang.org -e GOSUMDB=sum.golang.org -e GOTOOLCHAIN=local \
  -v "$fixture_dir:/out" golang:1.24.2 \
  sh -ec 'go install -p 2 github.com/minio/minio@v0.0.0-20250723155402-7ced9663e6a7; go install -p 2 github.com/minio/mc@v0.0.0-20250721052808-ee72571936f1'
test -x "$fixture_dir/minio"
test -x "$fixture_dir/mc"
docker run --rm -v "$fixture_dir:/fixture:ro" golang:1.24.2 go version -m /fixture/minio | grep -F 'v0.0.0-20250723155402-7ced9663e6a7'
docker run --rm -v "$fixture_dir:/fixture:ro" golang:1.24.2 go version -m /fixture/mc | grep -F 'v0.0.0-20250721052808-ee72571936f1'
mongo_id="$(docker run --rm -d --memory 768m --cpus 1 -e MONGO_INITDB_ROOT_USERNAME -e MONGO_INITDB_ROOT_PASSWORD -p 127.0.0.1::27017 mongo:8.0)"
minio_id="$(docker run --rm -d --memory 768m --cpus 1 -e MINIO_ROOT_USER -e MINIO_ROOT_PASSWORD -p 127.0.0.1::9000 -v "$fixture_dir:/fixture:ro" --entrypoint /fixture/minio golang:1.24.2 server /data --address :9000 --console-address :9001)"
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
}
fixture_snapshot before
export APF_OFFLINE_FIXTURE_ENABLED=1
dotnet test API/AmusementPark.Infrastructure.Tests/AmusementPark.Infrastructure.Tests.csproj \
  --configuration "${BACKEND_BUILD_CONFIGURATION:-Debug}" --no-build \
  --filter FullyQualifiedName~OfflinePackIntegrationTests \
  --logger "console;verbosity=detailed" --logger "trx;LogFileName=offline-pack-integration.trx" --results-directory TestResults
fixture_snapshot after
# Separate ACL/quota probes from the pack-generation resource observations.
bash tools/ci/test-offline-pack-minio-acl.sh "$fixture_dir/mc"
