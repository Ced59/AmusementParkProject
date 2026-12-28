package apf.mobile.presentation.features.parkdetail.components

import apf.mobile.domain.VisitLocalDate

/**
 * Pure display formatting for the IMP-037 practical sections, shared by
 * the park page and the item page and unit-tested without Compose.
 */

/** Shortest decimal rendering of a contract amount: 12.55 stays "12.55",
 * a whole 12.0 renders "12". No currency conversion ever happens here. */
internal fun formatAmount(value: Double): String {
    val raw = value.toString()
    return if (raw.contains('.')) raw.trimEnd('0').trimEnd('.') else raw
}

/** 0 = Monday … 6 = Sunday for a `yyyy-MM-dd` civil date. */
internal fun weekdayIndex(localDate: String): Int {
    val days = VisitLocalDate.epochDaysOf(localDate)
    // Epoch day 0 (1970-01-01) was a Thursday, index 3 when Monday is 0.
    return ((days + 3) % 7).toInt().let { if (it < 0) it + 7 else it }
}

/** `yyyy-MM-dd` -> `dd/MM/yyyy`, the unambiguous short date of the mockups. */
internal fun shortDate(localDate: String): String {
    val parts = localDate.split('-')
    return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else localDate
}

/**
 * Item opening/closing display: the structured date wins (rendered as a
 * short date from its ISO date part) and the published free text is the
 * fallback, mirroring the Web `buildTechnicalRows` (Codex review).
 */
internal fun itemDateDisplay(structured: String?, text: String?): String? =
    structured?.takeIf { it.isNotBlank() }?.let { shortDate(it.substringBefore('T')) }
        ?: text?.takeIf { it.isNotBlank() }
