package apf.mobile.infrastructure.contract.pack

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Contract test for the UTC re-pin migration ordering (Codex P2 on PR #1596).
 *
 * The Android store itself has no JVM double for AndroidKeyStore/AtomicFile,
 * so this exercises the extracted sequencing ([PilotUtcStagedMigration])
 * with an in-memory model of the two key/file pairs. The model's promote()
 * deliberately reproduces the hazard from the finding: it replaces the main
 * key FIRST and only then writes the main file, so a promotion failure
 * leaves the legacy main pair undecryptable — recovery must then come from
 * the staged pair, never from the network.
 */
class PilotUtcStagedMigrationTest {
    private class Fake {
        val receipt = byteArrayOf(7, 8, 9)
        // Main pair: key identity + binding the stored bytes authenticate under.
        var mainKeyId: Int? = 1
        var mainBinding: String? = "legacy"
        var mainBytes: ByteArray? = receipt
        private val legacyKeyId = 1
        // Staged pair.
        var stagedKeyId: Int? = null
        var stagedBytes: ByteArray? = null
        private var nextKeyId = 2
        var failStage = false
        var failPromote = false
        var stagedDiscarded = false

        fun migration() = PilotUtcStagedMigration(
            readCurrent = {
                if (mainKeyId != null && mainBinding == "current") mainBytes else null
            },
            readStaged = { if (stagedKeyId != null) stagedBytes else null },
            stage = { bytes ->
                check(!failStage) { "stage_write_failed" }
                stagedKeyId = nextKeyId++
                stagedBytes = bytes
            },
            promote = { bytes ->
                // Hazard model: the fresh key replaces the old one BEFORE
                // the file write, exactly like KeyGenerator under one alias.
                mainKeyId = nextKeyId++
                check(!failPromote) { "promote_write_failed" }
                mainBinding = "current"
                mainBytes = bytes
            },
            discardStaged = {
                stagedKeyId = null
                stagedBytes = null
                stagedDiscarded = true
            },
            readLegacy = {
                if (mainKeyId == legacyKeyId && mainBinding == "legacy") mainBytes else null
            },
        )
    }

    @Test fun legacyMigrationStagesThenPromotesAndDiscardsStaged() {
        val fake = Fake()
        assertContentEquals(fake.receipt, fake.migration().read())
        assertEquals("current", fake.mainBinding)
        assertNull(fake.stagedKeyId)
        assertTrue(fake.stagedDiscarded)
    }

    @Test fun interruptedPromotionRecoversFromStagedPairOnNextRead() {
        val fake = Fake()
        fake.failPromote = true
        // Promotion replaced the main key then failed: the legacy pair is
        // undecryptable, but the read still returns the anchor because the
        // staged pair was made durable first, and it is retained.
        assertContentEquals(fake.receipt, fake.migration().read())
        assertNotNull(fake.stagedKeyId)
        assertNull(fake.readLegacyProbe())
        // Next launch: recovery comes from the staged pair and promotion
        // now completes; the staged pair is discarded afterwards.
        fake.failPromote = false
        assertContentEquals(fake.receipt, fake.migration().read())
        assertEquals("current", fake.mainBinding)
        assertNull(fake.stagedKeyId)
    }

    @Test fun stageFailureFailsClosedAndLeavesLegacyPairUntouched() {
        val fake = Fake()
        fake.failStage = true
        assertNull(fake.migration().read())
        // Legacy pair intact: once the write works again, migration retries
        // and succeeds without any online refresh.
        fake.failStage = false
        assertContentEquals(fake.receipt, fake.migration().read())
        assertEquals("current", fake.mainBinding)
    }

    @Test fun currentReceiptDiscardsLeftoverStagedDuplicate() {
        val fake = Fake()
        fake.mainBinding = "current"
        fake.stagedKeyId = 99
        fake.stagedBytes = fake.receipt
        assertContentEquals(fake.receipt, fake.migration().read())
        assertNull(fake.stagedKeyId)
        assertTrue(fake.stagedDiscarded)
    }

    @Test fun noReceiptAnywhereReturnsNull() {
        val fake = Fake()
        fake.mainKeyId = null
        fake.mainBinding = null
        fake.mainBytes = null
        assertNull(fake.migration().read())
    }

    // The fake's legacy readability, probed through a fresh migration whose
    // current/staged reads see the post-interruption state.
    private fun Fake.readLegacyProbe(): ByteArray? = PilotUtcStagedMigration(
        readCurrent = { null },
        readStaged = { null },
        stage = { },
        promote = { },
        discardStaged = { },
        readLegacy = {
            if (mainKeyId == 1 && mainBinding == "legacy") mainBytes else null
        },
    ).read()
}
