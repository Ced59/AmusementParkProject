package apf.mobile.infrastructure.contract.pack

/**
 * Ordering contract for the Android UTC receipt re-pin migration.
 *
 * The legacy pair (main Keystore key + main sealed file) is never touched
 * until the migrated receipt is durably sealed under the CURRENT binding in
 * a separate staged pair (own key alias, own file). Only then may promotion
 * replace the main pair; the staged pair is discarded last. Any interruption
 * is recoverable on the next read:
 * - before staging is durable: the legacy pair is intact, migration retries;
 * - after staging, before/during promotion: the staged pair still holds the
 *   authenticated receipt under the current binding and promotion retries
 *   from it, even if promotion already replaced the main key;
 * - after promotion: the main pair is current and any staged leftover is a
 *   duplicate of the same bytes, safe to discard.
 *
 * Pure sequencing (no Android APIs) so the contract is JVM-testable; the
 * store supplies the real key/file operations as lambdas.
 */
internal class PilotUtcStagedMigration(
    private val readCurrent: () -> ByteArray?,
    private val readStaged: () -> ByteArray?,
    private val stage: (ByteArray) -> Unit,
    private val promote: (ByteArray) -> Unit,
    private val discardStaged: () -> Unit,
    private val readLegacy: () -> ByteArray?,
) {
    fun read(): ByteArray? {
        readCurrent()?.let { current ->
            discardStagedQuietly()
            return current
        }
        readStaged()?.let { staged ->
            if (promoteQuietly(staged)) discardStagedQuietly()
            return staged
        }
        val legacy = readLegacy() ?: return null
        // Fail closed WITHOUT touching the legacy pair when staging is not
        // durable: the anchor survives and the migration retries next read.
        try {
            stage(legacy)
        } catch (_: Exception) {
            return null
        }
        if (promoteQuietly(legacy)) discardStagedQuietly()
        return legacy
    }

    private fun promoteQuietly(bytes: ByteArray): Boolean = try {
        promote(bytes)
        true
    } catch (_: Exception) {
        false
    }

    private fun discardStagedQuietly() {
        try {
            discardStaged()
        } catch (_: Exception) {
            // Best effort: a leftover staged pair is re-examined next read.
        }
    }
}
