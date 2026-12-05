@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package apf.spike

import kotlinx.cinterop.*
import platform.CoreCrypto.CC_SHA256
import platform.CoreCrypto.CC_SHA256_DIGEST_LENGTH
import platform.Foundation.*

internal object IosPackDigest : PackDigest {
    override fun sha256(bytes: ByteArray): String {
        require(bytes.isNotEmpty())
        val hash = ByteArray(CC_SHA256_DIGEST_LENGTH.toInt())
        bytes.usePinned { input ->
            hash.usePinned { output ->
                CC_SHA256(input.addressOf(0), bytes.size.convert(), output.addressOf(0).reinterpret())
            }
        }
        return hash.joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }
    }
}

/** Disposable app-private cache; the OS may purge it. Not the future journal database. */
internal class IosOfflinePackStore : DemoPackStore {
    private val directory = NSHomeDirectory() + "/Library/Caches/imp006"
    private val path = "$directory/active.json"

    override fun replace(bytes: ByteArray) {
        require(bytes.isNotEmpty())
        check(NSFileManager.defaultManager.createDirectoryAtPath(
            directory, withIntermediateDirectories = true, attributes = null, error = null
        ))
        val data = bytes.usePinned { NSData.create(bytes = it.addressOf(0), length = bytes.size.convert()) }
        check(data.writeToFile(path, atomically = true))
    }

    override fun read(): ByteArray? {
        val data = NSData.dataWithContentsOfFile(path) ?: return null
        if (data.length == 0UL || data.length > 65536UL) return null
        return ByteArray(data.length.toInt()).apply {
            usePinned { data.getBytes(it.addressOf(0), length = data.length) }
        }
    }
}
