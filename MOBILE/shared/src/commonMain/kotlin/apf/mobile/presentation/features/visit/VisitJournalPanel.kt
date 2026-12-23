package apf.mobile.presentation.features.visit

import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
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
 * Day journal of the open local visit session (IMP-030, UX-VIS-11 /
 * MOB-VIS-05): the chronological timeline of every committed entry, with
 * its local time and its explicit type label, the ride counter kept
 * distinct from the total entry count (a meal, a show, a shop visit or a
 * service is never a ride, MOB-VIS-04), and the two corrections of an
 * erroneous entry — correct its local time, or delete it after an
 * explicit confirmation. Everything shown comes from the holder state,
 * which only ever reflects entries the port has committed: after a
 * correction and a restart, this timeline and the counters agree with
 * the stored journal because both are read back from it. Fully local and
 * offline; the list is the screen-reader accessible surface.
 */
@Composable
internal fun VisitJournalPanel(holder: VisitSessionStateHolder) {
    val state by holder.state.collectAsState()
    if (state.session == null) return
    var pendingDelete by remember { mutableStateOf<VisitJournalEntry?>(null) }
    var pendingEdit by remember { mutableStateOf<VisitJournalEntry?>(null) }
    ApfPanel(Modifier.testTag("visit:journal")) {
        ApfHeading(stringResource(Res.string.visit_journal_title))
        if (state.entryCount > 0) {
            Text(stringResource(Res.string.visit_rides_count, state.rideCount),
                modifier = Modifier.testTag("visit:journal-rides-count"))
            Text(stringResource(Res.string.visit_journal_entries_count, state.entryCount),
                modifier = Modifier.testTag("visit:journal-entries-count"))
        } else {
            ApfStatus(stringResource(Res.string.visit_journal_empty))
        }
        state.entries.forEach { entry ->
            Column(Modifier.testTag("visit:journal-entry-${entry.id}"),
                verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("${holder.localTimeOf(entry)} · ${entry.itemName}",
                    style = MaterialTheme.typography.titleSmall)
                Text(stringResource(when (entry.kind) {
                    VisitEntryKind.RIDE -> Res.string.visit_entry_kind_ride
                    VisitEntryKind.SHOW -> Res.string.visit_entry_kind_show
                    VisitEntryKind.MEAL -> Res.string.visit_entry_kind_meal
                    VisitEntryKind.SHOP -> Res.string.visit_entry_kind_shop
                    VisitEntryKind.SERVICE -> Res.string.visit_entry_kind_service
                }))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApfAction(stringResource(Res.string.visit_entry_edit_time), !state.busy,
                        { pendingEdit = entry }, primary = false,
                        modifier = Modifier.testTag("visit:journal-edit-${entry.id}"))
                    ApfAction(stringResource(Res.string.visit_entry_delete), !state.busy,
                        { pendingDelete = entry }, primary = false,
                        modifier = Modifier.testTag("visit:journal-delete-${entry.id}"))
                }
            }
        }
        if (state.correctionInFuture) {
            ApfStatus(stringResource(Res.string.visit_entry_edit_future))
        } else if (state.failed) {
            ApfStatus(stringResource(Res.string.visit_entry_failed))
        }
    }
    pendingDelete?.let { entry ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            modifier = Modifier.testTag("visit:journal-delete-confirm"),
            title = { Text(stringResource(Res.string.visit_entry_delete)) },
            text = { Text(stringResource(Res.string.visit_entry_delete_text, entry.itemName)) },
            confirmButton = {
                ApfAction(stringResource(Res.string.visit_entry_delete), true, {
                    pendingDelete = null
                    holder.removeEntry(entry.id)
                }, modifier = Modifier.testTag("visit:journal-delete-confirm-action"))
            },
            dismissButton = {
                ApfAction(stringResource(Res.string.visit_entry_cancel), true,
                    { pendingDelete = null }, primary = false,
                    modifier = Modifier.testTag("visit:journal-delete-cancel"))
            })
    }
    pendingEdit?.let { entry ->
        val localTime = holder.localTimeOf(entry)
        var hour by remember(entry.id, localTime) { mutableStateOf(localTime.substring(0, 2)) }
        var minute by remember(entry.id, localTime) { mutableStateOf(localTime.substring(3, 5)) }
        var invalid by remember(entry.id) { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { pendingEdit = null },
            modifier = Modifier.testTag("visit:journal-edit-dialog"),
            title = { Text(stringResource(Res.string.visit_entry_edit_time)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(entry.itemName)
                    ApfField(hour, { hour = it }, stringResource(Res.string.visit_entry_edit_hour),
                        enabled = true, modifier = Modifier.testTag("visit:journal-edit-hour"))
                    ApfField(minute, { minute = it }, stringResource(Res.string.visit_entry_edit_minute),
                        enabled = true, modifier = Modifier.testTag("visit:journal-edit-minute"))
                    if (invalid) ApfStatus(stringResource(Res.string.visit_entry_edit_invalid))
                }
            },
            confirmButton = {
                ApfAction(stringResource(Res.string.visit_entry_edit_save), true, {
                    val parsedHour = hour.toIntOrNull()
                    val parsedMinute = minute.toIntOrNull()
                    if (parsedHour == null || parsedMinute == null ||
                        parsedHour !in 0..23 || parsedMinute !in 0..59) {
                        invalid = true
                    } else {
                        pendingEdit = null
                        holder.correctEntryTime(entry.id, parsedHour, parsedMinute)
                    }
                }, modifier = Modifier.testTag("visit:journal-edit-confirm"))
            },
            dismissButton = {
                ApfAction(stringResource(Res.string.visit_entry_cancel), true,
                    { pendingEdit = null }, primary = false,
                    modifier = Modifier.testTag("visit:journal-edit-cancel"))
            })
    }
}
