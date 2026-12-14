package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.packSha256
import kotlin.test.*

class PilotApprovedConfigurationTest {
    private val registry = "a".repeat(64)
    private val json = """{"schema":"apf-dev-pilot-v1","endpoint":"https://amusement-parks.fun/api","parkId":"fixture-park","parkName":"Fixture only","locale":"fr","tier":"essential","appVersion":"0.2.0","registrySha256":"$registry","revokedRevisionIds":["r1"]}"""
    private fun hash(bytes: ByteArray) = packSha256 { update -> update(bytes, bytes.size) }
        .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
    private fun read(value: String = json, version: String = "0.2.0"): PilotApprovedConfiguration {
        val bytes = value.encodeToByteArray()
        return PilotApprovedConfiguration.read(bytes, hash(bytes), version)
    }

    @Test fun exactPinBindsEveryPilotField() {
        val bytes = json.encodeToByteArray()
        val pin = hash(bytes)
        val approved = PilotApprovedConfiguration.read(bytes, pin, "0.2.0")
        bytes.fill(0)
        assertEquals("fixture-park", approved.parkId)
        assertEquals("Fixture only", approved.parkName)
        assertEquals("https://amusement-parks.fun/api", approved.endpoint.baseUrl)
        assertEquals("0.2.0", approved.appVersion)
        assertEquals(registry, approved.registrySha256)
        assertEquals(setOf("r1"), approved.revokedRevisionIds)
        for ((old, replacement) in listOf("fixture-park" to "other-park", "Fixture only" to "Other name",
            "amusement-parks.fun" to "other.example.invalid", registry to "b".repeat(64),
            "\"r1\"" to "\"r2\"", "0.2.0" to "0.2.1")) {
            assertFails { PilotApprovedConfiguration.read(json.replace(old, replacement).encodeToByteArray(), pin, "0.2.0") }
        }
        assertFails { PilotApprovedConfiguration.read(json.encodeToByteArray(), "0".repeat(64), "0.2.0") }
    }

    @Test fun rejectsEvenPinnedUnsupportedOrAmbiguousConfiguration() {
        for (invalid in listOf(
            json.replace("amusement-parks.fun", "pilot.example.invalid"),
            json.replace("amusement-parks.fun", "www.amusement-parks.fun"),
            json.replace("amusement-parks.fun", "amusement-parks.fun:443"),
            json.replace("amusement-parks.fun", "amusement-parks.fun.evil.invalid"),
            json.replace("\"fr\"", "\"en\""),
            json.replace("\"essential\"", "\"complete\""),
            json.replace("\"r1\"", "\"r1\",\"r1\""),
            json.replace("\"parkId\":", "\"parkId\":\"other\",\"parkId\":"),
            json.replace("\"schema\":", "\"unknown\":true,\"schema\":"),
            json.replace("\"Fixture only\"", "\"\""),
            json.replace(registry, "not-a-digest")
        )) assertFails { read(invalid) }
        assertFails { read(version = "0.2.1") }
    }
}
