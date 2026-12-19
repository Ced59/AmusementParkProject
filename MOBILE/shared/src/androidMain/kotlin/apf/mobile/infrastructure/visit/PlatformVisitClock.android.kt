package apf.mobile.infrastructure.visit

import java.time.ZoneId
import java.util.UUID
import kotlin.time.Instant

internal actual fun platformTimeZoneId(): String = ZoneId.systemDefault().id

internal actual fun platformUtcOffsetMinutesAt(instant: Instant): Int =
    ZoneId.systemDefault().rules
        .getOffset(java.time.Instant.ofEpochSecond(instant.epochSeconds, instant.nanosecondsOfSecond.toLong()))
        .totalSeconds / 60

internal actual fun newVisitSessionId(): String = UUID.randomUUID().toString()
