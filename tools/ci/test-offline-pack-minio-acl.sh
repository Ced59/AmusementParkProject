#!/usr/bin/env bash
# Called only by the disposable CI fixture. No remote endpoints or production credentials.
set -euo pipefail
umask 077
if [[ "${GITHUB_ACTIONS:-}" != true || "${APF_OFFLINE_FIXTURE_ENABLED:-}" != 1 ||
      "${MINIO_ROOT_USER:-}" != apf-fixture || ! "${APF_OFFLINE_FIXTURE_MINIO_PORT:-}" =~ ^[0-9]{4,5}$ ]]; then
  echo "Isolated MinIO ACL fixture required." >&2
  exit 1
fi
[[ "$APF_OFFLINE_FIXTURE_MINIO_PORT" -ge 1024 && "$APF_OFFLINE_FIXTURE_MINIO_PORT" -le 65535 ]]
client="$1"
[[ -x "$client" ]]
scratch="$(mktemp -d)"
trap 'rm -rf -- "$scratch"' EXIT
base="http://127.0.0.1:$APF_OFFLINE_FIXTURE_MINIO_PORT"
writer_password="$(openssl rand -hex 24)"
reader_password="$(openssl rand -hex 24)"
maintenance_password="$(openssl rand -hex 24)"
media_password="$(openssl rand -hex 24)"
for secret in "$MINIO_ROOT_PASSWORD" "$writer_password" "$reader_password" "$maintenance_password" "$media_password"; do
  echo "::add-mask::$secret"
done
mc() {
  timeout 20s "$client" --config-dir "$scratch/config" "$@"
}
mc alias set fixture "$base" "$MINIO_ROOT_USER" "$MINIO_ROOT_PASSWORD" --api S3v4 --path on >/dev/null
for bucket in apf-acl-packs apf-acl-images apf-acl-other; do
  mc mb "fixture/$bucket" >/dev/null
done
# Separate identities, each granting only its needed actions and bucket.
policy() {
  local user="$1" password="$2" bucket="$3" actions="$4"
  jq -n --arg bucket "$bucket" --argjson actions "$actions" \
    '{Version:"2012-10-17",Statement:[
      {Effect:"Allow",Action:["s3:ListBucket","s3:GetBucketLocation"],Resource:[("arn:aws:s3:::"+$bucket)]},
      {Effect:"Allow",Action:$actions,Resource:[("arn:aws:s3:::"+$bucket+"/*")]}
    ]}' > "$scratch/$user.json"
  mc admin user add fixture "$user" "$password" >/dev/null
  mc admin policy create fixture "$user" "$scratch/$user.json" >/dev/null
  mc admin policy attach fixture "$user" --user "$user" >/dev/null
}
policy packwriter "$writer_password" apf-acl-packs '["s3:PutObject","s3:GetObject"]'
policy packreader "$reader_password" apf-acl-packs '["s3:GetObject"]'
policy packmaintenance "$maintenance_password" apf-acl-packs '["s3:GetObject","s3:DeleteObject"]'
policy mediareader "$media_password" apf-acl-images '["s3:GetObject"]'

printf 'apf fixture bytes' > "$scratch/payload"
head -c 1024 /dev/zero > "$scratch/over-quota"
response="$scratch/response"
request() {
  local method="$1" object="$2" user="$3" password="$4" expected="$5" code="$6" payload="${7:-}"
  local args=() actual
  if [[ -n "$user" ]]; then
    args+=(--aws-sigv4 'aws:amz:us-east-1:s3' --user "$user:$password")
  fi
  if [[ -n "$payload" ]]; then
    args+=(--data-binary "@$payload" -H "x-amz-content-sha256: $(sha256sum "$payload" | cut -d' ' -f1)")
  fi
  actual="$(curl --noproxy '*' --proto '=http' --silent --show-error --max-time 10 \
    --output "$response" --write-out '%{http_code}' --request "$method" \
    "${args[@]}" "$base/$object")"
  if [[ "$actual" != "$expected" ]]; then
    echo "APF_OFFLINE_ACL unexpected status: method=$method object=$object expected=$expected actual=$actual" >&2
    exit 1
  fi
  if [[ -n "$code" ]]; then
    grep -Fq "<Code>$code</Code>" "$response" || {
      echo "APF_OFFLINE_ACL expected S3 error $code not returned" >&2
      exit 1
    }
  fi
}
root="$MINIO_ROOT_USER"
rootpw="$MINIO_ROOT_PASSWORD"
request PUT apf-acl-images/source "$root" "$rootpw" 200 '' "$scratch/payload"
request PUT apf-acl-other/source "$root" "$rootpw" 200 '' "$scratch/payload"
request PUT apf-acl-packs/retained packwriter "$writer_password" 200 '' "$scratch/payload"
request GET apf-acl-packs/retained packwriter "$writer_password" 200 ''
cmp "$scratch/payload" "$response"
request GET apf-acl-packs/retained packreader "$reader_password" 200 ''
cmp "$scratch/payload" "$response"
request GET apf-acl-images/source mediareader "$media_password" 200 ''
cmp "$scratch/payload" "$response"

request GET apf-acl-packs/retained '' '' 403 AccessDenied
request DELETE apf-acl-packs/retained packwriter "$writer_password" 403 AccessDenied
request PUT apf-acl-images/source packwriter "$writer_password" 403 AccessDenied "$scratch/payload"
request DELETE apf-acl-images/source packwriter "$writer_password" 403 AccessDenied
request PUT apf-acl-other/source packwriter "$writer_password" 403 AccessDenied "$scratch/payload"
request PUT apf-acl-packs/retained packreader "$reader_password" 403 AccessDenied "$scratch/payload"
request DELETE apf-acl-packs/retained packreader "$reader_password" 403 AccessDenied
request PUT apf-acl-packs/retained packmaintenance "$maintenance_password" 403 AccessDenied "$scratch/payload"
request DELETE apf-acl-images/source packmaintenance "$maintenance_password" 403 AccessDenied
request PUT apf-acl-images/source mediareader "$media_password" 403 AccessDenied "$scratch/payload"
request GET apf-acl-packs/retained mediareader "$media_password" 403 AccessDenied

request PUT apf-acl-packs/orphan packwriter "$writer_password" 200 '' "$scratch/payload"
request DELETE apf-acl-packs/orphan packmaintenance "$maintenance_password" 204 ''
request GET apf-acl-packs/retained packreader "$reader_password" 200 ''
cmp "$scratch/payload" "$response"
request GET apf-acl-images/source "$root" "$rootpw" 200 ''
cmp "$scratch/payload" "$response"
request GET apf-acl-other/source "$root" "$rootpw" 200 ''
cmp "$scratch/payload" "$response"
echo "APF_OFFLINE_ACL MinIO four scoped identities, eleven explicit S3 denials, retained/source bytes intact (fixture only)"

# Prove the server-side per-bucket quota is configured and refuses a single
# oversized object. This is NOT a hard bound on physical disk use: scanner
# lag, filesystem overhead and concurrent writes require separate evidence.
mc quota set --size 1KiB fixture/apf-acl-packs >/dev/null
mc --json quota info fixture/apf-acl-packs | jq -e '.status == "success" and .quota == 1024 and .type == "hard"' >/dev/null
request PUT apf-acl-packs/oversized packwriter "$writer_password" 400 XMinioAdminBucketQuotaExceeded "$scratch/over-quota"
request GET apf-acl-packs/retained packreader "$reader_password" 200 ''
cmp "$scratch/payload" "$response"
echo "APF_OFFLINE_QUOTA configured 1024 bytes and oversized PUT rejected; not a physical disk quota or scanner-lag proof"
