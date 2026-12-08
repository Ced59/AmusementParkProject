package apf.mobile.infrastructure.contract.pack

import kotlin.test.*

class IosPackSignatureVerifierTest {
    @Test fun exactCrossPlatformFixtureAndTampering() {
        val spki = PackContractReader.decodeBase64Url(PackSyntheticFixture.publicKeySpkiBase64Url, 200)
        val verifier = IosPackSignatureVerifier(mapOf(PackSyntheticFixture.keyId to spki))
        val context = syntheticContext().copy(platform = "ios")
        assertEquals("fixture-park", PackContractReader.read(syntheticEnvelope(), verifier, context).parkId)
        val altered = PackSyntheticFixture.payload.encodeToByteArray().apply {
            this[0] = (this[0].toInt() xor 1).toByte()
        }
        assertFailsWith<IllegalArgumentException> { PackContractReader.read(syntheticEnvelope(altered), verifier, context) }
        assertFailsWith<IllegalArgumentException> { PackContractReader.read(syntheticEnvelope(keyId = "unknown"), verifier, context) }
        val sig = PackContractReader.decodeBase64Url(PackSyntheticFixture.signatureBase64Url, 86)
        sig[0] = (sig[0].toInt() xor 1).toByte()
        assertFailsWith<IllegalArgumentException> {
            PackContractReader.read(syntheticEnvelope(signature = PackContractReader.encodeBase64Url(sig)), verifier, context)
        }
        assertFailsWith<IllegalArgumentException> {
            PackContractReader.read(syntheticEnvelope(), IosPackSignatureVerifier(emptyMap()), context)
        }
    }
}
