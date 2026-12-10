package apf.mobile.infrastructure.contract.pack

import kotlinx.cinterop.*
import platform.Foundation.NSUUID
import platform.darwin.mach_continuous_time
import platform.darwin.mach_timebase_info
import platform.darwin.mach_timebase_info_data_t

/**
 * Darwin continuous time includes device sleep. Until a stable, independently
 * qualified boot identity exists, deliberately limit anchors to this source
 * instance. A recreated graph/process must obtain a fresh authenticated anchor.
 * This is neither UTC nor a source of authenticated time on its own.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosPilotMonotonicSource {
    private val session = "ios-session:" + NSUUID().UUIDString
    private val timebase = memScoped {
        val info = alloc<mach_timebase_info_data_t>()
        if (mach_timebase_info(info.ptr) != 0 || info.numer == 0u || info.denom == 0u) null
        else info.numer to info.denom
    }

    fun sample(): PilotMonotonicSample? {
        val (numer, denom) = timebase ?: return null
        val millis = pilotMachTicksToMillis(mach_continuous_time(), numer, denom) ?: return null
        return PilotMonotonicSample(session, millis)
    }
}

/** Integer conversion; a native failure or arithmetic overflow fails closed. */
internal fun pilotMachTicksToMillis(ticks: ULong, numer: UInt, denom: UInt): Long? {
    if (numer == 0u || denom == 0u) return null
    val n = numer.toULong()
    val d = denom.toULong()
    val q = ticks / d
    if (q > ULong.MAX_VALUE / n) return null
    val whole = q * n
    // Both factors of the remainder product fit in UInt.
    val fraction = (ticks % d) * n / d
    if (whole > ULong.MAX_VALUE - fraction) return null
    return (whole + fraction).div(1_000_000uL).toLong()
}
