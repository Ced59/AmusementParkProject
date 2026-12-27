package apf.mobile.presentation.features.visit

import apf.mobile.application.CatalogResult
import apf.mobile.application.VisitCorrectionResult
import apf.mobile.application.VisitSessions
import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
import apf.mobile.domain.VisitLocalDate
import apf.mobile.domain.VisitRecap
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * State holder for the local visit session panel (IMP-027). Explicit taps
 * only: nothing here creates a session on load — [load] is a local read
 * that recovers the session persisted before a kill, without pack or
 * network. A second start tap while one is running, or while a session is
 * already shown, is ignored here and refused again by the port/store, so a
 * double tap cannot create two sessions (MOB-VIS-01).
 */
internal class VisitSessionStateHolder(
    private val sessions: VisitSessions,
    private val target: VisitTarget,
    private val scope: CoroutineScope,
    /** One fresh gesture ID per intentional entry tap (IMP-029/030).
     * Injected so tests prove that a replayed gesture is deduplicated
     * while two distinct gestures count two entries. */
    private val newGestureId: () -> String = { newVisitGestureId() },
) {
    private val mutable = MutableStateFlow(VisitSessionUiState())
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var closed = false

    private fun available() = !closed && scope.isActive && !state.value.busy

    fun load() {
        if (!available()) return
        // IMP-032: a blocked port (database not openable safely, data
        // preserved untouched) is a terminal explained state, not a
        // retryable failure: surface the reason once and never run a
        // read or an action against it.
        sessions.storageBlockReason()?.let { reason ->
            mutable.update { it.copy(storageBlockReason = reason, loaded = true, busy = false, failed = false) }
            return
        }
        val shown = state.value
        if (shown.loaded) {
            // Surface re-entry on an already recovered holder (IMP-031
            // review): the session read stays one-shot, but two things
            // must not go stale for the shell's lifetime —
            // today's local date is re-read from the port clock, so a
            // visit left open overnight raises the forgotten-visit
            // reminder when the user comes back the next day (the app
            // process may have survived the night); and a carnet read
            // that failed at load is retried, so a transient failure
            // cannot hide the logbook until process restart.
            mutable.update { it.copy(todayLocalDate = todayLocalDate()) }
            if (!shown.carnetLoaded) {
                mutable.update { it.copy(busy = true, failed = false) }
                execute { refreshCarnet() }
            }
            return
        }
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = sessions.current()) {
                is CatalogResult.Data -> {
                    mutable.update {
                        it.copy(session = result.value, loaded = true, failed = false,
                            todayLocalDate = todayLocalDate())
                    }
                    // IMP-031: the carnet of finished visits is part of
                    // the same local recovery — read at load so the
                    // logbook is consultable from the first screen,
                    // without any pack or network.
                    refreshCarnet()
                    // IMP-029/030: recover the committed journal entries
                    // of the restored session by local read only, so the
                    // timeline and counters after a kill reflect the
                    // stored journal exactly.
                    val restored = result.value
                    if (restored != null) {
                        when (val entryResult = sessions.entries(restored.id)) {
                            is CatalogResult.Data -> mutable.update { it.copy(entries = entryResult.value) }
                            // The session is recovered but its journal
                            // is not: clear `loaded` (the same rule as
                            // every other failed journal read) so the
                            // next load() retries the recovery instead
                            // of presenting an empty journal as complete
                            // (IMP-031 review).
                            else -> mutable.update { it.copy(failed = true, loaded = false) }
                        }
                    }
                }
                // A failed read does NOT latch `loaded` (IMP-028 review):
                // since IMP-028 this holder lives for the whole shell, so
                // a transient failure must stay retryable — any surface
                // calling load() again (on recomposition, on return) runs
                // the read again instead of the failure becoming permanent
                // until process death. `loaded` only ever means « a read
                // succeeded », which is also what gates the start action:
                // no start is offered on an unread store.
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    fun start() {
        // Double-tap guard: an active/paused session is already shown, or a
        // start is already running; the port would return the same session
        // anyway. A recovered draft is the one case start must still serve:
        // the tap explicitly activates that exact draft, never a new one.
        val shown = state.value.session
        if (!available() || (shown != null && shown.state != VisitSessionState.DRAFT)) return
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = sessions.start(target)) {
                is CatalogResult.Data -> mutable.update {
                    it.copy(session = result.value, loaded = true, failed = false, recap = null)
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    /**
     * Records one journal entry of [kind] for [itemId] (IMP-029 rides,
     * IMP-030 every locally recordable experience). Only an ACTIVE shown
     * session records: on a paused session the tap is refused here (the
     * panel shows the paused hint) and again by the port. The gesture ID
     * is generated once per call — one call is one intentional tap — and
     * the entry joins the state ONLY from the port result, after its
     * commit: a failure leaves the shown journal and counters untouched.
     */
    fun recordEntry(itemId: String, itemName: String, kind: VisitEntryKind) {
        val current = state.value.session ?: return
        if (!available() || current.state != VisitSessionState.ACTIVE) return
        val gestureId = newGestureId()
        mutable.update { it.copy(busy = true, failed = false, correctionInFuture = false) }
        execute {
            when (val result = sessions.recordEntry(current.id, itemId, itemName, kind, gestureId)) {
                is CatalogResult.Data -> mutable.update {
                    // A replayed gesture returns the already shown entry:
                    // never list it twice.
                    if (it.entries.any { entry -> entry.id == result.value.id }) it.copy(failed = false)
                    else it.copy(entries = it.entries + result.value, failed = false)
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    /** Undoes the latest recorded entry of [itemId], by its exact stored
     * ID (IMP-029): another entry of the same item, recorded earlier, is
     * never touched. « Latest » is read from the shown order, so the undo
     * is refused while the journal is not known to be in stored order
     * (`loaded` cleared by a failed post-correction reload): deleting on
     * a stale order could remove the wrong entry. */
    fun undoLastEntry(itemId: String) {
        val current = state.value.session ?: return
        val last = state.value.entriesOf(itemId).lastOrNull() ?: return
        if (!available() || !state.value.loaded || current.state != VisitSessionState.ACTIVE) return
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = sessions.removeEntry(last.id)) {
                is CatalogResult.Data -> mutable.update {
                    it.copy(entries = it.entries.filterNot { entry -> entry.id == result.value.id },
                        failed = false)
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    /**
     * Deletes exactly the journal entry [entryId] from the journal view
     * (IMP-030, MOB-VIS-05). The UI asks for an explicit confirmation
     * before calling this. The entry leaves the state ONLY from the port
     * result, after its durable deletion: a failure leaves the shown
     * journal and counters untouched. Correcting the journal of the open
     * session is allowed while it is ACTIVE or PAUSED; recording is not
     * (see [recordEntry]).
     */
    fun removeEntry(entryId: String) {
        val current = state.value.session ?: return
        if (!available() || current.state == VisitSessionState.FINISHED) return
        mutable.update { it.copy(busy = true, failed = false, correctionInFuture = false) }
        execute {
            when (val result = sessions.removeEntry(entryId)) {
                is CatalogResult.Data -> mutable.update {
                    it.copy(entries = it.entries.filterNot { entry -> entry.id == result.value.id },
                        failed = false)
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    /**
     * Corrects the time of the journal entry [entryId] to [hour]:[minute]
     * local wall time (IMP-030, MOB-VIS-05). After the port commits the
     * correction, the shown journal is RELOADED from the port instead of
     * being re-sorted locally: the stored order is (instant, insertion
     * row), and a local sort by instant alone can disagree with it on
     * entries tied at the same instant — [undoLastEntry] must target the
     * same entry before and after a restart. The future refusal is the
     * port's dedicated outcome: only it raises [VisitSessionUiState.correctionInFuture];
     * any other refusal (or a failed reload) is the generic failure and
     * never shows the future message.
     */
    fun correctEntryTime(entryId: String, hour: Int, minute: Int) {
        val current = state.value.session ?: return
        if (!available() || current.state == VisitSessionState.FINISHED) return
        mutable.update { it.copy(busy = true, failed = false, correctionInFuture = false) }
        execute {
            when (val result = sessions.correctEntryTime(entryId, hour, minute)) {
                is VisitCorrectionResult.Corrected -> {
                    when (val reloaded = sessions.entries(current.id)) {
                        is CatalogResult.Data -> mutable.update {
                            it.copy(entries = reloaded.value, failed = false,
                                correctionInFuture = false)
                        }
                        // The correction IS committed; only the reload
                        // failed. Keep the corrected entry in place, flag
                        // the generic failure, and clear `loaded`: the
                        // shown order may now be stale, so the next load()
                        // MUST retry the read instead of returning early
                        // (the IMP-028 rule — a transient failure never
                        // latches), and undoLastEntry refuses to act on
                        // the stale order until the stored journal has
                        // been recovered by that reload.
                        else -> mutable.update {
                            it.copy(entries = it.entries.map { entry ->
                                if (entry.id == result.entry.id) result.entry else entry
                            }, failed = true, correctionInFuture = false, loaded = false)
                        }
                    }
                }
                VisitCorrectionResult.InFuture -> mutable.update {
                    it.copy(failed = true, correctionInFuture = true)
                }
                VisitCorrectionResult.Refused -> mutable.update {
                    it.copy(failed = true, correctionInFuture = false)
                }
            }
        }
    }

    /** Local wall time `HH:MM` of [entry], from the port's clock offset —
     * the same source the port uses to convert a correction back, so the
     * shown time and the corrected time always agree. */
    fun localTimeOf(entry: VisitJournalEntry): String =
        VisitLocalDate.timeOfDay(entry.occurredAtUtc, sessions.localUtcOffsetMinutesAt(entry.occurredAtUtc))

    fun pause() = act(VisitSessionState.ACTIVE) { id -> sessions.pause(id) }
    fun resume() = act(VisitSessionState.PAUSED) { id -> sessions.resume(id) }

    /**
     * Explicit finish of the shown session (IMP-031, MOB-VIS-06): the
     * panel asks the user for an explicit confirmation BEFORE calling
     * this — finishing is a deliberate tap, never an automatic
     * transition. The committed journal is re-read first (see below);
     * when the port then commits the finish, the end-of-visit recap is
     * built from that committed session and journal, the open session
     * clears, and the carnet is re-read so the finished visit joins
     * the logbook at once.
     */
    fun finish() {
        val current = state.value.session ?: return
        if (!available() || (current.state != VisitSessionState.ACTIVE &&
                current.state != VisitSessionState.PAUSED)) return
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            // IMP-031 review: the recap is built ONLY from the journal
            // as committed, re-read here — never from the shown list,
            // which a failed recovery or post-reopen reload may have
            // left empty or incomplete. If that read fails, the finish
            // is NOT committed and the failure is flagged: the visit
            // stays open on the same surface and the user retries.
            when (val entryResult = sessions.entries(current.id)) {
                is CatalogResult.Data -> {
                    when (val result = sessions.finish(current.id)) {
                        is CatalogResult.Data -> {
                            val recap = VisitRecap.of(result.value, entryResult.value)
                            mutable.update {
                                it.copy(session = null, entries = emptyList(), recap = recap,
                                    carnetSession = null, carnetEntries = emptyList(),
                                    failed = false, todayLocalDate = todayLocalDate())
                            }
                            refreshCarnet()
                        }
                        else -> mutable.update { it.copy(failed = true) }
                    }
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    /** Dismisses the just-finished recap (the visit stays in the carnet). */
    fun dismissRecap() {
        if (closed) return
        mutable.update { it.copy(recap = null) }
    }

    /**
     * Reopens a FINISHED session (IMP-031) — from its recap or from the
     * carnet: the port returns the SAME session back to ACTIVE, and its
     * committed journal is reloaded, so the visit continues exactly
     * where it was finished. No new session is ever created here; the
     * port refuses while another session is open.
     */
    fun reopen(sessionId: String) {
        if (!available()) return
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = sessions.reopen(sessionId)) {
                is CatalogResult.Data -> {
                    mutable.update {
                        it.copy(session = result.value, recap = null, carnetSession = null,
                            carnetEntries = emptyList(), failed = false,
                            todayLocalDate = todayLocalDate())
                    }
                    when (val entryResult = sessions.entries(result.value.id)) {
                        is CatalogResult.Data -> mutable.update { it.copy(entries = entryResult.value) }
                        // The reopen IS committed; only the journal
                        // reload failed. Clear `loaded` (the same rule
                        // as the post-correction reload): the shown
                        // journal is empty or stale, so the next load()
                        // MUST retry the read instead of returning
                        // early — otherwise the entries stay lost and
                        // a later finish would build its recap from
                        // that incomplete list (IMP-031 review).
                        else -> mutable.update { it.copy(failed = true, loaded = false) }
                    }
                    refreshCarnet()
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    /** Opens the journal of the finished session [sessionId] in the
     * carnet (IMP-031): a local read only. The entries are consultation
     * data — the holder offers no correction or deletion path for them. */
    fun openCarnet(sessionId: String) {
        if (!available()) return
        val session = state.value.carnet.firstOrNull { it.id == sessionId } ?: return
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = sessions.entries(sessionId)) {
                is CatalogResult.Data -> mutable.update {
                    it.copy(carnetSession = session, carnetEntries = result.value, failed = false)
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    /** Closes the carnet journal consultation. */
    fun closeCarnet() {
        if (closed) return
        mutable.update { it.copy(carnetSession = null, carnetEntries = emptyList()) }
    }

    /** Re-reads the finished sessions of the carnet from the port. A
     * failed read flags the generic failure and keeps the last known
     * carnet; it never touches the open session or its journal. Only a
     * successful read raises [VisitSessionUiState.carnetLoaded], and a
     * failed read clears it again — including after a finish or a
     * reopen, where the kept list is known to be stale (it would omit
     * the just-finished visit, or still show the reopened one as
     * finished): while it stays false, the next load() retries this
     * read on its own (IMP-031 review). */
    private suspend fun refreshCarnet() {
        when (val result = sessions.finishedSessions()) {
            is CatalogResult.Data -> mutable.update {
                it.copy(carnet = result.value, carnetLoaded = true)
            }
            else -> mutable.update { it.copy(failed = true, carnetLoaded = false) }
        }
    }

    /** Today's local date from the port's injected clock — the same
     * clock that stamps sessions and entries, so the forgotten-visit
     * reminder compares the session's stored local day with the day of
     * that one clock, never with a second source. */
    private fun todayLocalDate(): String {
        val now = sessions.now()
        return VisitLocalDate.of(now, sessions.localUtcOffsetMinutesAt(now))
    }

    private fun act(vararg from: VisitSessionState,
                    action: suspend (String) -> CatalogResult<apf.mobile.domain.VisitSession>) {
        val current = state.value.session ?: return
        if (!available() || current.state !in from) return
        mutable.update { it.copy(busy = true, failed = false) }
        execute {
            when (val result = action(current.id)) {
                is CatalogResult.Data -> mutable.update {
                    if (result.value.state == VisitSessionState.FINISHED) {
                        it.copy(session = null, entries = emptyList(), failed = false)
                    } else {
                        it.copy(session = result.value, failed = false)
                    }
                }
                else -> mutable.update { it.copy(failed = true) }
            }
        }
    }

    private fun execute(block: suspend () -> Unit) {
        job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (!closed) mutable.update { it.copy(failed = true) }
            } finally {
                if (!closed) mutable.update { it.copy(busy = false) }
            }
        }
    }

    fun close() {
        closed = true
        job?.cancel()
        mutable.value = VisitSessionUiState()
    }
}

/** Fresh random gesture ID for one intentional entry tap (IMP-029/030). */
@OptIn(ExperimentalUuidApi::class)
internal fun newVisitGestureId(): String = Uuid.random().toString()
