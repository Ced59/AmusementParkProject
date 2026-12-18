package apf.mobile.infrastructure.contract.pack

import kotlin.time.Instant
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/** Bounds established by an independently authenticated clock, not a pack response. */
internal data class PilotTrustedTime(val earliest: Instant, val latest: Instant) {
    init { require(earliest <= latest) }
}

/** Platform source must include suspend time and distinguish OS boots. */
internal data class PilotMonotonicSample(val bootSession: String, val elapsedMillis: Long) {
    init { require(bootSession.isNotBlank() && bootSession.length <= 128 && elapsedMillis >= 0) }
}

/**
 * Advance an already authenticated UTC interval with a boot-bound monotonic sample.
 * The caller must protect the anchor and establish both the UTC source and platform
 * drift bound independently. No wall clock, NTP fallback or self-authentication.
 * Maximum age and drift are explicit pilot safety limits, not hardware guarantees.
 */
internal class PilotAnchoredClock(
    private val anchor: PilotTrustedTime,
    private val atReceipt: PilotMonotonicSample,
    private val maximumAgeMillis: Long,
    private val sample: () -> PilotMonotonicSample?,
) {
    init {
        require(maximumAgeMillis in 1L..86_400_000L)
        require(anchor.latest - anchor.earliest <= 5.seconds)
        require(anchor.earliest >= Instant.parse("2020-01-01T00:00:00Z") &&
            anchor.latest < Instant.parse("2100-01-01T00:00:00Z"))
    }

    fun now(): PilotTrustedTime? {
        val reading = sample() ?: return null
        if (reading.bootSession != atReceipt.bootSession || reading.elapsedMillis < atReceipt.elapsedMillis) return null
        val elapsed = reading.elapsedMillis - atReceipt.elapsedMillis
        if (elapsed >= maximumAgeMillis) return null
        // At most 100 ppm oscillator error (assumption requiring qualification),
        // rounded upwards plus 1ms sampling quantization. Expand both bounds.
        val drift = (elapsed + 9_999L) / 10_000L + 1L
        return PilotTrustedTime(
            anchor.earliest + (elapsed - drift).milliseconds,
            anchor.latest + (elapsed + drift).milliseconds,
        )
    }
}
