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
 *
 * First installation additionally writes a durable preparation marker before
 * the empty sentinel slot and removes it only after the key commit is
 * confirmed. A marker with no key therefore proves a preparation that was
 * never published and may be discarded and retried; committed history has no
 * marker (a later initialize attempt or receipt write retires a leftover one),
 * so a missing key with slot files but no marker still fails closed.
 *
 * A provisioning re-pin (same authority, new approved pin) changes only the
 * AAD, never the key: a record sealed under a declared legacy pin is migrated
 * on first read by re-committing its exact authenticated bytes under the
 * current pin. History is preserved across in-place upgrades; no enrolment
 * reset and no app-data deletion is ever required by a re-pin.
 */
internal class AndroidPilotWithdrawalReceiptStore private constructor(
    baseDirectory: File,
    private val parkId: String,
    private val authorityId: String,
    authorityPin: String,
    legacyAuthorityPins: List<String>,
    private val keys: WithdrawalKeys,
    private val syncDirectory: (File) -> Unit,
) : PilotWithdrawalReceiptStore {
    // Canonicalize the base once, like the pack store: the per-file safety
    // check below compares canonical and absolute paths, so a symlinked
    // app-data path must not make every operation fail closed.
    private val directory = baseDirectory.canonicalFile
    private fun aadFor(pin: String) = "APF-WITHDRAWALS-LOCAL-V1:$parkId:fr:essential:$authorityId:$pin"
    private val aad = aadFor(authorityPin)
    // Bindings of previously distributed provisioning material. A record
    // sealed under a legacy binding is migrated on first read: the exact
    // authenticated bytes are re-committed under the current binding (new
    // slot, new key). A legacy binding never authorizes a write of new
    // content and never falls back silently — an unreadable record still
    // fails closed.
    private val legacyAads = legacyAuthorityPins.map(::aadFor)
    private val slots = List(2) { File(directory, "apf-withdrawals-v1.$it") }
    private val lockFile = File(directory, "apf-withdrawals-v1.lock")
    private val initMarker = File(directory, "apf-withdrawals-v1.init")
    private val limit = PilotWithdrawalReceipt.maximumReceiptBytes
    // One sentinel byte, never an empty plaintext: IV (12) + 1 + GCM tag
    // (16). Empty-plaintext AEAD through a hardware Keystore key is an
    // untested edge on device; the sentinel maps back to the empty history.
    private val sentinel = byteArrayOf(0)
    private val emptyRecordBytes = 29

    init {
        require(pilotWithdrawalId.matches(parkId) && pilotWithdrawalId.matches(authorityId))
        require(Regex("[a-f0-9]{64}").matches(authorityPin))
        require(legacyAuthorityPins.all { Regex("[a-f0-9]{64}").matches(it) && it != authorityPin })
    }

    constructor(context: Context, parkId: String, authorityId: String, authorityPin: String,
                legacyAuthorityPins: List<String> = emptyList()) :
        this(context.applicationContext.noBackupFilesDir, parkId, authorityId, authorityPin,
            legacyAuthorityPins, DeviceWithdrawalKeys(), { directory ->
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
                check((slots + lockFile + initMarker).all {
                    it.canonicalFile == it.absoluteFile && (!it.exists() || it.isFile)
                })
                RandomAccessFile(lockFile, "rw").use { file ->
                    val held = checkNotNull(file.channel.tryLock())
                    try { action() } finally { held.release() }
                }
            }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failure }
    }

    // Only the explicit, guarded first-install enrolment may invoke this.
    // Never call from open/restore/refresh, even when both files are absent.
    suspend fun initializeNewInstallation(): Boolean = locked(false) {
        if (keys.current() != null) {
            // A key was committed: history exists and is never reinitialized.
            // Retire a marker left by an interruption after that commit so a
            // later key loss cannot be mistaken for an unpublished preparation.
            retireInitMarker()
            return@locked false
        }
        if (initMarker.exists()) {
            // Never-published preparation: the marker precedes the slot write
            // and the key commit never happened. Only an absent or
            // empty-sentinel-sized first slot may be discarded; anything that
            // could hold receipts (second slot, larger record) fails closed.
            if (slots[1].exists() ||
                (slots[0].exists() && slots[0].length() > emptyRecordBytes)) return@locked false
            if (slots[0].exists()) {
                check(slots[0].delete())
                syncDirectory(directory)
            }
        } else {
            // No marker: any slot file is committed or unknown history whose
            // key is missing. Never reset it.
            if (slots.any { it.exists() }) return@locked false
            createInitMarker()
        }
        if (!commit(0, sentinel)) return@locked false
        retireInitMarker()
        true
    }

    private fun createInitMarker() {
        FileOutputStream(initMarker).use {
            it.write("APF-WITHDRAWALS-INIT-V1\n".encodeToByteArray())
            it.fd.sync()
        }
        syncDirectory(directory)
    }

    private fun retireInitMarker() {
        if (!initMarker.exists()) return
        check(initMarker.delete())
        syncDirectory(directory)
    }

    override suspend fun readAuthenticated(): ByteArray? = locked<ByteArray?>(null) { current()?.bytes }

    override suspend fun compareAndReplaceAuthenticated(expected: ByteArray, replacement: ByteArray): Boolean {
        if (expected.size > limit || replacement.size !in 1..limit) return false
        val before = expected.copyOf()
        val after = replacement.copyOf()
        return locked(false) {
            val current = current() ?: return@locked false
            if (!current.bytes.contentEquals(before)) return@locked false
            // A readable current slot proves the key commit happened, so a
            // leftover preparation marker is stale and must not survive into
            // a later key loss. Retire it before writing any receipt.
            retireInitMarker()
            commit(1 - current.slot, after)
        }
    }

    private fun current(): Current? {
        val key = keys.current() ?: return null
        currentUnder(key, aad)?.let { return Current(it.slot, mapped(it.bytes)) }
        // Provisioning re-pin migration: a record sealed under a legacy
        // binding still authenticates with the same key (the pin only enters
        // the AAD). Re-commit its exact raw bytes under the current binding;
        // the commit replaces the key, so the legacy record becomes
        // unreadable in the same step. Any failure fails closed, exactly
        // like an unreadable current record.
        for (legacyAad in legacyAads) {
            val legacy = currentUnder(key, legacyAad) ?: continue
            if (!commit(1 - legacy.slot, legacy.bytes)) return null
            val migrated = currentUnder(checkNotNull(keys.current()), aad) ?: return null
            return Current(migrated.slot, mapped(migrated.bytes))
        }
        return null
    }

    private fun mapped(raw: ByteArray) = if (raw.contentEquals(sentinel)) byteArrayOf() else raw

    // The single record decryptable under one binding, raw bytes (sentinel
    // byte preserved), or null when zero or several slots open.
    private fun currentUnder(key: SecretKey, bindingAad: String): Current? =
        slots.indices.mapNotNull { slot ->
            open(slot, key, bindingAad)?.let { Current(slot, it) }
        }.singleOrNull()

    private fun open(slot: Int, key: SecretKey, bindingAad: String = aad): ByteArray? {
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
        cipher.updateAAD("$bindingAad:$slot".encodeToByteArray())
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
        val expected = if (bytes.contentEquals(sentinel)) byteArrayOf() else bytes
        return confirmed.slot == slot && confirmed.bytes.contentEquals(expected)
    }

    internal companion object {
        private val processLock = Any()

        internal fun forTest(directory: File, parkId: String, authorityId: String, authorityPin: String,
                             keys: WithdrawalKeys, legacyAuthorityPins: List<String> = emptyList(),
                             sync: (File) -> Unit) =
            AndroidPilotWithdrawalReceiptStore(directory, parkId, authorityId, authorityPin,
                legacyAuthorityPins, keys, sync)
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
        // Decrypt-only imported key: encryption happened outside Keystore
        // with a fresh random IV, so randomized encryption must not be
        // required of a key that can never encrypt (CTS imports of GCM
        // keys with externally supplied IVs disable it the same way).
        val protection = KeyProtection.Builder(KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setRandomizedEncryptionRequired(false)
            .build()
        store().setEntry(alias, KeyStore.SecretKeyEntry(key), protection)
    }
}
