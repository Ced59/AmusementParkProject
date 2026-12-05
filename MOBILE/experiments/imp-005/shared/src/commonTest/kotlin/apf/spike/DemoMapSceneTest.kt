package apf.spike

import kotlinx.serialization.json.*
import kotlin.test.*

class DemoMapSceneTest {
    @Test
    fun styleUsesInlinePointsInLongitudeLatitudeOrderAndNoRemoteResources() {
        val pack = DemoPack(1, "synthetic-demo", 1, listOf(DemoPoint("a", "Test", 12.5, 23.5)))
        val style = demoMapStyle(pack)
        val root = Json.parseToJsonElement(style).jsonObject
        assertNull(root["glyphs"])
        assertNull(root["sprite"])
        val source = root.getValue("sources").jsonObject.getValue("points").jsonObject
        assertNull(source["url"])
        val coordinates = source.getValue("data").jsonObject.getValue("features").jsonArray[0]
            .jsonObject.getValue("geometry").jsonObject.getValue("coordinates").jsonArray
        assertEquals(23.5, coordinates[0].jsonPrimitive.double)
        assertEquals(12.5, coordinates[1].jsonPrimitive.double)
        val zone = root.getValue("sources").jsonObject.getValue("zone").jsonObject
        assertNull(zone["url"])
        val ring = zone.getValue("data").jsonObject.getValue("geometry").jsonObject
            .getValue("coordinates").jsonArray[0].jsonArray
        assertEquals(ring.first(), ring.last())
        assertTrue(root.getValue("layers").jsonArray.any {
            it.jsonObject["id"]?.jsonPrimitive?.content == "zone-fill"
        })
        assertFalse(style.contains("https://"))
        assertFalse(style.contains("http://"))
    }
}
