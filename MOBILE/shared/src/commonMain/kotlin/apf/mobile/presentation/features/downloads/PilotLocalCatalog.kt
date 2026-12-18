package apf.mobile.presentation.features.downloads

import apf.mobile.application.OfflineLocalItem
import apf.mobile.application.OfflineParkSummary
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
internal fun PilotLocalCatalog(summary: OfflineParkSummary) {
    var query by remember(summary.parkId, summary.expiresAtUtc) { mutableStateOf("") }
    var category by remember(summary.parkId, summary.expiresAtUtc) { mutableStateOf<String?>(null) }
    var selected by remember(summary.parkId, summary.expiresAtUtc) { mutableStateOf<OfflineLocalItem?>(null) }
    val categories = remember(summary.items) { summary.items.map { it.category }.distinct().sorted() }
    val visible = summary.items.filter { item ->
        (category == null || item.category == category) &&
            (query.isBlank() || item.name.contains(query.trim(), ignoreCase = true) ||
                item.zoneName?.contains(query.trim(), ignoreCase = true) == true)
    }
    Column(Modifier.testTag("pilot:local-catalog"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ApfField(query, { query = it }, stringResource(Res.string.pilot_local_search), enabled = true,
            modifier = Modifier.testTag("pilot:local-search"))
        if (categories.size > 1) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ApfChoiceChip(stringResource(Res.string.pilot_local_all), category == null, enabled = true) {
                    category = null
                }
                categories.forEach { value ->
                    ApfChoiceChip(pilotKindLabel(value), category == value, enabled = true) {
                        category = if (category == value) null else value
                    }
                }
            }
        }
        selected?.let { item ->
            AlertDialog(
                onDismissRequest = { selected = null },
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
                    }
                },
                confirmButton = {
                    ApfAction(stringResource(Res.string.pilot_local_close), true, { selected = null },
                        primary = false, modifier = Modifier.testTag("pilot:local-close"))
                })
        }
        if (visible.isEmpty()) {
            ApfStatus(stringResource(Res.string.pilot_local_empty))
        } else {
            visible.forEach { item ->
                ApfListEntry(item.name,
                    listOfNotNull(pilotKindLabel(item.category), item.zoneName).joinToString(" · "),
                    enabled = true,
                    modifier = Modifier.testTag("pilot:local-entry-${item.id}")) { selected = item }
            }
        }
    }
}
