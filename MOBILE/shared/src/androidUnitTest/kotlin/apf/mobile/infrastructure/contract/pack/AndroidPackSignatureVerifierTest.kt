package apf.mobile.infrastructure.contract.pack

import kotlin.test.*
import java.security.MessageDigest

class AndroidPackSignatureVerifierTest {
    @Test fun exactDotnetInteropFixtureAndTampering() {
        val spki = PackContractReader.decodeBase64Url(PackSyntheticFixture.publicKeySpkiBase64Url, 200)
        val verifier = AndroidPackSignatureVerifier(mapOf(PackSyntheticFixture.keyId to spki))
        val payload = PackSyntheticFixture.payload.encodeToByteArray()
        val digest = MessageDigest.getInstance("SHA-256").digest(payload).joinToString("") {
            (it.toInt() and 0xff).toString(16).padStart(2, '0')
        }
        assertEquals(PackSyntheticFixture.payloadSha256, digest)
        assertEquals("fixture-park", PackContractReader.read(syntheticEnvelope(), verifier, syntheticContext()).parkId)
        val altered = payload.copyOf().apply { this[0] = (this[0].toInt() xor 1).toByte() }
        assertFailsWith<IllegalArgumentException> { PackContractReader.read(syntheticEnvelope(altered), verifier, syntheticContext()) }
        assertFailsWith<IllegalArgumentException> { PackContractReader.read(syntheticEnvelope(keyId = "unknown"), verifier, syntheticContext()) }
        val sig = PackContractReader.decodeBase64Url(PackSyntheticFixture.signatureBase64Url, 86)
        sig[0] = (sig[0].toInt() xor 1).toByte()
        assertFailsWith<IllegalArgumentException> {
            PackContractReader.read(syntheticEnvelope(signature = PackContractReader.encodeBase64Url(sig)), verifier, syntheticContext())
        }
        val untrusted = AndroidPackSignatureVerifier(emptyMap())
        assertFailsWith<IllegalArgumentException> { PackContractReader.read(syntheticEnvelope(), untrusted, syntheticContext()) }
    }
}
