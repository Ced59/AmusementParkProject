package apf.mobile.presentation.features.explore.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.domain.SearchHit
import apf.mobile.domain.SearchTargetKind
import apf.mobile.presentation.designsystem.components.ApfListEntry
import apf.mobile.presentation.designsystem.components.ApfPanel
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * One global-search result (IMP-035). Parks open their public page,
 * standalone attractions open their dedicated page, park items open their
 * parent park's page; every other indexed kind (founders, operators,
 * manufacturers) is shown but deliberately not navigable — the app has no
 * page for it yet, and no fictitious parent is invented.
 */
@Composable
internal fun SearchHitRow(
    hit: SearchHit,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onOpenPark: (String) -> Unit,
    onOpenStandalone: (String) -> Unit,
) {
    val status = hit.parkStatus?.takeIf { hit.kind == SearchTargetKind.PARK }?.let { parkStatusWireLabel(it) }
    val subtitle = when (hit.kind) {
        SearchTargetKind.PARK_ITEM -> hit.parentParkName?.let { stringResource(Res.string.hit_in_park, it) }
            ?: hit.subtitle ?: hit.location
        else -> listOfNotNull(
            hit.location.takeIf { it.isNotBlank() },
            status,
            hit.subtitle?.takeIf { hit.location.isBlank() },
        ).joinToString(" · ")
    }
    when (hit.kind) {
        SearchTargetKind.PARK -> ApfListEntry(hit.title, subtitle, enabled, modifier) { onOpenPark(hit.id) }
        SearchTargetKind.STANDALONE -> ApfListEntry(hit.title, subtitle, enabled, modifier) { onOpenStandalone(hit.id) }
        SearchTargetKind.PARK_ITEM -> {
            val parent = hit.parentParkId
            if (parent != null) ApfListEntry(hit.title, subtitle, enabled, modifier) { onOpenPark(parent) }
            else DisplayOnlyRow(hit.title, subtitle, modifier)
        }
        SearchTargetKind.OTHER -> DisplayOnlyRow(hit.title, subtitle, modifier)
    }
}

@Composable
private fun DisplayOnlyRow(title: String, subtitle: String, modifier: Modifier = Modifier) {
    ApfPanel(modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle.isNotBlank()) Text(subtitle, color = apfColors.muted)
        }
    }
}
