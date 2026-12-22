package apf.mobile.presentation.features.visit

import apf.mobile.domain.VisitSessionState
import apf.mobile.presentation.designsystem.components.ApfAction
import apf.mobile.presentation.designsystem.theme.*
import apf.mobile.resources.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource

/**
 * Contextual session resume bar (IMP-028, UX-NAV-01): rendered by the
 * shell above the bottom navigation on the destinations that have neither
 * the home dashboard card nor the full session panel (Explorer today), so
 * an open visit stays one gesture away everywhere without ever stacking a
 * second bar over a surface that already shows the session. It renders
 * nothing when no session is open. The bar only navigates: it never
 * creates, pauses or ends the session, and navigating with it preserves
 * the current destination's scroll and selection (shell state only).
 */
@Composable
internal fun VisitResumeBar(holder: VisitDashboardStateHolder, onOpenVisit: () -> Unit) {
    val sessionHolder = holder.sessionHolder ?: return
    val state by sessionHolder.state.collectAsState()
    val session = state.session ?: return
    val p = apfColors
    Surface(color = p.panel, contentColor = p.ink, modifier = Modifier.testTag("visit:resume-bar")) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(color = p.line)
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(holder.parkName, style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(when (session.state) {
                        VisitSessionState.DRAFT -> Res.string.visit_state_draft
                        VisitSessionState.ACTIVE -> Res.string.visit_state_active
                        VisitSessionState.PAUSED -> Res.string.visit_state_paused
                        VisitSessionState.FINISHED -> Res.string.visit_state_finished
                    }), style = MaterialTheme.typography.bodySmall)
                }
                ApfAction(stringResource(Res.string.visit_open), true, onOpenVisit,
                    modifier = Modifier.testTag("visit:resume-open"))
            }
        }
    }
}
