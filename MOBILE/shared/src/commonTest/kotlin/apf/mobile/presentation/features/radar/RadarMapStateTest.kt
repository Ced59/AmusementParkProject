package apf.mobile.presentation.features.radar

import apf.mobile.domain.ParkMapPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RadarMapStateTest {
    private fun point(id: String, latitude: Double, longitude: Double) =
        ParkMapPoint(id, "Parc $id", null, "FR", "Operating", null, latitude, longitude)

    private val world = RadarViewport(-60.0, -180.0, 75.0, 180.0)

    @Test fun clustersGroupNearbyPointsAtLowZoomOnly() {
        val points = listOf(
            point("a", 50.0, 3.0), point("b", 50.4, 3.4), point("c", 48.0, 2.0),
        )
        // Zoom 5: 5-degree cells — a and b share a cell, c stands alone.
        val zoomedOut = RadarMapState.elements(points, world, 5.0)
        assertEquals(2, zoomedOut.size)
        val cluster = zoomedOut.filterIsInstance<RadarMapElement.Cluster>().single()
        assertEquals(2, cluster.points.size)
        assertEquals(1, zoomedOut.filterIsInstance<RadarMapElement.Single>().size)
        // Zoom 15: no clustering at street level.
        val zoomedIn = RadarMapState.elements(points, world, 15.0)
        assertEquals(3, zoomedIn.size)
        assertTrue(zoomedIn.all { it is RadarMapElement.Single })
    }

    @Test fun elementsOutsideTheViewportAreDropped() {
        val points = listOf(point("near", 50.0, 3.0), point("far", -30.0, 120.0))
        val viewport = RadarViewport(49.0, 2.0, 51.0, 4.0)
        val elements = RadarMapState.elements(points, viewport, 12.0)
        assertEquals(listOf("near"),
            elements.filterIsInstance<RadarMapElement.Single>().map { it.point.id })
    }

    @Test fun nearestElementHonoursTheTolerance() {
        val single = RadarMapElement.Single(point("a", 50.0, 3.0))
        val candidates = listOf(single to RadarScreenPoint(100f, 100f))
        assertEquals(single, RadarMapState.nearestElementId(candidates, RadarScreenPoint(110f, 105f), 40f))
        assertNull(RadarMapState.nearestElementId(candidates, RadarScreenPoint(300f, 300f), 40f))
        assertNull(RadarMapState.nearestElementId(emptyList(), RadarScreenPoint(0f, 0f), 40f))
    }

    @Test fun boundsAndRingStaySane() {
        assertNull(RadarMapState.bounds(emptyList()))
        val bounds = RadarMapState.bounds(listOf(point("a", 50.0, 3.0), point("b", 48.0, 5.0)))
        assertNotNull(bounds)
        assertEquals(48.0, bounds.minLatitude)
        assertEquals(5.0, bounds.maxLongitude)
        val ring = RadarMapState.ringPolygon(50.0, 3.0, 50.0)
        assertEquals(73, ring.size)
        // The ring closes on itself and stays around the centre.
        assertEquals(ring.first(), ring.last())
        assertTrue(ring.all { (latitude, _) -> latitude in 49.4..50.6 })
    }

    @Test fun zoomToFitIsBounded() {
        assertTrue(RadarMapState.zoomToFit(world, 1000, 1000) in 2.0..17.0)
        val city = RadarViewport(50.5, 2.9, 50.7, 3.2)
        assertTrue(RadarMapState.zoomToFit(city, 1000, 1000) > 8.0)
        assertEquals(2.0, RadarMapState.zoomToFit(world, 0, 0))
    }

    @Test fun distancePartsSplitMetresAndTenths() {
        assertEquals(450 to -1, RadarMapState.distanceParts(0.45))
        assertEquals(12 to 3, RadarMapState.distanceParts(12.34))
        assertEquals(0 to -1, RadarMapState.distanceParts(0.0))
    }
}
