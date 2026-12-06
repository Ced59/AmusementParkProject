package apf.spike

import kotlin.math.ceil

/** Exact allowlist; never infer permission from debuggable, a suffix or a user preference. */
fun isDevDiagnosticsPackage(packageName: String): Boolean =
    packageName == "fun.amusementparks.dev" || packageName == "fun.amusementparks.dev.debug"

internal fun nearestRank(samples: List<Long>, percentile: Double): Long? {
    require(percentile > 0.0 && percentile <= 1.0)
    if (samples.isEmpty()) return null
    require(samples.all { it >= 0 })
    return samples.sorted()[ceil(percentile * samples.size).toInt() - 1]
}
