package apf.mobile.presentation.features.downloads

import apf.mobile.application.*
import apf.mobile.domain.VisitSession
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import apf.mobile.presentation.features.visit.VisitSessionStateHolder
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*
import kotlin.time.Instant

class PilotInstalledStateHolderTest {
    @Test fun exactSelectionAndCleanupRequireFreshConfirmation() = runTest {
        val port = Port()
        val holder = PilotInstalledStateHolder(port, this)
        holder.open()
        holder.confirmRemoval()
        assertEquals(0, port.opens + port.removals)
        holder.refresh()
        assertSame(port.initial, holder.state.value.installed)
        holder.open()
        assertEquals(port.summary, holder.state.value.summary)
        assertNull(holder.state.value.installed)
        holder.open()
        assertEquals(1, port.opens)
        holder.refresh()
        assertNull(holder.state.value.summary)
        holder.requestRemoval()
        holder.cancelRemoval()
        holder.confirmRemoval()
        assertEquals(0, port.removals)
        holder.requestRemoval()
        holder.confirmRemoval()
        assertEquals(1, port.removals)
        assertTrue(assertNotNull(holder.state.value.installed).cleanupPending)
        holder.open()
        holder.confirmRemoval()
        assertEquals(1, port.opens)
        assertEquals(1, port.removals)
        holder.requestRemoval()
        holder.confirmRemoval()
        assertEquals(2, port.removals)
        assertNull(holder.state.value.installed)
        assertEquals(PilotUiStatus.REMOVED, holder.state.value.status)
        holder.close()
    }

    @Test fun failedRefreshDoesNotHidePendingCleanupAndCloseClearsSelection() = runTest {
        val port = Port()
        val holder = PilotInstalledStateHolder(port, this)
        holder.refresh()
        holder.requestRemoval()
        port.failRead = true
        holder.confirmRemoval()
        assertEquals(PilotUiStatus.CLEANUP_PENDING, holder.state.value.status)
        assertNull(holder.state.value.installed)
        assertFalse(holder.state.value.busy)
        holder.refresh()
        assertEquals(PilotUiStatus.CLEANUP_PENDING, holder.state.value.status)
        assertNull(holder.state.value.installed)
        holder.requestRemoval()
        holder.confirmRemoval()
        assertEquals(1, port.removals)
        port.failRead = false
        holder.refresh()
        assertTrue(assertNotNull(holder.state.value.installed).cleanupPending)
        port.returnReadError = true
        holder.refresh()
        assertEquals(PilotUiStatus.CLEANUP_PENDING, holder.state.value.status)
        assertNull(holder.state.value.installed)
        port.returnReadError = false
        holder.refresh()
        assertTrue(assertNotNull(holder.state.value.installed).cleanupPending)
        holder.close()
        holder.refresh()
        holder.requestRemoval()
        holder.confirmRemoval()
        assertEquals(PilotInstalledUiState(), holder.state.value)
        assertEquals(1, port.removals)
    }

    @Test fun visitHolderRecoversExistingSessionWithNoPackSummary() = runTest {
        // Finding IMP-027 review: an existing session is recoverable from
        // the downloads surface alone — no refresh/open of any pack (opens
        // stays 0, summary stays null), and no start is issued. Since
        // IMP-028 the shared visit holder is created once by the shell
        // dashboard holder and handed in; this screen only consumes it,
        // and closing this holder must not close the shared session holder.
        val visits = Visits()
        val port = Port(visits)
        val visitHolder = VisitSessionStateHolder(visits, VisitTarget.park(port.parkId), this)
        val holder = PilotInstalledStateHolder(port, this, visitHolder)
        assertSame(visitHolder, holder.visitHolder)
        assertNull(holder.state.value.summary)
        visitHolder.load()
        assertEquals(visits.session, visitHolder.state.value.session)
        assertEquals(0, visits.starts)
        assertEquals(0, port.opens)
        assertNull(holder.state.value.summary)
        visitHolder.pause()
        assertEquals(VisitSessionState.PAUSED, visitHolder.state.value.session?.state)
        assertEquals(0, visits.starts)
        holder.close()
        // The shell-owned session holder survives this screen's close.
        visitHolder.resume()
        assertEquals(VisitSessionState.ACTIVE, visitHolder.state.value.session?.state)
        visitHolder.close()
        // Without a visit holder handed in, there is none to consume.
        val withoutVisits = PilotInstalledStateHolder(Port(), this)
        assertNull(withoutVisits.visitHolder)
        withoutVisits.close()
    }

    private class Visits : VisitSessions {
        var starts = 0
        var session: VisitSession? = VisitSession(
            "11111111-2222-3333-4444-555555555555", VisitTarget.park("fixture"),
            VisitSessionState.ACTIVE, "2026-12-19", "Europe/Paris",
            Instant.parse("2026-12-19T09:00:00Z"), Instant.parse("2026-12-19T09:00:00Z"),
            startedAtUtc = Instant.parse("2026-12-19T09:00:00Z"))
        override suspend fun current(): CatalogResult<VisitSession?> = CatalogResult.Data(session)
        override suspend fun start(target: VisitTarget): CatalogResult<VisitSession> {
            starts++
            return CatalogResult.Data(assertNotNull(session))
        }
        override suspend fun pause(sessionId: String): CatalogResult<VisitSession> = move(VisitSessionState.PAUSED)
        override suspend fun resume(sessionId: String): CatalogResult<VisitSession> = move(VisitSessionState.ACTIVE)
        override suspend fun finish(sessionId: String): CatalogResult<VisitSession> = move(VisitSessionState.FINISHED)
        override suspend fun recordEntry(sessionId: String, itemId: String, itemName: String,
                                         kind: apf.mobile.domain.VisitEntryKind,
                                         gestureId: String): CatalogResult<apf.mobile.domain.VisitJournalEntry> =
            CatalogResult.InvalidResponse
        override suspend fun removeEntry(entryId: String): CatalogResult<apf.mobile.domain.VisitJournalEntry> =
            CatalogResult.InvalidResponse
        override suspend fun correctEntryTime(entryId: String, hour: Int,
                                              minute: Int): apf.mobile.application.VisitCorrectionResult =
            apf.mobile.application.VisitCorrectionResult.Refused
        override suspend fun entries(sessionId: String): CatalogResult<List<apf.mobile.domain.VisitJournalEntry>> =
            CatalogResult.Data(emptyList())
        override fun localUtcOffsetMinutesAt(instant: Instant): Int = 60
        override fun now(): Instant = Instant.parse("2026-12-19T09:00:00Z")
        override suspend fun reopen(sessionId: String): CatalogResult<VisitSession> =
            move(VisitSessionState.ACTIVE)
        override suspend fun finishedSessions(): CatalogResult<List<VisitSession>> =
            CatalogResult.Data(listOfNotNull(session?.takeIf { it.state == VisitSessionState.FINISHED }))
        private fun move(next: VisitSessionState): CatalogResult<VisitSession> {
            val moved = assertNotNull(session).transitionTo(next, Instant.parse("2026-12-19T10:00:00Z"))
            session = moved
            return CatalogResult.Data(assertNotNull(moved))
        }
    }

    private class Port(override val visitSessions: VisitSessions? = null) : OfflineDownloads {
        override val parkId = "fixture"
        override val parkName = "Fixture"
        val initial = OfflineInstalledCopy("fr", "2027-01-01T00:00:00Z", true)
        val summary = OfflineParkSummary(parkId, parkName, "fr", initial.expiresAtUtc, 1, 2,
            zones = listOf("Zone A"),
            items = listOf(
                OfflineLocalItem("i1", "Coaster", "Zone A", "attraction", "coaster", true),
                OfflineLocalItem("i2", "Snack", null, "restaurant", "snack", false)))
        var opens = 0
        var removals = 0
        var failRead = false
        var returnReadError = false
        private var installed: OfflineInstalledCopy? = initial
        override suspend fun inspect(): CatalogResult<OfflineDownloadOffer?> = CatalogResult.InvalidResponse
        override suspend fun download(offer: OfflineDownloadOffer, allowMetered: Boolean,
                                      progress: (OfflineDownloadProgress) -> Unit): CatalogResult<Unit> = CatalogResult.InvalidResponse
        override suspend fun installed(): CatalogResult<OfflineInstalledCopy?> {
            check(!failRead)
            if (returnReadError) return CatalogResult.InvalidResponse
            return CatalogResult.Data(installed)
        }
        override suspend fun openInstalled(confirmed: OfflineInstalledCopy): CatalogResult<OfflineParkSummary> {
            assertSame(installed, confirmed)
            opens++
            return CatalogResult.Data(summary)
        }
        override suspend fun remove(confirmed: OfflineInstalledCopy): CatalogResult<Boolean> {
            assertSame(installed, confirmed)
            removals++
            installed = if (confirmed.cleanupPending) null else OfflineInstalledCopy("fr", "", false, true)
            return CatalogResult.Data(installed != null)
        }
    }
}
