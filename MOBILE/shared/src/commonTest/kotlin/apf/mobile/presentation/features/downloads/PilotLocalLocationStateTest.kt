package apf.mobile.presentation.features.downloads

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PilotLocalLocationStateTest {
    private fun marker(id: String, lat: Double, lon: Double) =
        PilotMapMarker(id, id, "Attraction", lat, lon, "#E54B28")

    @Test fun distanceIsStraightLineHaversine() {
        // One degree of latitude is about 111.19 km anywhere.
        assertEquals(
            111_195.0,
            PilotLocalLocationState.distanceMetres(50.0, 3.0, 51.0, 3.0),
            50.0,
        )
        // Same point: zero, never a route length.
        assertEquals(0.0, PilotLocalLocationState.distanceMetres(50.0, 3.0, 50.0, 3.0), 1e-9)
        // Symmetric.
        assertEquals(
            PilotLocalLocationState.distanceMetres(50.0, 3.0, 50.01, 3.02),
            PilotLocalLocationState.distanceMetres(50.01, 3.02, 50.0, 3.0),
            1e-6,
        )
    }

    @Test fun bearingAndCardinals() {
        assertEquals(0.0, PilotLocalLocationState.bearingDegrees(50.0, 3.0, 51.0, 3.0), 1e-9)
        assertEquals(180.0, PilotLocalLocationState.bearingDegrees(51.0, 3.0, 50.0, 3.0), 1e-9)
        val east = PilotLocalLocationState.bearingDegrees(50.0, 3.0, 50.0, 4.0)
        assertTrue(east in 89.0..91.0)
        assertEquals(0, PilotLocalLocationState.cardinalIndex(0.0))
        assertEquals(0, PilotLocalLocationState.cardinalIndex(359.0))
        assertEquals(1, PilotLocalLocationState.cardinalIndex(45.0))
        assertEquals(2, PilotLocalLocationState.cardinalIndex(90.0))
        assertEquals(4, PilotLocalLocationState.cardinalIndex(180.0))
        assertEquals(6, PilotLocalLocationState.cardinalIndex(270.0))
        assertEquals(7, PilotLocalLocationState.cardinalIndex(315.0))
        assertEquals(0, PilotLocalLocationState.cardinalIndex(360.0))
        assertEquals(6, PilotLocalLocationState.cardinalIndex(-90.0))
    }

    @Test fun nearestMarkerAndEmptyCatalogue() {
        val position = PilotUserPosition(50.0, 3.0, 8.0, approximate = false)
        val near = marker("near", 50.001, 3.0)
        val far = marker("far", 50.05, 3.05)
        val (found, distance) = PilotLocalLocationState.nearestMarker(
            position, listOf(far, near))!!
        assertEquals("near", found.itemId)
        assertEquals(111.0, distance, 5.0)
        assertNull(PilotLocalLocationState.nearestMarker(position, emptyList()))
    }

    @Test fun unusablePositionsAreRejected() {
        assertTrue(PilotLocalLocationState.isUsable(50.0, 3.0, 8.0))
        assertTrue(PilotLocalLocationState.isUsable(50.0, 3.0, null))
        assertFalse(PilotLocalLocationState.isUsable(0.0, 0.0, 8.0))
        assertFalse(PilotLocalLocationState.isUsable(91.0, 3.0, 8.0))
        assertFalse(PilotLocalLocationState.isUsable(50.0, Double.NaN, 8.0))
        assertFalse(PilotLocalLocationState.isUsable(50.0, 3.0, -1.0))
        assertFalse(PilotLocalLocationState.isUsable(50.0, 3.0, Double.NaN))
    }

    @Test fun transitionsKeepMapUsableAndForgetStalePositions() {
        val fix = PilotUserPosition(50.0, 3.0, 8.0, approximate = true)
        val active = PilotLocalLocationState.onFix(fix)
        assertEquals(PilotLocationStatus.Active, active.status)
        assertEquals(fix, active.position)
        // Refusal / providers off / stop: no stale position is presented.
        assertNull(PilotLocalLocationState.onDenied().position)
        assertEquals(PilotLocationStatus.Denied, PilotLocalLocationState.onDenied().status)
        assertNull(PilotLocalLocationState.onProviderOff().position)
        assertEquals(
            PilotLocationStatus.ProviderOff,
            PilotLocalLocationState.onProviderOff().status,
        )
        assertEquals(PilotLocationUiState(), PilotLocalLocationState.onStopped())
        // A missing fix only downgrades a search, never an active position.
        assertEquals(
            PilotLocationStatus.NoFix,
            PilotLocalLocationState.onNoFix(
                PilotLocationUiState(PilotLocationStatus.Locating)).status,
        )
        assertEquals(active, PilotLocalLocationState.onNoFix(active))
    }

    @Test fun holderOwnsIntentAndForgetsStalePositions() {
        val holder = PilotLocationStateHolder()
        assertEquals(PilotLocationStatus.Idle, holder.state.status)
        assertFalse(holder.desired)
        holder.requestLocate()
        assertTrue(holder.desired)
        assertEquals(1, holder.locateRequests)
        holder.beginSearch()
        assertEquals(PilotLocationStatus.Locating, holder.state.status)
        holder.onFix(PilotUserPosition(50.0, 3.0, 8.0, approximate = false))
        assertEquals(PilotLocationStatus.Active, holder.state.status)
        // Resume after a background pause invalidates the stale fix first.
        holder.beginSearch()
        assertEquals(PilotLocationStatus.Locating, holder.state.status)
        assertNull(holder.state.position)
        // No fix, then refusal: intent ends, nothing stale is presented.
        holder.onNoFix()
        assertEquals(PilotLocationStatus.NoFix, holder.state.status)
        holder.onDenied()
        assertFalse(holder.desired)
        assertNull(holder.state.position)
        // Stop forgets everything and tells the adapter to cease.
        holder.requestLocate()
        holder.onFix(PilotUserPosition(50.0, 3.0, 8.0, approximate = true))
        holder.stop()
        assertFalse(holder.desired)
        assertEquals(1, holder.stopRequests)
        assertEquals(PilotLocationUiState(), holder.state)
        // Centre requests are counted for the surface to consume.
        holder.requestCenter()
        assertEquals(1, holder.centerRequests)
        // Each request is consumed once: recreating the surface after a
        // list/map toggle must not replay locate, stop or centre.
        assertTrue(holder.consumeLocateRequest())
        assertFalse(holder.consumeLocateRequest())
        assertTrue(holder.consumeStopRequest())
        assertFalse(holder.consumeStopRequest())
        assertTrue(holder.consumeCenterRequest())
        assertFalse(holder.consumeCenterRequest())
        holder.requestLocate()
        assertTrue(holder.consumeLocateRequest())
    }
}
