package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.PackSchemaValidator
import kotlin.time.Instant

/**
 * Locally issued record of an already-proven online acceptance (owner decision
 * 2026-12-16): the exact installed revision stays readable offline, process and
 * device restarts included, until pack expiry. A server withdrawal takes effect
 * on this device at reconnection (fresh proof) or at expiry. The lease creates
 * no new right; cryptographic acceptance is still evaluated online at install
 * and at every successful refresh, fail-closed.
 */
internal data class PilotVisitLease(
    val identity: LocalPackIdentity,
    val deviceKeySha256: String,
    val issuedUtc: String,
    val expiresUtc: String,
    val withdrawalSequence: Long,
    val lastSeenUtc: String,
) {
    fun validate() {
        identity.validate()
        require(Regex("[a-f0-9]{64}").matches(deviceKeySha256) && withdrawalSequence >= 0) { "lease" }
        // Issued/last-seen are local clock observations and may carry a
        // fractional second; expiry stays the manifest whole-second instant,
        // matched exactly against the signed identity below.
        val issued = leaseInstant(issuedUtc)
        val expires = PackSchemaValidator.instant(expiresUtc)
        val lastSeen = leaseInstant(lastSeenUtc)
        require(expiresUtc == identity.expiresUtc && issued < expires && lastSeen >= issued) { "lease_time" }
    }

    /** Bounded wall-clock model: never below the last instant already observed. */
    fun leaseNow(wallNow: Instant, anchoredNow: Instant? = null): Instant =
        maxOf(wallNow, leaseInstant(lastSeenUtc), anchoredNow ?: leaseInstant(lastSeenUtc))
}

internal enum class PilotLeaseRefusal { EXPIRED, WITHDRAWN, RECONNECT, CLOCK, UNAVAILABLE }

internal object PilotVisitLeasePolicy {
    /**
     * Pure read decision for an already accepted pack. [knownWithdrawn] is the
     * union of pinned, historical and fresh withdrawals known to this device;
     * [revokedInRegistry] is the irreversible local flag. Returns null when the
     * lease authorizes reading, otherwise the differentiated refusal reason.
     */
    fun refusal(
        lease: PilotVisitLease?,
        active: LocalPackIdentity?,
        revokedInRegistry: Boolean,
        knownWithdrawn: Set<String>,
        deviceKeySha256: String?,
        wallNow: Instant,
        anchoredNow: Instant? = null,
    ): PilotLeaseRefusal? {
        if (active == null) return PilotLeaseRefusal.UNAVAILABLE
        if (revokedInRegistry || active.revisionId in knownWithdrawn) return PilotLeaseRefusal.WITHDRAWN
        if (lease == null) return PilotLeaseRefusal.RECONNECT
        val valid = try {
            lease.validate()
            true
        } catch (_: Exception) {
            false
        }
        if (!valid || lease.identity != active) return PilotLeaseRefusal.RECONNECT
        if (deviceKeySha256 == null || deviceKeySha256 != lease.deviceKeySha256) {
            return PilotLeaseRefusal.RECONNECT
        }
        if (wallNow < leaseInstant(lease.issuedUtc)) return PilotLeaseRefusal.CLOCK
        if (lease.leaseNow(wallNow, anchoredNow) >= leaseInstant(lease.expiresUtc)) {
            return PilotLeaseRefusal.EXPIRED
        }
        return null
    }
}

/**
 * Canonical lease timestamp: fixed-width UTC with exactly nine fractional
 * digits (`2026-12-16T12:00:00.500000000Z`), so SQLite lexicographic order on
 * `last_seen_utc` is chronological order. The legacy variable-width form
 * (`...00Z` versus `...00.500Z`, where `Z` sorts after `.`) made a fractional
 * observation in the same second compare as older than the whole second, so
 * the monotone touch silently dropped it. Legacy values are still parsed and
 * are canonicalized by SQL comparisons and by the registry repair on open.
 */
internal fun Instant.toLeaseUtc(): String {
    val days = floorDiv(epochSeconds, 86_400L)
    val secondOfDay = epochSeconds - days * 86_400L
    val (year, month, day) = civilFromDays(days)
    require(year in 1..9999) { "lease_time" }
    fun pad(value: Long, width: Int) = value.toString().padStart(width, '0')
    return pad(year.toLong(), 4) + "-" + pad(month.toLong(), 2) + "-" + pad(day.toLong(), 2) +
        "T" + pad(secondOfDay / 3600, 2) + ":" + pad(secondOfDay % 3600 / 60, 2) + ":" +
        pad(secondOfDay % 60, 2) + "." + pad(nanosecondsOfSecond.toLong(), 9) + "Z"
}

/** Strict lease timestamp parse: whole second or 1-9 fractional digits, `Z` only. */
internal fun leaseInstant(value: String): Instant {
    val match = leaseUtc.matchEntire(value) ?: throw IllegalArgumentException("lease_time")
    val groups = match.groupValues
    val year = groups[1]; val month = groups[2]; val day = groups[3]
    val hour = groups[4]; val minute = groups[5]; val second = groups[6]
    val fraction = groups[7]
    val y = year.toInt()
    val mo = month.toInt()
    val d = day.toInt()
    val leap = y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)
    val monthDays = when (mo) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> if (leap) 29 else 28
        else -> 0
    }
    require(y >= 1 && d in 1..monthDays && hour.toInt() < 24 && minute.toInt() < 60 &&
        second.toInt() < 60) { "lease_time" }
    val epochSeconds = daysFromCivil(y, mo, d) * 86_400L +
        hour.toLong() * 3600 + minute.toLong() * 60 + second.toLong()
    return Instant.fromEpochSeconds(epochSeconds, fraction.padEnd(9, '0').toInt())
}

/** Canonical form of a stored lease timestamp; unreadable values fail closed. */
internal fun canonicalLeaseUtc(value: String): String = leaseInstant(value).toLeaseUtc()

private val leaseUtc = Regex(
    "([0-9]{4})-([0-9]{2})-([0-9]{2})T([0-9]{2}):([0-9]{2}):([0-9]{2})(?:\\.([0-9]{1,9}))?Z")

private fun floorDiv(value: Long, divisor: Long): Long =
    if (value >= 0 || value % divisor == 0L) value / divisor else value / divisor - 1

// Civil date <-> epoch day conversions (Howard Hinnant's algorithms), so the
// canonical format never depends on Instant.toString() fractional trimming.
private fun daysFromCivil(year: Int, month: Int, day: Int): Long {
    val y = if (month <= 2) year - 1 else year
    val era = floorDiv(y.toLong(), 400)
    val yearOfEra = y - era * 400
    val monthPrime = (month + 9) % 12
    val dayOfYear = (153 * monthPrime + 2) / 5 + day - 1
    val dayOfEra = yearOfEra * 365 + yearOfEra / 4 - yearOfEra / 100 + dayOfYear
    return era * 146_097 + dayOfEra - 719_468
}

private fun civilFromDays(epochDay: Long): Triple<Int, Int, Int> {
    val z = epochDay + 719_468
    val era = floorDiv(z, 146_097)
    val dayOfEra = z - era * 146_097
    val yearOfEra = (dayOfEra - dayOfEra / 1460 + dayOfEra / 36_524 - dayOfEra / 146_096) / 365
    val dayOfYear = dayOfEra - (365 * yearOfEra + yearOfEra / 4 - yearOfEra / 100)
    val monthPrime = (5 * dayOfYear + 2) / 153
    val day = dayOfYear - (153 * monthPrime + 2) / 5 + 1
    val month = if (monthPrime < 10) monthPrime + 3 else monthPrime - 9
    val year = yearOfEra + era * 400 + if (month <= 2) 1 else 0
    return Triple(year.toInt(), month.toInt(), day.toInt())
}
