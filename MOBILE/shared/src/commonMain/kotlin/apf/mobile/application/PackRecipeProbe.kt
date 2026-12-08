package apf.mobile.application

/** Dev-only manual recipe. No real park availability, no production key, no telemetry. */
enum class PackRecipeAction { CREATE, READ, CORRUPT, CLEAR }
enum class PackRecipeOutcome { CREATED, READ, CORRUPTION_REJECTED, CLEARED, MISSING, ALREADY_EXISTS, FAILED }
data class PackRecipeResult(
    val outcome: PackRecipeOutcome,
    val parkName: String? = null,
    val items: List<String> = emptyList(),
    val elapsedMillis: Long? = null,
    val databaseBytes: Long? = null,
)
fun interface PackRecipeProbe {
    suspend fun run(action: PackRecipeAction): PackRecipeResult
}
