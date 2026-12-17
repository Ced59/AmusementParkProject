package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.pack.download.PilotPackReadiness
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Real Essential bytes, separate from every Dev diagnostic/fixture, account and journal.
 * One configured pilot scope per instance. Original envelope and chunks are retained
 * beside the app-created SQLite DB; every open reauthenticates and compares all rows.
 * Private non-backup directory, fsync before pointer commit, no TTL/lock stealing.
 *
 * Not registered in the app yet: caller must provision independent authenticated trust,
 * clock and revocation policy. Never use a fixture key or simulated time here.
 */
internal class DurablePilotPackStore(
    baseDirectory: PilotPrivateFile,
    private val scope: PackChoiceScope,
    private val platform: String,
    private val trust: () -> PackTrustSnapshot,
    private val policy: (Long) -> PackValidationContext,
    private val verifierFactory: (Map<String, ByteArray>) -> PackSignatureVerifier,
    gzip: LocalPackGzipDecoder,
    private val openSqlite: (PilotPrivateFile, Boolean, Boolean) -> LocalPackSqliteConnection,
    // Visit lease ports (owner decision 2026-12-16). Defaults keep fixture
    // compositions on the fresh-proof path; real compositions must supply all
    // four. deviceKeySha256 must never create a key on a read path.
    // anchoredNow is the independently authenticated UTC anchor (same boot),
    // supplied independently of withdrawal-proof freshness: an expired
    // withdrawal proof must not hide authenticated time from the lease expiry
    // check. Null means no anchor is currently available (offline restart).
    private val leasePolicy: ((Long, Instant) -> PackValidationContext)? = null,
    private val leaseIssuance: (() -> Pair<Instant, Long>?)? = null,
    private val deviceKeySha256: () -> String? = { null },
    private val wallNow: () -> Instant = { Clock.System.now() },
    private val anchoredNow: () -> PilotTrustedTime? = { null },
) : ManagedLocalPilotPackStore {
    private val root = baseDirectory.child("apf-pilot-packs-v1")
    private val directory = root.child(scope.parkId + "-" + scope.locale + "-essential")
    private val registryFile = directory.child("registry.db")
    private val preparer = LocalPackImportPreparer(gzip)
    private val revisionName = Regex("r([1-9][0-9]{0,9})")
    private val maxDatabaseBytes = 4L * 1024 * 1024
    private val reserveBytes = PILOT_LOCAL_RESERVE_BYTES

    init {
        scope.validate()
        require(scope.tier == "essential")
        require(platform in setOf("android", "ios"))
    }

    override suspend fun highWater(): Long = withContext(Dispatchers.IO) {
        fenced { withRegistry { it.state().highWater } }
    }

    override suspend fun activeIdentity(): LocalPackIdentity? = withContext(Dispatchers.IO) {
        fenced {
            withRegistry { registry ->
                val state = registry.state()
                refreshWithdrawals(registry, state)
                val identity = state.active ?: return@withRegistry null
                identity.takeIf { readableIdentity(registry, state, it) }
            }
        }
    }

    override suspend fun retainedHighWater(): LocalPackIdentity? = withContext(Dispatchers.IO) {
        fenced { withRegistry { it.retainedHighWater()?.takeIf { retained -> retained.second }?.first } }
    }

    override suspend fun leaseRefusal(): PilotLeaseRefusal? = withContext(Dispatchers.IO) {
        fenced {
            withRegistry { registry ->
                val state = registry.state()
                refreshWithdrawals(registry, state)
                val active = state.active ?: return@withRegistry PilotLeaseRefusal.UNAVAILABLE
                leaseRefusal(registry, active)
            }
        }
    }

    override suspend fun install(evidence: LocalPackEvidence,
                                 currentOffer: PilotPackReadiness.Available): LocalPackIdentity = withContext(Dispatchers.IO) {
        val jobContext = currentCoroutineContext()
        jobContext.ensureActive()
        fenced {
            withRegistry { registry ->
                val state = registry.state()
                persistKnownWithdrawals(registry, state, trust().knownRevisionWithdrawals())
                val retained = registry.retainedHighWater()?.takeIf { it.second }?.first
                val exactReinstall = retained != null &&
                    currentOffer.revisionSequence == state.highWater &&
                    currentOffer.revisionId == retained.revisionId &&
                    state.active == null && state.previous == null
                val validationHighWater = if (exactReinstall) state.highWater - 1 else state.highWater
                val context = currentContext(validationHighWater)
                persistKnownWithdrawals(registry, state, context.revokedRevisionIds)
                val pack = evidence.prepare(trust(), verifierFactory, context, preparer)
                val identity = LocalPackIdentity.from(pack)
                require(LocalPackInstallPolicy.isCurrent(currentOffer, pack, evidence, context, state.highWater, retained))
                require(state.contains(identity) &&
                    (identity.revisionSequence > state.highWater ||
                        (identity == retained && state.active == null && state.previous == null)))
                require(pack.manifest.requiredFreeBytes <= directory.usableSpace &&
                    reserveBytes <= directory.usableSpace - pack.manifest.requiredFreeBytes) { "pilot_space" }

                // Reclaim only unreferenced directories after reading the durable registry.
                // Never delete a candidate after an ambiguous commit; the next fenced
                // operation must inspect the registry first.
                cleanup(state)
                val candidate = revisionDirectory(identity.revisionSequence)
                check(!candidate.exists())
                ensurePilotDirectory(candidate)
                writeNew(candidate.child("envelope.json"), evidence.copyEnvelope())
                for (role in LocalPackEvidence.roles) writeNew(candidate.child("$role.gz"), evidence.copyChunk(role))
                val dbFile = candidate.child("catalog.db")
                check(dbFile.createNewFile())
                val db = openSqlite(dbFile, false, false)
                try {
                    durableSqlite(db)
                    require(LocalPackCatalogWriter.write(db, pack) == identity)
                } finally { db.close() }
                syncFile(dbFile)
                syncDirectory(candidate)
                syncDirectory(directory)

                jobContext.ensureActive()
                check(registry.activate(identity, { requested ->
                    if (requested == identity) {
                        val verified = verifyStored(requested, validationHighWater)
                        verified != null && LocalPackInstallPolicy.isCurrent(currentOffer, verified, evidence,
                            currentContext(validationHighWater), state.highWater, retained)
                    } else verifyStored(requested, requested.revisionSequence - 1) != null
                }, lease = newLease(identity, context)) {
                    // Recheck the independent trust, known revocations and offer deadline
                    // inside the same transaction, before advancing the active pointer.
                    jobContext.ensureActive()
                    val fresh = currentContext(validationHighWater)
                    val verified = readEvidence(identity.revisionSequence)
                        .prepare(trust(), verifierFactory, fresh, preparer)
                    require(LocalPackIdentity.from(verified) == identity &&
                        LocalPackInstallPolicy.isCurrent(currentOffer, verified, evidence, fresh, state.highWater, retained))
                    jobContext.ensureActive()
                }) { "pilot_activation" }
                syncDirectory(directory)
                // Defer cleanup to the next fenced install, so a cleanup failure cannot
                // falsely report a successfully committed activation as unsuccessful.
                identity
            }
        }
    }

    override suspend fun readActive(): LocalPackCatalog? = readVerifiedActive(null)

    override suspend fun readActiveFor(expected: LocalPackActivationState): LocalPackCatalog? =
        readVerifiedActive(expected)

    private suspend fun readVerifiedActive(expected: LocalPackActivationState?): LocalPackCatalog? =
        withContext(Dispatchers.IO) {
            fenced {
                withRegistry { registry ->
                    val state = registry.state()
                    val fresh = refreshWithdrawals(registry, state)
                    if (expected != null && state != expected) return@withRegistry null
                    val active = state.active ?: return@withRegistry null
                    if (registry.isRevoked(active)) return@withRegistry null
                    // Fresh proof renews the lease; without it, a valid lease still
                    // authorizes reading the exact accepted revision until expiry.
                    // Only the retained exact active identity can use seq-1 when checking
                    // its existing signature; this NEVER authorizes a new older import.
                    if (fresh) {
                        // Record observed time before verification, including
                        // when it refuses an expired pack: losing the anchor
                        // afterwards must not reactivate it on the lease path.
                        persistObservedLeaseTime(registry, active)
                        verifyStored(active, active.revisionSequence - 1)?.also {
                            renewLeaseIfPossible(registry, active)
                        }?.catalog
                    } else {
                        val lease = registry.lease()
                        if (leaseRefusal(registry, active, lease) != null) return@withRegistry null
                        val verified = verifyStored(active, active.revisionSequence - 1,
                            leaseContext(active, checkNotNull(lease))) ?: return@withRegistry null
                        registry.touchLease(lease.leaseNow(wallNow(), anchoredLatest()))
                        verified.catalog
                    }
                }
            }
        }

    override suspend fun removalSnapshot(): LocalPackActivationState = withContext(Dispatchers.IO) {
        fenced { withRegistry { it.state() } }
    }

    override suspend fun managementSnapshot(): PilotPackManagementSnapshot = withContext(Dispatchers.IO) {
        fenced {
            withRegistry { registry ->
                val state = registry.state()
                persistKnownWithdrawals(registry, state, trust().knownRevisionWithdrawals())
                PilotPackManagementSnapshot(state,
                    state.active == null && state.previous == null && revisions().isNotEmpty())
            }
        }
    }

    override suspend fun remove(confirmed: LocalPackActivationState): PilotPackRemovalResult = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        fenced {
            withRegistry { registry ->
                val current = registry.state()
                // Even a retry of cleanup must be explicitly bound to the current
                // registry. Never delete a revision installed since confirmation.
                if (current != confirmed) return@withRegistry PilotPackRemovalResult(PackRemovalDecision.STATE_CHANGED)
                // This store exposes only bounded copied catalogue values, no
                // live SQLite handles. All native readers are inside this fence.
                // Future visit sessions must coordinate before calling this port.
                val decision = registry.detachForRemoval(confirmed, readerSessionActive = false)
                if (decision != PackRemovalDecision.READY && decision != PackRemovalDecision.NOTHING_INSTALLED)
                    return@withRegistry PilotPackRemovalResult(decision)
                val detached = registry.state()
                check(detached.active == null && detached.previous == null && detached.highWater == current.highWater)
                // The transaction has committed. An interrupted or refused cleanup
                // leaves inert bytes, never a readable active pack or a reset ledger.
                val pending = try {
                    cleanup(detached)
                    false
                } catch (_: Exception) { true }
                PilotPackRemovalResult(decision, pending)
            }
        }
    }

    // Only independent authenticated policy can persist a withdrawal. HTTP
    // unavailability or an absent catalogue is never interpreted as an irreversible
    // revocation. The registry flag survives policy replacement and process restart.
    /**
     * Persist every known withdrawal first, then try a fresh proof. Returns
     * true only when a fresh context was established; false leaves the lease
     * path available and never erases restrictive history.
     */
    private fun refreshWithdrawals(registry: LocalPackRegistry, state: LocalPackActivationState): Boolean {
        persistKnownWithdrawals(registry, state, trust().knownRevisionWithdrawals())
        val context = try {
            currentContext(state.highWater)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return false
        }
        persistKnownWithdrawals(registry, state, context.revokedRevisionIds)
        return true
    }

    /**
     * Upper bound of the authenticated anchor, matching the fresh-proof path
     * where expiry is judged on `now` (the upper bound), never the lower one.
     */
    private fun anchoredLatest(): Instant? = anchoredNow()?.latest

    /**
     * Persist the last observed instant before deciding, including on an
     * EXPIRED refusal: once authenticated time has been seen past expiry,
     * losing the anchor (reboot) or rolling the wall clock back must not
     * make the pack readable again. Monotone touch, exact identity only.
     * Applies on the fresh-proof path too, not only the lease fallback.
     */
    private fun persistObservedLeaseTime(registry: LocalPackRegistry, active: LocalPackIdentity,
                                         lease: PilotVisitLease? = registry.lease()) {
        if (lease != null && lease.identity == active) {
            val observed = lease.leaseNow(wallNow(), anchoredLatest())
            if (observed > Instant.parse(lease.lastSeenUtc)) {
                registry.touchLease(observed)
            }
        }
    }

    private fun leaseRefusal(registry: LocalPackRegistry, active: LocalPackIdentity,
                             lease: PilotVisitLease? = registry.lease()): PilotLeaseRefusal? {
        val wall = wallNow()
        val anchored = anchoredLatest()
        persistObservedLeaseTime(registry, active, lease)
        if (leasePolicy == null) return PilotLeaseRefusal.RECONNECT
        val known = trust().knownRevisionWithdrawals()
        return PilotVisitLeasePolicy.refusal(lease, active, registry.isRevoked(active), known,
            deviceKeySha256(), wall, anchored)
    }

    private fun leaseContext(active: LocalPackIdentity, lease: PilotVisitLease): PackValidationContext {
        val provider = checkNotNull(leasePolicy) { "pilot_lease_unconfigured" }
        return provider(active.revisionSequence - 1, Instant.parse(lease.issuedUtc)).let {
            it.copy(revokedRevisionIds = it.revokedRevisionIds + trust().knownRevisionWithdrawals())
        }.also {
            require(it.parkId == scope.parkId && it.locale == scope.locale && it.tier == scope.tier &&
                it.platform == platform && it.capabilities == setOf("catalog") &&
                it.lastAcceptedSequence == active.revisionSequence - 1 && it.clockTrusted) { "pilot_lease_policy" }
        }
    }

    private fun readableIdentity(registry: LocalPackRegistry, state: LocalPackActivationState,
                                 identity: LocalPackIdentity): Boolean {
        if (registry.isRevoked(identity)) return false
        // Fresh context when available; otherwise the lease decision alone.
        val fresh = try {
            currentContext(state.highWater)
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
        return if (fresh) {
            persistObservedLeaseTime(registry, identity)
            verifyStored(identity, identity.revisionSequence - 1) != null
        } else {
            val lease = registry.lease()
            leaseRefusal(registry, identity, lease) == null &&
                verifyStored(identity, identity.revisionSequence - 1,
                    leaseContext(identity, checkNotNull(lease))) != null
        }
    }

    private fun newLease(identity: LocalPackIdentity, context: PackValidationContext): PilotVisitLease? {
        val issuance = leaseIssuance?.invoke() ?: return null
        val fingerprint = deviceKeySha256() ?: return null
        val issued = maxOf(issuance.first, context.notBeforeTime)
        return PilotVisitLease(identity, fingerprint, issued.toString(), identity.expiresUtc,
            issuance.second, maxOf(issued, wallNow(), anchoredLatest() ?: issued).toString())
    }

    private fun renewLeaseIfPossible(registry: LocalPackRegistry, active: LocalPackIdentity) {
        try {
            val context = currentContext(registry.state().highWater)
            newLease(active, context)?.let { registry.renewLease(it) }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // Renewal failure never revokes an existing valid lease.
        }
    }

    private fun persistKnownWithdrawals(registry: LocalPackRegistry, state: LocalPackActivationState,
                                       withdrawn: Set<String>) {
        for (identity in listOfNotNull(state.active, state.previous)) {
            if (identity.revisionId in withdrawn && !registry.isRevoked(identity)) {
                registry.revoke(identity.revisionSequence)
            }
        }
    }

    private fun currentContext(highWater: Long): PackValidationContext =
        policy(highWater).let {
            it.copy(revokedRevisionIds = it.revokedRevisionIds + trust().knownRevisionWithdrawals())
        }.also {
            require(it.parkId == scope.parkId && it.locale == scope.locale && it.tier == scope.tier &&
                it.platform == platform && it.capabilities == setOf("catalog") &&
                it.lastAcceptedSequence == highWater && it.clockTrusted) { "pilot_policy" }
        }

    private fun <T> fenced(block: () -> T): T {
        ensurePilotDirectory(root)
        ensurePilotDirectory(directory)
        val lock = directory.child("scope.lock")
        require(lock.isSafe)
        val lease = lock.acquire()
        try { return block() } finally { lease.release() }
    }

    private fun <T> withRegistry(block: (LocalPackRegistry) -> T): T {
        require(registryFile.isSafe)
        initializeRegistryIfAbsent()
        require(registryFile.isFile && registryFile.length() in 1L..maxDatabaseBytes)
        val db = openSqlite(registryFile, false, true)
        try {
            durableSqlite(db)
            return block(LocalPackRegistry(db, scope.parkId, scope.locale, scope.tier, false))
        } finally { db.close() }
    }

    private fun initializeRegistryIfAbsent() {
        val temp = directory.child("registry.init.db")
        val scratch = listOf(temp, directory.child(temp.name + "-journal"), directory.child(temp.name + "-wal"), directory.child(temp.name + "-shm"))
        // Only this never-published filename can be removed after interruption.
        // Never reset an existing final registry, including an empty/corrupt one.
        require(scratch.all { it.isSafe && (!it.exists() || it.isFile) })
        if (registryFile.exists()) {
            require(scratch.none { it.exists() }) { "pilot_registry_ambiguous" }
            return
        }
        require(revisions().isEmpty()) { "pilot_registry_missing" }
        require(listOf("-journal", "-wal", "-shm").none { directory.child(registryFile.name + it).exists() })
        for (file in scratch) if (file.exists()) check(file.delete())
        check(temp.createNewFile())
        val db = openSqlite(temp, false, false)
        try {
            durableSqlite(db)
            require(LocalPackRegistry(db, scope.parkId, scope.locale, scope.tier, true).state().highWater == 0L)
        } finally { db.close() }
        require(scratch.drop(1).none { it.exists() })
        syncFile(temp)
        // Exclusive scope fence held; final path must not already exist.
        check(!registryFile.exists())
        temp.renameTo(registryFile)
        syncDirectory(directory)
    }

    private fun durableSqlite(db: LocalPackSqliteConnection) {
        require(db.query("PRAGMA journal_mode=DELETE", maximumRows = 1) == listOf(listOf("delete")))
        db.execute("PRAGMA synchronous=FULL")
        require(db.query("PRAGMA synchronous", maximumRows = 1) == listOf(listOf("2")))
    }

    private fun verifyStored(identity: LocalPackIdentity, highWater: Long,
                             context: PackValidationContext? = null): PreparedLocalPack? {
        return try {
            identity.validate()
            val pack = readEvidence(identity.revisionSequence)
                .prepare(trust(), verifierFactory, context ?: currentContext(highWater), preparer)
            if (LocalPackIdentity.from(pack) != identity) return null
            val path = revisionDirectory(identity.revisionSequence).child("catalog.db")
            if (!path.isFile || !path.isSafe ||
                path.length() !in 1L..maxDatabaseBytes ||
                listOf("-wal", "-shm", "-journal").any { path.parent.child(path.name + it).exists() }) return null
            val db = openSqlite(path, true, false)
            try {
                val reader = LocalPackCatalogReader(db, identity)
                if (db.query("PRAGMA quick_check(1)", maximumRows = 1) != listOf(listOf("ok")) ||
                    db.query("PRAGMA foreign_key_check", maximumRows = 1).isNotEmpty() ||
                    !reader.matchesSignedCatalog(pack.catalog)) null else pack
            } finally { db.close() }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) { null }
    }

    private fun readEvidence(sequence: Long): LocalPackEvidence {
        val path = revisionDirectory(sequence)
        require(path.isDirectory && path.isSafe)
        return LocalPackEvidence(readBounded(path.child("envelope.json")),
            LocalPackEvidence.roles.associateWith { readBounded(path.child("$it.gz")) })
    }

    private fun readBounded(file: PilotPrivateFile): ByteArray {
        require(file.isSafe && file.isFile)
        return file.readExact(LocalPackEvidence.maximumObjectBytes)
    }

    private fun writeNew(file: PilotPrivateFile, bytes: ByteArray) {
        require(bytes.size in 1..LocalPackEvidence.maximumObjectBytes && file.isSafe)
        file.writeNew(bytes)
    }

    private fun revisions(): List<Long> {
        val entries = directory.listFiles()
        require(entries.size <= 12) { "pilot_inventory" }
        return entries.mapNotNull { file ->
            val match = revisionName.matchEntire(file.name)
            if (match == null) {
                require(file.name in setOf("scope.lock", "registry.db", "registry.db-journal", "registry.db-wal", "registry.db-shm",
                    "registry.init.db", "registry.init.db-journal", "registry.init.db-wal", "registry.init.db-shm")
                    && file.isFile && file.isSafe) { "pilot_inventory" }
                null
            } else {
                require(file.isDirectory && file.isSafe)
                match.groupValues[1].toLong().also { require(it in 1L..2147483647L) }
            }
        }
    }

    private fun cleanup(state: LocalPackActivationState) {
        val retained = listOfNotNull(state.active?.revisionSequence, state.previous?.revisionSequence)
        for (sequence in revisions()) if (sequence !in retained) {
            val folder = revisionDirectory(sequence)
            val files = folder.listFiles()
            val allowed = setOf("envelope.json", "catalog.db", "catalog.db-journal", "catalog.db-wal", "catalog.db-shm") +
                LocalPackEvidence.roles.map { "$it.gz" }
            // Validate every entry before deleting anything. No recursive deletion.
            require(files.size <= allowed.size && files.all {
                it.name in allowed && it.isFile && it.isSafe
            }) { "pilot_inventory" }
            for (file in files) check(file.delete())
            check(folder.delete())
        }
        syncDirectory(directory)
    }

    private fun revisionDirectory(sequence: Long): PilotPrivateFile {
        require(sequence in 1L..2147483647L)
        return directory.child("r$sequence")
    }

    private fun syncFile(file: PilotPrivateFile) {
        require(file.isFile && file.isSafe && file.length() in 1L..maxDatabaseBytes)
        file.sync()
    }

    private fun syncDirectory(file: PilotPrivateFile) {
        require(file.isDirectory && file.isSafe)
        file.sync()
    }
}
