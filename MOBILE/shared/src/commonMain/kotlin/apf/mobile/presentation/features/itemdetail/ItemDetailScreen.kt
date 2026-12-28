package apf.mobile.presentation.features.itemdetail

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.domain.AccessCondition
import apf.mobile.domain.AttractionFacts
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.features.catalog.components.*
import apf.mobile.presentation.features.parkdetail.components.ParkHero
import apf.mobile.presentation.features.parkdetail.components.formatAmount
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
                entry.facts?.let { facts -> item { FactsPanel(facts) } }
                entry.facts?.accessConditions?.takeIf { it.isNotEmpty() }?.let { conditions ->
                    item { ApfHeading(stringResource(Res.string.item_conditions_title)) }
                    conditions.forEach { condition -> item { AccessConditionPanel(condition) } }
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
private fun FactsPanel(facts: AttractionFacts) {
    val rows = factsRows(facts)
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
private fun factsRows(facts: AttractionFacts): List<Pair<String, String>> {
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
    add(Res.string.fact_status, facts.status)
    add(Res.string.fact_material, facts.materialType)
    add(Res.string.fact_seating, facts.seatingType)
    add(Res.string.fact_launch, facts.launchType)
    add(Res.string.fact_restraint, facts.restraintType)
    addYesNo(Res.string.fact_launched, facts.isLaunched)
    add(Res.string.fact_opening, facts.openingDateText)
    add(Res.string.fact_closing, facts.closingDateText)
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
            stringResource(Res.string.unit_meters, formatAmount(facts.heightMeters))
        facts.heightFeet != null -> rows += stringResource(Res.string.fact_height) to
            stringResource(Res.string.unit_feet, formatAmount(facts.heightFeet))
    }
    when {
        facts.lengthMeters != null -> rows += stringResource(Res.string.fact_length) to
            stringResource(Res.string.unit_meters, formatAmount(facts.lengthMeters))
        facts.lengthFeet != null -> rows += stringResource(Res.string.fact_length) to
            stringResource(Res.string.unit_feet, formatAmount(facts.lengthFeet))
    }
    when {
        facts.speedKmH != null -> rows += stringResource(Res.string.fact_speed) to
            stringResource(Res.string.unit_kmh, formatAmount(facts.speedKmH))
        facts.speedMph != null -> rows += stringResource(Res.string.fact_speed) to
            stringResource(Res.string.unit_mph, formatAmount(facts.speedMph))
    }
    when {
        facts.dropMeters != null -> rows += stringResource(Res.string.fact_drop) to
            stringResource(Res.string.unit_meters, formatAmount(facts.dropMeters))
        facts.dropFeet != null -> rows += stringResource(Res.string.fact_drop) to
            stringResource(Res.string.unit_feet, formatAmount(facts.dropFeet))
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
private fun AccessConditionPanel(condition: AccessCondition) {
    ApfPanel {
        val title = condition.label?.takeIf { it.isNotBlank() }
            ?: condition.customTypeLabel?.takeIf { it.isNotBlank() }
            ?: stringResource(conditionTypeResource(condition.type))
        Text(title, style = MaterialTheme.typography.titleSmall)
        val measure = condition.value?.let { value ->
            when (condition.unit) {
                "Centimeter" -> stringResource(Res.string.unit_cm, formatAmount(value))
                "Inch" -> stringResource(Res.string.unit_inch, formatAmount(value))
                "Year" -> stringResource(Res.string.unit_years, formatAmount(value))
                else -> formatAmount(value)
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
