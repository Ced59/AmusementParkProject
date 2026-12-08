package apf.mobile.infrastructure.contract.pack

import kotlinx.cinterop.*
import platform.CoreFoundation.*
import platform.Security.*

/** Native Apple Security verifier for the same strict P-256 SPKI/P1363 wire profile.
 * The key registry is supplied by the caller; no production key or keychain writes.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosPackSignatureVerifier(keys: Map<String, ByteArray>) : PackSignatureVerifier {
    private val trusted = keys.mapValues { (_, key) -> key.copyOf() }

    override fun verify(keyId: String, payload: ByteArray, signature: ByteArray): Boolean {
        val spki = trusted[keyId] ?: return false
        if (!PackP256Encoding.isP256Spki(spki) || signature.size != 64 ||
            payload.isEmpty() || payload.size > PackContractReader.maxPayloadBytes) return false
        // Security imports the uncompressed X9.63 public point, not the SPKI wrapper.
        val point = spki.copyOfRange(spki.size - 65, spki.size)
        val attributes = CFDictionaryCreateMutable(null, 2,
            kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr) ?: return false
        try {
            CFDictionarySetValue(attributes, kSecAttrKeyType, kSecAttrKeyTypeECSECPrimeRandom)
            CFDictionarySetValue(attributes, kSecAttrKeyClass, kSecAttrKeyClassPublic)
            val keyData = point.cfData() ?: return false
            val key = try { SecKeyCreateWithData(keyData, attributes, null) }
                      finally { CFRelease(keyData) } ?: return false
            try {
                val message = payload.cfData() ?: return false
                try {
                    val der = PackP256Encoding.signatureDer(signature).cfData() ?: return false
                    try {
                        // Security uses the X9.62 DER signature and hashes the message with SHA-256.
                        val result: Any = SecKeyVerifySignature(
                            key, kSecKeyAlgorithmECDSASignatureMessageX962SHA256, message, der, null)
                        return when (result) {
                            is Boolean -> result
                            is UByte -> result != 0.toUByte()
                            is Byte -> result != 0.toByte()
                            else -> false
                        }
                    } finally { CFRelease(der) }
                } finally { CFRelease(message) }
            } finally { CFRelease(key) }
        } finally { CFRelease(attributes) }
    }

    private fun ByteArray.cfData(): CFDataRef? = usePinned {
        CFDataCreate(null, it.addressOf(0).reinterpret(), size.toLong())
    }
}
