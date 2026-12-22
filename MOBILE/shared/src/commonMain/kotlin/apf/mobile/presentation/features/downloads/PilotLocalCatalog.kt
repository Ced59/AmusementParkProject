package apf.mobile.presentation.features.downloads

import apf.mobile.application.OfflineParkSummary
import apf.mobile.domain.VisitSessionState
import apf.mobile.presentation.features.visit.VisitSessionPanel
import apf.mobile.presentation.features.visit.VisitSessionStateHolder
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.resources.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource

/** Local catalogue sheets from the verified pack only (IMP-022): manual
 * search, category filter and item sheet, fully offline. Unknown zone or
 * position stays explicitly unknown; no external photo, no request per row. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PilotLocalCatalog(summary: OfflineParkSummary, visitHolder: VisitSessionStateHolder? = null) {
    var state by remember(summary.parkId, summary.expiresAtUtc) { mutableStateOf(PilotLocalCatalogState()) }
    // IMP-023: offline marker map joined from the signed position points;
    // items without one stay in the list only. The list remains the
    // accessible equivalent and the fallback when the map cannot run.
    val markers = remember(summary.items, summary.points) {
        PilotLocalMapState.markers(summary.items, summary.points)
    }
    // IMP-025: three local modes; the official plan stays a rights-gated
    // fallback until an authorized plan exists (none in Essential).
    var mode by remember(summary.parkId, summary.expiresAtUtc) {
        mutableStateOf(if (markers.isNotEmpty()) "map" else "list")
    }
    val mapMode = mode == "map"
    // IMP-024: foreground GPS state lives here so the item sheet can show
    // the straight-line distance; it is memory-only and forgotten as soon
    // as the map is hidden (updates stop with the map surface).
    val locationHolder = remember(summary.parkId, summary.expiresAtUtc) {
        PilotLocationStateHolder()
    }
    LaunchedEffect(mapMode) {
        if (!mapMode) locationHolder.stop()
    }
    var mapUnavailable by remember(summary.parkId, summary.expiresAtUtc) { mutableStateOf(false) }
    val categories = remember(summary.items) { state.categories(summary.items) }
    val visible = state.visible(summary.items)
    val selected = state.selected(summary.items)
    Column(Modifier.testTag("pilot:local-catalog"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // IMP-027: local visit session panel for this exact verified park,
        // when the pilot composition supplies the port.
        if (visitHolder != null) VisitSessionPanel(visitHolder, summary.name)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ApfChoiceChip(stringResource(Res.string.pilot_map), mode == "map", enabled = true,
                modifier = Modifier.testTag("pilot:local-mode-map")) { mode = "map" }
            ApfChoiceChip(stringResource(Res.string.pilot_list), mode == "list", enabled = true,
                modifier = Modifier.testTag("pilot:local-mode-list")) { mode = "list" }
            ApfChoiceChip(stringResource(Res.string.pilot_plan), mode == "plan", enabled = true,
                modifier = Modifier.testTag("pilot:local-mode-plan")) { mode = "plan" }
        }
        if (mode == "plan") {
            PilotOfficialPlanPanel(onShowMap = { mode = "map" }, onShowList = { mode = "list" })
        }
        if (mapMode) {
            PilotOfflineMap(markers,
                locationHolder = locationHolder,
                onMarkerSelected = { state = state.copy(selectedId = it) },
                onUnavailable = { mapUnavailable = true })
        }
        selected?.let { item ->
            AlertDialog(
                onDismissRequest = { state = state.copy(selectedId = null) },
                modifier = Modifier.testTag("pilot:local-item"),
                title = { Text(item.name) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(listOf(pilotKindLabel(item.category), pilotKindLabel(item.type))
                            .distinct().joinToString(" · "))
                        Text(item.zoneName ?: stringResource(Res.string.pilot_local_zone_unknown))
                        Text(stringResource(
                            if (item.hasPosition) Res.string.pilot_local_position_known
                            else Res.string.pilot_local_position_unknown))
                        // IMP-029: quick ride recording, only for an
                        // attraction of this verified pack and only while
                        // the shown session is ACTIVE. The count and the
                        // last time come from committed occurrences only;
                        // a paused session shows the hint and no action.
                        if (visitHolder != null && item.category == "Attraction") {
                            val visitState by visitHolder.state.collectAsState()
                            val session = visitState.session
                            if (session != null && session.state == VisitSessionState.ACTIVE) {
                                val itemRides = visitState.ridesOf(item.id)
                                if (itemRides.isNotEmpty()) {
                                    Text(stringResource(Res.string.visit_ride_item_count, itemRides.size),
                                        modifier = Modifier.testTag("pilot:local-item-ride-count"))
                                    Text(stringResource(Res.string.visit_ride_last,
                                        itemRides.last().occurredAtUtc.toString().substring(11, 16)),
                                        modifier = Modifier.testTag("pilot:local-item-ride-last"))
                                }
                                ApfAction(stringResource(Res.string.visit_ride_record), !visitState.busy,
                                    { visitHolder.recordRide(item.id, item.name) },
                                    modifier = Modifier.testTag("pilot:local-item-ride-record"))
                                if (itemRides.isNotEmpty()) {
                                    ApfAction(stringResource(Res.string.visit_ride_undo), !visitState.busy,
                                        { visitHolder.undoLastRide(item.id) },
                                        primary = false, modifier = Modifier.testTag("pilot:local-item-ride-undo"))
                                }
                                if (visitState.failed) {
                                    ApfStatus(stringResource(Res.string.visit_ride_failed))
                                }
                            } else if (session != null && session.state == VisitSessionState.PAUSED) {
                                Text(stringResource(Res.string.visit_ride_paused_hint),
                                    modifier = Modifier.testTag("pilot:local-item-ride-paused"))
                            }
                        }
                        // IMP-024: straight-line distance and cardinal
                        // direction from the foreground position when both
                        // are known; explicitly not a route.
                        val position = locationHolder.state.position
                        val marker = markers.firstOrNull { it.itemId == item.id }
                        if (position != null && marker != null) {
                            Text(stringResource(
                                Res.string.pilot_location_item_distance,
                                pilotStraightLineDistance(
                                    PilotLocalLocationState.distanceMetres(
                                        position.latitude, position.longitude,
                                        marker.latitude, marker.longitude)),
                                pilotCardinalLabel(
                                    PilotLocalLocationState.bearingDegrees(
                                        position.latitude, position.longitude,
                                        marker.latitude, marker.longitude))),
                                modifier = Modifier.testTag("pilot:local-item-distance"))
                        }
                    }
                },
                confirmButton = {
                    ApfAction(stringResource(Res.string.pilot_local_close), true, { state = state.copy(selectedId = null) },
                        primary = false, modifier = Modifier.testTag("pilot:local-close"))
                })
        }
        val showList = mode == "list" || (mapMode && (mapUnavailable || markers.isEmpty()))
        if (showList) {
        ApfField(state.query, { state = state.copy(query = it) }, stringResource(Res.string.pilot_local_search), enabled = true,
            modifier = Modifier.testTag("pilot:local-search"))
        if (categories.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ApfChoiceChip(stringResource(Res.string.pilot_local_all), state.category == null, enabled = true) {
                    state = state.copy(category = null)
                }
                categories.forEach { value ->
                    ApfChoiceChip(pilotKindLabel(value), state.category == value, enabled = true) {
                        state = state.toggleCategory(value)
                    }
                }
            }
        }
            if (visible.isEmpty()) {
                ApfStatus(stringResource(Res.string.pilot_local_empty))
            } else {
            visible.forEach { item ->
                ApfListEntry(item.name,
                    listOfNotNull(pilotKindLabel(item.category), item.zoneName).joinToString(" · "),
                    enabled = true,
                    modifier = Modifier.testTag("pilot:local-entry-${item.id}")) { state = state.copy(selectedId = item.id) }
            }
            }
        }
    }
}
