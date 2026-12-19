package apf.mobile.infrastructure.visit

import apf.mobile.application.VisitClock
import kotlin.time.Clock
import kotlin.time.Instant

/** Platform local time zone identifier (for example `Europe/Paris`). */
internal expect fun platformTimeZoneId(): String

/** UTC offset, in minutes, in force in the local zone at [instant]. */
internal expect fun platformUtcOffsetMinutesAt(instant: Instant): Int

/** A fresh random UUID for a new session ID (platform secure generator). */
internal expect fun newVisitSessionId(): String

/** System clock for visit sessions; the only production [VisitClock]. */
internal object SystemVisitClock : VisitClock {
    override fun now(): Instant = Clock.System.now()
    override fun timeZoneId(): String = platformTimeZoneId()
    override fun utcOffsetMinutesAt(instant: Instant): Int = platformUtcOffsetMinutesAt(instant)
}
