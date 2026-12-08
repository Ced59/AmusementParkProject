package apf.mobile.application

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.TimeSource

internal enum class DiagnosticOperation { SEARCH, DETAIL }
internal enum class DiagnosticOutcome { SUCCESS, CACHED, NETWORK, HTTP, RESTRICTED, INVALID, UNCONFIGURED }

internal data class DiagnosticSample(val operation: DiagnosticOperation, val outcome: DiagnosticOutcome, val millis: Long)
internal data class DiagnosticState(val enabled: Boolean = false, val samples: List<DiagnosticSample> = emptyList(), val generation: Long = 0)

/** Session-only, opt-in and bounded. No arbitrary strings, identifiers, URLs or exception payloads. */
internal class LocalDiagnostics {
    private val mutable = MutableStateFlow(DiagnosticState())
    val state: StateFlow<DiagnosticState> = mutable.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        mutable.update { if (it.enabled == enabled) it else DiagnosticState(enabled, generation = it.generation + 1) }
    }

    fun clear() { mutable.update { DiagnosticState(it.enabled, generation = it.generation + 1) } }

    fun begin(): Long? = state.value.let { if (it.enabled) it.generation else null }

    fun record(generation: Long?, operation: DiagnosticOperation, outcome: DiagnosticOutcome, millis: Long) {
        if (generation == null) return
        val sample = DiagnosticSample(operation, outcome, millis.coerceIn(0, 120_000))
        mutable.update {
            if (!it.enabled || it.generation != generation) it else it.copy(samples = (it.samples + sample).takeLast(128))
        }
    }

    fun report(version: String, snapshot: DiagnosticState = state.value): String = buildString {
        appendLine("APF Dev - local diagnostics v1")
        appendLine("app=" + version.takeIf { it.matches(Regex("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}(-debug)?")) }.orEmpty().ifEmpty { "unknown" })
        appendLine("enabled=" + snapshot.enabled)
        appendLine("samples=" + snapshot.samples.size)
        for (operation in DiagnosticOperation.entries) {
            val values = snapshot.samples.filter { it.operation == operation }
            val sorted = values.map { it.millis }.sorted()
            fun percentile(percent: Int): Long? = if (sorted.isEmpty()) null else sorted[((sorted.size * percent + 99) / 100 - 1).coerceIn(0, sorted.lastIndex)]
            appendLine("${operation.name}: n=${values.size}; p50_ms=${percentile(50) ?: "n/a"}; p95_ms=${percentile(95) ?: "n/a"}")
            for (outcome in DiagnosticOutcome.entries) {
                val count = values.count { it.outcome == outcome }
                if (count > 0) appendLine("  ${outcome.name}=$count")
            }
        }
        appendLine("Timings include catalogue policy and cache; not raw HTTP, TTID, TTFD or frame metrics.")
        appendLine("No automatic upload. Session only.")
    }
}

internal class DiagnosticCatalogRepository(
    private val upstream: CatalogRepository,
    private val diagnostics: LocalDiagnostics,
) : CatalogRepository {
    override suspend fun parks(query: String, page: Int) = measure(DiagnosticOperation.SEARCH) { upstream.parks(query, page) }
    override suspend fun detail(id: String) = measure(DiagnosticOperation.DETAIL) { upstream.detail(id) }

    private suspend fun <T> measure(operation: DiagnosticOperation, block: suspend () -> CatalogResult<T>): CatalogResult<T> {
        val generation = diagnostics.begin() ?: return block()
        val start = TimeSource.Monotonic.markNow()
        val result = block()
        val outcome = when (result) {
            is CatalogResult.Data -> if (result.fallback == null) DiagnosticOutcome.SUCCESS else DiagnosticOutcome.CACHED
            is CatalogResult.HttpError -> DiagnosticOutcome.HTTP
            is CatalogResult.Restricted -> DiagnosticOutcome.RESTRICTED
            CatalogResult.NetworkError -> DiagnosticOutcome.NETWORK
            CatalogResult.InvalidResponse -> DiagnosticOutcome.INVALID
            CatalogResult.Unconfigured -> DiagnosticOutcome.UNCONFIGURED
        }
        diagnostics.record(generation, operation, outcome, start.elapsedNow().inWholeMilliseconds)
        return result
    }
}
