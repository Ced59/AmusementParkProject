package apf.mobile.application

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.time.TimeSource
import kotlinx.serialization.json.*

enum class DiagnosticPlatform { ANDROID, IOS, UNKNOWN }

/** Coarse non-identifying release context; no device model, unique ID, locale or location. */
data class DiagnosticContext(
    val platform: DiagnosticPlatform = DiagnosticPlatform.UNKNOWN,
    val build: Int? = null,
    val osMajor: Int? = null,
    val androidSdk: Int? = null,
) {
    internal val safeBuild get() = build?.takeIf { it in 1..2100000000 }
    internal val safeOsMajor get() = osMajor?.takeIf { it in 1..200 }
    internal val safeAndroidSdk get() = androidSdk?.takeIf { platform == DiagnosticPlatform.ANDROID && it in 1..200 }
}

internal enum class DiagnosticOperation { SEARCH, DETAIL }
internal enum class DiagnosticOutcome { SUCCESS, CACHED, NETWORK, HTTP, RESTRICTED, INVALID, UNCONFIGURED }

internal data class DiagnosticSample(val operation: DiagnosticOperation, val outcome: DiagnosticOutcome, val millis: Long)
internal data class DiagnosticState(
    val enabled: Boolean = false,
    val samples: List<DiagnosticSample> = emptyList(),
    val generation: Long = 0,
    val profileRequest: Long = 0,
    val profiling: Boolean = false,
    val profile: DiagnosticDeviceProfile? = null,
)

/** Session-only, opt-in and bounded. No arbitrary strings, identifiers, URLs or exception payloads. */
internal class LocalDiagnostics(
    private val context: DiagnosticContext = DiagnosticContext(),
    private val probe: DiagnosticDeviceProbe? = null,
) {
    val canProfile: Boolean get() = probe != null
    private val mutable = MutableStateFlow(DiagnosticState())
    val state: StateFlow<DiagnosticState> = mutable.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        mutable.update { if (it.enabled == enabled) it else DiagnosticState(enabled, generation = it.generation + 1) }
    }

    fun clear() { mutable.update { DiagnosticState(it.enabled, generation = it.generation + 1) } }

    fun begin(): Long? = state.value.let { if (it.enabled) it.generation else null }

    fun requestProfile() {
        if (!canProfile) return
        mutable.update {
            if (!it.enabled || it.profiling) it
            else it.copy(profileRequest = it.profileRequest + 1, profiling = true, profile = null)
        }
    }

    suspend fun runRequestedProfile(request: DiagnosticState) {
        val provider = probe ?: return
        fun isCurrent(current: DiagnosticState) =
            current.enabled && current.profiling && current.generation == request.generation &&
                current.profileRequest == request.profileRequest
        if (!request.profiling || !isCurrent(state.value)) return
        val profile = try {
            provider.profile().validated()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        mutable.update {
            if (!isCurrent(it)) it else it.copy(profiling = false, profile = profile)
        }
    }

    private fun profileStatus(snapshot: DiagnosticState): String = when {
        !canProfile -> "unsupported"
        snapshot.profiling -> "running"
        snapshot.profileRequest == 0L -> "not_requested"
        snapshot.profile == null -> "unavailable"
        else -> "finished"
    }

    fun record(generation: Long?, operation: DiagnosticOperation, outcome: DiagnosticOutcome, millis: Long) {
        if (generation == null) return
        val sample = DiagnosticSample(operation, outcome, millis.coerceIn(0, 120_000))
        mutable.update {
            if (!it.enabled || it.generation != generation) it else it.copy(samples = (it.samples + sample).takeLast(128))
        }
    }

    private fun safeVersion(version: String): String =
        version.takeIf { it.matches(Regex("[0-9]{1,6}\\.[0-9]{1,6}\\.[0-9]{1,6}(-debug)?")) } ?: "unknown"

    private data class Summary(
        val count: Int, val p50: Long?, val p95: Long?, val outcomes: Map<DiagnosticOutcome, Int>,
    )

    private fun summarize(operation: DiagnosticOperation, snapshot: DiagnosticState): Summary {
        val values = snapshot.samples.filter { it.operation == operation }
        val sorted = values.map { it.millis }.sorted()
        fun percentile(percent: Int): Long? =
            if (sorted.isEmpty()) null else sorted[((sorted.size * percent + 99) / 100 - 1).coerceIn(0, sorted.lastIndex)]
        return Summary(values.size, percentile(50), percentile(95),
            DiagnosticOutcome.entries.associateWith { outcome -> values.count { it.outcome == outcome } })
    }

    fun report(version: String, snapshot: DiagnosticState = state.value): String = buildString {
        appendLine("APF Dev - local diagnostics v1")
        appendLine("app=" + safeVersion(version))
        appendLine("platform=" + context.platform.name)
        appendLine("build=" + (context.safeBuild ?: "unknown"))
        appendLine("os_major=" + (context.safeOsMajor ?: "unknown"))
        appendLine("android_sdk=" + (context.safeAndroidSdk ?: "n/a"))
        appendLine("pack=not_available; pack_schema=not_available")
        appendLine("enabled=" + snapshot.enabled)
        appendLine("samples=" + snapshot.samples.size)
        for (operation in DiagnosticOperation.entries) {
            val summary = summarize(operation, snapshot)
            appendLine(operation.name + ": n=" + summary.count + "; p50_ms=" + (summary.p50 ?: "n/a") + "; p95_ms=" + (summary.p95 ?: "n/a"))
            for ((outcome, count) in summary.outcomes) {
                if (count > 0) appendLine("  " + outcome.name + "=" + count)
            }
        }
        appendLine("profile=" + profileStatus(snapshot))
        snapshot.profile?.let { profile ->
            appendLine("process_pss_kib=" + (profile.processPssKiB ?: "n/a"))
            val exits = profile.historicalExits
            appendLine("historical_app_exits_inspected=" + (exits?.inspected ?: "n/a") +
                "; crashes=" + (exits?.crashes ?: "n/a") + "; anrs=" + (exits?.anrs ?: "n/a"))
            val frames = profile.windowFrames
            appendLine("window_frames_n=" + (frames?.samples ?: "n/a") +
                "; p50_us=" + (frames?.p50Us ?: "n/a") + "; p95_us=" + (frames?.p95Us ?: "n/a") +
                "; max_us=" + (frames?.maxUs ?: "n/a") + "; dropped_callbacks=" + (frames?.droppedCallbacks ?: "n/a") +
                "; capped=" + (frames?.capped ?: "n/a"))
        }
        appendLine("Catalogue timings include policy and cache; not raw HTTP, TTID or TTFD.")
        appendLine("Profile: one PSS snapshot, up to 16 historical app exits (not a rate), and a bounded Android window frame sample (not GPU FPS).")
        appendLine("No automatic upload. Session only.")
    }

    /** Explicit export of aggregates only; raw samples and session generation never leave this report. */
    fun reportJson(version: String, snapshot: DiagnosticState = state.value): String = buildJsonObject {
        put("reportVersion", 1)
        put("app", safeVersion(version))
        put("platform", context.platform.name)
        put("build", context.safeBuild?.let { JsonPrimitive(it) } ?: JsonNull)
        put("os_major", context.safeOsMajor?.let { JsonPrimitive(it) } ?: JsonNull)
        put("android_sdk", context.safeAndroidSdk?.let { JsonPrimitive(it) } ?: JsonNull)
        put("pack", "not_available")
        put("pack_schema", JsonNull)
        put("enabled", snapshot.enabled)
        put("samples", snapshot.samples.size)
        put("scope", "session")
        put("timing", "catalogue_operation_including_policy_and_cache")
        put("automaticUpload", false)
        put("profileStatus", profileStatus(snapshot))
        put("profile", snapshot.profile?.let { profile ->
            buildJsonObject {
                put("process_pss_kib", profile.processPssKiB?.let { JsonPrimitive(it) } ?: JsonNull)
                put("historical_app_exits", profile.historicalExits?.let { exits ->
                    buildJsonObject {
                        put("inspected", exits.inspected)
                        put("crashes", exits.crashes)
                        put("anrs", exits.anrs)
                        put("scope", "up_to_16_historical_records_not_rate")
                    }
                } ?: JsonNull)
                put("window_frames", profile.windowFrames?.let { frames ->
                    buildJsonObject {
                        put("n", frames.samples)
                        put("p50_us", frames.p50Us)
                        put("p95_us", frames.p95Us)
                        put("max_us", frames.maxUs)
                        put("dropped_callbacks", frames.droppedCallbacks)
                        put("capped", frames.capped)
                        put("scope", "bounded_android_window_not_gpu_fps")
                    }
                } ?: JsonNull)
            }
        } ?: JsonNull)
        putJsonObject("operations") {
            for (operation in DiagnosticOperation.entries) {
                val summary = summarize(operation, snapshot)
                putJsonObject(operation.name) {
                    put("n", summary.count)
                    put("p50_ms", summary.p50?.let { JsonPrimitive(it) } ?: JsonNull)
                    put("p95_ms", summary.p95?.let { JsonPrimitive(it) } ?: JsonNull)
                    putJsonObject("outcomes") {
                        for ((outcome, count) in summary.outcomes) put(outcome.name, count)
                    }
                }
            }
        }
    }.toString()
}

internal class DiagnosticCatalogRepository(
    private val upstream: CatalogRepository,
    private val diagnostics: LocalDiagnostics,
) : CatalogRepository {
    override suspend fun parks(query: String, filters: ParkFilters, page: Int) = measure(DiagnosticOperation.SEARCH) { upstream.parks(query, filters, page) }
    override suspend fun detail(id: String) = measure(DiagnosticOperation.DETAIL) { upstream.detail(id) }
    override suspend fun search(query: String, category: SearchCategory?, page: Int) = measure(DiagnosticOperation.SEARCH) { upstream.search(query, category, page) }
    override suspend fun standalone(id: String) = measure(DiagnosticOperation.DETAIL) { upstream.standalone(id) }
    override suspend fun openingHours(parkId: String) = measure(DiagnosticOperation.DETAIL) { upstream.openingHours(parkId) }
    override suspend fun pricing(parkId: String) = measure(DiagnosticOperation.DETAIL) { upstream.pricing(parkId) }
    override suspend fun parkItems(parkId: String, page: Int) = measure(DiagnosticOperation.DETAIL) { upstream.parkItems(parkId, page) }
    override suspend fun parkItem(id: String) = measure(DiagnosticOperation.DETAIL) { upstream.parkItem(id) }
    override suspend fun mapPoints(query: String) = measure(DiagnosticOperation.SEARCH) { upstream.mapPoints(query) }
    override suspend fun geoSearch(latitude: Double, longitude: Double, radiusKm: Int, page: Int) = measure(DiagnosticOperation.SEARCH) { upstream.geoSearch(latitude, longitude, radiusKm, page) }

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
