package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.*
import kotlin.test.*
import kotlin.time.Instant

class PilotUtcAuthorityTest {
    private val key = PackSyntheticFixture.publicKeySpkiBase64Url
    private val config = """{"schema":"apf-dev-pilot-v1","endpoint":"https://amusement-parks.fun/api","parkId":"fixture-park","parkName":"Fixture only","locale":"fr","tier":"essential","appVersion":"0.2.0","registrySha256":"${"a".repeat(64)}","revokedRevisionIds":[]}"""
    private val authority = """{"schema":"apf-dev-pilot-utc-authority-v1","endpoint":"https://clock.example.invalid/api","keyId":"fixture-clock","spkiBase64Url":"$key","appVersion":"0.2.0"}"""
    private fun hash(bytes: ByteArray) = packSha256 { it(bytes, bytes.size) }
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    private val pack get() = config.encodeToByteArray().let { PilotApprovedConfiguration.read(it, hash(it), "0.2.0") }

    @Test fun independentlyPinnedAuthorityRejectsSubstitutionAndPackKeyReuse() {
        val bytes = authority.encodeToByteArray()
        val pin = hash(bytes)
        val approved = PilotUtcAuthority.read(bytes, pin, pack)
        assertEquals("clock.example.invalid", approved.endpoint.host)
        assertEquals("fixture-clock", approved.keyId)
        for ((from, to) in listOf("clock.example.invalid" to "other.example.invalid",
            "fixture-clock" to "other", "0.2.0" to "0.2.1")) {
            assertFails { PilotUtcAuthority.read(authority.replace(from, to).encodeToByteArray(), pin, pack) }
        }
        val spki = PackContractReader.decodeBase64Url(key, 200)
        val keys = approved.verifierKeys()
        keys.getValue(approved.keyId).fill(0)
        assertContentEquals(spki, approved.verifierKeys().getValue(approved.keyId))
        val snapshot = PackTrustSnapshot(listOf(PackTrustedKey("pack-key", spki,
            Instant.parse("2026-12-01T00:00:00Z"), Instant.parse("2027-01-01T00:00:00Z"))),
            setOf("pack-key"), Instant.parse("2027-01-01T00:00:00Z"))
        assertFails { approved.requireIndependentOf(snapshot) }
    }

    @Test fun evenPinnedInvalidAuthoritiesAreRejectedAndDefaultProvisioningIsOff() {
        for (invalid in listOf(authority.replace("clock.example.invalid", "amusement-parks.fun"),
            authority.replace("clock.example.invalid", "www.amusement-parks.fun"),
            authority.replace("0.2.0", "0.2.1"),
            authority.replace(key, "AA"),
            authority.replace("\"keyId\":", "\"keyId\":\"other\",\"keyId\":"))) {
            val bytes = invalid.encodeToByteArray()
            assertFails { PilotUtcAuthority.read(bytes, hash(bytes), pack) }
        }
        assertNull(DevPilotProvisioning.load("0.2.0"))
    }
}
