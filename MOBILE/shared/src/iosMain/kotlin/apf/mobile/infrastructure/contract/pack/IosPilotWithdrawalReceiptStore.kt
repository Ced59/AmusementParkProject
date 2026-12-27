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
    private val parkId: String,
    private val authorityId: String,
    authorityPin: String,
    legacyAuthorityPins: List<String>,
    private val item: IosWithdrawalKeychain,
) : PilotWithdrawalReceiptStore {
    private val lock = base.child("apf-withdrawals-v1.lock")
    private fun bindingFor(pin: String) =
        "APF-IOS-WITHDRAWALS-LOCAL-V1:$parkId:fr:essential:$authorityId:$pin\n".encodeToByteArray()
    private val binding = bindingFor(authorityPin)
    // Bindings of previously distributed provisioning material. The Keychain
    // record itself is the device-bound secret; the binding is its scope
    // prefix. A record written under a legacy binding is re-bound to the
    // current one on first read or CAS write, so a provisioning re-pin
    // preserves the withdrawal history across in-place upgrades.
    private val legacyBindings = legacyAuthorityPins.map(::bindingFor)
    private val limit = PilotWithdrawalReceipt.maximumReceiptBytes

    init {
        require(pilotWithdrawalId.matches(parkId) && pilotWithdrawalId.matches(authorityId))
        require(Regex("[a-f0-9]{64}").matches(authorityPin))
        require(legacyAuthorityPins.all { Regex("[a-f0-9]{64}").matches(it) && it != authorityPin })
    }

    constructor(parkId: String, authorityId: String, authorityPin: String,
                legacyAuthorityPins: List<String> = emptyList()) :
        this(IosPilotPrivateFile.devBase(), parkId, authorityId, authorityPin,
            legacyAuthorityPins, DeviceIosWithdrawalKeychain()) {
        require(NSBundle.mainBundle.bundleIdentifier == "fun.amusementparks.dev")
    }

    private suspend fun <T> locked(failure: T, action: () -> T): T = withContext(Dispatchers.IO) {
        try {
            val lease = lock.acquire()
            try { action() } finally { lease.release() }
        } catch (cancelled: CancellationException) { throw cancelled }
        catch (_: Exception) { failure }
    }

    private fun decode(record: ByteArray, bindingValue: ByteArray): ByteArray? {
        if (record.size !in bindingValue.size..(bindingValue.size + limit) ||
            !record.copyOfRange(0, bindingValue.size).contentEquals(bindingValue)) return null
        return record.copyOfRange(bindingValue.size, record.size)
    }

    // The authenticated payload under the current binding, or under a legacy
    // binding after re-binding the record to the current one. The payload is
    // served only when the re-bind verifies; otherwise the read fails closed
    // and a later read retries the migration.
    private fun readCurrentOrMigrated(): ByteArray? {
        val record = item.read() ?: return null
        decode(record, binding)?.let { return it }
        for (legacyBinding in legacyBindings) {
            val payload = decode(record, legacyBinding) ?: continue
            val rebound = binding + payload
            item.update(rebound)
            return if (item.read()?.contentEquals(rebound) == true) payload else null
        }
        return null
    }

    // Only the explicit, guarded first-install enrolment may invoke this.
    // Never call from open/restore/refresh; never reset a missing history.
    suspend fun initializeNewInstallation(): Boolean = locked(false) {
        if (item.read() != null) return@locked false
        if (!item.add(binding.copyOf())) return@locked false
        item.read()?.contentEquals(binding) == true
    }

    override suspend fun readAuthenticated(): ByteArray? = locked<ByteArray?>(null) {
        readCurrentOrMigrated()
    }

    override suspend fun compareAndReplaceAuthenticated(expected: ByteArray, replacement: ByteArray): Boolean {
        if (expected.size > limit || replacement.size !in 1..limit) return false
        val before = expected.copyOf()
        val next = binding + replacement.copyOf()
        return locked(false) {
            val record = item.read() ?: return@locked false
            // A legacy-bound record compares on its payload and is rewritten
            // under the current binding by this very update (migration).
            val decoded = decode(record, binding)
                ?: legacyBindings.firstNotNullOfOrNull { decode(record, it) }
                ?: return@locked false
            if (!decoded.contentEquals(before)) return@locked false
            // SecItemUpdate is a single record replacement. No delete/add or
            // plaintext fallback when the result is ambiguous.
            if (!item.update(next)) return@locked false
            item.read()?.contentEquals(next) == true
        }
    }

    companion object {
        internal fun forTest(base: PilotPrivateFile, parkId: String, authorityId: String,
                             authorityPin: String, item: IosWithdrawalKeychain,
                             legacyAuthorityPins: List<String> = emptyList()) =
            IosPilotWithdrawalReceiptStore(base, parkId, authorityId, authorityPin,
                legacyAuthorityPins, item)
    }
}

/** Null is exclusively item-not-found. Other failures must throw. */
internal interface IosWithdrawalKeychain {
    fun read(): ByteArray?
    fun add(record: ByteArray): Boolean
    fun update(record: ByteArray): Boolean
}
