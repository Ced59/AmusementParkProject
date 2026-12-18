package apf.mobile.infrastructure.contract.pack

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlin.time.Instant

/**
 * One immutable, independently provisioned Dev pilot approval.
 *
 * The exact registry digest, scope and revision withdrawals must come from trusted
 * application configuration, NOT from the pack server, a manifest or user input.
 * The registry bytes may be supplied separately; matching the approved digest is
 * mandatory before parsing. No TOFU, default key, network fallback or mutable
 * in-process key rotation. Updating the pin requires a newly approved app config.
 *
 * The clock port must independently establish trusted time, including after process
 * restart. Null means unavailable; this class does not bless device wall time.
 */
internal class PinnedPilotTrust(
    approvedRegistrySha256: String,
    registryBytes: ByteArray,
    private val parkId: String,
    private val locale: String,
    private val platform: String,
    private val appVersion: String,
    revokedRevisionIds: Set<String>,
    private val trustedNow: () -> PilotTrustedTime?,
) {
    private val withdrawals = revokedRevisionIds.toSet()
    private val snapshot: PackTrustSnapshot
    private val validUntil: Instant

    init {
        require(id.matches(parkId) && locale == "fr" && platform in setOf("android", "ios") &&
            version.matches(appVersion) && withdrawals.size <= 128 && withdrawals.all(id::matches))
        require(registryBytes.size in 1..16 * 1024 && sha.matches(approvedRegistrySha256))
        val bytes = registryBytes.copyOf()
        val actual = packSha256 { update -> update(bytes, bytes.size) }
            .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        require(actual == approvedRegistrySha256) { "pilot_trust_pin" }

        // Same exact PascalCase registry shape used by PinnedOfflinePackTrustProvider.
        val registry = PackStrictJson.parse(bytes, 16 * 1024) as? JsonObject
            ?: throw IllegalArgumentException("pilot_trust_registry")
        require(registry.keys == setOf("ValidUntilUtc", "Keys", "Revoked"))
        validUntil = Instant.parse(registry.string("ValidUntilUtc"))
        val keys = registry.getValue("Keys") as? JsonArray
            ?: throw IllegalArgumentException("pilot_trust_keys")
        val revoked = registry.getValue("Revoked") as? JsonArray
            ?: throw IllegalArgumentException("pilot_trust_revoked")
        require(keys.size in 1..32 && revoked.size <= 128)
        val revokedIds = revoked.map { value ->
            val item = value as? JsonPrimitive ?: throw IllegalArgumentException("pilot_trust_revoked")
            require(item.isString && id.matches(item.content))
            item.content
        }
        require(revokedIds.toSet().size == revokedIds.size)
        val entries = keys.map { value ->
            val key = value as? JsonObject ?: throw IllegalArgumentException("pilot_trust_key")
            require(key.keys == setOf("Id", "SpkiBase64Url", "NotBeforeUtc", "NotAfterUtc"))
            val keyId = key.string("Id")
            require(id.matches(keyId))
            PackTrustedKey(keyId, PackContractReader.decodeBase64Url(key.string("SpkiBase64Url"), 200),
                Instant.parse(key.string("NotBeforeUtc")), Instant.parse(key.string("NotAfterUtc")))
        }
        snapshot = PackTrustSnapshot(entries, revokedIds.toSet(), validUntil, withdrawals)
    }

    fun trust(): PackTrustSnapshot = snapshot

    /**
     * Cryptographic evaluation at a past acceptance instant (visit lease issue).
     * Key and registry validity are judged when the pack was accepted online,
     * never extended to a new download: install/preview keep using [policy].
     */
    fun policyAt(highWater: Long, issued: Instant): PackValidationContext {
        require(highWater >= 0)
        require(issued < validUntil) { "pilot_trust_expired" }
        val context = PackValidationContext(parkId, locale, "essential", platform, appVersion,
            issued, true, setOf("catalog"), highWater, withdrawals.toSet(), issued)
        require(snapshot.activeKeys(context).isNotEmpty()) { "pilot_no_active_key" }
        return context
    }

    fun policy(highWater: Long): PackValidationContext {
        require(highWater >= 0)
        val time = checkNotNull(trustedNow()) { "pilot_clock_untrusted" }
        require(time.latest < validUntil) { "pilot_trust_expired" }
        val context = PackValidationContext(parkId, locale, "essential", platform, appVersion,
            time.latest, true, setOf("catalog"), highWater, withdrawals.toSet(), time.earliest)
        require(snapshot.activeKeys(context).isNotEmpty()) { "pilot_no_active_key" }
        return context
    }

    private fun JsonObject.string(name: String): String {
        val value = getValue(name) as? JsonPrimitive ?: throw IllegalArgumentException("pilot_trust_field")
        require(value.isString) { "pilot_trust_field" }
        return value.content
    }

    private companion object {
        val id = Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}")
        val version = Regex("(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})")
        val sha = Regex("[a-f0-9]{64}")
    }
}
