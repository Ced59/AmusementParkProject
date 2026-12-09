package apf.mobile.infrastructure.pack.local

import kotlin.test.*

class LocalPackCatalogDecoderTest {
    private val catalog = """{"parkId":"fixture-park","isVisible":true,"name":"Parc fictif"}"""
    private val zones = """[{"id":"z1","name":"Zone","sortOrder":1}]"""
    private val items = """[{"id":"i1","name":"Attraction","zoneId":"z1","category":"Attraction","type":"RollerCoaster"}]"""
    private val points = """[{"entityKind":"item","entityId":"i1","kind":"entrance","latitudeE6":50123456,"longitudeE6":3123456}]"""

    private fun decode(c: String = catalog, z: String = zones, i: String = items, p: String = points) =
        LocalPackCatalogDecoder.decode("fixture-park", c.encodeToByteArray(), z.encodeToByteArray(), i.encodeToByteArray(), p.encodeToByteArray())

    @Test fun validRecordsAndEmptyOptionalLists() {
        val parsed = decode()
        assertEquals("Parc fictif", parsed.name)
        assertEquals("z1", parsed.items.single().zoneId)
        assertEquals(50123456L, parsed.points.single().latitudeE6)
        assertTrue(decode(z = "[]", i = "[]", p = "[]").items.isEmpty())
        assertNull(decode(i = items.replace("\"zoneId\":\"z1\"", "\"zoneId\":null")).items.single().zoneId)
    }

    @Test fun rejectsClosedFieldsAndWrongTypes() {
        assertFailsWith<IllegalArgumentException> { decode(c = catalog.replace("true", "false")) }
        assertFailsWith<IllegalArgumentException> { decode(z = zones.replace("\"sortOrder\":1", "\"sortOrder\":\"1\"")) }
        assertFailsWith<IllegalArgumentException> { decode(i = items.replace("\"type\":\"RollerCoaster\"", "\"type\":\"Unknown\"")) }
        assertFailsWith<IllegalArgumentException> { decode(i = items.replace("\"zoneId\":\"z1\"", "\"zoneId\":\"z1\",\"private\":true")) }
        assertFailsWith<IllegalArgumentException> { decode(i = items.replace("\"id\":\"i1\"", "\"id\":\"i1\",\"id\":\"i2\"")) }
    }

    @Test fun rejectsMissingOwnersDuplicatesAndInvalidCoordinates() {
        assertFailsWith<IllegalArgumentException> { decode(z = "[]") }
        assertFailsWith<IllegalArgumentException> { decode(i = "[]") }
        assertFailsWith<IllegalArgumentException> { decode(p = points.replace("50123456", "90000001")) }
        assertFailsWith<IllegalArgumentException> { decode(p = points.replace("\"entrance\"", "\"unknown\"")) }
        assertFailsWith<IllegalArgumentException> { decode(p = points.replace("\"item\"", "\"park\"")) }
        assertFailsWith<IllegalArgumentException> { decode(i = "[" + items.removeSurrounding("[", "]") + "," + items.removeSurrounding("[", "]") + "]") }
        assertFailsWith<IllegalArgumentException> { decode(p = "[" + points.removeSurrounding("[", "]") + "," + points.removeSurrounding("[", "]") + "]") }
    }

    @Test fun boundsBeforeStorage() {
        assertFailsWith<IllegalArgumentException> { decode(z = " ".repeat(256 * 1024 + 1)) }
        assertFailsWith<IllegalArgumentException> { decode(z = List(257) { zones.removeSurrounding("[", "]") }.joinToString(",", "[", "]")) }
        assertFailsWith<IllegalArgumentException> { decode(i = List(1001) { items.removeSurrounding("[", "]") }.joinToString(",", "[", "]")) }
    }
}
