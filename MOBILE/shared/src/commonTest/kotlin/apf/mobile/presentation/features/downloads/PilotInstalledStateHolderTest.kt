package apf.mobile.presentation.features.downloads

import apf.mobile.application.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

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

    private class Port : OfflineDownloads {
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
