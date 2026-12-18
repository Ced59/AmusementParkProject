package apf.mobile.infrastructure.contract.pack

import kotlin.time.Instant

/** Independently established policy for a new immutable revision, not a local rollback permission. */
internal data class PackValidationContext(
    val parkId: String,
    val locale: String,
    val tier: String,
    val platform: String,
    val appVersion: String,
    val now: Instant,
    val clockTrusted: Boolean,
    val capabilities: Set<String>,
    val lastAcceptedSequence: Long,
    val revokedRevisionIds: Set<String>,
    // For an independently bounded clock, now is the upper bound. Never use
    // that bound to accept a key or publication that may still be in the future.
    val earliestNow: Instant? = null,
) {
    val notBeforeTime: Instant get() = earliestNow ?: now
}

internal object PackManifestValidator {
    private val versionPattern = Regex("(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})\\.(0|[1-9][0-9]{0,5})")
    private val formats = mapOf(
        "json-gzip" to (".json.gz" to "application/gzip"),
        "ndjson-gzip" to (".ndjson.gz" to "application/gzip"),
        "png" to (".png" to "image/png"),
        "jpeg" to (".jpg" to "image/jpeg"),
        "pdf" to (".pdf" to "application/pdf"),
        "mbtiles" to (".mbtiles" to "application/vnd.sqlite3"),
    )

    /** Only for a schema-validated manifest. No filesystem, network or installation. */
    fun validateNewRevision(m: PackManifestV1, context: PackValidationContext) {
        require(context.clockTrusted && context.lastAcceptedSequence >= 0 && context.notBeforeTime <= context.now) { "policy" }
        require(m.parkId == context.parkId && m.locale == context.locale && m.tier == context.tier) { "scope" }
        require(m.revisionSequence > context.lastAcceptedSequence && m.revisionId !in context.revokedRevisionIds) { "revision" }
        val androidMin = version(m.compatibility.android.minApp)
        val androidMax = version(m.compatibility.android.maxApp)
        val iosMin = version(m.compatibility.ios.minApp)
        val iosMax = version(m.compatibility.ios.maxApp)
        require(androidMin <= androidMax && iosMin <= iosMax) { "range" }
        val app = version(context.appVersion)
        require(when (context.platform) {
            "android" -> app in androidMin..androidMax
            "ios" -> app in iosMin..iosMax
            else -> false
        }) { "app_version" }
        require(context.capabilities.containsAll(m.compatibility.requiredCapabilities)) { "capability" }
        require(m.locale !in m.fallbackLocales) { "fallback_locale" }
        val created = PackSchemaValidator.instant(m.createdAtUtc)
        val published = PackSchemaValidator.instant(m.publishedAtUtc)
        val expires = PackSchemaValidator.instant(m.expiresAtUtc)
        require(created <= published && published <= context.notBeforeTime && context.now < expires) { "freshness" }

        val sources = unique(m.sources.map { it.id }, "duplicate_source")
        val rights = unique(m.rights.map { it.id }, "duplicate_right")
        unique(m.chunks.map { it.id }, "duplicate_chunk")
        unique(m.chunks.map { it.path }, "duplicate_path")
        require(m.sources.all { it.publisher.isNotBlank() }) { "source" }
        m.rights.forEach { right ->
            require(right.sourceId in sources && right.offline && right.attribution.isNotBlank()) { "rights" }
            require(PackSchemaValidator.instant(right.verifiedAtUtc) <= published &&
                PackSchemaValidator.instant(right.expiresAtUtc) >= expires) { "rights_time" }
        }
        var transfer = 0L
        var expanded = 0L
        val roles = mutableSetOf<String>()
        m.chunks.forEach { c ->
            require(c.rightId in rights) { "chunk_right" }
            require(roleAllows(c.role, c.format)) { "role_format" }
            val (suffix, mime) = formats[c.format] ?: throw IllegalArgumentException("format")
            require(c.path.endsWith(suffix) && c.contentType == mime) { "format" }
            require(c.etag == "\"" + c.sha256 + "\"") { "etag" }
            if (!c.format.endsWith("-gzip")) require(c.expandedBytes == c.transferBytes) { "uncompressed_size" }
            require(m.tier != "essential" || c.role !in setOf("plan", "image")) { "essential_media" }
            transfer += c.transferBytes
            expanded += c.expandedBytes
            roles += c.role
        }
        // Every chunk and array was independently bounded by schema before these additions.
        require(transfer == m.totalTransferBytes && expanded == m.totalExpandedBytes) { "totals" }
        require(m.requiredFreeBytes >= transfer + expanded) { "free_space" }

        val r = m.readiness
        val v = m.validityByDataType
        require(r.catalog && !r.live && !r.routing) { "catalog" }
        val categories = listOf(
            Triple("catalog", r.catalog, v.catalog), Triple("map", r.map, v.map),
            Triple("plan", r.plan, v.plan), Triple("hours", r.hours, v.hours),
            Triple("pricing", r.pricing, v.pricing), Triple("restrictions", r.restrictions, v.restrictions),
        )
        categories.forEach { (name, ready, until) ->
            require(ready == (name in roles) && ready == (until != null)) { "readiness" }
            if (until != null) {
                val expiry = PackSchemaValidator.instant(until)
                require(published < expiry && context.now < expiry && expiry <= expires) { "validity_time" }
            }
        }
        require(m.compatibility.requiredCapabilities.all { required -> categories.any { it.first == required && it.second } }) {
            "capability_readiness"
        }
    }

    private fun version(value: String): Long {
        require(versionPattern.matches(value)) { "version" }
        val (major, minor, patch) = value.split('.').map { it.toLong() }
        return major * 1_000_000_000_000L + minor * 1_000_000L + patch
    }

    private fun unique(values: List<String>, code: String): Set<String> =
        values.toSet().also { require(it.size == values.size) { code } }

    private fun roleAllows(role: String, format: String): Boolean = when (role) {
        "catalog", "zones", "items", "points", "hours", "pricing", "restrictions" ->
            format == "json-gzip" || format == "ndjson-gzip"
        "map" -> format == "mbtiles"
        "plan" -> format in setOf("png", "jpeg", "pdf")
        "image" -> format in setOf("png", "jpeg")
        else -> false
    }
}
