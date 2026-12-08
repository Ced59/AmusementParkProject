package apf.mobile.application

import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail

sealed interface CatalogResult<out T> {
    data class Data<T>(val value: T, val fallback: CatalogResult<Nothing>? = null) : CatalogResult<T>
    data class HttpError(val status: Int, val validProblemDetails: Boolean = false, val retryAfterSeconds: Long? = null) : CatalogResult<Nothing>
    enum class Restricted : CatalogResult<Nothing> { MAINTENANCE, UPDATE_REQUIRED, CATALOG_DISABLED }
    data object NetworkError : CatalogResult<Nothing>
    data object InvalidResponse : CatalogResult<Nothing>
    data object Unconfigured : CatalogResult<Nothing>
}
interface CatalogRepository {
    suspend fun parks(query: String, page: Int): CatalogResult<ParkPage>
    suspend fun detail(id: String): CatalogResult<ParkDetail>
}
class BrowseParks(private val repository: CatalogRepository) {
    suspend fun search(query: String, page: Int = 1): CatalogResult<ParkPage> =
        repository.parks(query.trim().take(80), page.coerceIn(1, 100000))
    suspend fun detail(id: String): CatalogResult<ParkDetail> = repository.detail(id)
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
