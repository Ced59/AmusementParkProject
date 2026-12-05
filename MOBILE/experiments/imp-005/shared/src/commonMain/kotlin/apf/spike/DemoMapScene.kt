package apf.spike

import kotlinx.serialization.json.*

/** Inline GeoJSON only: no tile, glyph, sprite or remote style URL. */
internal fun demoMapStyle(pack: DemoPack): String = buildJsonObject {
    put("version", 8)
    put("name", "IMP-006 synthetic fixture")
    putJsonObject("sources") {
        // Synthetic test zone near 0°,0°; never a real park boundary.
        putJsonObject("zone") {
            put("type", "geojson")
            put("data", Json.parseToJsonElement("""{"type":"Feature","properties":{},"geometry":{"type":"Polygon","coordinates":[[[-0.00025,-0.00025],[0.00125,-0.00025],[0.00125,0.00125],[-0.00025,0.00125],[-0.00025,-0.00025]]]}}"""))
        }
        putJsonObject("points") {
            put("type", "geojson")
            putJsonObject("data") {
                put("type", "FeatureCollection")
                putJsonArray("features") {
                    pack.points.forEach { point ->
                        add(buildJsonObject {
                            put("type", "Feature")
                            put("id", point.id)
                            putJsonObject("properties") { put("label", point.label) }
                            putJsonObject("geometry") {
                                put("type", "Point")
                                putJsonArray("coordinates") {
                                    add(point.longitude)
                                    add(point.latitude)
                                }
                            }
                        })
                    }
                }
            }
        }
    }
    putJsonArray("layers") {
        add(buildJsonObject {
            put("id", "background")
            put("type", "background")
            putJsonObject("paint") { put("background-color", "#e7eedc") }
        })
        add(buildJsonObject {
            put("id", "zone-fill")
            put("type", "fill")
            put("source", "zone")
            putJsonObject("paint") {
                put("fill-color", "#7da87d")
                put("fill-opacity", 0.35)
                put("fill-outline-color", "#437448")
            }
        })
        add(buildJsonObject {
            put("id", "poi")
            put("type", "circle")
            put("source", "points")
            putJsonObject("paint") {
                put("circle-color", "#d65e25")
                put("circle-radius", 9)
                put("circle-stroke-color", "#ffffff")
                put("circle-stroke-width", 2)
            }
        })
    }
}.toString()
