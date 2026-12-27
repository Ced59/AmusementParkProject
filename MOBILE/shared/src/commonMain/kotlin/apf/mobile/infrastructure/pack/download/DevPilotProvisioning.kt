package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.packSha256

/** Public-only build-time material. No dynamic discovery, user-entered URL,
 * preference, intent, or fixture can enable the pilot. This source is intentionally
 * empty until an exact independently approved real candidate is available.
 *
 * DEC-020 (2026-12-17, option A): pack, UTC authority and withdrawal authority
 * all use endpoint https://amusement-parks.fun/api (same VPS API), with three
 * distinct P-256 signing keys (pack / UTC / withdrawals). Fill approvedMaterial()
 * only from the public output of the VPS provisioning step, in an explicitly
 * approved candidate commit, with exact bytes (no trailing newline) and pins
 * computed over those exact bytes:
 *   configuration       {"schema":"apf-dev-pilot-v1","endpoint":"https://amusement-parks.fun/api",
 *                        "parkId":"<parkId>","parkName":"Le Fleury","locale":"fr","tier":"essential",
 *                        "appVersion":"<build version>","registrySha256":"<sha256 of registry>",
 *                        "revokedRevisionIds":[]}
 *   registry            exact public trust registry bytes (trust.json); its SHA-256
 *                       must equal configuration.registrySha256 (checked in load()).
 *   utcAuthority        {"schema":"apf-dev-pilot-utc-authority-v1","endpoint":"https://amusement-parks.fun/api",
 *                        "keyId":"<utc keyId>","spkiBase64Url":"<utc SPKI>","appVersion":"<build version>"}
 *   withdrawalAuthority {"schema":"apf-dev-pilot-withdrawals-v1","endpoint":"https://amusement-parks.fun/api",
 *                        "parkId":"<parkId>","locale":"fr","tier":"essential","keyId":"<withdrawals keyId>",
 *                        "spkiBase64Url":"<withdrawals SPKI>","appVersion":"<build version>"}
 * Never embed private keys. appVersion must equal the distributed build version.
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

    // Gate B candidate material, provisioned on the VPS 2026-12-17 (DEC-020).
    // Public documents only; exact bytes, pins verified in load().
    // Train 0.3 lot 4 (2026-12-27): appVersion re-pinned 0.2.4 -> 0.3.0 in all
    // three documents and the three pins recomputed over the exact new bytes.
    // The 0.3.0 version bump had left the material at 0.2.4, so load() rejected
    // every 0.3.0 build and the whole pilot surface silently disappeared.
    // Registry bytes (and its registrySha256) are unchanged.
    private fun approvedMaterial(): Material = Material(
        configuration = """{"schema":"apf-dev-pilot-v1","endpoint":"https://amusement-parks.fun/api","parkId":"4e0155db-9dbf-4755-a32f-0cc8950d61c4","parkName":"Le Fleury","locale":"fr","tier":"essential","appVersion":"0.3.0","registrySha256":"5d216f451ceb3ff093561f00331d4a1c6155783c08e16a81dfdf4c86c8f201a8","revokedRevisionIds":[]}""".encodeToByteArray(),
        configurationPin = "9ebf5cc474241f53dbc2b612e9ba39a4a228254d36ebbd5a33098e8c9a65e37e",
        registry = ("""{"ValidUntilUtc":"2027-12-17T00:00:00Z","Keys":[{"Id":"apf-pack-2026-01","SpkiBase64Url":"MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAET3i_lgnnZYCGZNbt6tL9kFuJHl1obcd0KMX5gcnVgDFPAnspT8vr5BvJ56RAR_rFI-o7vbtvXaff-oWs_u9fMw","NotBeforeUtc":"2026-12-17T00:00:00Z","NotAfterUtc":"2028-12-17T00:00:00Z"}],"Revoked":[]}""" + "\n").encodeToByteArray(), // exact 305-byte trust.json, trailing newline included
        utcAuthority = """{"schema":"apf-dev-pilot-utc-authority-v1","endpoint":"https://amusement-parks.fun/api","keyId":"pilot-utc-2026-12","spkiBase64Url":"MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEwnhYaC7keHIqVqyL7k4-oSw5Ii_GKa7lDkD_dQStaOIh-Wap4r64Ccj4dKLl0gCwzQQM6dDC4fENHuR0wdgZmA","appVersion":"0.3.0"}""".encodeToByteArray(),
        utcAuthorityPin = "3963be9f38c9cc9cf481650ed219ac753005c49575e14f5d65a9bee5e3d3281e",
        withdrawalAuthority = """{"schema":"apf-dev-pilot-withdrawals-v1","endpoint":"https://amusement-parks.fun/api","parkId":"4e0155db-9dbf-4755-a32f-0cc8950d61c4","locale":"fr","tier":"essential","keyId":"pilot-withdrawals-2026-12","spkiBase64Url":"MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEfnamgoIBDgy37a5koXgX6QjEB8zyXonXtPQPZvzLTdKCk13QxAuo1OkOAXCKg1iSxrd64oe8OKgnVQdOJj8iWw","appVersion":"0.3.0"}""".encodeToByteArray(),
        withdrawalAuthorityPin = "fbdc9827996f6804d2f6cbae98d91bd37389c88907df15f0bfe38ffb9e3764e2",
    )

    internal data class Approved(
        val configuration: PilotApprovedConfiguration,
        val registry: ByteArray,
        val utcAuthority: PilotUtcAuthority,
        val withdrawalAuthority: PilotWithdrawalAuthority,
        val receiptBinding: String,
        // Pins of the previously distributed (0.2.4) material, retained ONLY
        // so receipts persisted locally under those bindings can be migrated
        // (read once under the legacy binding, re-sealed under the current
        // one). They approve nothing: the authority documents themselves are
        // still read exclusively under the current pins above.
        val legacyWithdrawalAuthorityPins: List<String>,
        val legacyReceiptBinding: String?,
    )

    fun load(version: String): Approved? {
        val material = approvedMaterial()
        val config = PilotApprovedConfiguration.read(material.configuration, material.configurationPin, version)
        val registryDigest = packSha256 { update -> update(material.registry, material.registry.size) }
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        require(registryDigest == config.registrySha256) { "pilot_registry_pin" }
        val authority = PilotUtcAuthority.read(material.utcAuthority, material.utcAuthorityPin, config)
        val withdrawals = PilotWithdrawalAuthority.read(material.withdrawalAuthority,
            material.withdrawalAuthorityPin, config)
        // DEC-020: same host, so key separation is the boundary. UTC and
        // withdrawal keys (and ids) must differ; pack-key separation is checked
        // against the trust snapshot by requireIndependentOf() at composition.
        require(authority.keyId != withdrawals.keyId) { "pilot_authority_key_id_reuse" }
        require(!authority.verifierKeys().getValue(authority.keyId)
            .contentEquals(withdrawals.verifierKeys().getValue(withdrawals.keyId))) {
            "pilot_authority_key_reuse"
        }
        return Approved(config, material.registry.copyOf(), authority, withdrawals,
            material.configurationPin + ":" + material.utcAuthorityPin,
            legacyWithdrawalAuthorityPins = listOf(previousWithdrawalAuthorityPin),
            legacyReceiptBinding = previousConfigurationPin + ":" + previousUtcAuthorityPin)
    }

    // 0.2.4 material pins (Gate B, 2026-12-17), superseded by the 0.3.0
    // re-pin in approvedMaterial(). Kept exclusively as local receipt-store
    // migration sources — see Approved. Never use them to read an authority
    // document.
    private const val previousConfigurationPin =
        "2879a2638e849c833ac84d8a36c01938a8e160f7b36ed7af663248c9ed641fb3"
    private const val previousUtcAuthorityPin =
        "b38202bfe41974691e8355162827967e411254bf367b4226d33c447fbcdd4739"
    private const val previousWithdrawalAuthorityPin =
        "bbaa7b1b26cd1882e48acb9bd47cf08c38ddf9c548e672e19a2b5fc8df3dfab4"
}
