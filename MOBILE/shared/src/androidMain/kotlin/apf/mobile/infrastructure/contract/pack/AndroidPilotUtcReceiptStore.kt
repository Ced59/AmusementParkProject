package apf.mobile.infrastructure.contract.pack

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Device-local Android receipt, authenticated by a non-exported AES-GCM key.
 * Fixed app-private no-backup path. Associated data binds the approved pack and
 * UTC authority pins. Every refresh deletes the previous key before network I/O;
 * saving requires a new key. Replaying a previous ciphertext after a successful
 * rotation cannot authenticate. No hardware rollback-resistance claim.
 */
internal class AndroidPilotUtcReceiptStore(context: Context, binding: String) : PilotUtcReceiptStore {
    private val app = context.applicationContext
    private val file = AtomicFile(File(app.noBackupFilesDir, "apf-pilot-utc-v1.sealed"))
    private val aad = ("APF-PILOT-UTC-LOCAL-V1:" + binding).encodeToByteArray()
    private val alias = "apf.dev.pilot.utc.receipt.v1"

    init {
        require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
        require(Regex("[a-f0-9]{64}:[a-f0-9]{64}").matches(binding))
    }

    private fun keys() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    override suspend fun readAuthenticated(): ByteArray? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val key = keys().getKey(alias, null) as? SecretKey ?: return@synchronized null
            val buffer = ByteArray(1054) // 1 version + 12 IV + 1024 plaintext + 16 tag + 1 sentinel
            val length = try {
                file.openRead().use { input ->
                    var count = 0
                    while (count < buffer.size) {
                        val n = input.read(buffer, count, buffer.size - count)
                        if (n < 0) break
                        check(n > 0)
                        count += n
                    }
                    count
                }
            } catch (_: java.io.FileNotFoundException) { return@synchronized null }
            require(length in 30..1053 && buffer[0] == 1.toByte())
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, buffer.copyOfRange(1, 13)))
            cipher.updateAAD(aad)
            cipher.doFinal(buffer, 13, length - 13).also { require(it.size in 1..1024) }
        }
    }

    override suspend fun clear(): Unit = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val keys = keys()
            if (keys.containsAlias(alias)) keys.deleteEntry(alias)
            check(!keys.containsAlias(alias)) { "pilot_utc_key_clear" }
            file.delete()
        }
    }

    override suspend fun save(bytes: ByteArray): Unit = withContext(Dispatchers.IO) {
        synchronized(lock) {
            require(bytes.size in 1..1024)
            val keys = keys()
            check(!keys.containsAlias(alias)) { "pilot_utc_key_not_rotated" }
            try {
                val key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                    init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .setRandomizedEncryptionRequired(true)
                        .build())
                }.generateKey()
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.ENCRYPT_MODE, key)
                cipher.updateAAD(aad)
                val iv = cipher.iv
                require(iv.size == 12)
                val sealed = byteArrayOf(1) + iv + cipher.doFinal(bytes)
                require(sealed.size == bytes.size + 29)
                val stream = file.startWrite()
                try {
                    stream.write(sealed)
                    stream.fd.sync()
                    file.finishWrite(stream)
                } catch (failure: Throwable) {
                    file.failWrite(stream)
                    throw failure
                }
                // AtomicFile.finishWrite may log certain failures instead of throwing.
                // Reopen and verify the exact bytes before reporting durable success.
                val verified = file.openRead().use { input ->
                    val result = ByteArray(sealed.size)
                    var offset = 0
                    while (offset < result.size) {
                        val n = input.read(result, offset, result.size - offset)
                        check(n > 0)
                        offset += n
                    }
                    check(input.read() == -1)
                    result
                }
                check(verified.contentEquals(sealed))
            } catch (failure: Throwable) {
                try { keys.deleteEntry(alias) } finally { file.delete() }
                throw failure
            }
        }
    }

    private companion object { val lock = Any() }
}
