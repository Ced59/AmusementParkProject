package apf.mobile.infrastructure.visit

import kotlin.time.Instant
import platform.Foundation.NSDate
import platform.Foundation.NSTimeZone
import platform.Foundation.NSUUID

internal actual fun platformTimeZoneId(): String = NSTimeZone.defaultTimeZone.name

/** Offset in force at the exact [instant] asked for, via the date-specific
 * Foundation API: the dateless `secondsFromGMT` shorthand answers for the
 * current date only, which is wrong across a DST change for any other
 * instant and is not the contract of the common expect.
 *
 * Kotlin/Native exposure notes: `NSTimeZone` has no `localTimeZone` member
 * (neither method nor property) in this Foundation binding, so the device
 * zone comes from `defaultTimeZone`; `NSDate` exposes no
 * `timeIntervalSince1970` constructor either, so the instant is built from
 * the 2001-01-01 reference date (epoch offset 978307200 s). */
internal actual fun platformUtcOffsetMinutesAt(instant: Instant): Int =
    (NSTimeZone.defaultTimeZone.secondsFromGMTForDate(
        NSDate(timeIntervalSinceReferenceDate = instant.epochSeconds.toDouble() - 978_307_200.0)) / 60L).toInt()

internal actual fun newVisitSessionId(): String = NSUUID().UUIDString.lowercase()
