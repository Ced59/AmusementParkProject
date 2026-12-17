package apf.mobile.infrastructure.contract.pack

import apf.mobile.infrastructure.pack.local.IosPilotPrivateFile
import apf.mobile.infrastructure.pack.local.PilotPrivateFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.withContext
import platform.Foundation.NSBundle

/**
 * Single Dev scope, one Keychain record, no app-managed historical copies.
 * The record binds the exact authority pin and scope. No automatic enrolment.
 * Keychain accessibility is ThisDeviceOnly/WhenUnlocked, not a guarantee of
 * hardware rollback resistance. A locked device or missing item fails closed.
 */
internal class IosPilotWithdrawalReceiptStore private constructor(
    base: PilotPrivateFile,
    parkId: String,
    authorityId: String,
    authorityPin: String,
    private val item: IosWithdrawalKeychain,
) : PilotWithdrawalReceiptStore {
    private val lock = base.child("apf-withdrawals-v1.lock")
    private val binding =
        "APF-IOS-WITHDRAWALS-LOCAL-V1:$parkId:fr:essential:$authorityId:$authorityPin\n".encodeToByteArray()
    private val limit = PilotWithdrawalReceipt.maximumReceiptBytes

    init {
        require(pilotWithdrawalId.matches(parkId) && pilotWithdrawalId.matches(authorityId))
        require(Regex("[a-f0-9]{64}").matches(authorityPin))
    }

    constructor(parkId: String, authorityId: String, authorityPin: String) :
        this(IosPilotPrivateFile.devBase(), parkId, authorityId, authorityPin, DeviceIosWithdrawalKeychain()) {
        require(NSBundle.mainBundle.bundleIdentifier == "fun.amusementparks.dev")
    }

    private suspend fun <T> locked(failure: T, action: () -> T): T = withContext(Dispatchers.IO) {
        try {
            val lease = lock.acquire()
            try { action() } finally { lease.release() }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failure }
    }

    private fun decode(record: ByteArray): ByteArray? {
        if (record.size !in binding.size..(binding.size + limit) ||
            !record.copyOfRange(0, binding.size).contentEquals(binding)) return null
        return record.copyOfRange(binding.size, record.size)
    }

    // Only the explicit, guarded first-install enrolment may invoke this.
    // Never call from open/restore/refresh; never reset a missing history.
    suspend fun initializeNewInstallation(): Boolean = locked(false) {
        if (item.read() != null) return@locked false
        if (!item.add(binding.copyOf())) return@locked false
        item.read()?.contentEquals(binding) == true
    }

    override suspend fun readAuthenticated(): ByteArray? = locked<ByteArray?>(null) {
        item.read()?.let(::decode)
    }

    override suspend fun compareAndReplaceAuthenticated(expected: ByteArray, replacement: ByteArray): Boolean {
        if (expected.size > limit || replacement.size !in 1..limit) return false
        val before = expected.copyOf()
        val next = binding + replacement.copyOf()
        return locked(false) {
            val record = item.read() ?: return@locked false
            val decoded = decode(record) ?: return@locked false
            if (!decoded.contentEquals(before)) return@locked false
            // SecItemUpdate is a single record replacement. No delete/add or
            // plaintext fallback when the result is ambiguous.
            if (!item.update(next)) return@locked false
            item.read()?.contentEquals(next) == true
        }
    }

    companion object {
        internal fun forTest(base: PilotPrivateFile, parkId: String, authorityId: String,
                             authorityPin: String, item: IosWithdrawalKeychain) =
            IosPilotWithdrawalReceiptStore(base, parkId, authorityId, authorityPin, item)
    }
}

/** Null is exclusively item-not-found. Other failures must throw. */
internal interface IosWithdrawalKeychain {
    fun read(): ByteArray?
    fun add(record: ByteArray): Boolean
    fun update(record: ByteArray): Boolean
}
