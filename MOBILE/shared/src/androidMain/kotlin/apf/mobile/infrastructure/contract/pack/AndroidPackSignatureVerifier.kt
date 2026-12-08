package apf.mobile.infrastructure.contract.pack

import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

/** Uses the OS/JCA implementation. No production trust store or keys are provisioned here. */
internal class AndroidPackSignatureVerifier(keys: Map<String, ByteArray>) : PackSignatureVerifier {
    private val trusted = keys.mapValues { (_, key) -> key.copyOf() }

    override fun verify(keyId: String, payload: ByteArray, signature: ByteArray): Boolean {
        val spki = trusted[keyId] ?: return false
        if (!PackP256Encoding.isP256Spki(spki) || signature.size != 64) return false
        return try {
            val publicKey = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(spki))
            Signature.getInstance("SHA256withECDSA").run {
                initVerify(publicKey)
                update(payload)
                verify(PackP256Encoding.signatureDer(signature))
            }
        } catch (_: GeneralSecurityException) {
            false
        }
    }
}
