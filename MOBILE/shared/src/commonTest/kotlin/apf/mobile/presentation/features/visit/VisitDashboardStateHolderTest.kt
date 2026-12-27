package apf.mobile.presentation.features.visit

import apf.mobile.application.*
import apf.mobile.domain.VisitSession
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import kotlinx.coroutines.test.runTest
import kotlin.test.*
import kotlin.time.Instant

class VisitDashboardStateHolderTest {
    private class Visits : VisitSessions {
        var starts = 0
        var session: VisitSession? = null
        override suspend fun current(): CatalogResult<VisitSession?> = CatalogResult.Data(session)
        override suspend fun start(target: VisitTarget): CatalogResult<VisitSession> {
            starts++
            val created = VisitSession(
                "11111111-2222-3333-4444-555555555555", target, VisitSessionState.ACTIVE,
                "2026-12-22", "Europe/Paris",
                Instant.parse("2026-12-22T09:00:00Z"), Instant.parse("2026-12-22T09:00:00Z"),
                startedAtUtc = Instant.parse("2026-12-22T09:00:00Z"))
            session = created
            return CatalogResult.Data(created)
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
        override fun now(): Instant = Instant.parse("2026-12-22T09:00:00Z")
        override suspend fun reopen(sessionId: String): CatalogResult<VisitSession> =
            move(VisitSessionState.ACTIVE)
        override suspend fun finishedSessions(): CatalogResult<List<VisitSession>> =
            CatalogResult.Data(listOfNotNull(session?.takeIf { it.state == VisitSessionState.FINISHED }))
        private fun move(next: VisitSessionState): CatalogResult<VisitSession> {
            val moved = assertNotNull(session).transitionTo(next, Instant.parse("2026-12-22T10:00:00Z"))
            session = moved
            return CatalogResult.Data(assertNotNull(moved))
        }
    }

    private class Port(
        override val visitSessions: VisitSessions? = null,
        var copy: OfflineInstalledCopy? = OfflineInstalledCopy("fr", "2027-01-01T00:00:00Z", true),
    ) : OfflineDownloads {
        override val parkId = "le-fleury"
        override val parkName = "Le Fleury"
        var installedReads = 0
        override suspend fun inspect(): CatalogResult<OfflineDownloadOffer?> = CatalogResult.InvalidResponse
        override suspend fun download(offer: OfflineDownloadOffer, allowMetered: Boolean,
                                      progress: (OfflineDownloadProgress) -> Unit): CatalogResult<Unit> =
            CatalogResult.InvalidResponse
        override suspend fun installed(): CatalogResult<OfflineInstalledCopy?> {
            installedReads++
            return CatalogResult.Data(copy)
        }
        override suspend fun openInstalled(confirmed: OfflineInstalledCopy): CatalogResult<OfflineParkSummary> =
            CatalogResult.InvalidResponse
        override suspend fun remove(confirmed: OfflineInstalledCopy): CatalogResult<Boolean> =
            CatalogResult.InvalidResponse
    }

    @Test fun shellLoadRecoversSessionAfterKillAndReadsPackStateOnce() = runTest {
        // MOB-APP-02: a fresh dashboard holder over the same ports (the
        // process-death case) shows the persisted session and the pack
        // state without creating anything and without opening the pack.
        val visits = Visits()
        visits.start(VisitTarget.park("le-fleury"))
        assertEquals(1, visits.starts)
        val port = Port(visits)
        val dashboard = VisitDashboardStateHolder(port, this)
        assertEquals("Le Fleury", dashboard.parkName)
        val sessionHolder = assertNotNull(dashboard.sessionHolder)
        dashboard.load()
        assertEquals(visits.session, sessionHolder.state.value.session)
        assertEquals(VisitSessionState.ACTIVE, sessionHolder.state.value.session?.state)
        assertEquals(1, visits.starts)
        assertEquals(VisitPackState.READY, dashboard.state.value.packState)
        assertEquals("2027-01-01T00:00:00Z", dashboard.state.value.packExpiresAtUtc)
        assertTrue(dashboard.state.value.packLoaded)
        // Loading again is a no-op for the pack read: one local read.
        dashboard.load()
        assertEquals(1, port.installedReads)
        dashboard.close()
    }

    @Test fun refreshPackPicksUpDownloadAndRemovalDuringShellLifetime() = runTest {
        // IMP-028 review: load() reads the pack once, but the pack can
        // change while the shell lives — refreshPack() (called whenever
        // the dashboard becomes visible again) must pick the change up.
        val port = Port(copy = null)
        val dashboard = VisitDashboardStateHolder(port, this)
        dashboard.load()
        assertEquals(VisitPackState.ABSENT, dashboard.state.value.packState)
        assertEquals(1, port.installedReads)
        // Download completed elsewhere in the shell.
        port.copy = OfflineInstalledCopy("fr", "2027-01-01T00:00:00Z", true)
        dashboard.refreshPack()
        assertEquals(VisitPackState.READY, dashboard.state.value.packState)
        assertEquals("2027-01-01T00:00:00Z", dashboard.state.value.packExpiresAtUtc)
        assertEquals(2, port.installedReads)
        // Plain load() still never re-reads: its one-shot contract stands.
        dashboard.load()
        assertEquals(2, port.installedReads)
        // Removal is picked up the same way.
        port.copy = null
        dashboard.refreshPack()
        assertEquals(VisitPackState.ABSENT, dashboard.state.value.packState)
        assertNull(dashboard.state.value.packExpiresAtUtc)
        assertEquals(3, port.installedReads)
        dashboard.close()
    }

    @Test fun dashboardActionsFlowThroughTheSharedSessionHolder() = runTest {
        val visits = Visits()
        visits.start(VisitTarget.park("le-fleury"))
        val dashboard = VisitDashboardStateHolder(Port(visits), this)
        val sessionHolder = assertNotNull(dashboard.sessionHolder)
        dashboard.load()
        sessionHolder.pause()
        assertEquals(VisitSessionState.PAUSED, sessionHolder.state.value.session?.state)
        sessionHolder.resume()
        assertEquals(VisitSessionState.ACTIVE, sessionHolder.state.value.session?.state)
        sessionHolder.finish()
        assertNull(sessionHolder.state.value.session)
        assertEquals(VisitSessionState.FINISHED, visits.session?.state)
        assertEquals(1, visits.starts)
        dashboard.close()
    }

    @Test fun packStateMappingCoversAbsentAndUnavailable() = runTest {
        val absent = VisitDashboardStateHolder(Port(copy = null), this)
        assertNull(absent.sessionHolder)
        absent.load()
        assertEquals(VisitPackState.ABSENT, absent.state.value.packState)
        assertNull(absent.state.value.packExpiresAtUtc)
        absent.close()

        val expired = VisitDashboardStateHolder(
            Port(copy = OfflineInstalledCopy("fr", "2026-01-01T00:00:00Z", false,
                refusal = OfflineInstalledRefusal.EXPIRED)), this)
        expired.load()
        assertEquals(VisitPackState.UNAVAILABLE, expired.state.value.packState)
        assertEquals("2026-01-01T00:00:00Z", expired.state.value.packExpiresAtUtc)
        expired.close()

        val cleanup = VisitDashboardStateHolder(
            Port(copy = OfflineInstalledCopy("fr", "2027-01-01T00:00:00Z", false, cleanupPending = true)), this)
        cleanup.load()
        assertEquals(VisitPackState.UNAVAILABLE, cleanup.state.value.packState)
        cleanup.close()
    }

    @Test fun noVisitPortMeansNoSessionHolderAndNoSession() = runTest {
        val dashboard = VisitDashboardStateHolder(Port(), this)
        assertNull(dashboard.sessionHolder)
        dashboard.load()
        assertEquals(VisitPackState.READY, dashboard.state.value.packState)
        dashboard.close()
        assertEquals(VisitDashboardUiState(), dashboard.state.value)
    }
}
