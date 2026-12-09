package apf.mobile.infrastructure.pack.local

import kotlin.time.Instant

/** Presentation/admission decisions only. Evidence is derived from authenticated
 * manifests and platform adapters, never from an editable UI flag. A ready decision
 * is not authorization to fetch, serve or activate a revision. */
internal enum class PackNetwork { OFFLINE, UNMETERED, METERED, UNKNOWN }
internal enum class PackChoiceDecision {
    NO_VERIFIED_OFFER, WRONG_SCOPE, UNSUPPORTED_TIER, NOT_CURRENT,
    OFFLINE, NETWORK_CONFIRMATION, SPACE_UNKNOWN, SPACE_INSUFFICIENT, READY
}
internal enum class PackFreshness { UNAVAILABLE, WITHDRAWN, UNKNOWN_TIME, EXPIRED, OFFLINE_COPY, CURRENT_COPY }
internal enum class PackRemovalDecision { NOTHING_INSTALLED, CONFIRMATION_REQUIRED, STATE_CHANGED, SESSION_ACTIVE, READY }

internal data class PackChoiceScope(val parkId: String, val locale: String, val tier: String) {
    fun validate() {
        require(Regex("[A-Za-z0-9][A-Za-z0-9_-]{0,95}").matches(parkId))
        require(locale in setOf("fr","en","de","es","it","nl","pl","pt"))
        require(tier in setOf("essential", "complete"))
    }
}

/** A trusted adapter must construct this only for an exact, verified revision.
 * Sizes are signed totals; reserve is separate local working-space budget. */
internal data class PackChoiceOffer(
    val scope: PackChoiceScope,
    val transferBytes: Long,
    val expandedBytes: Long,
    val requiredFreeBytes: Long,
    val currentRightsAndCompatibilityVerified: Boolean,
)

internal object LocalPackManagementPolicy {
    fun choice(scope: PackChoiceScope, offer: PackChoiceOffer?, network: PackNetwork,
               allowMetered: Boolean, freeBytes: Long?, reserveBytes: Long): PackChoiceDecision {
        scope.validate()
        require(reserveBytes >= 0)
        if (scope.tier != "essential") return PackChoiceDecision.UNSUPPORTED_TIER
        if (offer == null) return PackChoiceDecision.NO_VERIFIED_OFFER
        offer.scope.validate()
        if (offer.scope != scope) return PackChoiceDecision.WRONG_SCOPE
        if (!offer.currentRightsAndCompatibilityVerified) return PackChoiceDecision.NOT_CURRENT
        require(offer.transferBytes > 0 && offer.expandedBytes > 0 &&
            offer.transferBytes <= Long.MAX_VALUE - offer.expandedBytes &&
            offer.requiredFreeBytes >= offer.transferBytes + offer.expandedBytes)
        if (network == PackNetwork.OFFLINE) return PackChoiceDecision.OFFLINE
        if (network == PackNetwork.UNKNOWN ||
            (network == PackNetwork.METERED && !allowMetered)) return PackChoiceDecision.NETWORK_CONFIRMATION
        if (freeBytes == null || freeBytes < 0) return PackChoiceDecision.SPACE_UNKNOWN
        if (offer.requiredFreeBytes > freeBytes ||
            reserveBytes > freeBytes - offer.requiredFreeBytes) return PackChoiceDecision.SPACE_INSUFFICIENT
        return PackChoiceDecision.READY
    }

    /** Per-category signed expiry; local access still needs independent rights and
     * exact identity validation. No stale live data, and no claim that an offline
     * copy reflects a later server withdrawal. */
    fun freshness(expiresAt: Instant?, now: Instant?, clockTrusted: Boolean,
                  locallyVerified: Boolean, knownWithdrawn: Boolean,
                  exactOnlineRevalidated: Boolean, network: PackNetwork): PackFreshness {
        if (knownWithdrawn) return PackFreshness.WITHDRAWN
        if (!locallyVerified || expiresAt == null) return PackFreshness.UNAVAILABLE
        if (!clockTrusted || now == null) return PackFreshness.UNKNOWN_TIME
        if (now >= expiresAt) return PackFreshness.EXPIRED
        return if (exactOnlineRevalidated && network in setOf(PackNetwork.UNMETERED, PackNetwork.METERED))
            PackFreshness.CURRENT_COPY else PackFreshness.OFFLINE_COPY
    }

    /** Confirmation binds the exact registry state shown to the user. Recheck
     * while holding the same reader/writer fence used for registry detach. */
    fun removal(current: LocalPackActivationState, confirmed: LocalPackActivationState?,
                readerSessionActive: Boolean): PackRemovalDecision {
        current.validate()
        if (current.active == null && current.previous == null) return PackRemovalDecision.NOTHING_INSTALLED
        if (confirmed == null) return PackRemovalDecision.CONFIRMATION_REQUIRED
        if (confirmed != current) return PackRemovalDecision.STATE_CHANGED
        if (readerSessionActive) return PackRemovalDecision.SESSION_ACTIVE
        return PackRemovalDecision.READY
    }
}
