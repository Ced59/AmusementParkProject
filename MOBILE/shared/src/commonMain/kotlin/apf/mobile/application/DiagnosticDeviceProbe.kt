package apf.mobile.application

/** Local, explicit profiling only. No raw logs, trace, identifiers, or network. */
fun interface DiagnosticDeviceProbe {
    suspend fun profile(): DiagnosticDeviceProfile
}

data class DiagnosticExitCounts(val inspected: Int, val crashes: Int, val anrs: Int) {
    internal fun validated(): DiagnosticExitCounts? =
        takeIf { inspected in 0..16 && crashes in 0..inspected && anrs in 0..(inspected - crashes) }
}

data class DiagnosticFrameSummary(
    val samples: Int, val p50Us: Long, val p95Us: Long, val maxUs: Long,
    val droppedCallbacks: Long, val capped: Boolean,
) {
    internal fun validated(): DiagnosticFrameSummary? = takeIf {
        samples in 1..512 && p50Us in 0..120_000_000 &&
            p95Us in p50Us..120_000_000 && maxUs in p95Us..120_000_000 &&
            droppedCallbacks >= 0
    }

    companion object {
        internal fun fromWindowSamples(durationsUs: List<Long>, dropped: Long, capped: Boolean): DiagnosticFrameSummary? {
            val sorted = durationsUs.take(512).sorted()
            if (sorted.isEmpty()) return null
            fun rank(percent: Int) = sorted[(sorted.size * percent + 99) / 100 - 1]
            return DiagnosticFrameSummary(sorted.size, rank(50), rank(95), sorted.last(), dropped,
                capped || durationsUs.size > 512).validated()
        }
    }
}

data class DiagnosticDeviceProfile(
    val processPssKiB: Long? = null,
    val historicalExits: DiagnosticExitCounts? = null,
    val windowFrames: DiagnosticFrameSummary? = null,
) {
    internal fun validated() = DiagnosticDeviceProfile(
        processPssKiB?.takeIf { it in 1..67_108_864 },
        historicalExits?.validated(),
        windowFrames?.validated(),
    )
}
