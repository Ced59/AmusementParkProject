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
 *
 * A provisioning re-pin changes the binding (AAD) but not the Keystore key:
 * a receipt sealed under a declared legacy binding is re-sealed under the
 * current binding on first read, so an in-place upgrade keeps its local
 * time anchor instead of losing it until the next online refresh.
 *
 * The migration never replaces the main key before the migrated receipt is
 * durable elsewhere: it is first sealed under the current binding in a
 * staged pair (separate Keystore alias and file), and only then promoted
 * into the main pair, after which the staged pair is discarded. An
 * interruption at any point is recovered by [PilotUtcStagedMigration] on
 * the next read; in particular the legacy pair stays decryptable until the
 * staged copy is durable, so a failed or interrupted migration retries
 * instead of losing the anchor.
 */
internal class AndroidPilotUtcReceiptStore(context: Context, binding: String,
    legacyBindings: List<String> = emptyList()) : PilotUtcReceiptStore {
    private val app = context.applicationContext
    private val file = AtomicFile(File(app.noBackupFilesDir, "apf-pilot-utc-v1.sealed"))
    private val stagedFile = AtomicFile(File(app.noBackupFilesDir, "apf-pilot-utc-v1.sealed.staged"))
    private val aad = ("APF-PILOT-UTC-LOCAL-V1:" + binding).encodeToByteArray()
    // Bindings of previously distributed provisioning material. The Keystore
    // key does not depend on the binding (it only enters the AAD), so a
    // receipt sealed under a legacy binding still authenticates after a
    // re-pin; it is then re-sealed under the current binding via the staged
    // migration in readAuthenticated(). See PilotUtcStagedMigration.
    private val legacyAads = legacyBindings.map {
        ("APF-PILOT-UTC-LOCAL-V1:" + it).encodeToByteArray()
    }
    private val alias = "apf.dev.pilot.utc.receipt.v1"
    private val stagedAlias = "apf.dev.pilot.utc.receipt.v1.staged"

    init {
        require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
        require(Regex("[a-f0-9]{64}:[a-f0-9]{64}").matches(binding))
        require(legacyBindings.all { Regex("[a-f0-9]{64}:[a-f0-9]{64}").matches(it) && it != binding })
    }

    private fun keys() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    override suspend fun readAuthenticated(): ByteArray? = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val store = keys()
            val mainKey = store.getKey(alias, null) as? SecretKey
            val mainRaw = readRaw(file)
            val stagedKey = store.getKey(stagedAlias, null) as? SecretKey
            val stagedRaw = readRaw(stagedFile)
            PilotUtcStagedMigration(
                readCurrent = {
                    if (mainKey != null && mainRaw != null) decrypt(mainKey, mainRaw, aad) else null
                },
                readStaged = {
                    if (stagedKey != null && stagedRaw != null) decrypt(stagedKey, stagedRaw, aad) else null
                },
                stage = { bytes -> sealInto(stagedAlias, stagedFile, bytes) },
                promote = { bytes -> sealInto(alias, file, bytes) },
                discardStaged = { discardStagedLocked(store) },
                readLegacy = {
                    if (mainKey == null || mainRaw == null) null
                    else legacyAads.firstNotNullOfOrNull { legacyAad -> decrypt(mainKey, mainRaw, legacyAad) }
                },
            ).read()
        }
    }

    // Raw sealed record, or null when absent or not of the exact sealed
    // shape (1 version + 12 IV + 1..1024 plaintext + 16 tag).
    private fun readRaw(source: AtomicFile): ByteArray? {
        val buffer = ByteArray(1054) // exact shape + 1 sentinel
        val length = try {
            source.openRead().use { input ->
                var count = 0
                while (count < buffer.size) {
                    val n = input.read(buffer, count, buffer.size - count)
                    if (n < 0) break
                    check(n > 0)
                    count += n
                }
                count
            }
        } catch (_: java.io.FileNotFoundException) { return null }
        return if (length in 30..1053 && buffer[0] == 1.toByte()) buffer.copyOf(length) else null
    }

    private fun decrypt(key: SecretKey, sealed: ByteArray, bindingAad: ByteArray): ByteArray? {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed.copyOfRange(1, 13)))
        cipher.updateAAD(bindingAad)
        return try {
            cipher.doFinal(sealed, 13, sealed.size - 13).also { require(it.size in 1..1024) }
        } catch (_: javax.crypto.BadPaddingException) { null } // includes AEADBadTagException
    }

    override suspend fun clear(): Unit = withContext(Dispatchers.IO) {
        synchronized(lock) {
            val keys = keys()
            if (keys.containsAlias(alias)) keys.deleteEntry(alias)
            check(!keys.containsAlias(alias)) { "pilot_utc_key_clear" }
            discardStagedLocked(keys)
            file.delete()
        }
    }

    override suspend fun save(bytes: ByteArray): Unit = withContext(Dispatchers.IO) {
        synchronized(lock) {
            require(bytes.size in 1..1024)
            val keys = keys()
            check(!keys.containsAlias(alias)) { "pilot_utc_key_not_rotated" }
            try {
                sealLocked(bytes)
            } catch (failure: Throwable) {
                try { keys.deleteEntry(alias) } finally { file.delete() }
                throw failure
            }
            // The freshly saved receipt supersedes any staged migration copy.
            try { discardStagedLocked(keys) } catch (_: Exception) { }
        }
    }

    private fun discardStagedLocked(store: KeyStore) {
        if (store.containsAlias(stagedAlias)) store.deleteEntry(stagedAlias)
        stagedFile.delete()
    }

    // Generates a fresh key under the alias (replacing any previous entry),
    // seals under the CURRENT binding, proves in memory that the fresh key
    // opens the sealed record before the durable write, then verifies the
    // written file byte for byte. The caller holds the lock and owns failure
    // cleanup. Used by save() (after its rotation precondition) and by the
    // staged re-pin migration in readAuthenticated().
    private fun sealLocked(bytes: ByteArray) = sealInto(alias, file, bytes)

    private fun sealInto(targetAlias: String, targetFile: AtomicFile, bytes: ByteArray) {
        val key = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(targetAlias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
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
        check(decrypt(key, sealed, aad)?.contentEquals(bytes) == true)
        val stream = targetFile.startWrite()
        try {
            stream.write(sealed)
            stream.fd.sync()
            targetFile.finishWrite(stream)
        } catch (failure: Throwable) {
            targetFile.failWrite(stream)
            throw failure
        }
        // AtomicFile.finishWrite may log certain failures instead of throwing.
        // Reopen and verify the exact bytes before reporting durable success.
        val verified = targetFile.openRead().use { input ->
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
    }

    private companion object { val lock = Any() }
}
