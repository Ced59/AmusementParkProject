package apf.mobile.application

import kotlin.test.*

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
}
