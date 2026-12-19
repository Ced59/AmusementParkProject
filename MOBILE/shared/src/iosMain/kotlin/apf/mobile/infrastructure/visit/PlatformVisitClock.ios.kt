package apf.mobile.infrastructure.visit

import kotlin.time.Instant
import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.NSUUID

internal actual fun platformTimeZoneId(): String = NSTimeZone.localTimeZone().name

/** Offset in force at the exact [instant] asked for, via the date-specific
 * Foundation API: the dateless `secondsFromGMT` shorthand answers for the
 * current date only, which is wrong across a DST change for any other
 * instant and is not the contract of the common expect. */
internal actual fun platformUtcOffsetMinutesAt(instant: Instant): Int =
    (NSTimeZone.localTimeZone().secondsFromGMTForDate(
        NSDate.dateWithTimeIntervalSince1970(instant.epochSeconds.toDouble())) / 60L).toInt()

internal actual fun newVisitSessionId(): String = NSUUID().UUIDString.lowercase()
