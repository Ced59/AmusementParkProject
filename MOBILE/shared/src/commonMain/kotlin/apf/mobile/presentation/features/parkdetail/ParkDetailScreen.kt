package apf.mobile.presentation.features.parkdetail

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.application.OfflineDownloads
import apf.mobile.domain.OpeningDay
import apf.mobile.domain.OpeningDayState
import apf.mobile.domain.PriceOffer
import apf.mobile.domain.PriceOfferKind
import apf.mobile.domain.PriceValue
import apf.mobile.infrastructure.platformLanguageTag
import apf.mobile.presentation.features.downloads.PilotDownloadPanel
import apf.mobile.presentation.features.downloads.PilotDownloadStateHolder
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.features.parkdetail.components.ParkHero
import apf.mobile.presentation.features.parkdetail.components.formatMoney
import apf.mobile.presentation.features.parkdetail.components.shortDate
import apf.mobile.presentation.features.parkdetail.components.weekdayIndex
import apf.mobile.presentation.features.catalog.components.*
import apf.mobile.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun ParkDetailScreen(
    environment: Environment, version: String, uiState: ParkDetailUiState,
    listState: LazyListState, onBack: () -> Unit, onRetry: () -> Unit,
    pilot: OfflineDownloads? = null,
    onOpenItem: (String) -> Unit = {},
    onShowMoreItems: () -> Unit = {},
) {
    val detail = uiState.detail
    val busy = uiState.busy
    // The device language drives the price rendering, exactly as it
    // already drives the selection of localized contract texts.
    val languageTag = remember { platformLanguageTag() }
    // Route owns the transfer even when its LazyColumn item is not composed.
    val eligible = pilot?.takeIf { environment == Environment.DEV && it.parkId == uiState.parkId }
    val scope = rememberCoroutineScope()
    val downloadHolder = remember(eligible, uiState.parkId, scope) {
        eligible?.let { PilotDownloadStateHolder(it, scope) }
    }
    DisposableEffect(downloadHolder) { onDispose { downloadHolder?.close() } }
    CatalogFrame(environment, version, listState) {
        item { ApfAction(stringResource(Res.string.back), true, onBack, primary = false, modifier = Modifier.testTag("catalog:back")) }
        if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
        when (val item = detail) {
            is CatalogResult.Data -> {
                val park = item.value
                item { CatalogFreshness(item.fallback, busy, onRetry) }
                item {
                    ParkHero(park.park.name, park.park.location,
                        photoUrl = park.mainImage?.url, photoAltText = park.mainImage?.altText)
                }
                item {
                    ApfPanel {
                        ApfHeading(stringResource(Res.string.discover))
                        // Lot 2 dressing: the mockups' label/figure rows.
                        // A count row exists only when its count exists
                        // (non-null), exactly as the plain lines before.
                        var separated = false
                        park.attractions?.let {
                            ApfStatRow(stringResource(Res.string.stat_attractions), it.toString(), separated = separated)
                            separated = true
                        }
                        park.shows?.let {
                            ApfStatRow(stringResource(Res.string.stat_shows), it.toString(), separated = separated)
                            separated = true
                        }
                        park.restaurants?.let {
                            ApfStatRow(stringResource(Res.string.stat_restaurants), it.toString(), separated = separated)
                            separated = true
                        }
                        park.shops?.let {
                            ApfStatRow(stringResource(Res.string.stat_shops), it.toString(), separated = separated)
                            separated = true
                        }
                        if (listOf(park.attractions, park.shows, park.restaurants, park.shops).all { it == null })
                            ApfStatus(stringResource(Res.string.no_stats))
                    }
                }
                if (downloadHolder != null && eligible?.parkId == park.park.id)
                    item { PilotDownloadPanel(downloadHolder) }
                hoursSection(uiState, onRetry)
                if (park.hasCurrentPricing) pricingSection(uiState, languageTag, onRetry)
                itemsSection(uiState, onOpenItem, onShowMoreItems, onRetry)
                item { Text(stringResource(Res.string.source), style = MaterialTheme.typography.labelMedium, color = apfColors.muted) }
            }
            null -> Unit
            else -> item { ApfStatus(catalogMessage(item), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
        }
    }
}

/** IMP-037 opening hours: the published calendar window, day by day. An
 * undefined day is shown as unpublished, never as closed (MOB-EXP-07). */
private fun androidx.compose.foundation.lazy.LazyListScope.hoursSection(uiState: ParkDetailUiState, onRetry: () -> Unit) {
    when (val hours = uiState.hours) {
        is CatalogResult.Data -> {
            val calendar = hours.value
            item { ApfHeading(stringResource(Res.string.park_hours_title)) }
            item { CatalogFallbackNotice(hours.fallback, uiState.busy, onRetry) }
            if (calendar.days.isEmpty() && calendar.weeklyRules.isEmpty()) {
                // An empty near window is not "nothing published": the
                // repository's widened consultation separates a known
                // next opening, a finished season with hours on record,
                // and a park that truly never published any (recipe fix).
                when {
                    calendar.nextOpening != null -> item { NextOpeningPanel(calendar.nextOpening) }
                    calendar.hasPublishedHours -> item { ApfStatus(stringResource(Res.string.park_hours_season_ended)) }
                    else -> item { ApfStatus(stringResource(Res.string.park_hours_none)) }
                }
            } else {
                items(calendar.days, key = { "day:" + it.localDate }) { day -> OpeningDayRow(day) }
                calendar.weeklyRules.forEach { rule ->
                    item(key = "rule:" + rule.daysOfWeek.joinToString(",")) {
                        ApfPanel {
                            val days = rule.daysOfWeek.map { weekdayName(it) }.joinToString(", ")
                            Text(days, style = MaterialTheme.typography.titleSmall)
                            Text(openingSummary(rule.closed, rule.ranges.map { range ->
                                range.opensAt + "–" + range.closesAt
                            }, rule.label, rule.reason), color = apfColors.muted)
                        }
                    }
                }
            }
        }
        null -> Unit
        else -> item {
            ApfHeading(stringResource(Res.string.park_hours_title))
            ApfStatus(catalogMessage(hours), error = true)
        }
    }
}

@Composable
private fun OpeningDayRow(day: OpeningDay) {
    ApfPanel {
        Text(stringResource(weekdayResource(day.localDate)) + " " + shortDate(day.localDate),
            style = MaterialTheme.typography.titleSmall)
        Text(openingSummary(day.state == OpeningDayState.CLOSED, dayRangeTexts(day),
            day.label, day.reason, unknown = day.state == OpeningDayState.UNKNOWN), color = apfColors.muted)
    }
}

/** The next published opening of a park whose near window is empty
 * (between seasons): the date as a sentence, then its ranges. */
@Composable
private fun NextOpeningPanel(day: OpeningDay) {
    ApfPanel {
        Text(stringResource(Res.string.park_hours_next_opening,
            stringResource(weekdayResource(day.localDate)) + " " + shortDate(day.localDate)),
            style = MaterialTheme.typography.titleSmall)
        Text(openingSummary(false, dayRangeTexts(day), day.label, day.reason), color = apfColors.muted)
    }
}

@Composable
private fun dayRangeTexts(day: OpeningDay): List<String> = day.ranges.map { range ->
    range.opensAt + "–" + range.closesAt +
        (range.lastAdmissionAt?.let { " · " + stringResource(Res.string.park_hours_last_admission, it) } ?: "")
}

@Composable
private fun openingSummary(
    closed: Boolean, ranges: List<String>, label: String?, reason: String?, unknown: Boolean = false,
): String {
    val parts = buildList {
        when {
            unknown -> add(stringResource(Res.string.park_hours_unknown))
            closed -> add(stringResource(Res.string.park_hours_closed))
            ranges.isNotEmpty() -> add(ranges.joinToString(" · "))
        }
        label?.takeIf { it.isNotBlank() }?.let { add(it) }
        reason?.takeIf { it.isNotBlank() }?.let { add(it) }
    }
    return parts.joinToString(" — ")
}

private fun weekdayResource(localDate: String): StringResource = when (weekdayIndex(localDate)) {
    0 -> Res.string.weekday_mon
    1 -> Res.string.weekday_tue
    2 -> Res.string.weekday_wed
    3 -> Res.string.weekday_thu
    4 -> Res.string.weekday_fri
    5 -> Res.string.weekday_sat
    else -> Res.string.weekday_sun
}

/** Weekly rules carry English day names from the contract; map them to
 * the same short weekday labels instead of leaking the wire value. */
@Composable
private fun weekdayName(englishDay: String): String = stringResource(when (englishDay) {
    "Monday" -> Res.string.weekday_mon
    "Tuesday" -> Res.string.weekday_tue
    "Wednesday" -> Res.string.weekday_wed
    "Thursday" -> Res.string.weekday_thu
    "Friday" -> Res.string.weekday_fri
    "Saturday" -> Res.string.weekday_sat
    else -> Res.string.weekday_sun
})

/** IMP-037 pricing: current published offers in the contract currency.
 * Amounts are displayed as published; nothing is converted. Rendering
 * follows the active language (recipe fix): separators, currency
 * placement and the free label are localized. */
private fun androidx.compose.foundation.lazy.LazyListScope.pricingSection(
    uiState: ParkDetailUiState, languageTag: String?, onRetry: () -> Unit,
) {
    when (val pricing = uiState.pricing) {
        is CatalogResult.Data -> {
            val document = pricing.value
            item { ApfHeading(stringResource(Res.string.park_pricing_title)) }
            item { CatalogFallbackNotice(pricing.fallback, uiState.busy, onRetry) }
            if (document.offers.isEmpty() && document.creditOffers.isEmpty()) {
                item { ApfStatus(stringResource(Res.string.park_pricing_none)) }
            } else {
                document.offers.forEachIndexed { index, offer ->
                    // Keys carry the contract identity, never the display
                    // label: two seasonal offers may share one label.
                    item(key = "offer:" + (offer.id ?: "row:$index")) {
                        PriceOfferPanel(offer, document.currencyCode, languageTag)
                    }
                }
                document.creditOffers.forEachIndexed { index, credit ->
                    item(key = "credit:" + (credit.id ?: "row:$index")) {
                        ApfPanel {
                            Text(credit.label ?: stringResource(Res.string.park_pricing_kind_credits),
                                style = MaterialTheme.typography.titleSmall)
                            val pack = stringResource(Res.string.park_pricing_credit_pack,
                                credit.quantity, credit.unitCode ?: "")
                            Text(pack, color = apfColors.muted)
                            credit.onlinePrice?.let {
                                ApfStatRow(stringResource(Res.string.park_pricing_online),
                                    priceText(it, document.currencyCode, languageTag))
                            }
                            credit.gatePrice?.let {
                                ApfStatRow(stringResource(Res.string.park_pricing_gate),
                                    priceText(it, document.currencyCode, languageTag))
                            }
                            credit.conditions.forEach { condition ->
                                Text(condition, color = apfColors.muted)
                            }
                        }
                    }
                }
                document.notes.forEach { note ->
                    item { Text(note, color = apfColors.muted) }
                }
            }
        }
        null -> Unit
        else -> item {
            ApfHeading(stringResource(Res.string.park_pricing_title))
            ApfStatus(catalogMessage(pricing), error = true)
        }
    }
}

@Composable
private fun PriceOfferPanel(offer: PriceOffer, currencyCode: String?, languageTag: String?) {
    ApfPanel {
        Text(offer.label ?: stringResource(when (offer.kind) {
            PriceOfferKind.ADMISSION -> Res.string.park_pricing_kind_admission
            PriceOfferKind.ANNUAL_PASS -> Res.string.park_pricing_kind_pass
            PriceOfferKind.PARKING -> Res.string.park_pricing_kind_parking
        }), style = MaterialTheme.typography.titleSmall)
        // The audience category is a raw contract code (adult, child,
        // standard…): the localized label above already names the
        // audience, so the code is never displayed (recipe fix).
        offer.onlinePrice?.let {
            ApfStatRow(stringResource(Res.string.park_pricing_online), priceText(it, currencyCode, languageTag))
        }
        offer.gatePrice?.let {
            ApfStatRow(stringResource(Res.string.park_pricing_gate), priceText(it, currencyCode, languageTag))
        }
        val validity = listOfNotNull(
            offer.validFrom?.let { stringResource(Res.string.park_pricing_valid_from, shortDate(it)) },
            offer.validTo?.let { stringResource(Res.string.park_pricing_valid_until, shortDate(it)) },
        ).joinToString(" ")
        if (validity.isNotBlank()) Text(validity, color = apfColors.muted)
        offer.conditions.forEach { condition -> Text(condition, color = apfColors.muted) }
    }
}

@Composable
private fun priceText(value: PriceValue, currencyCode: String?, languageTag: String?): String {
    // The published shape decides, not the mode label: Range prices carry
    // bounds, and the Dynamic normalizer always clears the single amount
    // while keeping its published bounds — a bounded dynamic price shows
    // its range or starting bound, and the generic label is kept only
    // for a price with neither amount nor bounds (Codex review). Every
    // amount renders through the language-aware money formatter, and a
    // fixed price of exactly zero is the localized free label.
    return when {
        value.minimum != null && value.maximum != null ->
            stringResource(Res.string.park_pricing_range,
                formatMoney(value.minimum, currencyCode, languageTag),
                formatMoney(value.maximum, currencyCode, languageTag))
        value.minimum != null -> stringResource(Res.string.park_pricing_from,
            formatMoney(value.minimum, currencyCode, languageTag))
        value.maximum != null -> formatMoney(value.maximum, currencyCode, languageTag)
        value.amount != null -> if (value.amount == 0.0) stringResource(Res.string.park_pricing_free)
            else formatMoney(value.amount, currencyCode, languageTag)
        else -> stringResource(Res.string.park_pricing_dynamic)
    }
}

/** IMP-037 item list: every public item of the park opens its own page. */
private fun androidx.compose.foundation.lazy.LazyListScope.itemsSection(
    uiState: ParkDetailUiState, onOpenItem: (String) -> Unit, onShowMoreItems: () -> Unit,
    onRetry: () -> Unit,
) {
    when (val items = uiState.items) {
        is CatalogResult.Data -> {
            val page = items.value
            item { ApfHeading(stringResource(Res.string.park_items_title)) }
            item { CatalogFallbackNotice(items.fallback, uiState.busy, onRetry) }
            if (page.items.isEmpty()) {
                item { ApfStatus(stringResource(Res.string.park_items_none)) }
            } else {
                items(page.items, key = { "item:" + it.id }) { entry ->
                    ApfListEntry(
                        entry.name,
                        listOfNotNull(
                            (entry.type ?: entry.category)?.let { itemKindLabel(it) },
                            entry.subtype,
                        ).joinToString(" · "),
                        enabled = true,
                        modifier = Modifier.testTag("catalog:item:" + entry.id),
                    ) { onOpenItem(entry.id) }
                }
                if (uiState.itemsHasMore) {
                    item {
                        ApfAction(stringResource(Res.string.park_items_more), !uiState.itemsBusy,
                            onShowMoreItems, primary = false,
                            modifier = Modifier.testTag("catalog:items:more"))
                    }
                }
            }
        }
        null -> Unit
        else -> item {
            ApfHeading(stringResource(Res.string.park_items_title))
            ApfStatus(catalogMessage(items), error = true)
        }
    }
}
