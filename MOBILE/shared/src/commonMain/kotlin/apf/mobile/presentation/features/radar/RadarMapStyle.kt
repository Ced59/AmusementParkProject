package apf.mobile.presentation.features.radar

import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

internal const val RADAR_OSM_SOURCE = "apf-radar-osm"
internal const val RADAR_RING_SOURCE = "apf-radar-ring"

/**
 * Online OpenStreetMap style for the world radar (IMP-036), aligned on
 * the website's own map: the same tile template
 * (`https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png`, subdomains a/b/c,
 * tile size 256, max zoom 19) and the same attribution
 * (« © OpenStreetMap contributors », rendered by the screen next to the
 * APF data credit, the native attribution UI staying off as on the pilot
 * map).
 *
 * Rights and usage boundary: this surface is ONLINE ONLY. It declares a
 * plain raster source and lets the MapLibre SDK fetch the tiles the user
 * actually looks at, with the SDK's own ambient cache — no bulk download,
 * no prefetching, no offline tile store (OpenStreetMap tile usage
 * policy). The offline pilot map keeps its own tile-free style; nothing
 * here leaks into it (DEC-019 boundary preserved). Park points and
 * clusters are APF data drawn by the surface as Compose overlays, and the
 * only vector geometry in the style is the search radius ring, computed
 * locally from the chosen centre.
 */
internal fun radarMapStyle(center: RadarCenter?, radiusKm: Int, dark: Boolean): String =
    buildJsonObject {
        put("version", 8)
        put("name", "APF world radar")
        putJsonObject("sources") {
            putJsonObject(RADAR_OSM_SOURCE) {
                put("type", "raster")
                putJsonArray("tiles") {
                    add("https://a.tile.openstreetmap.org/{z}/{x}/{y}.png")
                    add("https://b.tile.openstreetmap.org/{z}/{x}/{y}.png")
                    add("https://c.tile.openstreetmap.org/{z}/{x}/{y}.png")
                }
                put("tileSize", 256)
                put("maxzoom", 19)
                put("attribution", "© OpenStreetMap contributors")
            }
            putJsonObject(RADAR_RING_SOURCE) {
                put("type", "geojson")
                putJsonObject("data") {
                    put("type", "FeatureCollection")
                    putJsonArray("features") {
                        if (center != null) {
                            add(buildJsonObject {
                                put("type", "Feature")
                                putJsonObject("properties") {}
                                putJsonObject("geometry") {
                                    put("type", "LineString")
                                    putJsonArray("coordinates") {
                                        RadarMapState.ringPolygon(
                                            center.latitude, center.longitude, radiusKm.toDouble(),
                                        ).forEach { (latitude, longitude) ->
                                            add(buildJsonArray { add(longitude); add(latitude) })
                                        }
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
                    put("background-color", if (dark) "#0E1A33" else "#E8EEF2")
                }
            })
            add(buildJsonObject {
                put("id", "apf-radar-osm-layer")
                put("type", "raster")
                put("source", RADAR_OSM_SOURCE)
                put("minzoom", 0)
                put("maxzoom", 19)
            })
            add(buildJsonObject {
                put("id", "apf-radar-ring-layer")
                put("type", "line")
                put("source", RADAR_RING_SOURCE)
                putJsonObject("paint") {
                    put("line-color", "#FF5A49")
                    put("line-width", 2.5)
                    putJsonArray("line-dasharray") { add(2); add(1.4) }
                }
            })
        }
    }.toString()

/** The ring geometry alone, to refresh the source when the centre or the
 * radius changes without rebuilding the whole style. */
internal fun radarRingGeoJson(center: RadarCenter?, radiusKm: Int): String =
    buildJsonObject {
        put("type", "FeatureCollection")
        putJsonArray("features") {
            if (center != null) {
                add(buildJsonObject {
                    put("type", "Feature")
                    putJsonObject("properties") {}
                    putJsonObject("geometry") {
                        put("type", "LineString")
                        putJsonArray("coordinates") {
                            RadarMapState.ringPolygon(
                                center.latitude, center.longitude, radiusKm.toDouble(),
                            ).forEach { (latitude, longitude) ->
                                add(buildJsonArray { add(longitude); add(latitude) })
                            }
                        }
                    }
                })
            }
        }
    }.toString()
