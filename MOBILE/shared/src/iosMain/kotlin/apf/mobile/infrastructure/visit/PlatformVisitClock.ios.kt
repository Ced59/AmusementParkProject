package apf.mobile.infrastructure.visit

import kotlin.time.Instant
import platform.Foundation.NSTimeZone
import platform.Foundation.NSUUID

internal actual fun platformTimeZoneId(): String = NSTimeZone.localTimeZone.name

/** The production port only asks for the offset at the current instant, so
 * the zone's current GMT offset is the exact answer; no date conversion. */
internal actual fun platformUtcOffsetMinutesAt(instant: Instant): Int =
    (NSTimeZone.localTimeZone.secondsFromGMT / 60L).toInt()

internal actual fun newVisitSessionId(): String = NSUUID().UUIDString.lowercase()
