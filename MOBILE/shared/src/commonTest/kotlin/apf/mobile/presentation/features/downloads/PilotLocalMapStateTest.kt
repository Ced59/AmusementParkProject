package apf.mobile.presentation.features.downloads

import apf.mobile.application.OfflineLocalItem
import apf.mobile.application.OfflineLocalPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PilotLocalMapStateTest {
    private val items = listOf(
        OfflineLocalItem("i1", "Grand Huit", "Zone A", "Attraction", "RollerCoaster", true),
        OfflineLocalItem("i2", "Snack du lac", null, "Restaurant", "Snack", true),
        OfflineLocalItem("i3", "Boutique", null, "Shop", "Shop", false),
        OfflineLocalItem("i4", "Manège", "Zone A", "Attraction", "FlatRide", true),
    )

    @Test fun joinKeepsOnlyPositionPointsOfKnownItems() {
        val markers = PilotLocalMapState.markers(items, listOf(
            OfflineLocalPoint("i1", "position", 50.10, 3.10),
            OfflineLocalPoint("i1", "entrance", 50.11, 3.11),
            // Entrance only: no marker, the item stays in the list.
            OfflineLocalPoint("i2", "entrance", 50.12, 3.12),
            // Unknown item and unknown position: never invented.
            OfflineLocalPoint("absent", "position", 50.13, 3.13),
            OfflineLocalPoint("i4", "position", 50.20, 3.20),
            OfflineLocalPoint("i4", "position", 50.21, 3.21),
        ))
        assertEquals(listOf("i1", "i4"), markers.map { it.itemId })
        assertEquals(50.10, markers.first().latitude)
        assertEquals("Grand Huit", markers.first().name)
        assertEquals(PilotLocalMapState.categoryColorHex("Attraction"), markers.first().colorHex)
    }

    @Test fun invalidAndSentinelCoordinatesAreExcluded() {
        val markers = PilotLocalMapState.markers(items, listOf(
            OfflineLocalPoint("i1", "position", 0.0, 0.0),
            OfflineLocalPoint("i2", "position", 91.0, 3.0),
            OfflineLocalPoint("i3", "position", 50.0, Double.NaN),
            OfflineLocalPoint("i4", "position", 50.0, 181.0),
        ))
        assertEquals(emptyList(), markers)
        assertNull(PilotLocalMapState.bounds(markers))
    }

    @Test fun boundsCentreAndDegenerate() {
        val markers = PilotLocalMapState.markers(items, listOf(
            OfflineLocalPoint("i1", "position", 50.10, 3.10),
            OfflineLocalPoint("i4", "position", 50.30, 3.50),
        ))
        val bounds = PilotLocalMapState.bounds(markers)!!
        assertEquals(50.10, bounds.minLatitude)
        assertEquals(50.30, bounds.maxLatitude)
        assertEquals(50.20, bounds.centerLatitude, 1e-9)
        assertEquals(3.30, bounds.centerLongitude, 1e-9)
        assertFalse(bounds.isDegenerate)
        val single = PilotLocalMapState.bounds(markers.take(1))!!
        assertTrue(single.isDegenerate)
        assertEquals(50.10, single.centerLatitude)
    }

    @Test fun selectionByMarkerId() {
        val markers = PilotLocalMapState.markers(items, listOf(
            OfflineLocalPoint("i1", "position", 50.10, 3.10),
        ))
        assertEquals("Grand Huit", PilotLocalMapState.selected(markers, "i1")?.name)
        assertNull(PilotLocalMapState.selected(markers, "i3"))
        assertNull(PilotLocalMapState.selected(markers, null))
    }

    @Test fun categoryColoursAreStableAndDistinct() {
        val categories = listOf("Attraction", "Restaurant", "Hotel", "Animal",
            "Show", "Shop", "Service", "Transport", "Other")
        val colours = categories.map { PilotLocalMapState.categoryColorHex(it) }
        assertEquals(colours.size, colours.toSet().size)
        assertEquals(PilotLocalMapState.categoryColorHex("Other"),
            PilotLocalMapState.categoryColorHex("Inconnu"))
    }

    @Test fun styleIsLocalOnlyWithoutTilesGlyphsOrRemoteUrls() {
        val markers = PilotLocalMapState.markers(items, listOf(
            OfflineLocalPoint("i1", "position", 50.10, 3.10),
        ))
        listOf(false, true).forEach { dark ->
            val style = pilotLocalMapStyle(markers, dark)
            assertTrue(style.contains("\"type\":\"geojson\""), style)
            assertTrue(style.contains("\"itemId\":\"i1\""), style)
            assertTrue(style.contains(PILOT_MAP_CIRCLE_LAYER), style)
            // Rights boundary: no tile, glyph, sprite or remote source.
            assertFalse(style.contains("http"), style)
            assertFalse(style.contains("glyphs"), style)
            assertFalse(style.contains("sprite"), style)
            assertFalse(style.contains("\"tiles\""), style)
            assertFalse(style.contains("raster"), style)
            assertTrue(style.contains(PILOT_MAP_GRID_LAYER), style)
            assertTrue(style.contains("[\"zoom\"]"), style)
            assertTrue(style.contains(PILOT_MAP_EXTENT_LINE_LAYER), style)
        }
        assertTrue(pilotLocalMapStyle(markers, dark = false).contains("#E9EFE2"))
        assertTrue(pilotLocalMapStyle(markers, dark = true).contains("#151A17"))
    }

    @Test fun labelsDeclutterAndRespectZoom() {
        val markers = PilotLocalMapState.markers(items, listOf(
            OfflineLocalPoint("i1", "position", 50.10, 3.10),
            OfflineLocalPoint("i2", "position", 50.11, 3.11),
            OfflineLocalPoint("i4", "position", 50.20, 3.20),
        ))
        val dense = markers.map { it to PilotMapScreenPoint(100f, 100f) }
        val placed = PilotLocalMapState.placeLabels(dense, 17.0, 800, 1000, 2f)
        assertEquals(1, placed.size)
        assertEquals("i1", placed.first().itemId)
        // Low zoom: restaurant label hidden, attractions kept.
        val spread = markers.mapIndexed { index, marker ->
            marker to PilotMapScreenPoint(60f + index * 260f, 100f)
        }
        val low = PilotLocalMapState.placeLabels(spread, 15.0, 1000, 1000, 2f)
        assertEquals(setOf("i1", "i4"), low.map { it.itemId }.toSet())
        val high = PilotLocalMapState.placeLabels(spread, 17.0, 1000, 1000, 2f)
        assertEquals(3, high.size)
    }

    @Test fun nearestMarkerWithinToleranceOnly() {
        val markers = PilotLocalMapState.markers(items, listOf(
            OfflineLocalPoint("i1", "position", 50.10, 3.10),
            OfflineLocalPoint("i4", "position", 50.20, 3.20),
        ))
        val candidates = listOf(
            markers[0] to PilotMapScreenPoint(100f, 100f),
            markers[1] to PilotMapScreenPoint(160f, 100f),
        )
        assertEquals("i4", PilotLocalMapState.nearestMarkerId(
            candidates, PilotMapScreenPoint(145f, 108f), 80f))
        assertNull(PilotLocalMapState.nearestMarkerId(
            candidates, PilotMapScreenPoint(400f, 400f), 80f))
    }

    @Test fun referenceGridAndExtentFromPackCoordinatesOnly() {
        val markers = PilotLocalMapState.markers(items, listOf(
            OfflineLocalPoint("i1", "position", 50.10, 3.10),
            OfflineLocalPoint("i2", "position", 50.11, 3.12),
            OfflineLocalPoint("i4", "position", 50.12, 3.10),
        ))
        val bounds = PilotLocalMapState.bounds(markers)!!
        val grid = PilotLocalMapState.referenceGrid(bounds)
        assertTrue(grid.isNotEmpty())
        assertTrue(grid.all { (a, b) -> a.first in 50.09..50.13 || a.second in 3.09..3.13 })
        val hull = PilotLocalMapState.extentHull(markers)
        assertEquals(3, hull.size)
    }
}
