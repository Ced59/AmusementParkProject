package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.*
import apf.mobile.infrastructure.pack.download.DurablePilotChunkStaging
import apf.mobile.infrastructure.pack.download.PilotPackReadiness
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import platform.Foundation.*
import platform.posix.symlink
import kotlin.test.*
import kotlin.time.Instant

/** Native filesystem and SQLite, with explicit synthetic signature/gzip test doubles.
 * Production Apple signature and gzip adapters have separate native tests.
 */
@OptIn(ExperimentalForeignApi::class)
class IosDurablePilotStoreTest {
    private val context = syntheticContext().copy(platform = "ios")
    private val scope = PackChoiceScope("fixture-park", "fr", "essential")
    private val raw = linkedMapOf(
        "catalog" to """{"parkId":"fixture-park","isVisible":true,"name":"Parc fictif"}""".encodeToByteArray(),
        "zones" to "[]".encodeToByteArray(), "items" to "[]".encodeToByteArray(), "points" to "[]".encodeToByteArray()
    )
    private val template = Json.decodeFromString<PackManifestV1>(PackSyntheticFixture.payload)
    private val manifest = template.copy(chunks = raw.map { (role, bytes) ->
        val hash = packSha256 { update -> update(bytes, bytes.size) }.joinToString("") {
            (it.toInt() and 255).toString(16).padStart(2, '0')
        }
        template.chunks.single().copy(id = role, role = role, path = "$role.json.gz",
            transferBytes = bytes.size.toLong(), expandedBytes = bytes.size.toLong(),
            sha256 = hash, etag = "\"" + hash + "\"")
    }, totalTransferBytes = raw.values.sumOf { it.size.toLong() },
        totalExpandedBytes = raw.values.sumOf { it.size.toLong() }, requiredFreeBytes = raw.values.sumOf { it.size.toLong() } * 2)
    private val payload = Json.encodeToString(manifest).encodeToByteArray()
    private val evidence = LocalPackEvidence(syntheticEnvelope(payload), raw)
    private val end = Instant.parse(manifest.expiresAtUtc)
    private val key = PackTrustedKey(PackSyntheticFixture.keyId,
        PackContractReader.decodeBase64Url(PackSyntheticFixture.publicKeySpkiBase64Url, 200),
        Instant.parse("2026-12-01T00:00:00Z"), end)
    private val trust = PackTrustSnapshot(listOf(key), emptySet(), end)
    private val offer = PilotPackReadiness.Available(scope.parkId, scope.locale, manifest.revisionId,
        manifest.revisionSequence, end, Instant.parse("2026-12-08T00:00:10Z"),
        evidence.envelopeBytes, evidence.transferBytes)

    private fun store(base: PilotPrivateFile, snapshot: PackTrustSnapshot = trust,
        leasePolicy: ((Long, Instant) -> PackValidationContext)? = null,
        leaseIssuance: (() -> Pair<Instant, Long>?)? = null,
        deviceKeySha256: () -> String? = { null },
        wallNow: () -> Instant = { Instant.parse("2026-12-08T00:00:00Z") },
        anchoredNow: () -> PilotTrustedTime? = { null },
        policy: (Long) -> PackValidationContext =
        { context.copy(lastAcceptedSequence = it) }) =
        DurablePilotPackStore(base, scope, "ios", { snapshot }, policy,
            { keys -> PackSignatureVerifier { id, bytes, _ -> id in keys && bytes.contentEquals(payload) } },
            LocalPackGzipDecoder { bytes, _ -> bytes },
            { file, readOnly, _ -> IosLocalPackSqliteConnection.open(file.path, readOnly) },
            leasePolicy, leaseIssuance, deviceKeySha256, wallNow, anchoredNow)

    private suspend fun withDirectory(block: suspend (PilotPrivateFile) -> Unit) {
        val base = IosPilotPrivateFile(checkNotNull(IosPilotPrivateFile.canonical(NSTemporaryDirectory())))
            .child("apf-pilot-test-" + NSUUID().UUIDString)
        ensurePilotDirectory(base)
        try { block(base) }
        finally { check(NSFileManager.defaultManager.removeItemAtPath(base.path, error = null)) }
    }

    private fun scopeDirectory(base: PilotPrivateFile): PilotPrivateFile {
        val root = base.child("apf-pilot-packs-v1")
        ensurePilotDirectory(root)
        return root.child("fixture-park-fr-essential").also(::ensurePilotDirectory)
    }

    @Test fun interruptedInitialRegistryRecoversButFinalRegistryNeverResets() = runTest {
        withDirectory { base ->
            val scopeDir = scopeDirectory(base)
            scopeDir.child("registry.init.db").writeNew("interrupted".encodeToByteArray())
            scopeDir.child("registry.init.db-journal").writeNew(byteArrayOf(1))
            val first = store(base)
            assertEquals(0L, first.highWater())
            assertFalse(scopeDir.child("registry.init.db").exists())
            assertFalse(scopeDir.child("registry.init.db-journal").exists())
            assertTrue(scopeDir.child("registry.db").isFile)
            val identity = first.install(evidence, offer)
            assertEquals(1L, first.highWater())
            val reopened = store(base)
            assertEquals(identity, reopened.activeIdentity())
            assertEquals("Parc fictif", reopened.readActive()?.name)
            val selected = reopened.removalSnapshot()
            assertEquals("Parc fictif", reopened.readActiveFor(selected)?.name)
            assertNull(reopened.readActiveFor(selected.copy(active = null)))
            assertFailsWith<IllegalArgumentException> { reopened.install(evidence, offer) }

            val chunk = scopeDir.child("r1").child("catalog.gz")
            check(chunk.delete())
            chunk.writeNew(byteArrayOf(1, 2, 3))
            assertNull(reopened.readActive())
            assertNull(reopened.readActiveFor(selected))
            assertNull(reopened.activeIdentity())
            assertEquals(1L, reopened.highWater())
            check(scopeDir.child("registry.db").delete())
            assertFails { store(base).highWater() }
            assertFalse(scopeDir.child("registry.db").exists())
        }
    }

    @Test fun cancellationBeforeCommitRetainsHighWaterAndPermitsRetry() = runTest {
        withDirectory { base ->
            val job = Job()
            var policyReads = 0
            val cancelled = store(base) { highWater ->
                // First context, candidate verification, eligibility, then precommit.
                if (++policyReads == 4) job.cancel()
                context.copy(lastAcceptedSequence = highWater)
            }
            try {
                assertFailsWith<CancellationException> { withContext(job) { cancelled.install(evidence, offer) } }
                assertEquals(4, policyReads)
            } finally { job.cancel() }
            val reopened = store(base)
            assertEquals(0L, reopened.highWater())
            assertNull(reopened.readActive())
            assertEquals(1L, reopened.install(evidence, offer).revisionSequence)
        }
    }

    @Test fun independentlyKnownWithdrawalRemainsDeniedAfterReopenAndPolicyReplacement() = runTest {
        withDirectory { base ->
            val initial = store(base)
            initial.install(evidence, offer)
            assertNotNull(initial.readActive())
            val before = initial.removalSnapshot()
            val withdrawn = store(base) { highWater ->
                context.copy(lastAcceptedSequence = highWater, revokedRevisionIds = setOf(manifest.revisionId))
            }
            assertNull(withdrawn.activeIdentity())
            assertNull(withdrawn.readActive())
            assertEquals(1L, withdrawn.highWater())
            // Even a later policy that accidentally omits the known withdrawal
            // cannot resurrect this exact registered revision.
            val reopened = store(base)
            assertNull(reopened.activeIdentity())
            assertNull(reopened.readActive())
            assertEquals(before, reopened.removalSnapshot())
            assertTrue(scopeDirectory(base).child("r1").exists())
            assertEquals(PackRemovalDecision.READY, reopened.remove(before).decision)
            assertEquals(1L, reopened.highWater())
            assertFailsWith<IllegalArgumentException> { reopened.install(evidence, offer) }
        }
    }

    @Test fun approvedWithdrawalSurvivesUnavailableClockAndLaterPolicyOmission() = runTest {
        withDirectory { base ->
            val initial = store(base)
            initial.install(evidence, offer)
            assertNotNull(initial.readActive())
            val state = initial.removalSnapshot()
            val withdrawnSnapshot = PackTrustSnapshot(listOf(key), emptySet(), end, setOf(manifest.revisionId))
            val withdrawn = store(base, withdrawnSnapshot) { error("pilot_clock_untrusted") }
            assertEquals(state, withdrawn.managementSnapshot().state)
            assertNull(withdrawn.activeIdentity())
            assertNull(withdrawn.readActiveFor(state))
            val reopened = store(base)
            assertNull(reopened.readActive())
            assertNull(reopened.activeIdentity())
            assertEquals(state, reopened.removalSnapshot())
            assertEquals(1L, reopened.highWater())
            assertEquals(PackRemovalDecision.READY, reopened.remove(state).decision)
        }
    }

    @Test fun anchoredTimeRefusesExpiredLeaseDespiteStaleWithdrawalProofAndRolledBackWall() = runTest {
        withDirectory { base ->
            val fingerprint = "b".repeat(64)
            val issued = Instant.parse("2026-12-08T00:00:00Z")
            val leasePolicy: (Long, Instant) -> PackValidationContext = { highWater, at ->
                context.copy(lastAcceptedSequence = highWater, now = at, earliestNow = at)
            }
            var anchored: PilotTrustedTime? = PilotTrustedTime(issued, issued)
            val initial = store(base, leasePolicy = leasePolicy,
                leaseIssuance = { issued to 7L }, deviceKeySha256 = { fingerprint },
                wallNow = { issued }, anchoredNow = { anchored })
            val identity = initial.install(evidence, offer)
            assertEquals(end, Instant.parse(identity.expiresUtc))

            // Withdrawal proof expired (fresh policy unavailable) but the
            // same-boot UTC anchor is still valid; wall clock rolled back.
            val stale: (Long) -> PackValidationContext = { error("pilot_withdrawals_unavailable") }
            val rolledBackWall = { Instant.parse("2026-12-20T00:00:00Z") }
            val beforeExpiry = Instant.parse("2026-12-31T23:59:59Z")
            anchored = PilotTrustedTime(beforeExpiry, beforeExpiry)
            val readable = store(base, leasePolicy = leasePolicy,
                deviceKeySha256 = { fingerprint }, wallNow = rolledBackWall,
                anchoredNow = { anchored }, policy = stale)
            assertNull(readable.leaseRefusal())
            assertEquals("Parc fictif", readable.readActive()?.name)

            // Authenticated time reaches expiry: refused despite the wall clock.
            anchored = PilotTrustedTime(end, end)
            val expired = store(base, leasePolicy = leasePolicy,
                deviceKeySha256 = { fingerprint }, wallNow = rolledBackWall,
                anchoredNow = { anchored }, policy = stale)
            assertEquals(PilotLeaseRefusal.EXPIRED, expired.leaseRefusal())
            assertNull(expired.readActive())
            assertNull(expired.activeIdentity())

            // Anchor lost (reboot) afterwards: the persisted last observed
            // instant keeps the expired pack unreadable.
            anchored = null
            val anchorless = store(base, leasePolicy = leasePolicy,
                deviceKeySha256 = { fingerprint }, wallNow = rolledBackWall,
                anchoredNow = { anchored }, policy = stale)
            assertEquals(PilotLeaseRefusal.EXPIRED, anchorless.leaseRefusal())
            assertNull(anchorless.readActive())
            assertNull(anchorless.activeIdentity())
        }
    }


    @Test fun freshProofRefusalPastExpiryPersistsObservedTime() = runTest {
        withDirectory { base ->
            val fingerprint = "b".repeat(64)
            val issued = Instant.parse("2026-12-08T00:00:00Z")
            val leasePolicy: (Long, Instant) -> PackValidationContext = { highWater, at ->
                context.copy(lastAcceptedSequence = highWater, now = at, earliestNow = at)
            }
            var anchored: PilotTrustedTime? = PilotTrustedTime(issued, issued)
            val initial = store(base, leasePolicy = leasePolicy,
                leaseIssuance = { issued to 7L }, deviceKeySha256 = { fingerprint },
                wallNow = { issued }, anchoredNow = { anchored })
            initial.install(evidence, offer)

            // Fresh withdrawal proof still available past expiry: opening is
            // refused, and the observed instant must be persisted anyway.
            val rolledBackWall = { Instant.parse("2026-12-20T00:00:00Z") }
            anchored = PilotTrustedTime(end, end)
            val freshExpired = store(base, leasePolicy = leasePolicy,
                deviceKeySha256 = { fingerprint }, wallNow = rolledBackWall,
                anchoredNow = { anchored },
                policy = { context.copy(lastAcceptedSequence = it, now = end, earliestNow = end) })
            assertNull(freshExpired.readActive())
            assertNull(freshExpired.activeIdentity())

            // Anchor lost (reboot), proof stale, wall rolled back: the pack
            // must not become readable again on the lease path.
            anchored = null
            val stale: (Long) -> PackValidationContext = { error("pilot_withdrawals_unavailable") }
            val anchorless = store(base, leasePolicy = leasePolicy,
                deviceKeySha256 = { fingerprint }, wallNow = rolledBackWall,
                anchoredNow = { anchored }, policy = stale)
            assertEquals(PilotLeaseRefusal.EXPIRED, anchorless.leaseRefusal())
            assertNull(anchorless.readActive())
            assertNull(anchorless.activeIdentity())
        }
    }

    @Test fun legacyLeaseClockIsRepairedOnOpenAndFractionalExpiryTouchPersists() = runTest {
        withDirectory { base ->
            val fingerprint = "b".repeat(64)
            val issued = Instant.parse("2026-12-08T00:00:00.500Z")
            val leasePolicy: (Long, Instant) -> PackValidationContext = { highWater, at ->
                context.copy(lastAcceptedSequence = highWater, now = at, earliestNow = at)
            }
            var anchored: PilotTrustedTime? = PilotTrustedTime(issued, issued)
            val initial = store(base, leasePolicy = leasePolicy,
                leaseIssuance = { issued to 7L }, deviceKeySha256 = { fingerprint },
                wallNow = { issued }, anchoredNow = { anchored })
            initial.install(evidence, offer)

            fun registry(block: (IosLocalPackSqliteConnection) -> Unit) {
                val db = IosLocalPackSqliteConnection.open(
                    scopeDirectory(base).child("registry.db").path, false)
                try { block(db) } finally { db.close() }
            }
            fun stored(sql: String): String? {
                var value: String? = null
                registry { value = it.query(sql, maximumRows = 1).singleOrNull()?.singleOrNull() }
                return value
            }
            // Fractional issuance is persisted in canonical nine-digit form.
            assertEquals("2026-12-08T00:00:00.500000000Z",
                stored("SELECT issued_utc FROM pack_visit_lease"))
            assertEquals("2026-12-08T00:00:00.500000000Z",
                stored("SELECT last_seen_utc FROM pack_visit_lease"))

            // Rewrite as a legacy database: pre-canonical lexicographic
            // trigger and a whole-second last_seen at the expiry second.
            val legacyTrigger = "CREATE TRIGGER lease_immutable BEFORE UPDATE ON pack_visit_lease " +
                "WHEN NEW.park_id <> OLD.park_id OR NEW.locale <> OLD.locale OR NEW.tier <> OLD.tier " +
                "OR NEW.revision_sequence <> OLD.revision_sequence OR NEW.revision_id <> OLD.revision_id " +
                "OR NEW.manifest_sha256 <> OLD.manifest_sha256 OR NEW.device_key_sha256 <> OLD.device_key_sha256 " +
                "OR NEW.issued_utc <> OLD.issued_utc OR NEW.expires_utc <> OLD.expires_utc " +
                "OR NEW.withdrawal_sequence <> OLD.withdrawal_sequence OR NEW.last_seen_utc < OLD.last_seen_utc " +
                "BEGIN SELECT RAISE(ABORT, 'lease_immutable'); END"
            registry { db ->
                db.transaction {
                    db.execute("DROP TRIGGER lease_immutable")
                    db.execute(legacyTrigger)
                    db.execute("UPDATE pack_visit_lease SET last_seen_utc='2027-01-01T00:00:00Z'")
                }
            }

            // Authenticated time half a second past expiry: the fractional
            // observation in the expiry second must be recorded despite the
            // legacy whole-second stored value, with no version bump.
            val stale: (Long) -> PackValidationContext = { error("pilot_withdrawals_unavailable") }
            val rolledBackWall = { Instant.parse("2026-12-20T00:00:00Z") }
            val pastExpiry = Instant.parse("2027-01-01T00:00:00.500Z")
            anchored = PilotTrustedTime(pastExpiry, pastExpiry)
            val expired = store(base, leasePolicy = leasePolicy,
                deviceKeySha256 = { fingerprint }, wallNow = rolledBackWall,
                anchoredNow = { anchored }, policy = stale)
            assertEquals(PilotLeaseRefusal.EXPIRED, expired.leaseRefusal())
            assertEquals("2027-01-01T00:00:00.500000000Z",
                stored("SELECT last_seen_utc FROM pack_visit_lease"))
            assertTrue(stored("SELECT sql FROM sqlite_master WHERE type='trigger' " +
                "AND name='lease_immutable'")!!.contains("length(NEW.last_seen_utc) = 20"))
            assertEquals("2", stored("PRAGMA user_version"))

            // Anchor lost and wall clock rolled back: still expired.
            anchored = null
            val anchorless = store(base, leasePolicy = leasePolicy,
                deviceKeySha256 = { fingerprint }, wallNow = rolledBackWall,
                anchoredNow = { anchored }, policy = stale)
            assertEquals(PilotLeaseRefusal.EXPIRED, anchorless.leaseRefusal())
            assertNull(anchorless.readActive())

            // An unreadable stored value fails closed on open, unmutated.
            registry { db ->
                db.transaction {
                    db.execute("DROP TRIGGER lease_immutable")
                    db.execute(legacyTrigger)
                    db.execute("UPDATE pack_visit_lease SET last_seen_utc='not-a-date'")
                }
            }
            var refused = false
            try {
                store(base, leasePolicy = leasePolicy,
                    deviceKeySha256 = { fingerprint }, wallNow = rolledBackWall,
                    anchoredNow = { anchored }, policy = stale).highWater()
            } catch (_: IllegalArgumentException) { refused = true }
            assertTrue(refused)
            assertEquals("not-a-date", stored("SELECT last_seen_utc FROM pack_visit_lease"))
            assertFalse(stored("SELECT sql FROM sqlite_master WHERE type='trigger' " +
                "AND name='lease_immutable'")!!.contains("length(NEW.last_seen_utc)"))
        }
    }

    @Test fun removalPreservesLedgerAndRetriesOnlyExactDetachedScope() = runTest {
        withDirectory { base ->
            val first = store(base)
            val before = first.removalSnapshot()
            first.install(evidence, offer)
            val installed = first.removalSnapshot()
            assertEquals(PackRemovalDecision.STATE_CHANGED, first.remove(before).decision)
            assertEquals("Parc fictif", first.readActive()?.name)

            val dir = scopeDirectory(base)
            val unrelated = base.child("journal-separate.db")
            unrelated.writeNew(byteArrayOf(7, 8, 9))
            // Unknown entry must not be deleted; detachment is still durable.
            val unexpected = dir.child("r1").child("unexpected")
            unexpected.writeNew(byteArrayOf(3))
            val result = first.remove(installed)
            assertEquals(PackRemovalDecision.READY, result.decision)
            assertTrue(result.cleanupPending)
            assertTrue(unexpected.exists())
            val reopened = store(base)
            assertNull(reopened.readActive())
            assertEquals(1L, reopened.highWater())
            assertEquals(PackRemovalDecision.STATE_CHANGED, reopened.remove(installed).decision)
            check(unexpected.delete())
            val residual = reopened.managementSnapshot()
            assertTrue(residual.cleanupPending)
            assertNull(residual.state.active)
            assertEquals(1L, residual.state.highWater)
            val retry = reopened.remove(residual.state)
            assertEquals(PackRemovalDecision.NOTHING_INSTALLED, retry.decision)
            assertFalse(reopened.managementSnapshot().cleanupPending)
            assertFalse(retry.cleanupPending)
            assertFalse(dir.child("r1").exists())
            assertContentEquals(byteArrayOf(7, 8, 9), unrelated.readExact(3))
            assertEquals(1L, reopened.highWater())
            // Exact retained revision reinstalls after removal (2026-12-16 fix).
            assertEquals(1L, reopened.install(evidence, offer).revisionSequence)
            assertEquals("Parc fictif", reopened.readActive()?.name)
        }
    }

    @Test fun durableCheckpointReopensAndNativeLockAndSymlinkAreRejected() = runTest {
        withDirectory { base ->
            val descriptor = manifest.chunks.first()
            val prefix = raw.getValue(descriptor.role).copyOf(3)
            val staging = DurablePilotChunkStaging(base, scope)
            staging.withManifest(manifest) { session ->
                assertTrue(session.readPrefix(descriptor).isEmpty())
                session.checkpoint(descriptor, prefix)
                assertFails { DurablePilotChunkStaging(base, scope).withManifest(manifest) {} }
            }
            DurablePilotChunkStaging(base, scope).withManifest(manifest) { session ->
                assertContentEquals(prefix, session.readPrefix(descriptor))
                session.discard(descriptor)
                assertTrue(session.readPrefix(descriptor).isEmpty())
            }
            val target = base.child("safe-target").also { it.writeNew(byteArrayOf(1)) }
            val link = base.child("unsafe-link")
            check(symlink(target.path, link.path) == 0)
            assertFalse(link.isSafe)
            assertFails { link.readExact(1) }
        }
    }
}
