package apf.mobile.infrastructure.pack.download

/** Public-only build-time material. No dynamic discovery, user-entered URL,
 * preference, intent, or fixture can enable the pilot. This source is intentionally
 * empty until an exact independently approved real candidate is available.
 */
internal object DevPilotProvisioning {
    private class Material(
        val configuration: ByteArray,
        val configurationPin: String,
        val registry: ByteArray,
        val utcAuthority: ByteArray,
        val utcAuthorityPin: String,
        val withdrawalAuthority: ByteArray,
        val withdrawalAuthorityPin: String,
    )

    // Replace only in an explicitly approved candidate commit; never embed private keys.
    private fun approvedMaterial(): Material? = null

    internal data class Approved(
        val configuration: PilotApprovedConfiguration,
        val registry: ByteArray,
        val utcAuthority: PilotUtcAuthority,
        val withdrawalAuthority: PilotWithdrawalAuthority,
        val receiptBinding: String,
    )

    fun load(version: String): Approved? {
        val material = approvedMaterial() ?: return null
        val config = PilotApprovedConfiguration.read(material.configuration, material.configurationPin, version)
        val authority = PilotUtcAuthority.read(material.utcAuthority, material.utcAuthorityPin, config)
        val withdrawals = PilotWithdrawalAuthority.read(material.withdrawalAuthority,
            material.withdrawalAuthorityPin, config)
        return Approved(config, material.registry.copyOf(), authority, withdrawals,
            material.configurationPin + ":" + material.utcAuthorityPin)
    }
}
