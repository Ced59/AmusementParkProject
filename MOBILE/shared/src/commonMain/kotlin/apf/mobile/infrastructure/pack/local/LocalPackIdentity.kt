package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.PackSchemaValidator

internal data class LocalPackIdentity(
    val parkId: String,
    val revisionId: String,
    val revisionSequence: Long,
    val locale: String,
    val tier: String,
    val payloadSha256: String,
    val expiresUtc: String,
) {
    companion object {
        fun from(pack: PreparedLocalPack): LocalPackIdentity {
            val m = pack.manifest
            return LocalPackIdentity(m.parkId, m.revisionId, m.revisionSequence, m.locale, m.tier,
                pack.payloadSha256, requireNotNull(m.validityByDataType.catalog))
        }
    }

    fun validate() {
        val id = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}")
        require(id.matches(parkId) && id.matches(revisionId) && revisionSequence in 1L..2147483647L &&
            locale in setOf("fr","en","de","es","it","nl","pl","pt") &&
            tier == "essential" && Regex("[a-f0-9]{64}").matches(payloadSha256)) { "local_identity" }
        PackSchemaValidator.instant(expiresUtc)
    }
}
