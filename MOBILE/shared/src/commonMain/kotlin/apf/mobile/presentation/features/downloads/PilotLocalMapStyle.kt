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
 * background is a plain theme colour with a local reference
 * grid and catalogue extent, and the only sources are inline
 * GeoJSON FeatureCollections built from the verified pack's APF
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
            // Local reference grid + catalogue extent, derived only from the
            // pack coordinates: spatial repères without third-party tiles.
            putJsonObject(PILOT_MAP_GRID_SOURCE) {
                put("type", "geojson")
                putJsonObject("data") {
                    put("type", "FeatureCollection")
                    putJsonArray("features") {
                        val bounds = PilotLocalMapState.bounds(markers)
                        if (bounds != null) {
                            PilotLocalMapState.referenceGrid(bounds).forEach { (a, b) ->
                                add(buildJsonObject {
                                    put("type", "Feature")
                                    putJsonObject("properties") {}
                                    putJsonObject("geometry") {
                                        put("type", "LineString")
                                        putJsonArray("coordinates") {
                                            add(kotlinx.serialization.json.buildJsonArray {
                                                add(a.second); add(a.first)
                                            })
                                            add(kotlinx.serialization.json.buildJsonArray {
                                                add(b.second); add(b.first)
                                            })
                                        }
                                    }
                                })
                            }
                        }
                    }
                }
            }
            putJsonObject(PILOT_MAP_EXTENT_SOURCE) {
                put("type", "geojson")
                putJsonObject("data") {
                    put("type", "FeatureCollection")
                    putJsonArray("features") {
                        val hull = PilotLocalMapState.extentHull(markers)
                        if (hull.size >= 3) {
                            add(buildJsonObject {
                                put("type", "Feature")
                                putJsonObject("properties") {}
                                putJsonObject("geometry") {
                                    put("type", "Polygon")
                                    putJsonArray("coordinates") {
                                        add(kotlinx.serialization.json.buildJsonArray {
                                            (hull + hull.first()).forEach { point ->
                                                add(kotlinx.serialization.json.buildJsonArray {
                                                    add(point.second); add(point.first)
                                                })
                                            }
                                        })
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
                put("id", PILOT_MAP_GRID_LAYER)
                put("type", "line")
                put("source", PILOT_MAP_GRID_SOURCE)
                putJsonObject("paint") {
                    put("line-color", if (dark) "#2A332D" else "#CBD8C2")
                    put("line-width", 1)
                }
            })
            add(buildJsonObject {
                put("id", PILOT_MAP_EXTENT_FILL_LAYER)
                put("type", "fill")
                put("source", PILOT_MAP_EXTENT_SOURCE)
                putJsonObject("paint") {
                    put("fill-color", if (dark) "#22301F" else "#DCE8CE")
                    put("fill-opacity", 0.55)
                }
            })
            add(buildJsonObject {
                put("id", PILOT_MAP_EXTENT_LINE_LAYER)
                put("type", "line")
                put("source", PILOT_MAP_EXTENT_SOURCE)
                putJsonObject("paint") {
                    put("line-color", if (dark) "#7FA36B" else "#5B7A4A")
                    put("line-width", 1.6)
                    putJsonArray("line-dasharray") { add(2); add(1.4) }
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
                    putJsonArray("circle-radius") {
                        add("interpolate"); add(kotlinx.serialization.json.buildJsonArray { add("linear") })
                        add(kotlinx.serialization.json.buildJsonArray { add("zoom") }); add(14); add(4); add(17); add(6); add(19); add(8)
                    }
                    put("circle-stroke-color", if (dark) "#151A17" else "#FFFFFF")
                    put("circle-stroke-width", 1.5)
                }
            })
        }
    }.toString()

internal const val PILOT_MAP_SOURCE = "apf-markers"
internal const val PILOT_MAP_CIRCLE_LAYER = "apf-marker-circles"
internal const val PILOT_MAP_GRID_SOURCE = "apf-reference-grid"
internal const val PILOT_MAP_GRID_LAYER = "apf-reference-grid-lines"
internal const val PILOT_MAP_EXTENT_SOURCE = "apf-catalogue-extent"
internal const val PILOT_MAP_EXTENT_FILL_LAYER = "apf-catalogue-extent-fill"
internal const val PILOT_MAP_EXTENT_LINE_LAYER = "apf-catalogue-extent-line"
