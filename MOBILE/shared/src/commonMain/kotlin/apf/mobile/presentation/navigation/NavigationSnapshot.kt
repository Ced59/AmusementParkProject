package apf.mobile.presentation.navigation

import apf.mobile.application.AudienceFilter
import apf.mobile.application.ClosedFilter
import apf.mobile.application.ParkFilters
import apf.mobile.application.ParkStatusFilter
import apf.mobile.application.ParkTypeFilter
import apf.mobile.application.SearchCategory
import apf.mobile.application.WorldRegionFilter
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
internal data class NavigationSnapshot(
    val route: String = Destination.HOME.name,
    val query: String = "",
    val submitted: String = "",
    val page: Int = 0,
    val parkId: String = "",
    val listIndex: Int = 0,
    val listOffset: Int = 0,
    val detailIndex: Int = 0,
    val detailOffset: Int = 0,
    // IMP-035 explorer state. Every field has a default so snapshots written
    // by earlier versions decode unchanged; unknown values are dropped by
    // normalized() instead of being sent to the API.
    val mode: String = MODE_PARKS,
    val category: String = "",
    val filterType: String = "",
    val filterRegion: String = "",
    val filterCountry: String = "",
    val filterAudience: String = "",
    val filterStatus: String = "",
    val filterClosed: String = "",
    val standaloneId: String = "",
    // IMP-037 item page, same retro-compatible pattern as standaloneId.
    val itemId: String = "",
    // IMP-037 (revue Codex) : la fiche élément a sa propre position de
    // défilement, distincte de celle de la fiche parc (detailIndex /
    // detailOffset). Ouvrir un élément depuis le bas de la fiche parc
    // n'écrase donc plus la position du parc, restaurée telle quelle
    // au retour de la fiche élément.
    val itemIndex: Int = 0,
    val itemOffset: Int = 0,
    // IMP-036 world radar, same retro-compatible pattern: the radar is
    // open or not, its place draft, its centre (0.0/0.0 means "no centre
    // yet" — a real centre is validated before it is stored), its label,
    // its radius and its map/list mode.
    val radarOpen: Boolean = false,
    val radarQuery: String = "",
    val radarCenterLat: Double = 0.0,
    val radarCenterLon: Double = 0.0,
    val radarCenterLabel: String = "",
    val radarCenterSource: String = "",
    val radarRadiusKm: Int = 50,
    val radarMode: String = RADAR_MODE_MAP,
) {
    fun normalized(): NavigationSnapshot = copy(
        route = Destination.fromStored(route).name,
        query = query.take(80),
        submitted = submitted.take(80),
        page = page.coerceIn(0, 100000),
        parkId = parkId.takeIf { it.matches(SAFE_ID) && page > 0 } ?: "",
        listIndex = listIndex.coerceIn(0, 30), listOffset = listOffset.coerceIn(0, 20000),
        // IMP-037: the park page grew far beyond the original ten rows
        // (a month of opening days, offers, paginated items); the detail
        // scroll bound is sized for the extended page so a position deep
        // in the pricing or items sections still restores.
        detailIndex = detailIndex.coerceIn(0, 1000), detailOffset = detailOffset.coerceIn(0, 20000),
        itemIndex = itemIndex.coerceIn(0, 1000), itemOffset = itemOffset.coerceIn(0, 20000),
        mode = if (mode == MODE_GLOBAL) MODE_GLOBAL else MODE_PARKS,
        category = SearchCategory.fromWire(category)?.wire ?: "",
        filterType = ParkTypeFilter.fromWire(filterType)?.wire ?: "",
        filterRegion = WorldRegionFilter.fromWire(filterRegion)?.wire ?: "",
        // Keep a partial country code while it is being typed; filters()
        // only applies it once it holds exactly two letters.
        filterCountry = filterCountry.trim().uppercase().takeIf { it.matches(COUNTRY_PARTIAL) } ?: "",
        filterAudience = AudienceFilter.fromWire(filterAudience)?.wire ?: "",
        filterStatus = ParkStatusFilter.fromWire(filterStatus)?.wire ?: "",
        filterClosed = ClosedFilter.fromWire(filterClosed).wire ?: "",
        standaloneId = standaloneId.takeIf { it.matches(SAFE_ID) && page > 0 } ?: "",
        itemId = itemId.takeIf { it.matches(SAFE_ID) && page > 0 } ?: "",
        radarQuery = radarQuery.take(80),
        radarCenterLat = radarCenterLat.takeIf { it.isFinite() && it in -90.0..90.0 } ?: 0.0,
        radarCenterLon = radarCenterLon.takeIf { it.isFinite() && it in -180.0..180.0 } ?: 0.0,
        radarCenterLabel = radarCenterLabel.take(80),
        radarCenterSource = radarCenterSource.takeIf { it in RADAR_SOURCES } ?: "",
        radarRadiusKm = radarRadiusKm.takeIf { it in RADAR_RADII } ?: 50,
        radarMode = if (radarMode == RADAR_MODE_LIST) RADAR_MODE_LIST else RADAR_MODE_MAP,
    )

    /** The radar centre, or null while the user has not chosen one. */
    fun radarCenter(): Pair<Double, Double>? =
        if (radarCenterLat == 0.0 && radarCenterLon == 0.0) null else radarCenterLat to radarCenterLon

    /** The validated park filters carried by this snapshot. */
    fun filters(): ParkFilters = ParkFilters(
        type = ParkTypeFilter.fromWire(filterType),
        region = WorldRegionFilter.fromWire(filterRegion),
        countryCode = filterCountry.takeIf { it.matches(COUNTRY_CODE) },
        audience = AudienceFilter.fromWire(filterAudience),
        status = ParkStatusFilter.fromWire(filterStatus),
        closed = ClosedFilter.fromWire(filterClosed),
    )

    fun searchCategory(): SearchCategory? = SearchCategory.fromWire(category)

    fun navigate(next: Destination): NavigationSnapshot = if (next.available) copy(route = next.name) else this
    fun back(): NavigationSnapshot = when {
        route == Destination.EXPLORE.name && radarOpen && parkId.isBlank() && standaloneId.isBlank() && itemId.isBlank() ->
            copy(radarOpen = false)
        route == Destination.EXPLORE.name && itemId.isNotBlank() ->
            // Leaving the item only clears the item's own scroll fields:
            // the parent park page underneath keeps its position.
            copy(itemId = "", itemIndex = 0, itemOffset = 0)
        route == Destination.EXPLORE.name && standaloneId.isNotBlank() ->
            copy(standaloneId = "", detailIndex = 0, detailOffset = 0)
        route == Destination.EXPLORE.name && parkId.isNotBlank() -> copy(parkId = "", detailIndex = 0, detailOffset = 0)
        route != Destination.HOME.name -> copy(route = Destination.HOME.name)
        else -> this
    }

    companion object {
        const val MODE_PARKS = "PARKS"
        const val MODE_GLOBAL = "GLOBAL"
        const val RADAR_MODE_MAP = "MAP"
        const val RADAR_MODE_LIST = "LIST"
        private val RADAR_RADII = listOf(10, 25, 50, 100, 250)
        private val RADAR_SOURCES = listOf("PLACE", "MAP", "POSITION")
        private val SAFE_ID = Regex("[A-Za-z0-9_-]{1,128}")
        private val COUNTRY_CODE = Regex("[A-Z]{2}")
        private val COUNTRY_PARTIAL = Regex("[A-Z]{0,2}")
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(value: String?): NavigationSnapshot = if (value == null || value.length > 4096) NavigationSnapshot()
            else runCatching { json.decodeFromString(serializer(), value).normalized() }.getOrDefault(NavigationSnapshot())
        fun encode(value: NavigationSnapshot): String = json.encodeToString(serializer(), value.normalized())
    }
}
