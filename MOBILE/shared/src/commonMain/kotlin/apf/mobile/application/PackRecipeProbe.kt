package apf.mobile.application

/** Dev-only manual recipe. No real park availability, no production key, no telemetry. */
enum class PackRecipeAction { CREATE, READ, CORRUPT, CLEAR, DOWNLOAD_PAUSE, DOWNLOAD_RESUME, DOWNLOAD_CORRUPT, DOWNLOAD_CLEAR }
enum class PackRecipeOutcome { CREATED, READ, CORRUPTION_REJECTED, CLEARED, MISSING, ALREADY_EXISTS, FAILED, DOWNLOAD_PAUSED, DOWNLOAD_VERIFIED, DOWNLOAD_REJECTED, DOWNLOAD_CLEARED }
data class PackRecipeResult(
    val outcome: PackRecipeOutcome,
    val parkName: String? = null,
    val items: List<String> = emptyList(),
    val elapsedMillis: Long? = null,
    val databaseBytes: Long? = null,
    val receivedBytes: Long? = null,
    val resumedBytes: Long? = null,
    val partialBytes: Long? = null,
)
fun interface PackRecipeProbe {
    suspend fun run(action: PackRecipeAction): PackRecipeResult
}
