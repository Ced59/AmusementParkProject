package apf.mobile.domain

import kotlin.time.Instant

/** Pure civil-date conversion for an instant shifted by a UTC offset.
 * No platform time-zone database is involved: the caller supplies the
 * offset in force at that instant, so day changes and zone changes are
 * fully testable in common code (IMP-027). */
object VisitLocalDate {
    fun of(instant: Instant, utcOffsetMinutes: Int): String {
        require(utcOffsetMinutes in -18 * 60..18 * 60) { "visit_offset" }
        val shifted = instant.epochSeconds + utcOffsetMinutes * 60L
        return fromEpochDays(floorDiv(shifted, 86_400L))
    }

    /** Howard Hinnant's civil-from-days algorithm, proleptic Gregorian. */
    fun fromEpochDays(epochDays: Long): String {
        val z = epochDays + 719_468L
        val era = floorDiv(z, 146_097L)
        val doe = z - era * 146_097L
        val yoe = (doe - doe / 1_460L + doe / 36_524L - doe / 146_096L) / 365L
        val y = yoe + era * 400L
        val doy = doe - (365L * yoe + yoe / 4L - yoe / 100L)
        val mp = (5L * doy + 2L) / 153L
        val day = doy - (153L * mp + 2L) / 5L + 1L
        val month = if (mp < 10L) mp + 3L else mp - 9L
        val year = if (month <= 2L) y + 1L else y
        return year.toString().padStart(4, '0') + "-" +
            month.toString().padStart(2, '0') + "-" +
            day.toString().padStart(2, '0')
    }

    private fun floorDiv(a: Long, b: Long): Long =
        if (a >= 0L) a / b else -((-a + b - 1L) / b)
}
