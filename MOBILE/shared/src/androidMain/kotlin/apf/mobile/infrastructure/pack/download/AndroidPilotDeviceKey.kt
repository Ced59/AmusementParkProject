package apf.mobile.infrastructure.pack.download

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import apf.mobile.application.PilotDeviceEnrollment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.MessageDigest
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** Explicit public-key display creates the installation key. Reading a pack never creates or replaces it. */
internal object AndroidPilotDeviceKey : PilotDeviceEnrollment {
    private const val alias = "apf-dev-pack-reads-p256-v1"
    private const val provider = "AndroidKeyStore"

    override suspend fun publicKeyForRegistration(): String = withContext(Dispatchers.IO) {
        synchronized(this@AndroidPilotDeviceKey) {
            val store = KeyStore.getInstance(provider).apply { load(null) }
            if (!store.containsAlias(alias)) {
                KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, provider).apply {
                    initialize(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                        .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                        .setDigests(KeyProperties.DIGEST_SHA256).build())
                    generateKeyPair()
                }
            }
            val publicKey = checkNotNull(store.getCertificate(alias)).publicKey
            check(publicKey.algorithm == "EC" && publicKey.encoded.size == 91)
            Base64.encodeToString(publicKey.encoded, Base64.NO_WRAP)
        }
    }

    /** SHA-256 of the existing SPKI, or null. Never creates/replaces the key. */
    fun existingFingerprintSha256(): String? = synchronized(this) {
        try {
            val store = KeyStore.getInstance(provider).apply { load(null) }
            val publicKey = store.getCertificate(alias)?.publicKey ?: return null
            if (publicKey.algorithm != "EC" || publicKey.encoded.size != 91) return null
            MessageDigest.getInstance("SHA-256").digest(publicKey.encoded)
                .joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
        } catch (_: Exception) {
            null
        }
    }

    suspend fun sign(message: ByteArray): ByteArray = withContext(Dispatchers.IO) {
        val store = KeyStore.getInstance(provider).apply { load(null) }
        val privateKey = checkNotNull(store.getKey(alias, null) as? PrivateKey)
        Signature.getInstance("SHA256withECDSA").run {
            initSign(privateKey)
            update(message)
            sign()
        }
    }
}
