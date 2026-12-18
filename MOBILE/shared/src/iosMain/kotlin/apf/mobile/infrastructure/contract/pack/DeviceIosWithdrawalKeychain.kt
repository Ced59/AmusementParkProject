package apf.mobile.infrastructure.contract.pack

import kotlinx.cinterop.*
import platform.CoreFoundation.*
import platform.Security.*

/** A single non-synchronizing generic password in the app's own Keychain.
 * Fixed account/service across configuration changes to prevent silent
 * re-enrolment when the approved scope or pin changes.
 */
@OptIn(ExperimentalForeignApi::class)
internal class DeviceIosWithdrawalKeychain : IosWithdrawalKeychain {
    private val maximum = PilotWithdrawalReceipt.maximumReceiptBytes + 512

    private fun <T> dictionary(action: (CFMutableDictionaryRef) -> T): T {
        val value = checkNotNull(CFDictionaryCreateMutable(null, 0,
            kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr))
        return try { action(value) } finally { CFRelease(value) }
    }

    private fun putString(dictionary: CFMutableDictionaryRef, key: CFStringRef?, text: String) {
        val bytes = text.encodeToByteArray()
        val value = checkNotNull(bytes.usePinned {
            CFStringCreateWithBytes(null, it.addressOf(0).reinterpret(), bytes.size.toLong(),
                kCFStringEncodingUTF8, false)
        })
        try { CFDictionarySetValue(dictionary, key, value) } finally { CFRelease(value) }
    }

    private fun <T> query(action: (CFMutableDictionaryRef) -> T): T = dictionary { value ->
        CFDictionarySetValue(value, kSecClass, kSecClassGenericPassword)
        putString(value, kSecAttrService, "fun.amusementparks.dev.pilot.withdrawals.v1")
        putString(value, kSecAttrAccount, "current")
        CFDictionarySetValue(value, kSecAttrSynchronizable, kCFBooleanFalse)
        action(value)
    }

    private fun putData(dictionary: CFMutableDictionaryRef, record: ByteArray) {
        require(record.size in 1..maximum)
        val data = checkNotNull(record.usePinned {
            CFDataCreate(null, it.addressOf(0).reinterpret(), record.size.toLong())
        })
        try { CFDictionarySetValue(dictionary, kSecValueData, data) } finally { CFRelease(data) }
    }

    override fun read(): ByteArray? = query { value ->
        CFDictionarySetValue(value, kSecMatchLimit, kSecMatchLimitOne)
        CFDictionarySetValue(value, kSecReturnData, kCFBooleanTrue)
        memScoped {
            val output = alloc<CFTypeRefVar>()
            output.value = null
            val status = SecItemCopyMatching(value, output.ptr)
            val item = output.value
            if (status == errSecItemNotFound && item == null) return@memScoped null
            try {
                check(status == errSecSuccess && item != null) { "pilot_keychain_read" }
                check(CFGetTypeID(item) == CFDataGetTypeID())
                val data: CFDataRef = item.reinterpret()
                val length = CFDataGetLength(data)
                check(length in 1L..maximum.toLong())
                checkNotNull(CFDataGetBytePtr(data)).reinterpret<ByteVar>().readBytes(length.toInt())
            } finally { if (item != null) CFRelease(item) }
        }
    }

    override fun add(record: ByteArray): Boolean = query { value ->
        CFDictionarySetValue(value, kSecAttrAccessible, kSecAttrAccessibleWhenUnlockedThisDeviceOnly)
        putData(value, record)
        SecItemAdd(value, null) == errSecSuccess
    }

    override fun update(record: ByteArray): Boolean = query { value ->
        dictionary { changes ->
            putData(changes, record)
            // Preserve accessibility and identity, never replace via delete/add.
            SecItemUpdate(value, changes) == errSecSuccess
        }
    }
}
