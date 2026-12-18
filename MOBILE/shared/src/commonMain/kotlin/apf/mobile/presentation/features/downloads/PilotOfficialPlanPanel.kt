package apf.mobile.presentation.features.downloads

import apf.mobile.presentation.designsystem.components.*
import apf.mobile.resources.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource

/** IMP-025 official-plan reader surface. The Essential pack carries no
 * plan and no plan rights (outside DEC-019), so this shows the explicit
 * rights-absent fallback: nothing is downloaded or displayed, no GPS is
 * overlaid, and the marker map / list stay the equivalent. When an
 * authorized plan exists, [PilotOfficialPlanState] gates its display. */
@Composable
internal fun PilotOfficialPlanPanel(onShowMap: () -> Unit, onShowList: () -> Unit) {
    val availability = PilotOfficialPlanState.availability(null)
    Column(
        Modifier.testTag("pilot:official-plan"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(Res.string.pilot_plan_title),
            style = MaterialTheme.typography.titleMedium,
        )
        if (availability == PilotPlanAvailability.RightsAbsent) {
            ApfStatus(stringResource(Res.string.pilot_plan_rights_absent))
            Text(stringResource(Res.string.pilot_plan_fallback))
            Text(stringResource(Res.string.pilot_plan_no_gps))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ApfAction(
                stringResource(Res.string.pilot_map), true, onShowMap,
                primary = false, modifier = Modifier.testTag("pilot:plan-show-map"),
            )
            ApfAction(
                stringResource(Res.string.pilot_list), true, onShowList,
                primary = false, modifier = Modifier.testTag("pilot:plan-show-list"),
            )
        }
    }
}
