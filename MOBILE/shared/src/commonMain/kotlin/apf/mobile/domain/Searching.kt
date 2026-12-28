package apf.mobile.domain

/** Where a global-search hit can take the reader; OTHER hits are display-only. */
enum class SearchTargetKind { PARK, STANDALONE, PARK_ITEM, OTHER }

data class SearchHit(
    /** Target identifier for PARK and STANDALONE hits; the raw index id otherwise. */
    val id: String,
    val kind: SearchTargetKind,
    /** Raw category from the search index (park, humanized item category, founders, …). */
    val category: String?,
    val title: String,
    val subtitle: String?,
    val description: String?,
    val city: String?,
    val countryCode: String?,
    val parentParkId: String?,
    val parentParkName: String?,
    /** Public park status wire value for park hits; unknown future values stay legal. */
    val parkStatus: String?,
    val attractionCount: Int?,
) {
    val location: String get() = listOfNotNull(city?.takeIf { it.isNotBlank() }, countryCode?.takeIf { it.isNotBlank() }).joinToString(" · ")
}

data class SearchPage(val hits: List<SearchHit>, val page: Int, val totalPages: Int?)

/** A standalone attraction read from its own public page — never through a fictitious parent park. */
data class StandaloneAttraction(
    val id: String,
    val name: String,
    /** Public park-item type wire value; unknown future values stay legal. */
    val type: String?,
    val subtype: String?,
    val city: String?,
    val countryCode: String?,
    /** Official website, kept only when it is an http(s) URL. */
    val websiteUrl: String?,
    /** Description resolved in the app language when the contract provides it. */
    val description: String?,
) {
    val location: String get() = listOfNotNull(city?.takeIf { it.isNotBlank() }, countryCode?.takeIf { it.isNotBlank() }).joinToString(" · ")
}
