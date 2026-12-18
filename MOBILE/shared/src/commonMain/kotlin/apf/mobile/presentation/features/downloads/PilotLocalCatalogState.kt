package apf.mobile.presentation.features.downloads

import apf.mobile.application.OfflineLocalItem

/** Pure presentation state for the local catalogue: manual search, category
 * filter and item selection, testable without Compose. */
internal data class PilotLocalCatalogState(
    val query: String = "",
    val category: String? = null,
    val selectedId: String? = null,
) {
    fun categories(items: List<OfflineLocalItem>): List<String> =
        items.map { it.category }.distinct().sorted()

    fun visible(items: List<OfflineLocalItem>): List<OfflineLocalItem> {
        val needle = query.trim()
        return items.filter { item ->
            (category == null || item.category == category) &&
                (needle.isBlank() || item.name.contains(needle, ignoreCase = true) ||
                    item.zoneName?.contains(needle, ignoreCase = true) == true)
        }
    }

    fun selected(items: List<OfflineLocalItem>): OfflineLocalItem? =
        items.firstOrNull { it.id == selectedId }

    fun toggleCategory(value: String): PilotLocalCatalogState =
        copy(category = if (category == value) null else value)
}
