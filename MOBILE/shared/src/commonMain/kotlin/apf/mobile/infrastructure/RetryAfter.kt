package apf.mobile.infrastructure

import kotlin.time.Clock
import kotlin.time.Instant

private val httpDate = Regex("(?:Mon|Tue|Wed|Thu|Fri|Sat|Sun), ([0-9]{2}) ([A-Z][a-z]{2}) ([0-9]{4}) ([0-9]{2}:[0-9]{2}:[0-9]{2}) GMT")
private val months = listOf("Jan","Feb","Mar","Apr","May","Jun","Jul","Aug","Sep","Oct","Nov","Dec")

/** Bounded delta-seconds or IMF-fixdate. Invalid/unreasonably distant hints are ignored. */
internal fun retryAfterSeconds(raw: String?, now: Instant = Clock.System.now()): Long? {
    val value = raw?.trim()?.takeIf { it.length in 1..64 } ?: return null
    if (value.all { it in '0'..'9' }) return value.toLongOrNull()?.takeIf { it in 0..86400 }
    val match = httpDate.matchEntire(value) ?: return null
    val (day, month, year, time) = match.destructured
    val number = (months.indexOf(month) + 1).takeIf { it > 0 } ?: return null
    val target = runCatching { Instant.parse("$year-${number.toString().padStart(2, '0')}-$day" + "T" + time + "Z") }.getOrNull() ?: return null
    val delta = target - now
    if (delta.isNegative()) return 0
    val millis = delta.inWholeMilliseconds
    if (millis > 86_400_000L) return null
    return (millis + 999) / 1000
}
