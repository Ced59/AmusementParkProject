package apf.mobile.infrastructure.pack.local

import android.content.Context
import android.system.Os
import android.system.OsConstants
import apf.mobile.application.*
import java.io.File
import java.io.RandomAccessFile

/** Only an isolated synthetic Dev scope. All reads and writes hold one non-blocking
 * process/file fence. No production pack, IMP-017 database, account or journal access. */
internal class AndroidAtomicInstallRecipe(context: Context) {
    private val app = context.applicationContext
    private val directory = File(app.noBackupFilesDir, "imp019-recipe-only")
    private val registryFile = File(directory, "registry.db")

    init { require(app.packageName in setOf("fun.amusementparks.dev", "fun.amusementparks.dev.debug")) }

    private class InjectedFailure : IllegalStateException("fixture_injected_failure")

    private val pendingRemoval = LocalPackRemovalConfirmation { java.util.UUID.randomUUID().toString() }

    private fun <T> withFence(block: () -> T): T {
        check(directory.isDirectory || directory.mkdir())
        syncDirectory(directory.parentFile!!)
        RandomAccessFile(File(directory, "recipe.lock"), "rw").use { lockFile ->
            val lease = checkNotNull(lockFile.channel.tryLock()) { "fixture_busy" }
            try { return block() } finally { lease.release() }
        }
    }

    private fun <T> withRegistry(
        block: (LocalPackRegistry, AndroidInstallFixture, (LocalPackIdentity) -> Boolean) -> T
    ): T {
        val bytes = app.assets.open("imp019-install-fixtures.json").use { stream ->
            val buffer = ByteArray(16 * 1024 + 1)
            var size = 0
            while (size < buffer.size) {
                val count = stream.read(buffer, size, buffer.size - size)
                if (count < 0) break
                check(count > 0)
                size += count
            }
            require(size in 1..16 * 1024)
            buffer.copyOf(size)
        }
        val fixture = AndroidInstallFixture(bytes)
        val newRegistry = !registryFile.exists()
        if (newRegistry) {
            // A missing registry beside existing revision files is not a new scope.
            require(!revisionFile(1).exists() && !revisionFile(2).exists())
            check(registryFile.createNewFile())
            syncDirectory(directory)
        }
        require(registryFile.length() <= 2_097_152L)
        val db = AndroidLocalPackSqliteConnection.openRegistry(registryFile)
        try {
            require(db.query("PRAGMA journal_mode=DELETE", maximumRows = 1) == listOf(listOf("delete")))
            db.execute("PRAGMA synchronous=FULL")
            require(db.query("PRAGMA synchronous", maximumRows = 1) == listOf(listOf("2")))
            val registry = LocalPackRegistry(db, "fixture-park", "fr", "essential", newRegistry)
            if (newRegistry) syncDirectory(directory)
            fun eligible(identity: LocalPackIdentity): Boolean = try {
                val prepared = fixture.prepare(identity.revisionSequence, identity.revisionSequence - 1)
                LocalPackIdentity.from(prepared) == identity && verifyFile(identity, prepared)
            } catch (_: Exception) { false }
            return block(registry, fixture, ::eligible)
        } finally { db.close() }
    }

    fun run(action: PackRecipeAction): PackRecipeResult = withFence {
        pendingRemoval.cancel()
        if (action == PackRecipeAction.INSTALL_RESET) {
            for (name in listOf("registry.db", "r1.db", "r2.db")) {
                deleteExact(File(directory, name))
            }
            syncDirectory(directory)
            PackRecipeResult(PackRecipeOutcome.INSTALL_RESET)
        } else withRegistry { registry, fixture, eligible ->
            val before = registry.state()
            val outcome = when (action) {
                PackRecipeAction.INSTALL_FIRST -> {
                    if (before.highWater == 0L) install(registry, fixture, 1, eligible, null)
                    else require(before.active?.revisionSequence == 1L) { "fixture_reset_required" }
                    PackRecipeOutcome.INSTALL_COMMITTED
                }
                PackRecipeAction.INSTALL_UPDATE -> {
                    require(before.highWater == 1L && before.active?.revisionSequence == 1L)
                    install(registry, fixture, 2, eligible, null)
                    PackRecipeOutcome.INSTALL_COMMITTED
                }
                PackRecipeAction.INSTALL_FAIL_BEFORE, PackRecipeAction.INSTALL_FAIL_DURING -> {
                    require(before.highWater == 1L && before.active?.revisionSequence == 1L)
                    try {
                        install(registry, fixture, 2, eligible, action)
                        error("fixture_expected_failure")
                    } catch (_: InjectedFailure) {
                        require(registry.state() == before && eligible(checkNotNull(before.active)))
                    }
                    PackRecipeOutcome.INSTALL_FAILURE_PRESERVED
                }
                PackRecipeAction.INSTALL_RECOVER -> PackRecipeOutcome.INSTALL_RECOVERED
                PackRecipeAction.INSTALL_REVOKE -> {
                    require(before.active?.revisionSequence == 2L && before.previous?.revisionSequence == 1L)
                    registry.revoke(2)
                    PackRecipeOutcome.INSTALL_RECOVERED
                }
                else -> error("fixture_action")
            }
            val state = registry.recover(eligible)
            cleanup(state)
            val identity = state.active
            val prepared = identity?.let { fixture.prepare(it.revisionSequence, it.revisionSequence - 1) }
            PackRecipeResult(outcome, prepared?.catalog?.name,
                prepared?.catalog?.items?.map { it.name } ?: emptyList(),
                databaseBytes = identity?.let { revisionFile(it.revisionSequence).length() },
                activeRevision = identity?.revisionSequence, previousRevision = state.previous?.revisionSequence,
                highWater = state.highWater)
        }
    }

    /** Controlled Dev scenarios only. The signed fixture clock, network and
     * session inputs never represent production rights or device connectivity. */
    fun manage(request: ManagementRecipeRequest): ManagementRecipeResult = withFence {
        withRegistry { registry, fixture, eligible ->
            val scope = PackChoiceScope("fixture-park", request.locale, request.tier)
            scope.validate()
            val exactScope = scope.locale == "fr" && scope.tier == "essential"
            val before = registry.state()
            // Never advertise a candidate at or below high-water as a fresh download.
            // Reinstalling a detached exact revision needs a separate audited policy.
            val manifest = if (exactScope && before.highWater < 2)
                fixture.prepare(before.highWater + 1, before.highWater).manifest else null
            val offer = manifest?.let {
                PackChoiceOffer(scope, it.totalTransferBytes, it.totalExpandedBytes, it.requiredFreeBytes, true)
            }
            val free = directory.usableSpace
            val evaluatedFree = if (request.simulateLowSpace) 0L else free
            val reserve = 4_194_304L
            val network = PackNetwork.valueOf(request.network.name)
            val choice = LocalPackManagementPolicy.choice(scope, offer, network,
                request.allowMetered, evaluatedFree, reserve)

            var removal: String? = null
            var confirmation: String? = null
            var journalIntact: Boolean? = null
            when (request.action) {
                ManagementRecipeAction.INSPECT -> {
                    pendingRemoval.cancel()
                    // Finish a previously committed detach whose bounded file cleanup was interrupted.
                    if (before.highWater > 0 && before.active == null && before.previous == null) cleanup(before)
                }
                ManagementRecipeAction.CANCEL_REMOVAL -> {
                    pendingRemoval.cancel()
                    removal = "CANCELLED"
                }
                ManagementRecipeAction.PREVIEW_REMOVAL -> {
                    pendingRemoval.cancel()
                    if (!exactScope) removal = "WRONG_SCOPE"
                    else {
                        val decision = LocalPackManagementPolicy.removal(before, null, false)
                        removal = decision.name
                        if (decision == PackRemovalDecision.CONFIRMATION_REQUIRED) {
                            confirmation = pendingRemoval.issue(before)
                        }
                    }
                }
                ManagementRecipeAction.CONFIRM_REMOVAL -> {
                    val pending = pendingRemoval.consume(request.confirmation) // One-shot even when refused.
                    if (!exactScope) removal = "WRONG_SCOPE"
                    else if (pending == null) removal = "CONFIRMATION_EXPIRED"
                    else {
                        val privateFixture = AndroidManagementJournalFixture(app)
                        val journalDigest = privateFixture.digest()
                        val decision = registry.detachForRemoval(pending, request.simulateReaderSession)
                        removal = decision.name
                        if (decision == PackRemovalDecision.READY) {
                            val detached = registry.state()
                            check(detached.active == null && detached.previous == null && detached.highWater == before.highWater)
                            cleanup(detached)
                            removal = "REMOVED"
                        }
                        journalIntact = privateFixture.digest().contentEquals(journalDigest)
                        check(journalIntact == true) { "fixture_private_changed" }
                    }
                }
            }

            val state = registry.state()
            val identity = state.active
            val activeManifest = identity?.let {
                fixture.prepare(it.revisionSequence, it.revisionSequence - 1).manifest
            }
            val expiry = activeManifest?.validityByDataType?.catalog?.let { kotlin.time.Instant.parse(it) }
            val now = if (request.freshness == ManagementRecipeFreshness.EXPIRED)
                expiry ?: kotlin.time.Instant.parse("2027-01-01T00:00:00Z")
            else kotlin.time.Instant.parse("2026-12-08T00:00:00Z")
            val locallyRevoked = identity?.let(registry::isRevoked) == true
            val freshness = LocalPackManagementPolicy.freshness(expiry, now, true,
                !locallyRevoked && identity?.let(eligible) == true,
                locallyRevoked || (request.freshness == ManagementRecipeFreshness.WITHDRAWN && identity != null),
                false, network)
            val activeBytes = identity?.let { revisionBytes(it.revisionSequence) } ?: 0L
            val previousBytes = state.previous?.let { revisionBytes(it.revisionSequence) } ?: 0L
            val unreferencedBytes = (1L..2L).filter { it != identity?.revisionSequence && it != state.previous?.revisionSequence }
                .sumOf { revisionBytes(it) }
            ManagementRecipeResult(choiceCode = choice.name, freshnessCode = freshness.name,
                removalCode = removal, confirmation = confirmation, transferBytes = offer?.transferBytes,
                expandedBytes = offer?.expandedBytes, requiredFreeBytes = offer?.requiredFreeBytes,
                reserveBytes = reserve, actualFreeBytes = free, evaluatedFreeBytes = evaluatedFree,
                activeRevision = identity?.revisionSequence, previousRevision = state.previous?.revisionSequence,
                highWater = state.highWater, activeBytes = activeBytes, previousBytes = previousBytes,
                unreferencedBytes = unreferencedBytes, publishedUtc = activeManifest?.publishedAtUtc,
                expiryUtc = activeManifest?.validityByDataType?.catalog, journalFixtureIntact = journalIntact)
        }
    }

    private fun revisionBytes(sequence: Long): Long =
        listOf("", "-journal", "-wal", "-shm").sumOf { suffix ->
            val file = File(revisionFile(sequence).path + suffix)
            if (!file.exists()) 0L else {
                require(file.isFile && file.length() in 0L..2_097_152L)
                file.length()
            }
        }

    private fun install(registry: LocalPackRegistry, fixture: AndroidInstallFixture, sequence: Long,
                        eligible: (LocalPackIdentity) -> Boolean, failure: PackRecipeAction?) {
        val state = registry.state()
        require(sequence > state.highWater && state.active?.revisionSequence != sequence &&
            state.previous?.revisionSequence != sequence)
        val pack = fixture.prepare(sequence, state.highWater)
        val identity = LocalPackIdentity.from(pack)
        val file = revisionFile(sequence)
        // Unreferenced file at this exact slot can be a previous interrupted staging attempt.
        deleteExact(file)
        check(directory.usableSpace >= 4_194_304L) { "fixture_space" }
        check(file.createNewFile())
        val db = AndroidLocalPackSqliteConnection.open(file, false)
        try {
            require(db.query("PRAGMA journal_mode=DELETE", maximumRows = 1) == listOf(listOf("delete")))
            db.execute("PRAGMA synchronous=FULL")
            LocalPackCatalogWriter.write(db, pack)
        } finally { db.close() }
        require(verifyFile(identity, pack))
        RandomAccessFile(file, "rw").use { it.fd.sync() }
        syncDirectory(directory)
        if (failure == PackRecipeAction.INSTALL_FAIL_BEFORE) throw InjectedFailure()
        // Candidate file is durable before the registry commits. On any ambiguous
        // commit failure leave files untouched; recovery uses only registry pointers.
        check(registry.activate(identity, eligible) {
            if (failure == PackRecipeAction.INSTALL_FAIL_DURING) throw InjectedFailure()
        })
        syncDirectory(directory)
    }

    private fun verifyFile(identity: LocalPackIdentity, pack: PreparedLocalPack): Boolean {
        val file = revisionFile(identity.revisionSequence)
        if (!file.isFile || file.length() !in 1L..2_097_152L ||
            listOf("-wal", "-shm", "-journal").any { File(file.path + it).exists() }) return false
        val db = AndroidLocalPackSqliteConnection.open(file, true)
        try {
            val reader = LocalPackCatalogReader(db, identity)
            return db.query("PRAGMA quick_check(1)", maximumRows = 1) == listOf(listOf("ok")) &&
                db.query("PRAGMA foreign_key_check", maximumRows = 1).isEmpty() &&
                reader.matchesSignedCatalog(pack.catalog)
        } finally { db.close() }
    }

    private fun cleanup(state: LocalPackActivationState) {
        val retained = listOfNotNull(state.active?.revisionSequence, state.previous?.revisionSequence)
        for (sequence in 1L..2L) if (sequence !in retained) deleteExact(revisionFile(sequence))
        syncDirectory(directory)
    }

    private fun revisionFile(sequence: Long): File {
        require(sequence in 1L..2L)
        return File(directory, "r$sequence.db")
    }

    private fun deleteExact(file: File) {
        for (suffix in listOf("", "-journal", "-wal", "-shm")) {
            val target = File(file.path + suffix)
            check(!target.exists() || (target.isFile && target.delete()))
        }
    }

    private fun syncDirectory(file: File) {
        val fd = Os.open(file.absolutePath, OsConstants.O_RDONLY, 0)
        try {
            // O_DIRECTORY is not exposed by the Android SDK; check the opened descriptor itself.
            require(OsConstants.S_ISDIR(Os.fstat(fd).st_mode)) { "fixture_not_directory" }
            Os.fsync(fd)
        } finally { Os.close(fd) }
    }
}
