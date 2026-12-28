package apf.mobile.presentation.features.parkdetail.components

import apf.mobile.domain.VisitLocalDate
import kotlin.math.abs

/**
 * Pure display formatting for the IMP-037 practical sections, shared by
 * the park page and the item page and unit-tested without Compose.
 *
 * Numbers are rendered in the conventions of the active language (the
 * device tag the app already uses to select localized contract texts):
 * decimal separator, thousands grouping and currency placement follow
 * the language, never a hardcoded English shape (recipe fix, IMP-037).
 */

/** Primary language subtag of a BCP-47 tag (`fr-CA` -> `fr`); `en` when unknown. */
private fun primaryLanguage(languageTag: String?): String =
    languageTag?.substringBefore('-')?.lowercase()?.takeIf { it.isNotBlank() } ?: "en"

/** (decimal separator, thousands separator) of a language. */
private fun numberSeparators(languageTag: String?): Pair<String, String> = when (primaryLanguage(languageTag)) {
    "de", "es", "it", "pt" -> "," to "."
    "fr", "pl" -> "," to "\u00A0"
    "nl" -> "," to " "
    else -> "." to ","
}

private fun groupThousands(integerPart: String, separator: String): String {
    val digits = integerPart.removePrefix("-")
    if (digits.length <= 3) return integerPart
    val grouped = digits.reversed().chunked(3).joinToString(separator) { it }.reversed()
    return if (integerPart.startsWith("-")) "-$grouped" else grouped
}

/** Renders a plain decimal string (optional sign, optional fraction) with
 * the separators of the language. */
private fun localizeDecimal(canonical: String, languageTag: String?): String {
    val (decimal, group) = numberSeparators(languageTag)
    val parts = canonical.split('.')
    val fraction = parts.getOrNull(1)?.takeIf { it.isNotEmpty() }
    return groupThousands(parts[0], group) + (fraction?.let { decimal + it } ?: "")
}

/**
 * Shortest decimal rendering of a contract amount in the conventions of
 * the language: 12.55 stays "12,55" in French, a whole 12.0 renders "12".
 * No currency conversion ever happens here.
 */
internal fun formatAmount(value: Double, languageTag: String? = null): String {
    val raw = value.toString()
    // Exponent or non-finite renderings keep the raw contract shape.
    if (raw.contains('E') || raw.contains('N') || raw.contains("Infinity")) return raw
    val trimmed = if (raw.contains('.')) raw.trimEnd('0').trimEnd('.') else raw
    if (trimmed.isEmpty() || trimmed == "-") return "0"
    return localizeDecimal(trimmed, languageTag)
}

/**
 * Money rendering of a published price amount: a fractional amount
 * always shows its two fraction digits ("20,50" in French, "20.50" in
 * English), a whole amount shows none ("19"). Rounds half-up to cents;
 * the published amount itself is never converted.
 */
internal fun formatPriceAmount(value: Double, languageTag: String? = null): String {
    val cents = (abs(value) * 100 + 0.5).toLong()
    val units = cents / 100
    val fraction = cents % 100
    val canonical = if (fraction == 0L) units.toString()
        else units.toString() + "." + fraction.toString().padStart(2, '0')
    val localized = localizeDecimal(canonical, languageTag)
    return if (value < 0 && cents != 0L) "-$localized" else localized
}

/** Display symbol of a contract currency code; null when the code has no
 * established symbol and must be shown as-is. */
internal fun currencySymbol(currencyCode: String?): String? = when (currencyCode?.uppercase()) {
    "EUR" -> "€"
    "USD", "CAD", "AUD" -> "$"
    "GBP" -> "£"
    "JPY" -> "¥"
    "CHF" -> "CHF"
    "PLN" -> "zł"
    "SEK", "NOK", "DKK" -> "kr"
    "CZK" -> "Kč"
    "HUF" -> "Ft"
    else -> null
}

/**
 * A money amount with its currency: single-glyph symbols lead in
 * English ("€20.50") and follow elsewhere ("20,50 €"); an unknown code
 * follows the amount unchanged. No conversion ever happens here.
 */
internal fun formatMoney(amount: Double, currencyCode: String?, languageTag: String? = null): String {
    val rendered = formatPriceAmount(amount, languageTag)
    val code = currencyCode?.takeIf { it.isNotBlank() } ?: return rendered
    val symbol = currencySymbol(code) ?: return "$rendered $code"
    return if (primaryLanguage(languageTag) == "en" && symbol.length == 1) symbol + rendered
        else "$rendered $symbol"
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
