package apf.mobile.presentation.features.visit

import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
import apf.mobile.domain.VisitRecap
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.resources.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.stringResource

/**
 * End-of-visit recap and anonymous local logbook (IMP-031, UX-VIS-12/13,
 * MOB-VIS-07, MOB-PASS-01).
 *
 * Two blocks, both fed only by what the port has committed:
 * - the recap of the visit the user has just finished: counts per entry
 *   kind with rides kept distinct (a meal is never a ride), the number of
 *   distinct items visited, the timeline in local time, and the visit
 *   duration ONLY when the session carries both its real start and real
 *   finish stamps — an unknown duration is omitted, never invented. The
 *   finished visit can be reopened from here (the same session, never a
 *   new one) or dismissed into the logbook.
 * - the logbook (carnet) of every finished visit, most recent first:
 *   each journal is consultable in READ-ONLY form — no correction, no
 *   deletion; reopening the visit is the only way back to editing — and
 *   each visit can be reopened from its row.
 *
 * The logbook lives only on this device: the panel says so plainly
 * (uninstalling the app or losing the device erases it, MOB-PASS-01).
 * Fully local and offline; with no recap and no finished visit, the
 * panel renders nothing at all.
 */
@Composable
internal fun VisitCarnetPanel(holder: VisitSessionStateHolder) {
    val state by holder.state.collectAsState()
    val recap = state.recap
    if (recap == null && state.carnet.isEmpty()) return
    ApfPanel(Modifier.testTag("visit:carnet")) {
        recap?.let { VisitRecapBlock(holder, it) }
        if (state.carnet.isNotEmpty()) {
            ApfHeading(stringResource(Res.string.visit_carnet_title))
            state.carnet.forEach { finished ->
                Column(Modifier.testTag("visit:carnet-entry-${finished.id}"),
                    verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(Res.string.visit_date, finished.localDate),
                        style = MaterialTheme.typography.titleSmall)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApfAction(stringResource(Res.string.visit_carnet_view), !state.busy,
                            { holder.openCarnet(finished.id) }, primary = false,
                            modifier = Modifier.testTag("visit:carnet-view-${finished.id}"))
                        ApfAction(stringResource(Res.string.visit_reopen), !state.busy,
                            { holder.reopen(finished.id) }, primary = false,
                            modifier = Modifier.testTag("visit:carnet-reopen-${finished.id}"))
                    }
                    if (state.carnetSession?.id == finished.id) {
                        if (state.carnetEntries.isEmpty()) {
                            ApfStatus(stringResource(Res.string.visit_journal_empty))
                        } else {
                            state.carnetEntries.forEach { entry ->
                                CarnetEntryRow(holder, entry)
                            }
                        }
                        ApfAction(stringResource(Res.string.visit_carnet_close), !state.busy,
                            holder::closeCarnet, primary = false,
                            modifier = Modifier.testTag("visit:carnet-close"))
                    }
                }
            }
        }
        // MOB-PASS-01: the logbook is local-only, and the user is told
        // what that means before they rely on it.
        ApfStatus(stringResource(Res.string.visit_local_only_warning))
        if (state.failed) ApfStatus(stringResource(Res.string.visit_failed))
    }
}

/** The recap block of the just-finished visit (IMP-031). Shared with
 * the home dashboard (IMP-031 review): finishing from Home renders
 * this same block there, so the end-of-visit summary and its reopen
 * action appear on the surface where the finish was confirmed. */
@Composable
internal fun VisitRecapBlock(holder: VisitSessionStateHolder, recap: VisitRecap) {
    val state by holder.state.collectAsState()
    ApfHeading(stringResource(Res.string.visit_recap_title))
    Text(stringResource(Res.string.visit_date, recap.session.localDate),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.testTag("visit:recap-date"))
    if (recap.totalEntries > 0) {
        Text(stringResource(Res.string.visit_journal_entries_count, recap.totalEntries),
            modifier = Modifier.testTag("visit:recap-entries-count"))
        Text(stringResource(Res.string.visit_rides_count, recap.rideCount),
            modifier = Modifier.testTag("visit:recap-rides-count"))
        VisitEntryKind.entries.forEach { kind ->
            val count = recap.countsByKind[kind] ?: 0
            if (count > 0) {
                Text(stringResource(Res.string.visit_recap_kind_count,
                    stringResource(when (kind) {
                        VisitEntryKind.RIDE -> Res.string.visit_entry_kind_ride
                        VisitEntryKind.SHOW -> Res.string.visit_entry_kind_show
                        VisitEntryKind.MEAL -> Res.string.visit_entry_kind_meal
                        VisitEntryKind.SHOP -> Res.string.visit_entry_kind_shop
                        VisitEntryKind.SERVICE -> Res.string.visit_entry_kind_service
                    }), count), modifier = Modifier.testTag("visit:recap-kind-${kind.stored}"))
            }
        }
        Text(stringResource(Res.string.visit_recap_distinct, recap.distinctItems),
            modifier = Modifier.testTag("visit:recap-distinct"))
    } else {
        ApfStatus(stringResource(Res.string.visit_journal_empty))
    }
    // MOB-VIS-07: the duration line exists only when the duration is
    // known (both real stamps present). Nothing replaces it otherwise.
    recap.duration?.let { duration ->
        val totalMinutes = duration.inWholeMinutes
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        Text(stringResource(Res.string.visit_recap_duration, when {
            hours > 0 && minutes > 0 -> stringResource(Res.string.visit_duration_hours_minutes, hours, minutes)
            hours > 0 -> stringResource(Res.string.visit_duration_hours, hours)
            else -> stringResource(Res.string.visit_duration_minutes, minutes)
        }), modifier = Modifier.testTag("visit:recap-duration"))
    }
    recap.entries.forEach { entry -> CarnetEntryRow(holder, entry) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ApfAction(stringResource(Res.string.visit_reopen), !state.busy,
            { holder.reopen(recap.session.id) }, primary = false,
            modifier = Modifier.testTag("visit:recap-reopen"))
        ApfAction(stringResource(Res.string.visit_recap_done), !state.busy,
            holder::dismissRecap, primary = false,
            modifier = Modifier.testTag("visit:recap-done"))
    }
}

/** One read-only journal line: local time, item name, kind label. No
 * action is ever offered on a finished journal (IMP-031 carnet rule). */
@Composable
private fun CarnetEntryRow(holder: VisitSessionStateHolder, entry: VisitJournalEntry) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("${holder.localTimeOf(entry)} · ${entry.itemName}",
            style = MaterialTheme.typography.titleSmall)
        Text(stringResource(when (entry.kind) {
            VisitEntryKind.RIDE -> Res.string.visit_entry_kind_ride
            VisitEntryKind.SHOW -> Res.string.visit_entry_kind_show
            VisitEntryKind.MEAL -> Res.string.visit_entry_kind_meal
            VisitEntryKind.SHOP -> Res.string.visit_entry_kind_shop
            VisitEntryKind.SERVICE -> Res.string.visit_entry_kind_service
        }))
    }
}
