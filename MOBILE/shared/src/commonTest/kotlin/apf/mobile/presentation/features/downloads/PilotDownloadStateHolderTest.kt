package apf.mobile.presentation.features.downloads

import apf.mobile.application.*
import kotlinx.coroutines.*
import kotlinx.coroutines.test.runTest
import kotlin.test.*

class PilotDownloadStateHolderTest {
    @Test fun consentIsOneShotAndPauseCancelsInFlightTransfer() = runTest {
        val offer = OfflineDownloadOffer("fr", 20, 40, "2027-01-01T00:00:00Z", emptyList())
        var calls = 0
        val cancelled = CompletableDeferred<Unit>()
        val port = object : OfflineDownloads {
            override val parkId = "fixture"
            override val parkName = "Fixture"
            override suspend fun inspect(): CatalogResult<OfflineDownloadOffer?> = CatalogResult.Data(offer)
            override suspend fun download(offer: OfflineDownloadOffer, allowMetered: Boolean, progress: (OfflineDownloadProgress) -> Unit): CatalogResult<Unit> {
                calls++
                assertTrue(allowMetered)
                progress(OfflineDownloadProgress.Transferring(10, 20))
                try { awaitCancellation() } finally { cancelled.complete(Unit) }
            }
            override suspend fun installed(): CatalogResult<OfflineInstalledCopy?> = CatalogResult.Data(null)
            override suspend fun openInstalled(confirmed: OfflineInstalledCopy): CatalogResult<OfflineParkSummary> = CatalogResult.InvalidResponse
            override suspend fun remove(confirmed: OfflineInstalledCopy): CatalogResult<Boolean> = CatalogResult.InvalidResponse
        }
        val holder = PilotDownloadStateHolder(port, this)
        holder.confirm()
        assertEquals(0, calls)
        holder.inspect()
        assertSame(offer, holder.state.value.offer)
        holder.toggleMetered()
        holder.confirm()
        holder.confirm()
        assertEquals(1, calls)
        assertEquals(OfflineDownloadProgress.Transferring(10, 20), holder.state.value.phase)
        holder.pause()
        cancelled.await()
        assertFalse(holder.state.value.busy)
        assertNull(holder.state.value.offer)
        assertFalse(holder.state.value.allowMetered)
        assertEquals(PilotUiStatus.PAUSED, holder.state.value.status)
        holder.confirm()
        assertEquals(1, calls)
        holder.inspect()
        assertSame(offer, holder.state.value.offer)
        holder.close()
        assertEquals(PilotDownloadUiState(), holder.state.value)
        holder.confirm()
        assertEquals(1, calls)
    }

    @Test fun closingDuringTransferClearsStateAndIgnoresLateResults() = runTest {
        val offer = OfflineDownloadOffer("fr", 20, 40, "2027-01-01T00:00:00Z", emptyList())
        val release = CompletableDeferred<Unit>()
        val finished = CompletableDeferred<Unit>()
        var report: ((OfflineDownloadProgress) -> Unit)? = null
        val port = object : OfflineDownloads {
            override val parkId = "fixture"
            override val parkName = "Fixture"
            override suspend fun inspect(): CatalogResult<OfflineDownloadOffer?> = CatalogResult.Data(offer)
            override suspend fun download(offer: OfflineDownloadOffer, allowMetered: Boolean,
                                          progress: (OfflineDownloadProgress) -> Unit): CatalogResult<Unit> {
                report = progress
                withContext(NonCancellable) {
                    release.await()
                    progress(OfflineDownloadProgress.Installing)
                    finished.complete(Unit)
                }
                return CatalogResult.Data(Unit)
            }
            override suspend fun installed(): CatalogResult<OfflineInstalledCopy?> = CatalogResult.Data(null)
            override suspend fun openInstalled(confirmed: OfflineInstalledCopy): CatalogResult<OfflineParkSummary> = CatalogResult.InvalidResponse
            override suspend fun remove(confirmed: OfflineInstalledCopy): CatalogResult<Boolean> = CatalogResult.InvalidResponse
        }
        val holder = PilotDownloadStateHolder(port, this)
        holder.inspect()
        holder.confirm()
        assertTrue(holder.state.value.busy)
        holder.close()
        assertEquals(PilotDownloadUiState(), holder.state.value)
        assertNotNull(report).invoke(OfflineDownloadProgress.Verifying)
        release.complete(Unit)
        finished.await()
        yield()
        assertEquals(PilotDownloadUiState(), holder.state.value)
    }
}
