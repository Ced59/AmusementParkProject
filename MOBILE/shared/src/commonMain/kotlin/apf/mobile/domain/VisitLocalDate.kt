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

    /** Local time-of-day `HH:MM` of [instant] shifted by [utcOffsetMinutes]
     * (IMP-030): the journal displays and corrects local wall time, never a
     * raw UTC reading. */
    fun timeOfDay(instant: Instant, utcOffsetMinutes: Int): String {
        require(utcOffsetMinutes in -18 * 60..18 * 60) { "visit_offset" }
        val shifted = instant.epochSeconds + utcOffsetMinutes * 60L
        val secondsOfDay = shifted - floorDiv(shifted, 86_400L) * 86_400L
        val hour = secondsOfDay / 3_600L
        val minute = secondsOfDay % 3_600L / 60L
        return hour.toString().padStart(2, '0') + ":" + minute.toString().padStart(2, '0')
    }

    /** The instant of [localDate] at [hour]:[minute] local wall time, for
     * the UTC offset in force (IMP-030 time correction). */
    fun atTimeOfDay(localDate: String, hour: Int, minute: Int, utcOffsetMinutes: Int): Instant {
        require(hour in 0..23 && minute in 0..59) { "visit_time" }
        require(utcOffsetMinutes in -18 * 60..18 * 60) { "visit_offset" }
        val epochSeconds = epochDaysOf(localDate) * 86_400L +
            hour * 3_600L + minute * 60L - utcOffsetMinutes * 60L
        return Instant.fromEpochMilliseconds(epochSeconds * 1_000L)
    }

    /** Inverse of [fromEpochDays]: days since 1970-01-01 of a
     * `yyyy-MM-dd` civil date (Hinnant's days-from-civil). */
    fun epochDaysOf(localDate: String): Long {
        val parts = localDate.split('-')
        require(parts.size == 3) { "visit_local_date" }
        val year = parts[0].toLongOrNull() ?: throw IllegalArgumentException("visit_local_date")
        val month = parts[1].toLongOrNull() ?: throw IllegalArgumentException("visit_local_date")
        val day = parts[2].toLongOrNull() ?: throw IllegalArgumentException("visit_local_date")
        require(month in 1..12 && day in 1..31) { "visit_local_date" }
        val shiftedYear = if (month <= 2L) year - 1L else year
        val era = floorDiv(shiftedYear, 400L)
        val yearOfEra = shiftedYear - era * 400L
        val monthPrime = if (month > 2L) month - 3L else month + 9L
        val dayOfYear = (153L * monthPrime + 2L) / 5L + day - 1L
        val dayOfEra = yearOfEra * 365L + yearOfEra / 4L - yearOfEra / 100L + dayOfYear
        return era * 146_097L + dayOfEra - 719_468L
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
