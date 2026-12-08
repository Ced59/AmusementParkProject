package apf.mobile.infrastructure.contract.pack

import java.security.MessageDigest

internal actual fun packSha256(feed: ((ByteArray, Int) -> Unit) -> Unit): ByteArray {
    val digest = MessageDigest.getInstance("SHA-256")
    feed { bytes, count -> digest.update(bytes, 0, count) }
    return digest.digest()
}
