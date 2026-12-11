package apf.mobile.infrastructure.contract.pack

import kotlin.test.*
import kotlin.time.Instant

class PinnedPilotTrustTest {
    private val current = Instant.parse("2026-12-08T00:00:00Z")
    private val expiry = Instant.parse("2027-01-01T00:00:00Z")
    private val keyId = PackSyntheticFixture.keyId
    private fun registry(revoked: String = "[]") = """{"ValidUntilUtc":"2027-01-01T00:00:00+00:00","Keys":[{"Id":"$keyId","SpkiBase64Url":"${PackSyntheticFixture.publicKeySpkiBase64Url}","NotBeforeUtc":"2026-12-01T00:00:00+00:00","NotAfterUtc":"2027-01-01T00:00:00+00:00"}],"Revoked":$revoked}""".encodeToByteArray()

    private fun hash(bytes: ByteArray) = packSha256 { update -> update(bytes, bytes.size) }
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }

    private fun create(bytes: ByteArray, pin: String = hash(bytes), now: () -> Instant? = { current },
                       withdrawn: Set<String> = emptySet()) =
        PinnedPilotTrust(pin, bytes, "fixture-park", "fr", "android", "0.2.0", withdrawn,
            { now()?.let { PilotTrustedTime(it, it) } })

    @Test fun exactPinScopeAndIndependentClockAreMandatory() {
        val bytes = registry()
        val approved = hash(bytes)
        var now: Instant? = current
        val revoked = mutableSetOf("fixture-r2")
        val trust = create(bytes, approved, { now }, revoked)
        bytes.fill(0)
        revoked.clear()
        val policy = trust.policy(17)
        assertEquals("fixture-park", policy.parkId)
        assertEquals("fr", policy.locale)
        assertEquals("essential", policy.tier)
        assertEquals(17L, policy.lastAcceptedSequence)
        assertEquals(setOf("fixture-r2"), policy.revokedRevisionIds)
        assertEquals(setOf(keyId), trust.trust().activeKeys(policy).keys)
        now = null
        assertFails { trust.policy(17) }
        assertEquals(setOf("fixture-r2"), trust.trust().knownRevisionWithdrawals())
        now = expiry
        assertFails { trust.policy(17) }
        now = Instant.parse("2026-11-30T00:00:00Z")
        assertFails { trust.policy(17) }
        assertFails { create(registry(), "0".repeat(64)) }
    }

    @Test fun uncertaintyCannotExtendTrustOrPrematurelyActivateKeys() {
        val bytes = registry()
        val keyStart = Instant.parse("2026-12-01T00:00:00Z")
        var time = PilotTrustedTime(keyStart - kotlin.time.Duration.parse("1s"), keyStart)
        val trust = PinnedPilotTrust(hash(bytes), bytes, "fixture-park", "fr", "android", "0.2.0",
            emptySet()) { time }
        assertFails { trust.policy(0) }
        time = PilotTrustedTime(current, current)
        assertEquals(current, trust.policy(0).notBeforeTime)
        time = PilotTrustedTime(expiry - kotlin.time.Duration.parse("1s"), expiry)
        assertFails { trust.policy(0) }
    }

    @Test fun independentlyPinnedMalformedAndRevokedRegistriesFailClosed() {
        val valid = registry().decodeToString()
        for (invalid in listOf(
            valid.replace("\"Keys\":", "\"Unknown\":"),
            valid.replace("\"Keys\":", "\"Keys\":[],\"Keys\":"),
            valid.replace("\"Id\":\"$keyId\"", "\"Id\":123"),
            valid.replace(PackSyntheticFixture.publicKeySpkiBase64Url, "AA"),
            valid.replace("\"Revoked\":[]", "\"Revoked\":[\"$keyId\",\"$keyId\"]"),
            valid.replace("\"Keys\":[", "\"Extra\":true,\"Keys\":[")
        )) assertFails { create(invalid.encodeToByteArray()) }
        val revoked = create(registry("[\"$keyId\"]"))
        assertFails { revoked.policy(0) }
        assertFails { create(ByteArray(16 * 1024 + 1)) }
    }
}
