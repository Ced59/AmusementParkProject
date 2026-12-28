package apf.mobile.application

import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.SearchPage
import apf.mobile.domain.StandaloneAttraction

sealed interface CatalogResult<out T> {
    data class Data<T>(val value: T, val fallback: CatalogResult<Nothing>? = null) : CatalogResult<T>
    data class HttpError(val status: Int, val validProblemDetails: Boolean = false, val retryAfterSeconds: Long? = null) : CatalogResult<Nothing>
    enum class Restricted : CatalogResult<Nothing> { MAINTENANCE, UPDATE_REQUIRED, CATALOG_DISABLED }
    data object NetworkError : CatalogResult<Nothing>
    data object InvalidResponse : CatalogResult<Nothing>
    data object Unconfigured : CatalogResult<Nothing>
}
interface CatalogRepository {
    suspend fun parks(query: String, filters: ParkFilters, page: Int): CatalogResult<ParkPage>
    suspend fun detail(id: String): CatalogResult<ParkDetail>
    suspend fun search(query: String, category: SearchCategory?, page: Int): CatalogResult<SearchPage>
    suspend fun standalone(id: String): CatalogResult<StandaloneAttraction>
}
class BrowseParks(private val repository: CatalogRepository) {
    suspend fun parks(query: String, filters: ParkFilters = ParkFilters.NONE, page: Int = 1): CatalogResult<ParkPage> =
        repository.parks(query.trim().take(80), filters.normalized(), page.coerceIn(1, 100000))

    /**
     * Global search (IMP-035): the public contract requires a term or a
     * category; with neither, the request is refused locally as a named
     * invalid response instead of surfacing the server's 400.
     */
    suspend fun globalSearch(query: String, category: SearchCategory?, page: Int = 1): CatalogResult<SearchPage> {
        val term = query.trim().take(80)
        if (term.isBlank() && category == null) return CatalogResult.InvalidResponse
        return repository.search(term, category, page.coerceIn(1, 100000))
    }

    suspend fun detail(id: String): CatalogResult<ParkDetail> = repository.detail(id)
    suspend fun standalone(id: String): CatalogResult<StandaloneAttraction> = repository.standalone(id)
}
enum class Environment(val label: String, val baseUrl: String?) {
    DEV("Dev", "https://amusement-parks.fun/api"),
    STAGING("Staging", null),
    PRODUCTION("Production", "https://amusement-parks.fun/api");
    companion object {
        fun fromName(name: String): Environment = when (name) {
            "dev" -> DEV
            "staging" -> STAGING
            "production" -> PRODUCTION
            else -> error("Unknown APF environment")
        }
    }
}
