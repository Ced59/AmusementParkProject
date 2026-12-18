package apf.mobile.infrastructure.contract.pack

import kotlin.time.Instant

/** Entry from an independently authenticated snapshot, not supplied by a pack. */
internal data class PackTrustedKey(
    val id: String,
    val spki: ByteArray,
    val notBefore: Instant,
    val notAfter: Instant,
)

/** Trust selection only; authenticating/persisting and monotonically updating the snapshot
 * are separate integration gates. No runtime key material is provisioned in this lot.
 */
internal class PackTrustSnapshot(
    keys: List<PackTrustedKey>,
    revoked: Set<String>,
    private val validUntil: Instant,
    permanentRevisionWithdrawals: Set<String> = emptySet(),
) {
    private val entries: Map<String, PackTrustedKey>
    private val revokedIds = revoked.toSet()
    private val withdrawnRevisions = permanentRevisionWithdrawals.toSet()

    init {
        require(withdrawnRevisions.size <= 128 && withdrawnRevisions.all {
            Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(it)
        }) { "trust_withdrawals" }
        require(keys.size <= 32 && revoked.size <= 128 &&
            keys.map { it.id }.toSet().size == keys.size) { "trust_snapshot" }
        require(keys.all { it.id.isNotBlank() && it.notBefore < it.notAfter &&
            PackP256Encoding.isP256Spki(it.spki) }) { "trust_snapshot" }
        entries = keys.associate { it.id to it.copy(spki = it.spki.copyOf()) }
    }

    /** Refuse reuse of a pack key as the independent UTC authority. Includes revoked keys. */
    fun containsKeyMaterial(spki: ByteArray): Boolean = entries.values.any { it.spki.contentEquals(spki) }

    /** Permanent independently authenticated revision withdrawals are not leases. */
    fun knownRevisionWithdrawals(): Set<String> = withdrawnRevisions.toSet()

    fun withWithdrawals(additional: Set<String>): PackTrustSnapshot {
        if (additional.isEmpty()) return this
        return PackTrustSnapshot(entries.values.toList(), revokedIds, validUntil,
            withdrawnRevisions + additional)
    }

    fun activeKeys(context: PackValidationContext): Map<String, ByteArray> {
        require(context.clockTrusted && context.notBeforeTime <= context.now && context.now < validUntil) { "trust" }
        return entries.values.filter { it.id !in revokedIds &&
            it.notBefore <= context.notBeforeTime && context.now < it.notAfter }
            .associate { it.id to it.spki.copyOf() }
    }

    fun verifier(
        context: PackValidationContext,
        factory: (Map<String, ByteArray>) -> PackSignatureVerifier,
    ): PackSignatureVerifier = factory(activeKeys(context))
}
