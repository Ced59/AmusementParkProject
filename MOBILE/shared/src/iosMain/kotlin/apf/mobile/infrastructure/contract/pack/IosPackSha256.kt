package apf.mobile.infrastructure.contract.pack

import kotlinx.cinterop.*
import platform.CoreCrypto.*

@OptIn(ExperimentalForeignApi::class)
internal actual fun packSha256(feed: ((ByteArray, Int) -> Unit) -> Unit): ByteArray = memScoped {
    val context = alloc<CC_SHA256_CTX>()
    check(CC_SHA256_Init(context.ptr) == 1) { "sha256_init" }
    feed { bytes, count ->
        bytes.usePinned { pinned ->
            check(CC_SHA256_Update(context.ptr, pinned.addressOf(0), count.toUInt()) == 1) { "sha256_update" }
        }
    }
    ByteArray(32).also { result ->
        result.usePinned { pinned ->
            check(CC_SHA256_Final(pinned.addressOf(0).reinterpret(), context.ptr) == 1) { "sha256_final" }
        }
    }
}
