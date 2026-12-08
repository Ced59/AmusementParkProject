#!/usr/bin/env bash
# Explicitly disposable fixture on GitHub-hosted CI; never use production URLs or credentials.
set -euo pipefail
if [[ "${GITHUB_ACTIONS:-}" != true ]]; then
  echo "This fixture is restricted to the isolated GitHub Actions runner." >&2
  exit 1
fi
mongo_id=""
minio_id=""
cleanup() {
  if [[ -n "$minio_id" ]]; then docker rm -f "$minio_id" >/dev/null 2>&1 || true; fi
  if [[ -n "$mongo_id" ]]; then docker rm -f "$mongo_id" >/dev/null 2>&1 || true; fi
}
trap cleanup EXIT
export MINIO_ROOT_USER=apf-fixture
export MINIO_ROOT_PASSWORD="$(openssl rand -hex 24)"
mongo_id="$(docker run --rm -d --memory 768m --cpus 1 -p 127.0.0.1::27017 mongo:8.0)"
minio_id="$(docker run --rm -d --memory 768m --cpus 1 -e MINIO_ROOT_USER -e MINIO_ROOT_PASSWORD -p 127.0.0.1::9000 quay.io/minio/minio:RELEASE.2025-07-23T15-54-02Z server /data)"
export APF_OFFLINE_FIXTURE_MONGO_PORT="$(docker port "$mongo_id" 27017/tcp | sed 's/.*://')"
export APF_OFFLINE_FIXTURE_MINIO_PORT="$(docker port "$minio_id" 9000/tcp | sed 's/.*://')"
export APF_OFFLINE_FIXTURE_MINIO_PASSWORD="$MINIO_ROOT_PASSWORD"
ready=false
for attempt in $(seq 1 60); do
  if docker exec "$mongo_id" mongosh --quiet --eval 'db.adminCommand({ping:1}).ok' >/dev/null 2>&1 \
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
export APF_OFFLINE_FIXTURE_ENABLED=1
dotnet test API/AmusementPark.Infrastructure.Tests/AmusementPark.Infrastructure.Tests.csproj \
  --configuration "${BACKEND_BUILD_CONFIGURATION:-Debug}" --no-build \
  --filter FullyQualifiedName~OfflinePackIntegrationTests \
  --logger "console;verbosity=normal" --logger "trx;LogFileName=offline-pack-integration.trx" --results-directory TestResults
