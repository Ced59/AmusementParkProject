package apf.mobile.presentation.features.explore.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import apf.mobile.application.AudienceFilter
import apf.mobile.application.ClosedFilter
import apf.mobile.application.ParkFilters
import apf.mobile.application.ParkStatusFilter
import apf.mobile.application.ParkTypeFilter
import apf.mobile.application.WorldRegionFilter
import apf.mobile.presentation.designsystem.components.ApfAction
import apf.mobile.presentation.designsystem.components.ApfChoiceChip
import apf.mobile.presentation.designsystem.components.ApfField
import apf.mobile.presentation.designsystem.components.ApfHeading
import apf.mobile.presentation.designsystem.components.ApfPanel
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * The native park filters (IMP-035). Chip changes apply immediately through
 * [onChange]; the country code is edited through [onCountryChange] and only
 * applies once it holds two letters (see NavigationSnapshot.filters()).
 */
@Composable
internal fun ExploreFilters(
    filters: ParkFilters,
    countryDraft: String,
    enabled: Boolean,
    onChange: (ParkFilters) -> Unit,
    onReset: () -> Unit,
    onCountryChange: (String) -> Unit,
) {
    ApfPanel {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ApfHeading(stringResource(Res.string.filters))
            if (filters.isActive || countryDraft.isNotBlank()) {
                ApfAction(stringResource(Res.string.filters_reset), enabled, onReset,
                    primary = false, modifier = Modifier.fillMaxWidth().testTag("catalog:filters:reset"))
            }
            FilterChips(stringResource(Res.string.filter_type), stringResource(Res.string.filter_all),
                filters.type == null, enabled, "type:all") { onChange(filters.copy(type = null)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ParkTypeFilter.entries.forEach { type ->
                    ApfChoiceChip(parkTypeLabel(type), filters.type == type, enabled,
                        Modifier.testTag("catalog:filter:type:" + type.wire)) { onChange(filters.copy(type = type)) }
                }
            }
            FilterChips(stringResource(Res.string.filter_region), stringResource(Res.string.filter_all_f),
                filters.region == null, enabled, "region:all") { onChange(filters.copy(region = null)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                WorldRegionFilter.entries.forEach { region ->
                    ApfChoiceChip(regionLabel(region), filters.region == region, enabled,
                        Modifier.testTag("catalog:filter:region:" + region.wire)) { onChange(filters.copy(region = region)) }
                }
            }
            FilterChips(stringResource(Res.string.filter_status), stringResource(Res.string.filter_all),
                filters.status == null, enabled, "status:all") { onChange(filters.copy(status = null)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ParkStatusFilter.entries.forEach { status ->
                    ApfChoiceChip(parkStatusLabel(status), filters.status == status, enabled,
                        Modifier.testTag("catalog:filter:status:" + status.wire)) { onChange(filters.copy(status = status)) }
                }
            }
            FilterChips(stringResource(Res.string.filter_audience), stringResource(Res.string.filter_all_f),
                filters.audience == null, enabled, "audience:all") { onChange(filters.copy(audience = null)) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AudienceFilter.entries.forEach { audience ->
                    ApfChoiceChip(audienceLabel(audience), filters.audience == audience, enabled,
                        Modifier.testTag("catalog:filter:audience:" + audience.wire)) { onChange(filters.copy(audience = audience)) }
                }
            }
            ApfHeading(stringResource(Res.string.filter_closed))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ClosedFilter.entries.forEach { closed ->
                    ApfChoiceChip(closedLabel(closed), filters.closed == closed, enabled,
                        Modifier.testTag("catalog:filter:closed:" + closed.name)) { onChange(filters.copy(closed = closed)) }
                }
            }
            ApfField(countryDraft, onCountryChange, stringResource(Res.string.filter_country), enabled,
                modifier = Modifier.testTag("catalog:filter:country"))
        }
    }
}

/** A group label followed by its « all » chip; the value chips follow in their own row. */
@Composable
private fun FilterChips(
    label: String, allLabel: String, allSelected: Boolean, enabled: Boolean,
    allTag: String, onAll: () -> Unit,
) {
    ApfHeading(label)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ApfChoiceChip(allLabel, allSelected, enabled, Modifier.testTag("catalog:filter:$allTag"), onAll)
    }
}
