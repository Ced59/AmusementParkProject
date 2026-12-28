package apf.mobile.presentation.features.radar

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.application.RADAR_RADII_KM
import apf.mobile.domain.ParkMapPoint
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.features.catalog.components.CatalogFallbackNotice
import apf.mobile.presentation.features.catalog.components.CatalogFrame
import apf.mobile.presentation.features.catalog.components.ParkCard
import apf.mobile.presentation.features.catalog.components.catalogMessage
import apf.mobile.presentation.features.downloads.PilotLocationStateHolder
import apf.mobile.presentation.features.downloads.PilotLocationStatus
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * World radar screen (IMP-036, MOB-EXP-03): find the parks around a
 * place, the map centre or your own position — permission never
 * required, the GPS is one centre source among three. The map is an
 * online OpenStreetMap surface; when it cannot run, the screen says so
 * and the list below — the same parks, ranked by straight-line
 * distance — is the radar (R4: a map failure never blanks the feature).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RadarScreen(
    environment: Environment, version: String, state: RadarUiState,
    listState: LazyListState,
    locationHolder: PilotLocationStateHolder,
    onQueryChange: (String) -> Unit,
    onPlaceSearch: () -> Unit,
    onPickPlace: (ParkMapPoint) -> Unit,
    onCenterChosen: (RadarCenter) -> Unit,
    onRadiusChange: (Int) -> Unit,
    onModeChange: (RadarMode) -> Unit,
    onOpenPark: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRetryResults: () -> Unit,
    onRefreshResults: () -> Unit,
    onRetryPoints: () -> Unit,
    onMapUnavailable: () -> Unit,
    onBack: () -> Unit,
) {
    val dark = apfColors.paper.luminance() < 0.5f
    var placeSearchPending by remember { mutableStateOf(false) }
    var awaitingPosition by remember { mutableStateOf(false) }
    var useCenterRequests by remember { mutableStateOf(0) }
    val locationState = locationHolder.state

    // A fresh fix becomes the centre only while the user is waiting for
    // it (explicit locate tap): later fixes keep the map dot current but
    // never move the search centre behind the user's back.
    LaunchedEffect(locationState.position, awaitingPosition) {
        val position = locationState.position
        if (awaitingPosition && position != null && locationState.status == PilotLocationStatus.Active) {
            awaitingPosition = false
            onCenterChosen(RadarCenter(position.latitude, position.longitude, "", RadarCenterSource.POSITION))
        }
    }
    LaunchedEffect(locationState.status) {
        if (locationState.status == PilotLocationStatus.Denied ||
            locationState.status == PilotLocationStatus.Unavailable
        ) awaitingPosition = false
    }

    val points = (state.points as? CatalogResult.Data)?.value.orEmpty()
    val resultsError = state.resultsError
    // The location binding lives at screen level: a locate tap is
    // handled in map mode, in list mode and after a map failure alike.
    RadarLocationBinding(locationHolder)
    CatalogFrame(environment, version, listState) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ApfAction(stringResource(Res.string.radar_back), true, onBack, primary = false,
                    modifier = Modifier.testTag("radar:back"))
            }
        }
        item { ApfHeading(stringResource(Res.string.radar_title)) }
        item { ApfStatus(stringResource(Res.string.radar_intro)) }
        item {
            ApfField(state.query, { onQueryChange(it); placeSearchPending = false },
                stringResource(Res.string.radar_place_label), !state.placeBusy,
                modifier = Modifier.testTag("radar:query"))
        }
        item {
            ApfAction(stringResource(Res.string.radar_place_search),
                !state.placeBusy && state.query.isNotBlank() && environment.baseUrl != null,
                { placeSearchPending = true; onPlaceSearch() },
                modifier = Modifier.fillMaxWidth().testTag("radar:place-search"))
        }
        if (placeSearchPending && state.placeBusy) {
            item { ApfLoading(stringResource(Res.string.loading)) }
        }
        if (placeSearchPending && !state.placeBusy) {
            // Suggestions come from the dedicated place search, never
            // from the world point set behind the map (Codex review).
            when (val current = state.placeResults) {
                is CatalogResult.Data -> {
                    if (current.value.isEmpty()) {
                        item { ApfStatus(stringResource(Res.string.radar_place_none)) }
                    } else {
                        itemsIndexed(current.value.take(8), key = { _, point -> "place:" + point.id }) { _, point ->
                            ParkCard(point.name, point.location, 0, true,
                                modifier = Modifier.testTag("radar:place:" + point.id)) {
                                placeSearchPending = false
                                onPickPlace(point)
                            }
                        }
                    }
                }
                null -> Unit
                else -> item {
                    ApfStatus(catalogMessage(current), error = true)
                    ApfAction(stringResource(Res.string.retry), true, onPlaceSearch, primary = false)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val locating = locationState.status == PilotLocationStatus.Locating ||
                    locationState.status == PilotLocationStatus.Active ||
                    locationState.status == PilotLocationStatus.NoFix
                if (locating) {
                    ApfAction(stringResource(Res.string.pilot_location_stop), true,
                        { awaitingPosition = false; locationHolder.stop() }, primary = false,
                        modifier = Modifier.testTag("radar:location-stop"))
                } else {
                    ApfAction(stringResource(Res.string.pilot_location_locate), true,
                        { awaitingPosition = true; locationHolder.requestLocate() }, primary = false,
                        modifier = Modifier.testTag("radar:location-locate"))
                }
                if (state.mode == RadarMode.MAP && !state.mapUnavailable) {
                    ApfAction(stringResource(Res.string.radar_use_map_center), true,
                        { useCenterRequests++ }, primary = false,
                        modifier = Modifier.testTag("radar:use-map-center"))
                }
            }
        }
        when (locationState.status) {
            PilotLocationStatus.Locating -> item { ApfStatus(stringResource(Res.string.pilot_location_searching)) }
            PilotLocationStatus.Denied -> item { ApfStatus(stringResource(Res.string.pilot_location_denied)) }
            PilotLocationStatus.ProviderOff -> item { ApfStatus(stringResource(Res.string.pilot_location_provider_off)) }
            PilotLocationStatus.NoFix -> item { ApfStatus(stringResource(Res.string.pilot_location_no_fix)) }
            PilotLocationStatus.Unavailable -> item { ApfStatus(stringResource(Res.string.pilot_location_unavailable)) }
            PilotLocationStatus.Active -> locationState.position?.let { position ->
                item {
                    ApfStatus(
                        position.accuracyMetres?.let {
                            stringResource(Res.string.pilot_location_accuracy, it.roundToInt())
                        } ?: stringResource(Res.string.pilot_location_accuracy_unknown),
                    )
                }
            }
            PilotLocationStatus.Idle -> Unit
        }
        state.center?.let { center ->
            item {
                ApfStatusChip(
                    when (center.source) {
                        RadarCenterSource.PLACE -> stringResource(Res.string.radar_center_place, center.label)
                        RadarCenterSource.MAP -> stringResource(Res.string.radar_center_map)
                        RadarCenterSource.POSITION -> stringResource(Res.string.radar_center_position)
                    },
                )
            }
        }
        item {
            // FlowRow, not a fixed Row: five chips plus gaps overflow a
            // phone-width screen and would clip the largest radii
            // (Codex review) — every radius stays reachable.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RADAR_RADII_KM.forEach { radius ->
                    ApfChoiceChip("$radius km", state.radiusKm == radius, !state.resultsBusy,
                        Modifier.testTag("radar:radius:$radius")) { onRadiusChange(radius) }
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ApfChoiceChip(stringResource(Res.string.radar_mode_map),
                    state.mode == RadarMode.MAP, !state.mapUnavailable,
                    Modifier.testTag("radar:mode:map")) { onModeChange(RadarMode.MAP) }
                ApfChoiceChip(stringResource(Res.string.radar_mode_list),
                    state.mode == RadarMode.LIST, true,
                    Modifier.testTag("radar:mode:list")) { onModeChange(RadarMode.LIST) }
            }
        }
        if (state.mode == RadarMode.MAP && !state.mapUnavailable) {
            item {
                val mapScroll = remember {
                    object : NestedScrollConnection {
                        override fun onPreScroll(available: Offset, source: NestedScrollSource) = available
                        override suspend fun onPreFling(available: Velocity) = available
                    }
                }
                val mapDescription = stringResource(Res.string.radar_title)
                RadarMapSurface(
                    points = points,
                    center = state.center,
                    radiusKm = state.radiusKm,
                    dark = dark,
                    locationHolder = locationHolder,
                    useCenterRequests = useCenterRequests,
                    onPointSelected = onOpenPark,
                    onMapCenter = { latitude, longitude ->
                        onCenterChosen(RadarCenter(latitude, longitude, "", RadarCenterSource.MAP))
                    },
                    onUnavailable = onMapUnavailable,
                    modifier = Modifier.fillMaxWidth().height(420.dp).nestedScroll(mapScroll)
                        .semantics { contentDescription = mapDescription }
                        .testTag("radar:map"),
                )
            }
            item { ApfStatus(stringResource(Res.string.radar_attribution)) }
        }
        if (state.mapUnavailable) {
            item { ApfStatus(stringResource(Res.string.radar_map_unavailable)) }
        }
        // A failed world-points load is named with its retry (R3): the
        // map and the list stay usable, but the missing points are never
        // silently presented as "no parks in the world".
        val pointsResult = state.points
        if (pointsResult != null && pointsResult !is CatalogResult.Data && !state.pointsBusy) {
            item {
                ApfStatus(catalogMessage(pointsResult), error = true)
                ApfAction(stringResource(Res.string.retry), true, onRetryPoints, primary = false)
            }
        }
        // Cached points are labelled as such, with their retry — never
        // presented as a current answer (Codex review).
        if (state.pointsFallback != null) {
            item { CatalogFallbackNotice(state.pointsFallback, state.pointsBusy, onRetryPoints) }
        }
        if (state.resultsFallback != null) {
            // Refresh (restart at page 1), not the pagination retry.
            item { CatalogFallbackNotice(state.resultsFallback, state.resultsBusy, onRefreshResults) }
        }
        if (state.pointsBusy) item { ApfLoading(stringResource(Res.string.loading)) }
        when {
            // Loaded cards come FIRST and stay on screen: pagination
            // loading and a failed next page render ALONGSIDE them,
            // never instead of them — parks already available stay
            // reachable when connectivity drops mid-pagination
            // (Codex review).
            state.results.isNotEmpty() -> {
                item { ApfStatusChip(stringResource(Res.string.radar_count, state.results.size)) }
                itemsIndexed(state.results, key = { _, geo -> "geo:" + geo.park.id }) { index, geo ->
                    val (whole, fraction) = RadarMapState.distanceParts(geo.distanceKm)
                    val distance = if (fraction < 0) {
                        stringResource(Res.string.radar_distance_m, whole)
                    } else {
                        stringResource(Res.string.radar_distance_km, whole, fraction)
                    }
                    val location = listOf(geo.park.location, distance)
                        .filter { it.isNotBlank() }.joinToString(" · ")
                    ParkCard(geo.park.name, location, index, true,
                        modifier = Modifier.testTag("radar:park:" + geo.park.id)) { onOpenPark(geo.park.id) }
                }
                when {
                    state.resultsBusy -> item { ApfLoading(stringResource(Res.string.loading)) }
                    resultsError != null -> item {
                        ApfStatus(catalogMessage(resultsError), error = true)
                        ApfAction(stringResource(Res.string.retry), true, onRetryResults, primary = false)
                    }
                    state.resultsTotalPages?.let { state.resultsPage < it } == true -> item {
                        ApfAction(stringResource(Res.string.radar_more), true, onLoadMore,
                            primary = false, modifier = Modifier.fillMaxWidth().testTag("radar:more"))
                    }
                }
            }
            state.resultsBusy -> item { ApfLoading(stringResource(Res.string.loading)) }
            resultsError != null -> item {
                ApfStatus(catalogMessage(resultsError), error = true)
                ApfAction(stringResource(Res.string.retry), true, onRetryResults, primary = false)
            }
            state.center == null -> {
                // No centre chosen yet: the loaded world points are the
                // radar's content — in list mode (and on iOS, where the
                // map always falls back) they render as selectable
                // cards instead of disappearing (Codex review).
                if (points.isNotEmpty()) {
                    item { ApfStatusChip(stringResource(Res.string.radar_count, points.size)) }
                    itemsIndexed(points, key = { _, point -> "point:" + point.id }) { index, point ->
                        ParkCard(point.name, point.location, index, true,
                            modifier = Modifier.testTag("radar:point:" + point.id)) { onOpenPark(point.id) }
                    }
                }
            }
            state.resultsPage > 0 -> item {
                ApfStatus(stringResource(Res.string.radar_no_results, state.radiusKm))
            }
        }
    }
}
