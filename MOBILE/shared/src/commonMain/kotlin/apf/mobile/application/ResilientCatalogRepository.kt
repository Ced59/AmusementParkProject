package apf.mobile.application

import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import kotlin.time.TimeSource
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One validated page and one detail per app graph, in memory only. Never reuse
 * data across queries, environments, or explicit access/visibility failures.
 * No automatic retries, no disk persistence, no implication of a downloaded pack.
 */
internal class ResilientCatalogRepository(
    private val upstream: CatalogRepository,
    private val nowMillis: () -> Long = run {
        val origin = TimeSource.Monotonic.markNow()
        val clock: () -> Long = { origin.elapsedNow().inWholeMilliseconds }
        clock
    },
) : CatalogRepository {
    private data class Entry<K, V>(val key: K, val value: V, val savedAt: Long)
    private val mutex = Mutex()
    private var pageEntry: Entry<Pair<String, Int>, ParkPage>? = null
    private var detailEntry: Entry<String, ParkDetail>? = null

    override suspend fun parks(query: String, page: Int): CatalogResult<ParkPage> {
        val key = query to page
        val result = upstream.parks(query, page)
        return mutex.withLock {
            when {
                result is CatalogResult.Data -> {
                    pageEntry = Entry(key, result.value, nowMillis())
                    result
                }
                transient(result) -> pageEntry?.takeIf { it.key == key && valid(it.savedAt) }
                    ?.let { CatalogResult.Data(it.value, failure(result)) } ?: result
                else -> { if (pageEntry?.key == key) pageEntry = null; result }
            }
        }
    }

    override suspend fun detail(id: String): CatalogResult<ParkDetail> {
        val result = upstream.detail(id)
        return mutex.withLock {
            when {
                result is CatalogResult.Data -> {
                    detailEntry = Entry(id, result.value, nowMillis())
                    result
                }
                transient(result) -> detailEntry?.takeIf { it.key == id && valid(it.savedAt) }
                    ?.let { CatalogResult.Data(it.value, failure(result)) } ?: result
                else -> { if (detailEntry?.key == id) detailEntry = null; result }
            }
        }
    }

    private fun valid(savedAt: Long): Boolean = nowMillis() - savedAt in 0..600_000L
    private fun transient(result: CatalogResult<*>): Boolean =
        result is CatalogResult.Restricted || result == CatalogResult.NetworkError ||
            (result is CatalogResult.HttpError && result.status in setOf(429, 500, 502, 503, 504))
    private fun failure(result: CatalogResult<*>): CatalogResult<Nothing> = when (result) {
        is CatalogResult.Restricted -> result
        is CatalogResult.HttpError -> result
        else -> CatalogResult.NetworkError
    }
}
