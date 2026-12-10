package apf.mobile.presentation.navigation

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
) {
    fun normalized(): NavigationSnapshot = copy(
        route = Destination.fromStored(route).name,
        query = query.take(80),
        submitted = submitted.take(80),
        page = page.coerceIn(0, 100000),
        parkId = parkId.takeIf { it.matches(Regex("[A-Za-z0-9_-]{1,128}")) && page > 0 } ?: "",
        listIndex = listIndex.coerceIn(0, 30), listOffset = listOffset.coerceIn(0, 20000),
        detailIndex = detailIndex.coerceIn(0, 10), detailOffset = detailOffset.coerceIn(0, 20000),
    )
    fun navigate(next: Destination): NavigationSnapshot = if (next.available) copy(route = next.name) else this
    fun back(): NavigationSnapshot = when {
        route == Destination.EXPLORE.name && parkId.isNotBlank() -> copy(parkId = "", detailIndex = 0, detailOffset = 0)
        route != Destination.HOME.name -> copy(route = Destination.HOME.name)
        else -> this
    }

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun decode(value: String?): NavigationSnapshot = if (value == null || value.length > 4096) NavigationSnapshot()
            else runCatching { json.decodeFromString(serializer(), value).normalized() }.getOrDefault(NavigationSnapshot())
        fun encode(value: NavigationSnapshot): String = json.encodeToString(serializer(), value.normalized())
    }
}
