# IMP-014 — Offline pack contract v1 (initial draft)

This is a **disabled, synthetic contract**, not an endpoint or a downloadable pack. The example is unsigned but its synthetic gzip chunk has real sizes and SHA-256; it must never be treated as an authentic signed artifact. No production key, real park, third-party map, user data or network traffic is introduced.

## Wire profile

- Envelope: maximum 256 KiB UTF-8 before parsing; strict base64url without padding, canonical encoding. Profile ES256-P1363 = ECDSA P-256 + SHA-256, 64 byte IEEE P1363 r||s signature. Sign exact decoded payload bytes. Verify with a locally trusted key selected by keyId before parsing payload; no key fetched from envelope, no algorithm negotiation. Key rotation and platform interop vectors still required.
- v1 payload: closed schema; unknown fields fail closed. Future incompatible fields require explicit version support/coexistence. Existing HTTP catalog OpenAPI remains unchanged in this tranche; future endpoints additive, capability OFF by default.
- All ids opaque, all paths relative and lower case, no URI, query, absolute path, backslash, dot segments, percent escapes, symlinks or archive members. v1 no ZIP; only named formats, map/plan/image require actual rights. No public tile prefetch, no video, private cache, token, identity or journal.
- Hard provisional ceilings for both tiers: 128 chunks, 50,000,000 transfer bytes, 150,000,000 expanded bytes. Complete tier has no larger entitlement without measurements and explicit change. RequiredFreeBytes is a signed lower bound, not a replacement for local calculation of staging/active/previous storage. Recheck actual bytes streaming, never allocate by signed sizes alone.
- All expiry values UTC. Validate timestamps, monotonic online revision, no reactivation of known revoked content. Offline old revision fallback only if independently compatible and authorized. Uncertain clock means not fresh. Locale fallback explicit and unique, never infer a missing translation.
- ETag profile: strong quoted SHA-256 of transferred bytes; verify actual length/hash separately. Resolve path only below an independently trusted immutable base; no redirects to arbitrary hosts. Range and atomic install are later lots.

## Mandatory semantic validation beyond JSON Schema

Reject duplicate JSON members, duplicate IDs and paths, unsupported locale/version/capability, min > max, invalid dates or date order, missing catalog/readiness evidence, non-null freshness for unavailable categories, missing/mismatched rights and source references, expired or non-offline rights, essential media/plan (excluded in v1), format/extension/content-type mismatch, ETag/hash mismatch, unsafe total/free-space arithmetic, readiness inconsistent with chunks, rollback/revocation. Source projection must exclude invisible or private data; schema alone cannot prove visibility or rights. No parse of business payload before signature verification.

## Remaining work before IMP-014 completion

Generated common Kotlin and standalone .NET transport types, reference Python schema/semantic checks and actual synthetic chunk are included. Run `python3 MOBILE/tools/generate_pack_models.py` (verify; `--write` regenerates), `python3 MOBILE/tools/verify_pack_contract.py`, and `python3 -m unittest discover -s MOBILE/tools -p test_pack_contract.py`. The existing catalogue contract gate invokes these and builds the standalone .NET model project. Runtime .NET/Kotlin semantic validators, exact-byte positive/negative cryptographic vectors .NET/Android/iOS, rotation/revocation integration, OpenAPI diff and CI/review remain required. No generation worker, storage, downloads or feature activation in this lot. The contract is not approved for delivery until these proofs exist.
