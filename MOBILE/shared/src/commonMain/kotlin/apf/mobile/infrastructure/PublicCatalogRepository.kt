package apf.mobile.infrastructure

import apf.mobile.application.CatalogRepository
import apf.mobile.application.CatalogResult
import apf.mobile.application.ParkFilters
import apf.mobile.application.SearchCategory
import apf.mobile.domain.Park
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.SearchHit
import apf.mobile.domain.SearchPage
import apf.mobile.domain.SearchTargetKind
import apf.mobile.domain.StandaloneAttraction
import apf.mobile.infrastructure.contract.ParkDto
import apf.mobile.infrastructure.contract.PageDto
import apf.mobile.infrastructure.contract.DetailDto
import apf.mobile.infrastructure.contract.SearchHitDto
import apf.mobile.infrastructure.contract.SearchPageDto
import apf.mobile.infrastructure.contract.StandaloneDto
import io.ktor.client.HttpClient

private const val PAGE_SIZE = 20
private val safeId = Regex("[A-Za-z0-9_-]{1,128}")

/**
 * The standalone contract carries editorial rich text (the public web page
 * renders the same field as HTML). The app renders plain Compose text, so
 * the mapping converts the markup to readable text: block-level closings
 * and line breaks become line breaks, every other tag is dropped and HTML
 * entities are decoded (Codex review, IMP-035).
 */
internal fun richTextToPlainText(raw: String): String {
    val withBreaks = raw
        .replace(Regex("(?i)<br\\s*/?>"), "\n")
        .replace(Regex("(?i)</(p|div|li|ul|ol|h[1-6]|tr|section|article)\\s*>"), "\n\n")
        .replace(Regex("(?i)<li[^>]*>"), "\n- ")
    val withoutTags = withBreaks.replace(Regex("<[^>]+>"), "")
    val decoded = decodeHtmlEntities(withoutTags)
    return decoded.lines().joinToString("\n") { it.trim() }
        .replace(Regex("\n{3,}"), "\n\n").trim()
}

private fun decodeHtmlEntities(text: String): String =
    text.replace(Regex("&#x([0-9a-fA-F]+);")) {
            it.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: it.value
        }
        .replace(Regex("&#(\\d+);")) {
            it.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: it.value
        }
        .replace("&nbsp;", " ")
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        // Ampersand last, so an escaped entity (e.g. &amp;lt;) decodes once.
        .replace("&amp;", "&")

private fun ParkDto.toDomain(): Park {
    require(isVisible && id != null && safeId.matches(id) && !name.isNullOrBlank())
    return Park(id, name, city, countryCode, type, status, audienceClassification)
}

private fun SearchHitDto.toDomain(): SearchHit {
    val rawId = originalId
    require(!rawId.isNullOrBlank() && !title.isNullOrBlank())
    val (kind, target) = when {
        rawId.startsWith("park_") -> SearchTargetKind.PARK to rawId.removePrefix("park_")
        rawId.startsWith("standaloneAttraction_") ->
            SearchTargetKind.STANDALONE to rawId.removePrefix("standaloneAttraction_")
        rawId.startsWith("parkItem_") -> SearchTargetKind.PARK_ITEM to rawId.removePrefix("parkItem_")
        else -> SearchTargetKind.OTHER to rawId
    }
    // A hit whose target id cannot be opened safely degrades to display-only,
    // never to a navigation toward an unvalidated identifier.
    val openable = kind == SearchTargetKind.OTHER || safeId.matches(target)
    return SearchHit(
        id = if (openable) target else rawId,
        kind = if (openable) kind else SearchTargetKind.OTHER,
        category = category,
        title = title,
        subtitle = subtitle,
        description = description,
        city = city,
        countryCode = countryCode,
        parentParkId = parentParkId?.takeIf { safeId.matches(it) },
        parentParkName = parentParkName,
        parkStatus = parkStatus,
        attractionCount = attractionCount?.takeIf { it >= 0 },
    )
}

internal class PublicCatalogRepository(
    client: HttpClient,
    baseUrl: String?,
    private val language: String? = null,
) : CatalogRepository {
    private val http = PublicHttpClient(client, baseUrl)

    override suspend fun parks(query: String, filters: ParkFilters, page: Int): CatalogResult<ParkPage> {
        require(page in 1..100000 && query.length <= 80)
        val parameters = buildMap {
            put("page", page.toString())
            put("size", PAGE_SIZE.toString())
            put("visibleOnly", "true")
            put("cardView", "true")
            if (query.isNotBlank()) put("query", query)
            filters.type?.let { put("type", it.wire) }
            filters.region?.let { put("region", it.wire) }
            filters.countryCode?.let { put("countryCode", it) }
            filters.audience?.let { put("audienceClassification", it.wire) }
            filters.status?.let { put("status", it.wire) }
            filters.closed.wire?.let { put("closedFilter", it) }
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

    override suspend fun search(query: String, category: SearchCategory?, page: Int): CatalogResult<SearchPage> {
        require(page in 1..100000 && query.length <= 80)
        if (query.isBlank() && category == null) return CatalogResult.InvalidResponse
        val parameters = buildMap {
            put("page", page.toString())
            put("size", PAGE_SIZE.toString())
            if (query.isNotBlank()) put("query", query)
            category?.let { put("categories", it.wire) }
        }
        return http.get("/search", SearchPageDto.serializer(), parameters, language) { dto ->
            require(dto.data.size <= PAGE_SIZE)
            val hits = dto.data.map { it.toDomain() }
            val meta = dto.pagination
            require(meta?.currentPage == null || meta.currentPage == page)
            require(meta?.totalPages == null || meta.totalPages >= 0)
            SearchPage(hits, page, meta?.totalPages)
        }
    }

    override suspend fun standalone(id: String): CatalogResult<StandaloneAttraction> {
        if (!safeId.matches(id)) return CatalogResult.InvalidResponse
        return http.get("/standalone-attractions/$id", StandaloneDto.serializer(), language = language) { dto ->
            require(dto.isVisible && dto.id != null && safeId.matches(dto.id))
            require(dto.id.equals(id, ignoreCase = true) && !dto.name.isNullOrBlank())
            // Match on the primary language subtag: a regional device tag
            // (fr-CA) must still select the French text, and English stays
            // the fallback for genuinely missing translations only.
            val wantedLanguage = language?.substringBefore('-')?.lowercase()
            val description = dto.descriptions.firstOrNull {
                wantedLanguage != null && it.languageCode.substringBefore('-')
                    .equals(wantedLanguage, ignoreCase = true) && !it.value.isNullOrBlank()
            }?.value ?: dto.descriptions.firstOrNull {
                it.languageCode.startsWith("en", ignoreCase = true) && !it.value.isNullOrBlank()
            }?.value ?: dto.descriptions.firstOrNull { !it.value.isNullOrBlank() }?.value
            val plainDescription = description?.let { richTextToPlainText(it) }?.takeIf { it.isNotBlank() }
            StandaloneAttraction(
                id = dto.id,
                name = dto.name,
                type = dto.type,
                subtype = dto.subtype,
                city = dto.city,
                countryCode = dto.countryCode,
                websiteUrl = dto.websiteUrl?.takeIf {
                    it.startsWith("https://", ignoreCase = true) || it.startsWith("http://", ignoreCase = true)
                },
                description = plainDescription,
            )
        }
    }
}
