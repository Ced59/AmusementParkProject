package apf.mobile.presentation.features.visit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitSessionState
import apf.mobile.presentation.designsystem.components.ApfChipTone
import apf.mobile.presentation.designsystem.components.ApfTagChip
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Train 0.3 lot 2 dressing helpers shared by the visit surfaces
 * (session panel, home dashboard, journal, recap and logbook): the
 * session state as the mockups' coloured tag chip, and one journal
 * line as time — name — kind tag. Pure presentation: labels are the
 * existing localized strings, tones are decoration mapped per kind
 * (ride sky, show coral, meal sun, shop mint, service neutral, as in
 * the mockups' colour coding), and the state chip keeps the polite
 * live region the plain status text had.
 */
@Composable
internal fun VisitStateChip(state: VisitSessionState) {
    val (text, tone) = when (state) {
        VisitSessionState.DRAFT -> stringResource(Res.string.visit_state_draft) to ApfChipTone.SKY
        VisitSessionState.ACTIVE -> stringResource(Res.string.visit_state_active) to ApfChipTone.MINT
        VisitSessionState.PAUSED -> stringResource(Res.string.visit_state_paused) to ApfChipTone.SUN
        VisitSessionState.FINISHED -> stringResource(Res.string.visit_state_finished) to ApfChipTone.NEUTRAL
    }
    ApfTagChip(text, tone, liveRegion = true)
}

@Composable
internal fun visitKindTone(kind: VisitEntryKind): ApfChipTone = when (kind) {
    VisitEntryKind.RIDE -> ApfChipTone.SKY
    VisitEntryKind.SHOW -> ApfChipTone.CORAL
    VisitEntryKind.MEAL -> ApfChipTone.SUN
    VisitEntryKind.SHOP -> ApfChipTone.MINT
    VisitEntryKind.SERVICE -> ApfChipTone.NEUTRAL
}

@Composable
internal fun visitKindLabel(kind: VisitEntryKind): String = stringResource(when (kind) {
    VisitEntryKind.RIDE -> Res.string.visit_entry_kind_ride
    VisitEntryKind.SHOW -> Res.string.visit_entry_kind_show
    VisitEntryKind.MEAL -> Res.string.visit_entry_kind_meal
    VisitEntryKind.SHOP -> Res.string.visit_entry_kind_shop
    VisitEntryKind.SERVICE -> Res.string.visit_entry_kind_service
})

/** One journal line: Fredoka local time in the sky ink, the item name
 * in heavy body text, and the kind tag. Read-only — the journal panel
 * adds its correction actions below the line, the logbook never does.
 * At narrow widths the kind tag stacks under the time/name line: the
 * unweighted tag is measured before the weighted name, so a long
 * localized tag at 200% text scaling could otherwise starve the
 * recorded item's name out of the row (Codex review, PR #1591). */
@Composable
internal fun VisitEntryRow(time: String, name: String, kind: VisitEntryKind, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        if (maxWidth < 300.dp) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(time, style = MaterialTheme.typography.labelLarge,
                        color = apfColors.timeInk, modifier = Modifier.width(44.dp))
                    Text(name, style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                }
                ApfTagChip(visitKindLabel(kind), visitKindTone(kind))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(time, style = MaterialTheme.typography.labelLarge,
                    color = apfColors.timeInk, modifier = Modifier.width(44.dp))
                Text(name, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                ApfTagChip(visitKindLabel(kind), visitKindTone(kind))
            }
        }
    }
}
