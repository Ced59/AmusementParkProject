package apf.mobile.application

import kotlinx.coroutines.test.runTest
import kotlin.test.*

class MobileCapabilityGateTest {
    private fun policy(maintenance: Boolean = false, enabled: Boolean = true, version: String = "0.1.0") =
        MobileCapabilities(1, version, 1, 2, maintenance, enabled, 2, listOf(PublicMobileFlag("live", true)))
    private fun snapshot(p: MobileCapabilities) = CatalogResult.Data(CapabilitySnapshot(p, null))

    @Test fun noStartupRequestAndOldServerFallbackIsBounded() = runTest {
        for (status in listOf(401, 404)) {
            var requests = 0
            var now = 0L
            val gate = MobileCapabilityGate(MobileCapabilitySource { requests++; CatalogResult.HttpError(status) }, "0.1.4") { now }
            assertEquals(0, requests)
            assertFalse(gate.isFlagEnabled("live"))
            assertNull(gate.restriction())
            assertNull(gate.restriction())
            assertFalse(gate.isFlagEnabled("live"))
            assertEquals(1, requests)
            now = 60_000
            assertNull(gate.restriction())
            assertEquals(2, requests)
        }
    }

    @Test fun freshFlagsExpireAndFailedRefreshDoesNotEnableThem() = runTest {
        var now = 0L
        var result: CatalogResult<CapabilitySnapshot> = snapshot(policy())
        val gate = MobileCapabilityGate(MobileCapabilitySource { result }, "0.1.4") { now }
        assertNull(gate.restriction())
        assertTrue(gate.isFlagEnabled("live"))
        assertFalse(gate.isFlagEnabled("unknown"))
        now = 2000
        result = CatalogResult.NetworkError
        assertFalse(gate.isFlagEnabled("live"))
        assertEquals(CatalogResult.NetworkError, gate.restriction())
    }

    @Test fun explicitRestrictionsSurviveFailureUntilConfirmedNewPolicy() = runTest {
        var now = 0L
        var result: CatalogResult<CapabilitySnapshot> = snapshot(policy(maintenance = true))
        val gate = MobileCapabilityGate(MobileCapabilitySource { result }, "0.1.4") { now }
        assertEquals(CatalogResult.Restricted.MAINTENANCE, gate.restriction())
        now = 2000
        result = CatalogResult.HttpError(404)
        assertEquals(CatalogResult.Restricted.MAINTENANCE, gate.restriction())
        result = CatalogResult.HttpError(401)
        assertEquals(CatalogResult.Restricted.MAINTENANCE, gate.restriction())
        assertFalse(gate.isFlagEnabled("live"))
        result = snapshot(policy(enabled = false))
        assertEquals(CatalogResult.Restricted.CATALOG_DISABLED, gate.restriction())
        now = 4000
        result = snapshot(policy(version = "0.1.10"))
        assertEquals(CatalogResult.Restricted.UPDATE_REQUIRED, gate.restriction())
        now = 6000
        result = snapshot(policy())
        assertNull(gate.restriction())
    }

    @Test fun legacyFallbackDoesNotSwallowForbiddenOrKnownPolicyFailures() = runTest {
        var now = 0L
        var result: CatalogResult<CapabilitySnapshot> = CatalogResult.HttpError(403)
        val gate = MobileCapabilityGate(MobileCapabilitySource { result }, "0.1.4") { now }
        assertEquals(CatalogResult.HttpError(403), gate.restriction())
        result = snapshot(policy())
        assertNull(gate.restriction())
        now = 2000
        result = CatalogResult.HttpError(401)
        assertEquals(CatalogResult.HttpError(401), gate.restriction())
        assertFalse(gate.isFlagEnabled("live"))
    }

    @Test fun versionsAndPackRangesAreNumericAndValidated() {
        assertTrue(policy(version = "0.1.9").supportsApp("0.1.10"))
        assertFalse(policy(version = "0.1.10").supportsApp("0.1.9"))
        assertFalse(policy().supportsApp("unknown"))
        assertTrue(policy().supportsRemotePack(2))
        assertFalse(policy().supportsRemotePack(3))
        assertFailsWith<IllegalArgumentException> { policy().copy(ttlSeconds = 601).validated() }
        assertFailsWith<IllegalArgumentException> { policy().copy(contractVersion = 2).validated() }
    }
}
