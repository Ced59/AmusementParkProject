package apf.mobile.application

/** Dev-only controlled inputs, not evidence about the phone's network, server or rights. */
enum class ManagementRecipeNetwork { UNMETERED, METERED, OFFLINE, UNKNOWN }
enum class ManagementRecipeFreshness { WITHIN_TTL, EXPIRED, WITHDRAWN }
enum class ManagementRecipeAction { INSPECT, PREVIEW_REMOVAL, CONFIRM_REMOVAL, CANCEL_REMOVAL }
data class ManagementRecipeRequest(
    val action: ManagementRecipeAction = ManagementRecipeAction.INSPECT,
    val locale: String = "fr",
    val tier: String = "essential",
    val network: ManagementRecipeNetwork = ManagementRecipeNetwork.UNMETERED,
    val allowMetered: Boolean = false,
    val simulateLowSpace: Boolean = false,
    val freshness: ManagementRecipeFreshness = ManagementRecipeFreshness.WITHIN_TTL,
    val simulateReaderSession: Boolean = false,
    val confirmation: String? = null,
)
data class ManagementRecipeResult(
    val failed: Boolean = false,
    val choiceCode: String? = null,
    val freshnessCode: String? = null,
    val removalCode: String? = null,
    val confirmation: String? = null,
    val transferBytes: Long? = null,
    val expandedBytes: Long? = null,
    val requiredFreeBytes: Long? = null,
    val reserveBytes: Long? = null,
    val actualFreeBytes: Long? = null,
    val evaluatedFreeBytes: Long? = null,
    val activeRevision: Long? = null,
    val previousRevision: Long? = null,
    val highWater: Long? = null,
    val activeBytes: Long = 0,
    val previousBytes: Long = 0,
    val unreferencedBytes: Long = 0,
    val publishedUtc: String? = null,
    val expiryUtc: String? = null,
    val journalFixtureIntact: Boolean? = null,
)
