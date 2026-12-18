package apf.mobile.infrastructure.contract.pack

import kotlinx.cinterop.*
import platform.Foundation.NSUUID
import platform.posix.CLOCK_MONOTONIC_RAW
import platform.posix.clock_gettime
import platform.posix.timespec

/** Darwin CLOCK_MONOTONIC_RAW includes sleep and is independent of wall time.
 * An anchor is deliberately limited to this instance; no persistence or UTC
 * authentication is implied by the platform counter.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosPilotMonotonicSource {
    private val session = "ios-session:" + NSUUID().UUIDString

    fun sample(): PilotMonotonicSample? = memScoped {
        val reading = alloc<timespec>()
        if (clock_gettime(CLOCK_MONOTONIC_RAW.toUInt(), reading.ptr) != 0) return@memScoped null
        val millis = pilotTimespecToMillis(reading.tv_sec.toLong(), reading.tv_nsec.toLong())
            ?: return@memScoped null
        PilotMonotonicSample(session, millis)
    }
}

/** Integer conversion of the POSIX reading, rejecting invalid fields and overflow. */
internal fun pilotTimespecToMillis(seconds: Long, nanos: Long): Long? {
    if (seconds < 0 || nanos !in 0L..999_999_999L) return null
    val fraction = nanos / 1_000_000L
    if (seconds > (Long.MAX_VALUE - fraction) / 1000L) return null
    return seconds * 1000L + fraction
}
