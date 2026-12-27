package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.*
import kotlin.test.*
import kotlin.time.Instant

class PilotUtcAuthorityTest {
    private val key = PackSyntheticFixture.publicKeySpkiBase64Url
    private val config = """{"schema":"apf-dev-pilot-v1","endpoint":"https://amusement-parks.fun/api","parkId":"fixture-park","parkName":"Fixture only","locale":"fr","tier":"essential","appVersion":"0.2.0","registrySha256":"${"a".repeat(64)}","revokedRevisionIds":[]}"""
    // DEC-020 option A: authority endpoint is the exact pack origin.
    private val authority = """{"schema":"apf-dev-pilot-utc-authority-v1","endpoint":"https://amusement-parks.fun/api","keyId":"fixture-clock","spkiBase64Url":"$key","appVersion":"0.2.0"}"""
    private fun hash(bytes: ByteArray) = packSha256 { it(bytes, bytes.size) }
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    private val pack get() = config.encodeToByteArray().let { PilotApprovedConfiguration.read(it, hash(it), "0.2.0") }

    @Test fun independentlyPinnedAuthorityRejectsSubstitutionAndPackKeyReuse() {
        val bytes = authority.encodeToByteArray()
        val pin = hash(bytes)
        val approved = PilotUtcAuthority.read(bytes, pin, pack)
        assertEquals("amusement-parks.fun", approved.endpoint.host)
        assertEquals("fixture-clock", approved.keyId)
        for ((from, to) in listOf("amusement-parks.fun" to "other.example.invalid",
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
        // Even with a matching pin, any endpoint other than the exact pack
        // origin is rejected (other host, www, subdomain, explicit port).
        for (invalid in listOf(authority.replace("amusement-parks.fun", "clock.example.invalid"),
            authority.replace("amusement-parks.fun", "www.amusement-parks.fun"),
            authority.replace("amusement-parks.fun", "pilot.amusement-parks.fun"),
            authority.replace("amusement-parks.fun/api", "amusement-parks.fun:443/api"),
            authority.replace("0.2.0", "0.2.1"),
            authority.replace(key, "AA"),
            authority.replace("\"keyId\":", "\"keyId\":\"other\",\"keyId\":"))) {
            val bytes = invalid.encodeToByteArray()
            assertFails { PilotUtcAuthority.read(bytes, hash(bytes), pack) }
        }
        assertFails { DevPilotProvisioning.load("0.2.0") }
        // Train 0.3 lot 4: provisioning material is pinned to the distributed
        // build version; 0.3.0 loads, the previous 0.2.4 pin no longer does.
        assertFails { DevPilotProvisioning.load("0.2.4") }
        val approved = assertNotNull(DevPilotProvisioning.load("0.3.0"))
        // The superseded 0.2.4 pins survive only as local receipt-store
        // migration sources (withdrawal history and UTC anchor re-binding);
        // they no longer approve any authority document.
        assertEquals(listOf("bbaa7b1b26cd1882e48acb9bd47cf08c38ddf9c548e672e19a2b5fc8df3dfab4"),
            approved.legacyWithdrawalAuthorityPins)
        assertEquals("2879a2638e849c833ac84d8a36c01938a8e160f7b36ed7af663248c9ed641fb3:" +
            "b38202bfe41974691e8355162827967e411254bf367b4226d33c447fbcdd4739",
            approved.legacyReceiptBinding)
    }
}
