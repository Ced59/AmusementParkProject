package apf.spike

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.assertFailsWith

class DiagnosticStatisticsTest {
    @Test fun onlyExactDevPackagesAllowed() {
        assertTrue(isDevDiagnosticsPackage("fun.amusementparks.dev"))
        assertTrue(isDevDiagnosticsPackage("fun.amusementparks.dev.debug"))
        for (id in listOf("fun.amusementparks", "fun.amusementparks.prod", "fun.amusementparks.dev.fake", "", "dev")) {
            assertFalse(isDevDiagnosticsPackage(id))
        }
    }
    @Test fun percentilesUseNearestRankAndDoNotInventEmptySamples() {
        assertNull(nearestRank(emptyList(), .95))
        val values = (20L downTo 1L).toList()
        assertEquals(10L, nearestRank(values, .50))
        assertEquals(19L, nearestRank(values, .95))
        assertEquals(20L, nearestRank(values, 1.0))
        assertFailsWith<IllegalArgumentException> { nearestRank(values, 0.0) }
    }
}
