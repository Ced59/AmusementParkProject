package apf.mobile.presentation.features.visit

import apf.mobile.application.VisitStorageBlockReason
import apf.mobile.domain.VisitRecap
import apf.mobile.domain.VisitSession
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/**
 * Train 0.3 lot 3: the home visit slot shows exactly one real surface.
 * The split is a pure derivation over the two states the surfaces
 * already read — these tests pin the three owner-visible cases (a
 * visit exists → the dashboard alone; a park is installed → the start
 * entry; no park → the install entry) and the states in which Home
 * must announce nothing rather than guess.
 */
class VisitHomeSectionTest {
    private fun session(state: VisitSessionState): VisitSession = VisitSession(
        "11111111-2222-3333-4444-555555555555", VisitTarget.park("le-fleury"), state,
        "2026-12-22", "Europe/Paris",
        Instant.parse("2026-12-22T09:00:00Z"), Instant.parse("2026-12-22T09:00:00Z"),
        startedAtUtc = if (state == VisitSessionState.DRAFT) null
            else Instant.parse("2026-12-22T09:00:00Z"),
        finishedAtUtc = if (state == VisitSessionState.FINISHED)
            Instant.parse("2026-12-22T18:00:00Z") else null)

    private fun dashboard(packState: VisitPackState, packLoaded: Boolean = true) =
        VisitDashboardUiState(
            packState = packState,
            packExpiresAtUtc = if (packState == VisitPackState.READY) "2027-01-01T00:00:00Z" else null,
            packLoaded = packLoaded)

    @Test fun openSessionLeavesHomeToTheDashboard() {
        val state = VisitSessionUiState(session = session(VisitSessionState.ACTIVE), loaded = true)
        assertEquals(VisitHomeSection.DASHBOARD, visitHomeSection(state, dashboard(VisitPackState.READY)))
    }

    @Test fun draftSessionLeavesHomeToTheDashboard() {
        // A recovered draft is resumed from the dashboard's own start
        // action; the entry panel must not offer a second start.
        val state = VisitSessionUiState(session = session(VisitSessionState.DRAFT), loaded = true)
        assertEquals(VisitHomeSection.DASHBOARD, visitHomeSection(state, dashboard(VisitPackState.READY)))
    }

    @Test fun failedSessionLoadLeavesHomeToTheDashboard() {
        val state = VisitSessionUiState(loaded = true, failed = true)
        assertEquals(VisitHomeSection.DASHBOARD, visitHomeSection(state, dashboard(VisitPackState.READY)))
    }

    @Test fun freshRecapLeavesHomeToTheDashboard() {
        val finished = session(VisitSessionState.FINISHED)
        val state = VisitSessionUiState(loaded = true, recap = VisitRecap.of(finished, emptyList()))
        assertEquals(VisitHomeSection.DASHBOARD, visitHomeSection(state, dashboard(VisitPackState.READY)))
    }

    @Test fun blockedStorageOffersNoStartFromHome() {
        // IMP-032: while the visit storage is protected, every start
        // would refuse; Home shows neither the dashboard card nor a
        // start offer — the explanation lives on the session surfaces.
        val state = VisitSessionUiState(
            loaded = true, storageBlockReason = VisitStorageBlockReason.DAMAGED)
        assertEquals(VisitHomeSection.DASHBOARD, visitHomeSection(state, dashboard(VisitPackState.READY)))
    }

    @Test fun installedParkOffersTheStartEntry() {
        val state = VisitSessionUiState(loaded = true)
        assertEquals(VisitHomeSection.START, visitHomeSection(state, dashboard(VisitPackState.READY)))
    }

    @Test fun noParkInstalledOffersTheInstallEntry() {
        val state = VisitSessionUiState(loaded = true)
        assertEquals(VisitHomeSection.INSTALL, visitHomeSection(state, dashboard(VisitPackState.ABSENT)))
    }

    @Test fun unusableCopyOffersTheInstallEntry() {
        // An expired or withdrawn copy cannot open the local
        // catalogue, so no start may be offered: installing (again)
        // through the explorer is the only real path.
        val state = VisitSessionUiState(loaded = true)
        assertEquals(VisitHomeSection.INSTALL, visitHomeSection(state, dashboard(VisitPackState.UNAVAILABLE)))
    }

    @Test fun unreadStatesShowNothing() {
        // Session not read yet: a visit may well exist — guess nothing.
        assertEquals(VisitHomeSection.NONE,
            visitHomeSection(VisitSessionUiState(), dashboard(VisitPackState.READY)))
        // Pack not read yet: an installed park may well exist.
        assertEquals(VisitHomeSection.NONE,
            visitHomeSection(VisitSessionUiState(loaded = true),
                dashboard(VisitPackState.UNKNOWN, packLoaded = false)))
        assertEquals(VisitHomeSection.NONE,
            visitHomeSection(VisitSessionUiState(loaded = true), dashboard(VisitPackState.UNKNOWN)))
    }

    @Test fun noVisitPortShowsNothing() {
        // A composition without the visit port has no local page to
        // start from: offering a start would be a dead end.
        assertEquals(VisitHomeSection.NONE, visitHomeSection(null, dashboard(VisitPackState.READY)))
        assertEquals(VisitHomeSection.NONE, visitHomeSection(null, dashboard(VisitPackState.ABSENT)))
    }
}
