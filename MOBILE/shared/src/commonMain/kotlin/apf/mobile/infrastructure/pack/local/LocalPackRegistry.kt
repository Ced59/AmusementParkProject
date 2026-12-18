package apf.mobile.infrastructure.pack.local

import kotlin.time.Instant

/** Single private registry. Caller owns exclusive filesystem/reader fence for every
 * operation, including closing the connection. Eligibility is fresh server/fixture
 * evidence plus verified durable catalogue, never a caller assertion from UI. */
internal class LocalPackRegistry(
    private val db: LocalPackSqliteConnection,
    private val parkId: String,
    private val locale: String,
    private val tier: String,
    initialize: Boolean,
) {
    private val scope = listOf(parkId, locale, tier)
    private val where = "park_id=? AND locale=? AND tier=?"

    init {
        LocalPackActivationState(parkId, locale, tier).validate()
        require(!db.readOnly)
        db.execute("PRAGMA foreign_keys = ON")
        require(db.query("PRAGMA foreign_keys", maximumRows = 1) == listOf(listOf("1")))
        if (initialize) {
            require(db.query("PRAGMA user_version", maximumRows = 1) == listOf(listOf("0")) &&
                db.query("SELECT name FROM sqlite_master LIMIT 1", maximumRows = 1).isEmpty()) { "registry_not_empty" }
            db.transaction {
                LocalRegistrySql.statements.filterNot { it == "PRAGMA foreign_keys = ON" }.forEach { db.execute(it) }
            }
        }
        require(db.query("PRAGMA application_id", maximumRows = 1) == listOf(listOf("1095779922"))) { "registry_schema" }
        // Additive v1 -> v2 migration (visit lease table). No retroactive lease:
        // an existing pack needs one online reconnection to issue its lease.
        val version = db.query("PRAGMA user_version", maximumRows = 1).singleOrNull()?.singleOrNull()
        if (!initialize && version == "1") {
            db.transaction {
                migrationV2.forEach { db.execute(it) }
            }
        }
        require(db.query("PRAGMA user_version", maximumRows = 1) == listOf(listOf("2"))) { "registry_schema" }
        require(db.query("PRAGMA quick_check(1)", maximumRows = 1) == listOf(listOf("ok")) &&
            db.query("PRAGMA foreign_key_check", maximumRows = 1).isEmpty()) { "registry_integrity" }
        repairLeaseClock()
    }

    /**
     * In-place lease-clock repair, no schema version bump: databases written
     * before the canonical nine-digit `last_seen_utc` format carry the old
     * lexicographic `lease_immutable` trigger and possibly a whole-second or
     * short-fraction value. Compare the stored trigger with the contract one
     * and normalize the stored value, atomically: the old trigger is dropped
     * first inside the transaction because it would abort canonicalizing a
     * whole second (`...00.000000000Z` sorts before `...00Z`). An unreadable
     * stored value fails closed before any mutation.
     */
    private fun repairLeaseClock() {
        val storedTrigger = db.query(
            "SELECT sql FROM sqlite_master WHERE type='trigger' AND name='lease_immutable' LIMIT 2",
            maximumRows = 1).singleOrNull()?.singleOrNull()
        val row = db.query("SELECT last_seen_utc FROM pack_visit_lease WHERE $where LIMIT 2",
            scope, 1).singleOrNull()
        val storedLastSeen = row?.let { requireNotNull(it.singleOrNull()) { "lease_time" } }
        val canonicalLastSeen = storedLastSeen?.let { canonicalLeaseUtc(it) }
        val triggerCurrent = storedTrigger != null &&
            normalizeSql(storedTrigger) == normalizeSql(leaseImmutableTrigger)
        if (triggerCurrent && storedLastSeen == canonicalLastSeen) return
        db.transaction {
            db.execute("DROP TRIGGER IF EXISTS lease_immutable")
            if (canonicalLastSeen != null && canonicalLastSeen != storedLastSeen) {
                db.execute("UPDATE pack_visit_lease SET last_seen_utc=? WHERE $where",
                    listOf(canonicalLastSeen) + scope)
            }
            db.execute(leaseImmutableTrigger)
        }
    }

    private fun revision(sequence: Long): Pair<LocalPackIdentity, Boolean> {
        val row = db.query("SELECT revision_id,manifest_sha256,catalog_expires_utc,revoked FROM pack_revision WHERE $where AND revision_sequence=?",
            scope + sequence.toString(), 1).single()
        val identity = LocalPackIdentity(parkId, requireNotNull(row[0]), sequence, locale, tier,
            requireNotNull(row[1]), requireNotNull(row[2]))
        identity.validate()
        require(row[3] == "0" || row[3] == "1")
        return identity to (row[3] == "0")
    }

    fun state(): LocalPackActivationState {
        val row = db.query("SELECT high_water,active_sequence,previous_sequence FROM pack_scope WHERE $where", scope, 1)
            .singleOrNull() ?: return LocalPackActivationState(parkId, locale, tier)
        return LocalPackActivationState(parkId, locale, tier, requireNotNull(row[0]).toLong(),
            row[1]?.toLong()?.let { revision(it).first },
            row[2]?.toLong()?.let { revision(it).first }).also { it.validate() }
    }

    private fun retainedEligible(identity: LocalPackIdentity, eligible: (LocalPackIdentity) -> Boolean): Boolean {
        val stored = revision(identity.revisionSequence)
        return stored.first == identity && stored.second && eligible(identity)
    }

    /** Exact retained high-water identity and non-revoked flag, or null before any install. */
    fun retainedHighWater(): Pair<LocalPackIdentity, Boolean>? {
        val current = state()
        if (current.highWater == 0L) return null
        return revision(current.highWater)
    }

    fun lease(): PilotVisitLease? {
        val row = db.query(
            "SELECT revision_sequence,revision_id,manifest_sha256,device_key_sha256,issued_utc," +
                "expires_utc,withdrawal_sequence,last_seen_utc FROM pack_visit_lease WHERE $where",
            scope, 1).singleOrNull() ?: return null
        val sequence = requireNotNull(row[0]).toLong()
        val identity = LocalPackIdentity(parkId, requireNotNull(row[1]), sequence, locale, tier,
            requireNotNull(row[2]), requireNotNull(row[5]))
        return PilotVisitLease(identity, requireNotNull(row[3]), requireNotNull(row[4]),
            requireNotNull(row[5]), requireNotNull(row[6]).toLong(), requireNotNull(row[7]))
            .also { it.validate() }
    }

    /**
     * Monotone last-seen touch; never lowers the lease clock bound. The new
     * value is stored canonically and both sides of the comparison are
     * canonicalized in SQL, so a legacy whole-second stored value does not
     * hide a fractional observation in the same second. The canonicalizing
     * expression repeats its operand, hence the repeated placeholders.
     */
    fun touchLease(lastSeen: Instant) {
        val canonical = lastSeen.toLeaseUtc()
        db.transaction {
            db.execute("UPDATE pack_visit_lease SET last_seen_utc=? WHERE $where AND " +
                canonicalLeaseSql("last_seen_utc") + " < " + canonicalLeaseSql("?"),
                listOf(canonical) + scope + List(5) { canonical })
        }
    }

    private fun writeLease(lease: PilotVisitLease?) {
        db.execute("DELETE FROM pack_visit_lease WHERE $where", scope)
        if (lease != null) {
            lease.validate()
            val identity = lease.identity
            require(identity.parkId == parkId && identity.locale == locale && identity.tier == tier)
            db.execute("INSERT INTO pack_visit_lease VALUES (?,?,?,?,?,?,?,?,?,?,?)",
                scope + listOf(identity.revisionSequence, identity.revisionId, identity.payloadSha256,
                    lease.deviceKeySha256, canonicalLeaseUtc(lease.issuedUtc), lease.expiresUtc,
                    lease.withdrawalSequence, canonicalLeaseUtc(lease.lastSeenUtc)))
        }
    }

    fun activate(candidate: LocalPackIdentity, eligible: (LocalPackIdentity) -> Boolean,
                 lease: PilotVisitLease? = null, beforeCommit: () -> Unit = {}): Boolean {
        var activated = false
        db.transaction {
            val current = state()
            val retained = retainedHighWater()?.takeIf { it.second }?.first
            val next = LocalPackActivationPolicy.activate(current, candidate, retained) { identity ->
                if (identity == candidate) eligible(identity) else retainedEligible(identity, eligible)
            }
            if (next != null) {
                // Exact reinstall reuses the retained row; never re-insert it.
                if (candidate.revisionSequence > current.highWater) {
                    // SQL uniqueness also rejects reuse of a revision ID no longer retained.
                    db.execute("INSERT INTO pack_revision VALUES (?,?,?,?,?,?,?,0)",
                        scope + listOf(candidate.revisionSequence, candidate.revisionId, candidate.payloadSha256, candidate.expiresUtc))
                }
                if (current.highWater == 0L) {
                    db.execute("INSERT INTO pack_scope VALUES (?,?,?,?,?,?)",
                        scope + listOf(next.highWater, next.active?.revisionSequence, next.previous?.revisionSequence))
                } else {
                    writeState(next)
                }
                // Lease issued/replaced atomically with activation; a lease for a
                // different identity is a programming error, never persisted.
                require(lease == null || lease.identity == candidate) { "lease_identity" }
                writeLease(lease)
                beforeCommit()
                activated = true
            }
        }
        return activated
    }

    /** Renew/replace the lease for the exact active identity after a fresh online proof. */
    fun renewLease(lease: PilotVisitLease) {
        db.transaction {
            val current = state()
            require(current.active == lease.identity && !isRevoked(lease.identity)) { "lease_renew" }
            writeLease(lease)
        }
    }

    fun recover(eligible: (LocalPackIdentity) -> Boolean): LocalPackActivationState {
        var recovered: LocalPackActivationState? = null
        db.transaction {
            val current = state()
            val next = LocalPackActivationPolicy.recover(current) { retainedEligible(it, eligible) }
            if (next != current) {
                writeState(next)
                // A fallback identity has no lease; it needs a fresh online proof.
                if (next.active != current.active) writeLease(null)
            }
            recovered = next
        }
        return checkNotNull(recovered)
    }

    /**
     * Detach only, no file deletion. Caller must hold the exclusive reader/writer
     * fence and establish readerSessionActive inside that fence. The confirmed
     * state is the exact snapshot shown before confirmation, not a path or revision
     * supplied by UI. Cleanup may follow only after a successful durable commit.
     */
    fun detachForRemoval(confirmed: LocalPackActivationState?,
                         readerSessionActive: Boolean): PackRemovalDecision {
        var decision: PackRemovalDecision? = null
        db.transaction {
            val current = state()
            val result = LocalPackManagementPolicy.removal(current, confirmed, readerSessionActive)
            if (result == PackRemovalDecision.READY) {
                writeState(current.copy(active = null, previous = null))
                writeLease(null)
            }
            decision = result
        }
        return checkNotNull(decision)
    }

    /** Read the irreversible local withdrawal flag for the exact registered identity. */
    fun isRevoked(identity: LocalPackIdentity): Boolean {
        require(identity.parkId == parkId && identity.locale == locale && identity.tier == tier)
        val stored = revision(identity.revisionSequence)
        require(stored.first == identity) { "registry_identity" }
        return !stored.second
    }

    fun revoke(sequence: Long) {
        require(sequence in 1L..2147483647L)
        db.transaction {
            db.execute("UPDATE pack_revision SET revoked=1 WHERE $where AND revision_sequence=?", scope + sequence)
            db.execute("DELETE FROM pack_visit_lease WHERE $where AND revision_sequence=?", scope + sequence)
        }
    }

    private fun writeState(state: LocalPackActivationState) {
        db.execute("UPDATE pack_scope SET high_water=?,active_sequence=?,previous_sequence=? WHERE $where",
            listOf(state.highWater, state.active?.revisionSequence, state.previous?.revisionSequence) + scope)
    }
}

private val migrationV2 = listOf(
    "CREATE TABLE pack_visit_lease (\n    park_id TEXT NOT NULL,\n    locale TEXT NOT NULL,\n    tier TEXT NOT NULL,\n    revision_sequence INTEGER NOT NULL CHECK (revision_sequence BETWEEN 1 AND 2147483647),\n    revision_id TEXT NOT NULL CHECK (length(revision_id) BETWEEN 1 AND 96),\n    manifest_sha256 TEXT NOT NULL CHECK (length(manifest_sha256) = 64 AND manifest_sha256 NOT GLOB '*[^0-9a-f]*'),\n    device_key_sha256 TEXT NOT NULL CHECK (length(device_key_sha256) = 64 AND device_key_sha256 NOT GLOB '*[^0-9a-f]*'),\n    issued_utc TEXT NOT NULL,\n    expires_utc TEXT NOT NULL,\n    withdrawal_sequence INTEGER NOT NULL CHECK (withdrawal_sequence >= 0),\n    last_seen_utc TEXT NOT NULL,\n    PRIMARY KEY (park_id,locale,tier),\n    FOREIGN KEY (park_id,locale,tier,revision_sequence)\n        REFERENCES pack_revision(park_id,locale,tier,revision_sequence)\n)",
    "CREATE TRIGGER lease_bounded BEFORE INSERT ON pack_visit_lease\nWHEN NEW.expires_utc > (SELECT catalog_expires_utc FROM pack_revision\n    WHERE park_id=NEW.park_id AND locale=NEW.locale AND tier=NEW.tier\n      AND revision_sequence=NEW.revision_sequence)\n  OR NEW.revision_id <> (SELECT revision_id FROM pack_revision\n    WHERE park_id=NEW.park_id AND locale=NEW.locale AND tier=NEW.tier\n      AND revision_sequence=NEW.revision_sequence)\n  OR NEW.manifest_sha256 <> (SELECT manifest_sha256 FROM pack_revision\n    WHERE park_id=NEW.park_id AND locale=NEW.locale AND tier=NEW.tier\n      AND revision_sequence=NEW.revision_sequence)\nBEGIN SELECT RAISE(ABORT, 'lease_identity'); END",
    "CREATE TRIGGER lease_immutable BEFORE UPDATE ON pack_visit_lease\nWHEN NEW.park_id <> OLD.park_id OR NEW.locale <> OLD.locale OR NEW.tier <> OLD.tier\n    OR NEW.revision_sequence <> OLD.revision_sequence OR NEW.revision_id <> OLD.revision_id\n    OR NEW.manifest_sha256 <> OLD.manifest_sha256 OR NEW.device_key_sha256 <> OLD.device_key_sha256\n    OR NEW.issued_utc <> OLD.issued_utc OR NEW.expires_utc <> OLD.expires_utc\n    OR NEW.withdrawal_sequence <> OLD.withdrawal_sequence\n    OR (CASE WHEN length(NEW.last_seen_utc) = 20 THEN substr(NEW.last_seen_utc,1,19) || '.000000000Z'\n        ELSE substr(NEW.last_seen_utc,1,19) || '.' ||\n            substr(substr(NEW.last_seen_utc,21,length(NEW.last_seen_utc)-21) || '000000000',1,9) || 'Z' END)\n      < (CASE WHEN length(OLD.last_seen_utc) = 20 THEN substr(OLD.last_seen_utc,1,19) || '.000000000Z'\n        ELSE substr(OLD.last_seen_utc,1,19) || '.' ||\n            substr(substr(OLD.last_seen_utc,21,length(OLD.last_seen_utc)-21) || '000000000',1,9) || 'Z' END)\nBEGIN SELECT RAISE(ABORT, 'lease_immutable'); END",
    "PRAGMA user_version = 2",
)

private val leaseImmutableTrigger: String =
    LocalRegistrySql.statements.single { it.startsWith("CREATE TRIGGER lease_immutable") }

private fun normalizeSql(sql: String): String =
    sql.trim().removeSuffix(";").replace(Regex("\\s+"), " ")

/**
 * SQL canonicalization of a lease timestamp to the fixed nine-fraction-digit
 * form, for legacy whole-second or short-fraction values. Mirrors the
 * expression in the `lease_immutable` trigger of local-registry-v2.sql.
 */
private fun canonicalLeaseSql(value: String): String =
    "(CASE WHEN length($value) = 20 THEN substr($value,1,19) || '.000000000Z' " +
        "ELSE substr($value,1,19) || '.' || " +
        "substr(substr($value,21,length($value)-21) || '000000000',1,9) || 'Z' END)"
