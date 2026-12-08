package apf.mobile.application

import kotlin.test.*
import kotlinx.serialization.json.*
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

    @Test fun structuredReportContainsOnlyBoundedAggregates() {
        val diagnostics = LocalDiagnostics()
        diagnostics.setEnabled(true)
        diagnostics.record(diagnostics.begin(), DiagnosticOperation.SEARCH, DiagnosticOutcome.SUCCESS, 10)
        diagnostics.record(diagnostics.begin(), DiagnosticOperation.SEARCH, DiagnosticOutcome.CACHED, 20)
        val raw = diagnostics.reportJson("secret/token")
        val report = Json.parseToJsonElement(raw).jsonObject
        assertEquals("unknown", report.getValue("app").jsonPrimitive.content)
        assertEquals(2, report.getValue("samples").jsonPrimitive.int)
        assertFalse(report.getValue("automaticUpload").jsonPrimitive.boolean)
        assertFalse(raw.contains("secret"))
        assertFalse(raw.contains("generation"))
        val ops = report.getValue("operations").jsonObject
        val search = ops.getValue("SEARCH").jsonObject
        assertEquals(10L, search.getValue("p50_ms").jsonPrimitive.long)
        assertEquals(20L, search.getValue("p95_ms").jsonPrimitive.long)
        assertEquals(1, search.getValue("outcomes").jsonObject.getValue("CACHED").jsonPrimitive.int)
        assertEquals(JsonNull, ops.getValue("DETAIL").jsonObject.getValue("p95_ms"))
        diagnostics.setEnabled(false)
        val disabled = Json.parseToJsonElement(diagnostics.reportJson("0.1.5")).jsonObject
        assertEquals(0, disabled.getValue("samples").jsonPrimitive.int)
        assertFalse(disabled.getValue("enabled").jsonPrimitive.boolean)
    }

    @Test fun releaseContextUsesCoarseBoundedValuesOnly() {
        val diagnostics = LocalDiagnostics(DiagnosticContext(DiagnosticPlatform.ANDROID, 10402, 17, 37))
        val report = Json.parseToJsonElement(diagnostics.reportJson("0.1.5")).jsonObject
        assertEquals("ANDROID", report.getValue("platform").jsonPrimitive.content)
        assertEquals(10402, report.getValue("build").jsonPrimitive.int)
        assertEquals(17, report.getValue("os_major").jsonPrimitive.int)
        assertEquals(37, report.getValue("android_sdk").jsonPrimitive.int)
        assertEquals(JsonNull, report.getValue("pack_schema"))
        val invalid = LocalDiagnostics(DiagnosticContext(DiagnosticPlatform.IOS, -1, 300, 37))
        val invalidReport = Json.parseToJsonElement(invalid.reportJson("0.1.5")).jsonObject
        assertEquals(JsonNull, invalidReport.getValue("build"))
        assertEquals(JsonNull, invalidReport.getValue("os_major"))
        assertEquals(JsonNull, invalidReport.getValue("android_sdk"))
    }
}
