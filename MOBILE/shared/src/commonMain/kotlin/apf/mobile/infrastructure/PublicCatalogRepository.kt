package apf.mobile.infrastructure

import apf.mobile.application.CatalogRepository
import apf.mobile.application.CatalogResult
import apf.mobile.domain.Park
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val PAGE_SIZE = 20
private const val MAX_BYTES = 524288
private val safeId = Regex("[A-Za-z0-9_-]{1,128}")
@Serializable private data class ParkDto(
    val id: String?, val name: String?, val isVisible: Boolean,
    val city: String? = null, val countryCode: String? = null
) {
    fun toDomain(): Park {
        require(isVisible && id != null && safeId.matches(id) && !name.isNullOrBlank())
        return Park(id, name, city, countryCode)
    }
}
@Serializable private data class PageDto(val data: List<ParkDto>, val pagination: PaginationDto? = null)
@Serializable private data class PaginationDto(val totalPages: Int? = null, val currentPage: Int? = null)
@Serializable private data class DetailDto(val park: ParkDto, val stats: StatsDto? = null)
@Serializable private data class StatsDto(
    val attractionCount: Int? = null, val showCount: Int? = null,
    val restaurantCount: Int? = null, val shopCount: Int? = null
)
internal fun HttpClientConfig<*>.configurePublicClient() {
    expectSuccess = false
    followRedirects = false
    install(HttpTimeout) {
        requestTimeoutMillis = 15000
        connectTimeoutMillis = 5000
        socketTimeoutMillis = 10000
    }
}
internal expect fun createPlatformClient(): HttpClient

internal class PublicCatalogRepository(private val client: HttpClient, private val baseUrl: String?) : CatalogRepository {
    private val json = Json { ignoreUnknownKeys = true }

    override suspend fun parks(query: String, page: Int): CatalogResult<ParkPage> {
        require(page in 1..100000 && query.length <= 80)
        return read("/parks", query, page) { raw ->
            val dto = json.decodeFromString<PageDto>(raw)
            require(dto.data.size <= PAGE_SIZE)
            val parks = dto.data.map { it.toDomain() }
            require(parks.map { it.id }.distinct().size == parks.size)
            val meta = dto.pagination
            require(meta?.currentPage == null || meta.currentPage == page)
            require(meta?.totalPages == null || meta.totalPages >= 0)
            ParkPage(parks, page, meta?.totalPages)
        }
    }

    override suspend fun detail(id: String): CatalogResult<ParkDetail> {
        if (!safeId.matches(id)) return CatalogResult.InvalidResponse
        return read("/parks/$id/detail-summary") { raw ->
            val dto = json.decodeFromString<DetailDto>(raw)
            val park = dto.park.toDomain()
            require(park.id.equals(id, ignoreCase = true))
            val s = dto.stats
            val counts = listOf(s?.attractionCount, s?.showCount, s?.restaurantCount, s?.shopCount)
            require(counts.all { it == null || it >= 0 })
            ParkDetail(park, s?.attractionCount, s?.showCount, s?.restaurantCount, s?.shopCount)
        }
    }

    private suspend fun <T> read(path: String, query: String? = null, page: Int? = null, decode: (String) -> T): CatalogResult<T> {
        val base = baseUrl ?: return CatalogResult.Unconfigured
        return try {
            client.prepareGet(base + path) {
                accept(ContentType.Application.Json)
                if (page != null) {
                    parameter("page", page)
                    parameter("size", PAGE_SIZE)
                    parameter("visibleOnly", true)
                    parameter("cardView", true)
                    if (!query.isNullOrBlank()) parameter("query", query)
                }
            }.execute { response ->
                if (!response.status.isSuccess()) return@execute CatalogResult.HttpError(response.status.value)
                val bytes = response.bodyAsChannel().readRemaining(MAX_BYTES.toLong() + 1).readByteArray()
                if (bytes.size > MAX_BYTES) return@execute CatalogResult.InvalidResponse
                try {
                    CatalogResult.Data(decode(bytes.decodeToString(throwOnInvalidSequence = true)))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    CatalogResult.InvalidResponse
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CatalogResult.NetworkError
        }
    }
}
