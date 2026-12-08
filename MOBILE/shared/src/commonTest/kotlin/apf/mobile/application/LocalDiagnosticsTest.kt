package apf.mobile.application

import kotlin.test.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail

class LocalDiagnosticsTest {
    @Test fun optInAndClearInvalidateInFlightMeasurements() {
        val diagnostics = LocalDiagnostics()
        assertNull(diagnostics.begin())
        diagnostics.record(null, DiagnosticOperation.SEARCH, DiagnosticOutcome.SUCCESS, 100)
        assertTrue(diagnostics.state.value.samples.isEmpty())
        diagnostics.setEnabled(true)
        val token = diagnostics.begin()
        diagnostics.record(token, DiagnosticOperation.SEARCH, DiagnosticOutcome.SUCCESS, 100)
        assertEquals(1, diagnostics.state.value.samples.size)
        diagnostics.setEnabled(false)
        diagnostics.setEnabled(true)
        diagnostics.record(token, DiagnosticOperation.DETAIL, DiagnosticOutcome.NETWORK, 10)
        assertTrue(diagnostics.state.value.samples.isEmpty())
        val next = diagnostics.begin()
        diagnostics.clear()
        diagnostics.record(next, DiagnosticOperation.DETAIL, DiagnosticOutcome.SUCCESS, 10)
        assertTrue(diagnostics.state.value.samples.isEmpty())
    }

    @Test fun boundedPercentilesAndRedactedVersion() {
        val diagnostics = LocalDiagnostics()
        diagnostics.setEnabled(true)
        repeat(150) { index -> diagnostics.record(diagnostics.begin(), DiagnosticOperation.SEARCH, DiagnosticOutcome.SUCCESS, index.toLong()) }
        assertEquals(128, diagnostics.state.value.samples.size)
        val report = diagnostics.report("0.1.5")
        assertTrue(report.contains("p50_ms=85; p95_ms=143"))
        assertTrue(report.contains("samples=128"))
        assertFalse(diagnostics.report("token=secret").contains("secret"))
        diagnostics.record(diagnostics.begin(), DiagnosticOperation.DETAIL, DiagnosticOutcome.NETWORK, Long.MAX_VALUE)
        assertTrue(diagnostics.report("0.1.5").contains("p50_ms=120000"))
    }
    @Test fun repositoryKeepsFailuresAndDoesNotCollectRequestValues() = runTest {
        val diagnostics = LocalDiagnostics()
        var calls = 0
        val upstream = object : CatalogRepository {
            override suspend fun parks(query: String, page: Int): CatalogResult<ParkPage> {
                calls++
                return CatalogResult.HttpError(429, retryAfterSeconds = 15)
            }
            override suspend fun detail(id: String): CatalogResult<ParkDetail> {
                calls++
                return CatalogResult.NetworkError
            }
        }
        val repository = DiagnosticCatalogRepository(upstream, diagnostics)
        assertEquals(CatalogResult.HttpError(429, retryAfterSeconds = 15), repository.parks("private-query", 2))
        assertTrue(diagnostics.state.value.samples.isEmpty())
        diagnostics.setEnabled(true)
        assertEquals(CatalogResult.HttpError(429, retryAfterSeconds = 15), repository.parks("private-query", 2))
        assertEquals(CatalogResult.NetworkError, repository.detail("private-id"))
        assertEquals(3, calls)
        assertEquals(listOf(DiagnosticOutcome.HTTP, DiagnosticOutcome.NETWORK), diagnostics.state.value.samples.map { it.outcome })
        val report = diagnostics.report("0.1.5")
        assertTrue(report.contains("HTTP=1"))
        assertTrue(report.contains("NETWORK=1"))
        assertFalse(report.contains("private-query"))
        assertFalse(report.contains("private-id"))
        diagnostics.setEnabled(false)
        assertTrue(diagnostics.state.value.samples.isEmpty())
    }

    @Test fun cancellationIsNotSwallowedOrRecorded() = runTest {
        val diagnostics = LocalDiagnostics()
        diagnostics.setEnabled(true)
        val repository = DiagnosticCatalogRepository(object : CatalogRepository {
            override suspend fun parks(query: String, page: Int): CatalogResult<ParkPage> =
                throw CancellationException("private cancellation")
            override suspend fun detail(id: String): CatalogResult<ParkDetail> =
                CatalogResult.Restricted.MAINTENANCE
        }, diagnostics)
        assertFailsWith<CancellationException> { repository.parks("private-query", 1) }
        assertTrue(diagnostics.state.value.samples.isEmpty())
        assertEquals(CatalogResult.Restricted.MAINTENANCE, repository.detail("private-id"))
        assertEquals(DiagnosticOutcome.RESTRICTED, diagnostics.state.value.samples.single().outcome)
        assertFalse(diagnostics.report("0.1.5").contains("private"))
    }
}
