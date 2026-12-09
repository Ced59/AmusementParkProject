package apf.mobile.infrastructure.pack.local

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
        require(db.query("PRAGMA application_id", maximumRows = 1) == listOf(listOf("1095779922")) &&
            db.query("PRAGMA user_version", maximumRows = 1) == listOf(listOf("1"))) { "registry_schema" }
        require(db.query("PRAGMA quick_check(1)", maximumRows = 1) == listOf(listOf("ok")) &&
            db.query("PRAGMA foreign_key_check", maximumRows = 1).isEmpty()) { "registry_integrity" }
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

    fun activate(candidate: LocalPackIdentity, eligible: (LocalPackIdentity) -> Boolean,
                 beforeCommit: () -> Unit = {}): Boolean {
        var activated = false
        db.transaction {
            val current = state()
            val next = LocalPackActivationPolicy.activate(current, candidate) { identity ->
                if (identity == candidate) eligible(identity) else retainedEligible(identity, eligible)
            }
            if (next != null) {
                // SQL uniqueness also rejects reuse of a revision ID no longer retained.
                db.execute("INSERT INTO pack_revision VALUES (?,?,?,?,?,?,?,0)",
                    scope + listOf(candidate.revisionSequence, candidate.revisionId, candidate.payloadSha256, candidate.expiresUtc))
                if (current.highWater == 0L) {
                    db.execute("INSERT INTO pack_scope VALUES (?,?,?,?,?,?)",
                        scope + listOf(next.highWater, next.active?.revisionSequence, next.previous?.revisionSequence))
                } else {
                    writeState(next)
                }
                beforeCommit()
                activated = true
            }
        }
        return activated
    }

    fun recover(eligible: (LocalPackIdentity) -> Boolean): LocalPackActivationState {
        var recovered: LocalPackActivationState? = null
        db.transaction {
            val current = state()
            val next = LocalPackActivationPolicy.recover(current) { retainedEligible(it, eligible) }
            if (next != current) writeState(next)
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
        }
    }

    private fun writeState(state: LocalPackActivationState) {
        db.execute("UPDATE pack_scope SET high_water=?,active_sequence=?,previous_sequence=? WHERE $where",
            listOf(state.highWater, state.active?.revisionSequence, state.previous?.revisionSequence) + scope)
    }
}
