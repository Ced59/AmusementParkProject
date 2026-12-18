package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.*

/** iOS composition of the same durable lifecycle; only the private file and
 * SQLite adapters differ from Android. No production trust or UI wiring yet.
 * Lease device binding is weaker than Android: no device key exists yet in the
 * draft, so the fingerprint binds the lease to the approved scope only. This
 * is explicit, not equivalent, and does not block Android (decision 2026-12-07).
 */
internal class IosPilotPackStore(
    scope: PackChoiceScope,
    trust: () -> PackTrustSnapshot,
    policy: (Long) -> PackValidationContext,
    leasePolicy: ((Long, kotlin.time.Instant) -> PackValidationContext)? = null,
    leaseIssuance: (() -> Pair<kotlin.time.Instant, Long>?)? = null,
    anchoredNow: () -> PilotTrustedTime? = { null },
) : ManagedLocalPilotPackStore by DurablePilotPackStore(IosPilotPrivateFile.devBase(), scope, "ios",
    trust, policy, ::IosPackSignatureVerifier, IosLocalPackGzipDecoder,
    { file, readOnly, _ -> IosLocalPackSqliteConnection.open(file.path, readOnly) },
    leasePolicy, leaseIssuance,
    anchoredNow = anchoredNow,
    deviceKeySha256 = {
        val material = "apf-ios-lease-scope-v1:${scope.parkId}:${scope.locale}:${scope.tier}"
            .encodeToByteArray()
        packSha256 { update -> update(material, material.size) }
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    })
