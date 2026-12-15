package apf.mobile.infrastructure.contract.pack

import android.content.Context
import android.security.keystore.KeyProperties
import android.security.keystore.KeyProtection
import android.system.Os
import android.system.OsConstants
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.KeyStore
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/** One approved Dev scope. Only the current Keystore key can open a slot.
 * Write/fsync/verify the inactive slot first. Replacing the sole decrypt key
 * commits the change. A missing key, missing current slot or ambiguous result
 * never authorizes a fallback. No hardware rollback resistance is assumed.
 */
internal class AndroidPilotWithdrawalReceiptStore private constructor(
    private val directory: File,
    parkId: String,
    authorityId: String,
    authorityPin: String,
    private val keys: WithdrawalKeys,
    private val syncDirectory: (File) -> Unit,
) : PilotWithdrawalReceiptStore {
    private val aad = "APF-WITHDRAWALS-LOCAL-V1:$parkId:fr:essential:$authorityId:$authorityPin"
    private val slots = List(2) { File(directory, "apf-withdrawals-v1.$it") }
    private val lockFile = File(directory, "apf-withdrawals-v1.lock")
    private val limit = PilotWithdrawalReceipt.maximumReceiptBytes

    init {
        require(pilotWithdrawalId.matches(parkId) && pilotWithdrawalId.matches(authorityId))
        require(Regex("[a-f0-9]{64}").matches(authorityPin))
    }

    constructor(context: Context, parkId: String, authorityId: String, authorityPin: String) :
        this(context.applicationContext.noBackupFilesDir, parkId, authorityId, authorityPin,
            DeviceWithdrawalKeys(), { directory ->
                val fd = Os.open(directory.absolutePath, OsConstants.O_RDONLY or OsConstants.O_NOFOLLOW, 0)
                try {
                    require(OsConstants.S_ISDIR(Os.fstat(fd).st_mode))
                    Os.fsync(fd)
                } finally { Os.close(fd) }
            }) {
        require(context.applicationContext.packageName in
            setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug"))
    }

    private class Current(val slot: Int, val bytes: ByteArray)

    private suspend fun <T> locked(failure: T, action: () -> T): T = withContext(Dispatchers.IO) {
        try {
            synchronized(processLock) {
                check((slots + lockFile).all { it.canonicalFile == it.absoluteFile && (!it.exists() || it.isFile) })
                RandomAccessFile(lockFile, "rw").use { file ->
                    val held = checkNotNull(file.channel.tryLock())
                    try { action() } finally { held.release() }
                }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failure }
    }

    // Only an independently authorized, first-install enrolment may invoke this.
    // Never call from open/restore/refresh, even when both files are absent.
    suspend fun initializeNewInstallation(): Boolean = locked(false) {
        if (keys.current() != null || slots.any { it.exists() }) return@locked false
        commit(0, byteArrayOf())
    }

    override suspend fun readAuthenticated(): ByteArray? = locked<ByteArray?>(null) { current()?.bytes }

    override suspend fun compareAndReplaceAuthenticated(expected: ByteArray, replacement: ByteArray): Boolean {
        if (expected.size > limit || replacement.size !in 1..limit) return false
        val before = expected.copyOf()
        val after = replacement.copyOf()
        return locked(false) {
            val current = current() ?: return@locked false
            if (!current.bytes.contentEquals(before)) return@locked false
            commit(1 - current.slot, after)
        }
    }

    private fun current(): Current? {
        val key = keys.current() ?: return null
        return slots.indices.mapNotNull { slot ->
            open(slot, key)?.let { Current(slot, it) }
        }.singleOrNull()
    }

    private fun open(slot: Int, key: SecretKey): ByteArray? {
        val file = slots[slot]
        val size = file.length()
        if (size !in 28L..(limit + 28L)) return null
        val record = ByteArray(size.toInt())
        java.io.DataInputStream(file.inputStream()).use {
            it.readFully(record)
            check(it.read() == -1)
        }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, record, 0, 12))
        cipher.updateAAD("$aad:$slot".encodeToByteArray())
        return try {
            cipher.doFinal(record, 12, record.size - 12)
        } catch (_: javax.crypto.BadPaddingException) { null } // includes AEADBadTagException
    }

    private fun commit(slot: Int, bytes: ByteArray): Boolean {
        // Fresh single-use data key, imported as decrypt-only after durable staging.
        val raw = ByteArray(32).also { SecureRandom().nextBytes(it) }
        val key = try { SecretKeySpec(raw, "AES") } finally { raw.fill(0) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key)
        cipher.updateAAD("$aad:$slot".encodeToByteArray())
        val iv = cipher.iv
        check(iv.size == 12)
        val record = iv + cipher.doFinal(bytes)
        check(record.size == bytes.size + 28)
        FileOutputStream(slots[slot]).use {
            it.write(record)
            it.fd.sync()
        }
        syncDirectory(directory)
        if (open(slot, key)?.contentEquals(bytes) != true) return false
        keys.replace(key)
        val confirmed = current() ?: return false
        return confirmed.slot == slot && confirmed.bytes.contentEquals(bytes)
    }

    internal companion object {
        private val processLock = Any()

        internal fun forTest(directory: File, parkId: String, authorityId: String, authorityPin: String,
                             keys: WithdrawalKeys, sync: (File) -> Unit) =
            AndroidPilotWithdrawalReceiptStore(directory, parkId, authorityId, authorityPin, keys, sync)
    }
}

internal interface WithdrawalKeys {
    fun current(): SecretKey?
    fun replace(key: SecretKey)
}

private class DeviceWithdrawalKeys : WithdrawalKeys {
    private val alias = "apf.dev.pilot.withdrawals.v1"
    private fun store() = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }

    override fun current(): SecretKey? {
        val store = store()
        if (!store.containsAlias(alias)) return null
        return store.getKey(alias, null) as SecretKey
    }

    override fun replace(key: SecretKey) {
        val protection = KeyProtection.Builder(KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .build()
        store().setEntry(alias, KeyStore.SecretKeyEntry(key), protection)
    }
}
