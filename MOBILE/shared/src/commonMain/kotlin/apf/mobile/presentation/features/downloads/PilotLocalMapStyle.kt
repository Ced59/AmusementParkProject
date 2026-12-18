package apf.mobile.presentation.features.downloads

import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Local MapLibre style for the offline marker map (IMP-023).
 *
 * Rights boundary, by design: tiles and the official plan are outside the
 * Essential metadata rights (DEC-019), so this style contains NO tile
 * source, NO glyphs, NO sprite and NO remote URL of any kind. The
 * background is a plain theme colour and the only source is an inline
 * GeoJSON FeatureCollection built from the verified pack's APF
 * coordinates. The map therefore renders fully offline and fetches
 * nothing. Marker names are drawn by the platform surface as native
 * labels, because text layers would need a glyph source. */
internal fun pilotLocalMapStyle(markers: List<PilotMapMarker>, dark: Boolean): String =
    buildJsonObject {
        put("version", 8)
        put("name", "APF offline markers")
        putJsonObject("sources") {
            putJsonObject(PILOT_MAP_SOURCE) {
                put("type", "geojson")
                putJsonObject("data") {
                    put("type", "FeatureCollection")
                    putJsonArray("features") {
                        markers.forEach { marker ->
                            add(buildJsonObject {
                                put("type", "Feature")
                                putJsonObject("properties") {
                                    put("itemId", marker.itemId)
                                    put("name", marker.name)
                                    put("category", marker.category)
                                    put("color", marker.colorHex)
                                }
                                putJsonObject("geometry") {
                                    put("type", "Point")
                                    putJsonArray("coordinates") {
                                        add(marker.longitude)
                                        add(marker.latitude)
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
                putJsonObject("paint") {
                    put("background-color", if (dark) "#151A17" else "#E9EFE2")
                }
            })
            add(buildJsonObject {
                put("id", PILOT_MAP_CIRCLE_LAYER)
                put("type", "circle")
                put("source", PILOT_MAP_SOURCE)
                putJsonObject("paint") {
                    putJsonArray("circle-color") {
                        add("get")
                        add("color")
                    }
                    put("circle-radius", 10)
                    put("circle-stroke-color", if (dark) "#151A17" else "#FFFFFF")
                    put("circle-stroke-width", 2.5)
                }
            })
        }
    }.toString()

internal const val PILOT_MAP_SOURCE = "apf-markers"
internal const val PILOT_MAP_CIRCLE_LAYER = "apf-marker-circles"
