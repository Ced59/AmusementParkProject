package apf.mobile.infrastructure

import apf.mobile.application.CatalogRepository
import apf.mobile.application.CatalogResult
import apf.mobile.domain.Park
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.infrastructure.contract.ParkDto
import apf.mobile.infrastructure.contract.PageDto
import apf.mobile.infrastructure.contract.DetailDto
import io.ktor.client.HttpClient

private const val PAGE_SIZE = 20
private val safeId = Regex("[A-Za-z0-9_-]{1,128}")

private fun ParkDto.toDomain(): Park {
    require(isVisible && id != null && safeId.matches(id) && !name.isNullOrBlank())
    return Park(id, name, city, countryCode)
}

internal class PublicCatalogRepository(
    client: HttpClient,
    baseUrl: String?,
    private val language: String? = null,
) : CatalogRepository {
    private val http = PublicHttpClient(client, baseUrl)

    override suspend fun parks(query: String, page: Int): CatalogResult<ParkPage> {
        require(page in 1..100000 && query.length <= 80)
        val parameters = buildMap {
            put("page", page.toString())
            put("size", PAGE_SIZE.toString())
            put("visibleOnly", "true")
            put("cardView", "true")
            if (query.isNotBlank()) put("query", query)
        }
        return http.get("/parks", PageDto.serializer(), parameters, language) { dto ->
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
        return http.get("/parks/$id/detail-summary", DetailDto.serializer(), language = language) { dto ->
            val park = dto.park.toDomain()
            require(park.id.equals(id, ignoreCase = true))
            val s = dto.stats
            val counts = listOf(s?.attractionCount, s?.showCount, s?.restaurantCount, s?.shopCount)
            require(counts.all { it == null || it >= 0 })
            ParkDetail(park, s?.attractionCount, s?.showCount, s?.restaurantCount, s?.shopCount)
        }
    }
}
