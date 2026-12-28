package apf.mobile.presentation.features.itemdetail

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.domain.AccessCondition
import apf.mobile.domain.AttractionFacts
import apf.mobile.infrastructure.platformLanguageTag
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.features.catalog.components.*
import apf.mobile.presentation.features.parkdetail.components.ParkHero
import apf.mobile.presentation.features.parkdetail.components.formatAmount
import apf.mobile.presentation.features.parkdetail.components.itemDateDisplay
import apf.mobile.resources.*
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Dedicated page for one park item (IMP-037): description, technical
 * characteristics and published access conditions, read from the item's
 * own public contract. An unknown or no-longer-visible item (HTTP 404)
 * gets the same named, non-disclosing state as the standalone page.
 */
@Composable
internal fun ItemDetailScreen(
    environment: Environment, version: String, uiState: ItemDetailUiState,
    listState: LazyListState, onBack: () -> Unit, onRetry: () -> Unit,
    onOpenPark: (String) -> Unit,
) {
    val busy = uiState.busy
    // Measurements render in the conventions of the active language,
    // like the park page prices (recipe fix, IMP-037).
    val languageTag = remember { platformLanguageTag() }
    CatalogFrame(environment, version, listState) {
        item { ApfAction(stringResource(Res.string.back), true, onBack, primary = false, modifier = Modifier.testTag("catalog:back")) }
        if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
        when (val current = uiState.result) {
            is CatalogResult.Data -> {
                val entry = current.value
                item { CatalogFreshness(current.fallback, busy, onRetry) }
                item { ParkHero(entry.name, "") }
                item {
                    ApfPanel {
                        val kind = (entry.type ?: entry.category)?.let { itemKindLabel(it) }
                        listOfNotNull(kind, entry.subtype).joinToString(" · ")
                            .takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.titleMedium)
                            }
                        entry.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = apfColors.muted)
                        }
                    }
                }
                entry.facts?.let { facts -> item { FactsPanel(facts, languageTag) } }
                entry.facts?.accessConditions?.takeIf { it.isNotEmpty() }?.let { conditions ->
                    item { ApfHeading(stringResource(Res.string.item_conditions_title)) }
                    conditions.forEach { condition -> item { AccessConditionPanel(condition, languageTag) } }
                }
                item {
                    ApfAction(stringResource(Res.string.item_view_park), !busy,
                        { onOpenPark(entry.parkId) }, primary = false,
                        modifier = Modifier.testTag("item:view-park"))
                }
                item { ApfStatus(stringResource(Res.string.source)) }
            }
            null -> Unit
            is CatalogResult.HttpError -> if (current.status == 404) {
                item { ApfStatus(stringResource(Res.string.item_not_found)) }
            } else {
                item { ApfStatus(catalogMessage(current), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
            }
            else -> item { ApfStatus(catalogMessage(current), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
        }
    }
}

@Composable
private fun FactsPanel(facts: AttractionFacts, languageTag: String?) {
    val rows = factsRows(facts, languageTag)
    if (rows.isEmpty()) return
    ApfPanel {
        ApfHeading(stringResource(Res.string.item_facts_title))
        var separated = false
        rows.forEach { (label, value) ->
            ApfStatRow(label, value, separated = separated)
            separated = true
        }
    }
}

/**
 * The visible fact rows: a row exists only when its value exists.
 * Measurements render metric first, with the published imperial figure
 * as fallback only (never a conversion).
 */
@Composable
private fun factsRows(facts: AttractionFacts, languageTag: String?): List<Pair<String, String>> {
    val rows = mutableListOf<Pair<String, String>>()
    @Composable
    fun add(label: StringResource, value: String?) {
        value?.takeIf { it.isNotBlank() }?.let { rows += stringResource(label) to it }
    }
    @Composable
    fun addYesNo(label: StringResource, value: Boolean?) {
        value?.let { rows += stringResource(label) to stringResource(if (it) Res.string.fact_yes else Res.string.fact_no) }
    }
    add(Res.string.fact_model, facts.model)
    // Known status and technical values render through resources in all
    // eight languages; free values keep the published text (Codex review,
    // mirroring the Web status/technical value keys).
    @Composable
    fun addKnown(label: StringResource, value: String?, resource: StringResource?) {
        value?.takeIf { it.isNotBlank() }?.let {
            rows += stringResource(label) to (resource?.let { res -> stringResource(res) } ?: it)
        }
    }
    addKnown(Res.string.fact_status, facts.status, facts.status?.let { statusResource(it) })
    addKnown(Res.string.fact_material, facts.materialType, facts.materialType?.let { technicalResource("material", it) })
    addKnown(Res.string.fact_seating, facts.seatingType, facts.seatingType?.let { technicalResource("seating", it) })
    addKnown(Res.string.fact_launch, facts.launchType, facts.launchType?.let { technicalResource("launch", it) })
    addKnown(Res.string.fact_restraint, facts.restraintType, facts.restraintType?.let { technicalResource("restraint", it) })
    addYesNo(Res.string.fact_launched, facts.isLaunched)
    add(Res.string.fact_opening, itemDateDisplay(facts.openingDate, facts.openingDateText))
    add(Res.string.fact_closing, itemDateDisplay(facts.closingDate, facts.closingDateText))
    facts.durationInSeconds?.let { seconds ->
        rows += stringResource(Res.string.fact_duration) to if (seconds >= 60) {
            stringResource(Res.string.fact_duration_min_sec, seconds / 60, seconds % 60)
        } else {
            stringResource(Res.string.fact_duration_sec, seconds)
        }
    }
    facts.capacityPerHour?.let { rows += stringResource(Res.string.fact_capacity) to it.toString() }
    when {
        facts.heightMeters != null -> rows += stringResource(Res.string.fact_height) to
            stringResource(Res.string.unit_meters, formatAmount(facts.heightMeters, languageTag))
        facts.heightFeet != null -> rows += stringResource(Res.string.fact_height) to
            stringResource(Res.string.unit_feet, formatAmount(facts.heightFeet, languageTag))
    }
    when {
        facts.lengthMeters != null -> rows += stringResource(Res.string.fact_length) to
            stringResource(Res.string.unit_meters, formatAmount(facts.lengthMeters, languageTag))
        facts.lengthFeet != null -> rows += stringResource(Res.string.fact_length) to
            stringResource(Res.string.unit_feet, formatAmount(facts.lengthFeet, languageTag))
    }
    when {
        facts.speedKmH != null -> rows += stringResource(Res.string.fact_speed) to
            stringResource(Res.string.unit_kmh, formatAmount(facts.speedKmH, languageTag))
        facts.speedMph != null -> rows += stringResource(Res.string.fact_speed) to
            stringResource(Res.string.unit_mph, formatAmount(facts.speedMph, languageTag))
    }
    when {
        facts.dropMeters != null -> rows += stringResource(Res.string.fact_drop) to
            stringResource(Res.string.unit_meters, formatAmount(facts.dropMeters, languageTag))
        facts.dropFeet != null -> rows += stringResource(Res.string.fact_drop) to
            stringResource(Res.string.unit_feet, formatAmount(facts.dropFeet, languageTag))
    }
    facts.inversionCount?.let { rows += stringResource(Res.string.fact_inversions) to it.toString() }
    facts.trainCount?.let { rows += stringResource(Res.string.fact_trains) to it.toString() }
    facts.carsPerTrain?.let { rows += stringResource(Res.string.fact_cars_per_train) to it.toString() }
    facts.ridersPerVehicle?.let { rows += stringResource(Res.string.fact_riders_per_vehicle) to it.toString() }
    addYesNo(Res.string.fact_single_rider, facts.hasSingleRider)
    addYesNo(Res.string.fact_fast_pass, facts.hasFastPass)
    addYesNo(Res.string.fact_reduced_mobility, facts.accessibleForReducedMobility)
    addYesNo(Res.string.fact_indoor, facts.isIndoor)
    facts.waterExposureLevel?.takeIf { it.isNotBlank() }?.let { level ->
        rows += stringResource(Res.string.fact_water) to stringResource(waterExposureResource(level))
    }
    return rows
}

/**
 * Known attraction statuses, mirroring the Web
 * `getAttractionStatusValueKey` normalization (case, spaces, underscores
 * and hyphens ignored, published aliases included). An unrecognized
 * status returns null and the caller keeps the published free text.
 */
private fun statusResource(status: String): StringResource? =
    when (status.lowercase().replace(Regex("[\\s_-]+"), "")) {
        "operating", "open", "opened", "enfonctionnement" -> Res.string.status_operating
        "underconstruction", "construction" -> Res.string.status_under_construction
        "temporarilyclosed", "temporaryclosed", "closedtemporarily" -> Res.string.status_temporarily_closed
        "closeddefinitively", "permanentlyclosed", "definitivelyclosed", "fermedefinitivement" ->
            Res.string.status_closed_definitively
        "removed", "dismantled" -> Res.string.status_removed
        "planned", "announced" -> Res.string.status_planned
        "unknown" -> Res.string.status_unknown
        else -> null
    }

/**
 * Known technical values per kind, mirroring the Web
 * `getAttractionTechnicalValueKey` segments and its normalization
 * (trimmed, accent-folded, lowercased, separators spaced). An
 * unrecognized value returns null and the caller keeps the free text.
 */
private fun technicalResource(kind: String, value: String): StringResource? {
    val normalized = foldAccents(value.trim().lowercase())
        .replace(Regex("[_-]+"), " ")
        .replace(Regex("\\s+"), " ")
    return when (kind) {
        "material" -> when (normalized) {
            "steel" -> Res.string.tech_steel
            else -> null
        }
        "seating" -> when (normalized) {
            "sit down", "sitdown" -> Res.string.tech_sit_down
            else -> null
        }
        "launch" -> when (normalized) {
            "lift a cable", "cable lift", "cablelift" -> Res.string.tech_cable_lift
            "lift a chaine", "chain lift", "chainlift" -> Res.string.tech_chain_lift
            "lift a pneus", "luft a pneus", "tire lift", "tyre lift" -> Res.string.tech_tire_lift
            else -> null
        }
        "restraint" -> when (normalized) {
            "ceinture", "ceinture de securite", "seat belt", "seatbelt" -> Res.string.tech_seat_belt
            "common lap bar", "lap bar commune", "lapbar commune", "shared lap bar" -> Res.string.tech_shared_lap_bar
            else -> null
        }
        else -> null
    }
}

/** Latin-1 accent folding for the technical-value normalization (the
 * common code has no NFD normalizer; the recognized values only need
 * the Latin-1 letters). */
private fun foldAccents(value: String): String = buildString(value.length) {
    for (char in value) {
        append(
            when (char) {
                'à', 'á', 'â', 'ã', 'ä', 'å' -> "a"
                'ç' -> "c"
                'è', 'é', 'ê', 'ë' -> "e"
                'ì', 'í', 'î', 'ï' -> "i"
                'ñ' -> "n"
                'ò', 'ó', 'ô', 'õ', 'ö' -> "o"
                'ù', 'ú', 'û', 'ü' -> "u"
                'ý', 'ÿ' -> "y"
                'ß' -> "ss"
                else -> char.toString()
            }
        )
    }
}

/** The 5 published water-exposure levels (`AttractionWaterExposureLevel`);
 * an unknown future value keeps the generic label instead of leaking the
 * raw wire value, like the access-condition types below. */
private fun waterExposureResource(level: String): StringResource = when (level) {
    "None" -> Res.string.water_none
    "Splash" -> Res.string.water_splash
    "Moderate" -> Res.string.water_moderate
    "Soaking" -> Res.string.water_soaking
    "ExtremeSoaking" -> Res.string.water_extreme
    else -> Res.string.water_unknown
}

@Composable
private fun AccessConditionPanel(condition: AccessCondition, languageTag: String?) {
    ApfPanel {
        val title = condition.label?.takeIf { it.isNotBlank() }
            ?: condition.customTypeLabel?.takeIf { it.isNotBlank() }
            ?: stringResource(conditionTypeResource(condition.type))
        Text(title, style = MaterialTheme.typography.titleSmall)
        val measure = condition.value?.let { value ->
            when (condition.unit) {
                "Centimeter" -> stringResource(Res.string.unit_cm, formatAmount(value, languageTag))
                "Inch" -> stringResource(Res.string.unit_inch, formatAmount(value, languageTag))
                "Year" -> stringResource(Res.string.unit_years, formatAmount(value, languageTag))
                else -> formatAmount(value, languageTag)
            }
        }
        measure?.let { Text(it, color = apfColors.muted) }
        if (condition.requiresAccompaniment == true) {
            Text(stringResource(Res.string.condition_accompanied), color = apfColors.muted)
        }
        condition.minimumCompanionAge?.let {
            Text(stringResource(Res.string.condition_companion_age, it), color = apfColors.muted)
        }
        condition.description?.takeIf { it.isNotBlank() }?.let {
            Text(it, color = apfColors.muted)
        }
    }
}

/** The 11 published access-condition types; an unknown future type keeps
 * the generic label instead of leaking the raw wire value. */
private fun conditionTypeResource(type: String?): StringResource = when (type) {
    "MinHeight" -> Res.string.condition_min_height
    "MinHeightAccompanied" -> Res.string.condition_min_height_accompanied
    "MaxHeight" -> Res.string.condition_max_height
    "MinAge" -> Res.string.condition_min_age
    "MinAgeAccompanied" -> Res.string.condition_min_age_accompanied
    "PregnancyRestriction" -> Res.string.condition_pregnancy
    "HeartRestriction" -> Res.string.condition_heart
    "BackNeckRestriction" -> Res.string.condition_back_neck
    "WheelchairTransferRequired" -> Res.string.condition_wheelchair_transfer
    "AccessPassRequired" -> Res.string.condition_access_pass
    else -> Res.string.condition_custom
}
