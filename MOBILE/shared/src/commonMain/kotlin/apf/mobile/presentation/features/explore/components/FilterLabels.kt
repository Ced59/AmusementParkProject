package apf.mobile.presentation.features.explore.components

import androidx.compose.runtime.Composable
import apf.mobile.application.AudienceFilter
import apf.mobile.application.ClosedFilter
import apf.mobile.application.ParkStatusFilter
import apf.mobile.application.ParkTypeFilter
import apf.mobile.application.WorldRegionFilter
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

/** Localized labels for the public catalog filter values (IMP-035). */
@Composable
internal fun parkTypeLabel(type: ParkTypeFilter): String = stringResource(when (type) {
    ParkTypeFilter.THEME_PARK -> Res.string.type_theme_park
    ParkTypeFilter.WATER_PARK -> Res.string.type_water_park
    ParkTypeFilter.ZOO -> Res.string.type_zoo
    ParkTypeFilter.ANIMAL_PARK -> Res.string.type_animal_park
    ParkTypeFilter.AMUSEMENT_PARK -> Res.string.type_amusement_park
    ParkTypeFilter.RESORT -> Res.string.type_resort
})

@Composable
internal fun regionLabel(region: WorldRegionFilter): String = stringResource(when (region) {
    WorldRegionFilter.EUROPE -> Res.string.region_europe
    WorldRegionFilter.NORTH_AMERICA -> Res.string.region_north_america
    WorldRegionFilter.SOUTH_AMERICA -> Res.string.region_south_america
    WorldRegionFilter.ASIA -> Res.string.region_asia
    WorldRegionFilter.MIDDLE_EAST -> Res.string.region_middle_east
    WorldRegionFilter.OCEANIA -> Res.string.region_oceania
    WorldRegionFilter.ORIENT -> Res.string.region_orient
    WorldRegionFilter.AFRICA -> Res.string.region_africa
})

@Composable
internal fun audienceLabel(audience: AudienceFilter): String = stringResource(when (audience) {
    AudienceFilter.INTERNATIONAL -> Res.string.audience_international
    AudienceFilter.NATIONAL -> Res.string.audience_national
    AudienceFilter.REGIONAL -> Res.string.audience_regional
    AudienceFilter.LOCAL -> Res.string.audience_local
})

@Composable
internal fun parkStatusLabel(status: ParkStatusFilter): String = stringResource(when (status) {
    ParkStatusFilter.OPERATING -> Res.string.status_operating
    ParkStatusFilter.TEMPORARILY_CLOSED -> Res.string.status_temporarily_closed
    ParkStatusFilter.CLOSED_DEFINITIVELY -> Res.string.status_closed_definitively
    ParkStatusFilter.PLANNED -> Res.string.status_planned
    ParkStatusFilter.UNDER_CONSTRUCTION -> Res.string.status_under_construction
    ParkStatusFilter.CANCELLED -> Res.string.status_cancelled
})

/** Label for a park status wire value; unknown future values are shown as received. */
@Composable
internal fun parkStatusWireLabel(wire: String): String =
    ParkStatusFilter.fromWire(wire)?.let { parkStatusLabel(it) } ?: wire

@Composable
internal fun closedLabel(closed: ClosedFilter): String = stringResource(when (closed) {
    ClosedFilter.OPEN_ONLY -> Res.string.closed_open_only
    ClosedFilter.ALL -> Res.string.closed_include
    ClosedFilter.CLOSED_ONLY -> Res.string.closed_only
})
