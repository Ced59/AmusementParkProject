package apf.mobile.infrastructure.visit

import apf.mobile.application.VisitStorageBlockReason
import apf.mobile.domain.VisitEntryKind
import apf.mobile.domain.VisitJournalEntry
import apf.mobile.domain.VisitSession
import apf.mobile.domain.VisitSessionState
import apf.mobile.domain.VisitTarget
import apf.mobile.infrastructure.pack.local.LocalPackSqliteConnection
import kotlin.time.Instant

/**
 * Durable store for local visit sessions (IMP-027) in its own small app
 * database (`apf-visit-sessions.db`), deliberately separate from the pack
 * registry/catalogue databases: deleting or reinstalling a pack must never
 * delete a session, and this database is never inside a pack scope.
 *
 * Schema is versioned with `PRAGMA user_version`: v0 empty -> v1 sessions
 * (IMP-027), v1 -> v2 additive ride occurrences (IMP-029), v2 -> v3
 * journal entries (IMP-030). Migrations only ever ADD: a v1 database
 * keeps its session rows untouched and gains the empty `visit_ride`
 * table; a v2 database keeps its ride rows untouched in `visit_ride` and
 * gains `visit_journal`, pre-filled by copying every ride occurrence as
 * an entry of kind `ride` — the journal is conserved, never rewritten in
 * place, and no non-ride entry can ever appear from the copy. Since
 * IMP-032, opening a database this build cannot handle safely — schema
 * newer than [CURRENT_VERSION] (a rollback build meeting a newer
 * database), foreign application ID, or a failed integrity check —
 * refuses with a typed [VisitStorageBlockedException] on reads only,
 * before any write: the file is preserved exactly as-is and the
 * composition substitutes a blocked port that explains the state
 * (MOB-VIS-08). A partial unique index on a constant expression
 * guarantees at most one non-finished
 * session in the database itself, and every write runs in a transaction
 * that commits before the caller can announce it.
 */
internal class SqliteVisitSessionStore(private val db: LocalPackSqliteConnection) {
    init {
        require(!db.readOnly) { "visit_read_only" }
        // IMP-032: every refusal at open is a typed
        // [VisitStorageBlockedException] and happens on READS ONLY,
        // before any write — a database this build cannot open safely
        // is left strictly untouched, never reset, never migrated down.
        val version = db.query("PRAGMA user_version", maximumRows = 1)
            .singleOrNull()?.singleOrNull()?.toIntOrNull()
            ?: throw VisitStorageBlockedException(VisitStorageBlockReason.DAMAGED)
        if (version > CURRENT_VERSION) {
            // Written by a newer build (for example this build is a
            // rollback): refuse as-is; the newer build recovers the
            // data exactly as it was left.
            throw VisitStorageBlockedException(VisitStorageBlockReason.NEWER_SCHEMA)
        }
        when (version) {
            0 -> {
                if (db.query("SELECT name FROM sqlite_master LIMIT 1", maximumRows = 1).isNotEmpty()) {
                    throw VisitStorageBlockedException(VisitStorageBlockReason.DAMAGED)
                }
                db.transaction {
                    schemaV1.forEach { db.execute(it) }
                    schemaV2.forEach { db.execute(it) }
                    schemaV3.forEach { db.execute(it) }
                }
            }
            1 -> {
                // Additive v1 -> v2 -> v3: existing sessions are preserved
                // as-is; the journal starts empty.
                db.transaction {
                    schemaV2.forEach { db.execute(it) }
                    schemaV3.forEach { db.execute(it) }
                }
            }
            2 -> {
                // Additive v2 -> v3: sessions and ride rows are preserved
                // as-is; every ride occurrence is copied into the journal as
                // an entry of kind `ride` (IMP-030).
                db.transaction {
                    schemaV3.forEach { db.execute(it) }
                }
            }
            CURRENT_VERSION -> Unit
            else -> throw VisitStorageBlockedException(VisitStorageBlockReason.DAMAGED)
        }
        if (db.query("PRAGMA application_id", maximumRows = 1) != listOf(listOf(APPLICATION_ID.toString()))) {
            throw VisitStorageBlockedException(VisitStorageBlockReason.DAMAGED)
        }
        if (db.query("PRAGMA user_version", maximumRows = 1) != listOf(listOf(CURRENT_VERSION.toString()))) {
            throw VisitStorageBlockedException(VisitStorageBlockReason.DAMAGED)
        }
        if (db.query("PRAGMA quick_check(1)", maximumRows = 1) != listOf(listOf("ok"))) {
            throw VisitStorageBlockedException(VisitStorageBlockReason.DAMAGED)
        }
    }

    fun close() = db.close()

    /** The single open session (draft/active/paused), or null. */
    fun current(): VisitSession? =
        db.query("$selectSql WHERE state <> 'finished' ORDER BY created_at_utc LIMIT 2", maximumRows = 2)
            .singleOrNull()?.let(::decode)

    fun byId(id: String): VisitSession? =
        db.query("$selectSql WHERE id=? LIMIT 2", listOf(id), 1).singleOrNull()?.let(::decode)

    /** All FINISHED sessions of the carnet (IMP-031), most recently
     * finished first. Rows are fetched in insertion (rowid) order and
     * sorted on the PARSED finish instant — never on the stored TEXT,
     * whose variable-width fraction would order instants wrongly (the
     * journal rule of [entries] applies to every stored instant). The
     * sort is stable, so insertion order breaks the (impossible in
     * practice) tie of two finishes at the same instant. */
    fun finished(): List<VisitSession> =
        db.query("$selectSql WHERE state = 'finished' ORDER BY rowid", maximumRows = 4096)
            .map(::decode)
            .sortedByDescending { it.finishedAtUtc }

    /** Number of stored rows, open and finished (test/diagnostic support). */
    fun count(): Int =
        db.query("SELECT COUNT(*) FROM visit_session LIMIT 1", maximumRows = 1)
            .singleOrNull()?.singleOrNull()?.toIntOrNull() ?: error("visit_count")

    /**
     * Inserts [session] in one transaction. When an open session already
     * exists, returns it unchanged instead of inserting: the store-level
     * guard behind the double-start rule, also enforced by the partial
     * unique index if two writers race.
     */
    fun insert(session: VisitSession): VisitSession {
        session.validate()
        var stored: VisitSession? = null
        db.transaction {
            val existing = current()
            if (existing != null) {
                stored = existing
            } else {
                db.execute(
                    "INSERT INTO visit_session VALUES (?,?,?,?,?,?,?,?,?,?)",
                    listOf(session.id, session.target.kind, session.target.id, session.state.stored,
                        session.localDate, session.timeZoneId, session.createdAtUtc.toString(),
                        session.updatedAtUtc.toString(), session.startedAtUtc?.toString(),
                        session.finishedAtUtc?.toString()))
                stored = session
            }
        }
        return checkNotNull(stored)
    }

    /** Persists a validated transition; refuses to overwrite a changed row. */
    fun update(expected: VisitSession, next: VisitSession): VisitSession {
        next.validate()
        require(expected.id == next.id) { "visit_identity" }
        db.transaction {
            val stored = byId(expected.id) ?: error("visit_missing")
            require(stored == expected) { "visit_changed" }
            db.execute(
                "UPDATE visit_session SET state=?, updated_at_utc=?, started_at_utc=?, finished_at_utc=? WHERE id=?",
                listOf(next.state.stored, next.updatedAtUtc.toString(), next.startedAtUtc?.toString(),
                    next.finishedAtUtc?.toString(), next.id))
        }
        return next
    }

    /** All journal entries of [sessionId], in true chronological
     * order. The stored TEXT must not decide that order: [Instant]'s
     * text form emits a variable-width fraction (none, 3, 6 or 9
     * digits) and '.' sorts before 'Z', so the text of 10:00:00.500
     * sorts BEFORE 10:00:00 although it is the later instant — a
     * corrected whole-second timestamp would then jump after a
     * fractional recording and an undo-last could target the wrong
     * entry. Rows are therefore fetched in insertion (rowid) order and
     * sorted on the parsed instant; the sort is stable, so insertion
     * order still breaks ties between equal instants. New entry writes
     * also use the fixed-width [toStoredText] form, which keeps the
     * stored text itself chronological for any other reader. */
    fun entries(sessionId: String): List<VisitJournalEntry> =
        db.query("$entrySelectSql WHERE session_id=? ORDER BY rowid", listOf(sessionId), 4096)
            .map(::decodeEntry)
            .sortedBy { it.occurredAtUtc }

    fun entryById(id: String): VisitJournalEntry? =
        db.query("$entrySelectSql WHERE id=? LIMIT 2", listOf(id), 1).singleOrNull()?.let(::decodeEntry)

    fun entryByGesture(sessionId: String, gestureId: String): VisitJournalEntry? =
        db.query("$entrySelectSql WHERE session_id=? AND gesture_id=? LIMIT 2",
            listOf(sessionId, gestureId), 1).singleOrNull()?.let(::decodeEntry)

    /** Number of stored journal entries of [sessionId] (test support). */
    fun entryCount(sessionId: String): Int =
        db.query("SELECT COUNT(*) FROM visit_journal WHERE session_id=? LIMIT 1", listOf(sessionId), 1)
            .singleOrNull()?.singleOrNull()?.toIntOrNull() ?: error("visit_entry_count")

    /**
     * Inserts [entry] in one transaction. When the same gesture was
     * already recorded for the session (replay of one tap), returns the
     * stored entry unchanged instead of inserting: the store-level dedup,
     * also enforced by the UNIQUE(session_id, gesture_id) constraint if
     * two writers race. The commit happens before any return.
     */
    fun insertEntry(entry: VisitJournalEntry): VisitJournalEntry {
        entry.validate()
        var stored: VisitJournalEntry? = null
        db.transaction {
            val existing = entryByGesture(entry.sessionId, entry.gestureId)
            if (existing != null) {
                stored = existing
            } else {
                db.execute(
                    "INSERT INTO visit_journal VALUES (?,?,?,?,?,?,?)",
                    listOf(entry.id, entry.sessionId, entry.itemId, entry.itemName,
                        entry.kind.stored, entry.occurredAtUtc.toStoredText(), entry.gestureId))
                stored = entry
            }
        }
        return checkNotNull(stored)
    }

    /** Deletes exactly the entry [id]; an unknown ID is an error and
     * deletes nothing. Returns the removed entry. */
    fun deleteEntry(id: String): VisitJournalEntry {
        var removed: VisitJournalEntry? = null
        db.transaction {
            val existing = entryById(id) ?: error("visit_entry_missing")
            db.execute("DELETE FROM visit_journal WHERE id=?", listOf(id))
            removed = existing
        }
        return checkNotNull(removed)
    }

    /** Persists a time correction of [expected]; refuses to overwrite an
     * entry that changed since it was read (same discipline as [update]). */
    fun updateEntryTime(expected: VisitJournalEntry, next: VisitJournalEntry): VisitJournalEntry {
        next.validate()
        require(expected.id == next.id && expected.sessionId == next.sessionId &&
            expected.kind == next.kind && expected.gestureId == next.gestureId) { "visit_entry_identity" }
        db.transaction {
            val stored = entryById(expected.id) ?: error("visit_entry_missing")
            require(stored == expected) { "visit_entry_changed" }
            db.execute(
                "UPDATE visit_journal SET occurred_at_utc=? WHERE id=?",
                listOf(next.occurredAtUtc.toStoredText(), next.id))
        }
        return next
    }

    /** Canonical stored form of a journal entry instant: ISO-8601 UTC
     * with a fixed nine-digit fraction. [Instant.toString] drops the
     * fraction when it is zero and shortens it otherwise (3 or 6
     * digits), which makes the TEXT order differ from the chronological
     * order ('.' sorts before 'Z', and a shorter fraction that is a
     * prefix of a longer one compares by the following 'Z'); padding
     * every fraction to the same width keeps the two orders identical.
     * No precision is lost — the padding only appends zeros — and
     * [Instant.parse] reads both the padded and the legacy forms. */
    private fun Instant.toStoredText(): String {
        val text = toString()
        val dot = text.indexOf('.')
        if (dot < 0) return text.dropLast(1) + ".000000000Z"
        val fraction = text.substring(dot + 1, text.lastIndex)
        return text.substring(0, dot + 1) + fraction.padEnd(9, '0') + "Z"
    }

    private fun decodeEntry(row: List<String?>): VisitJournalEntry {
        require(row.size == 7) { "visit_entry_row" }
        return VisitJournalEntry(
            id = requireNotNull(row[0]) { "visit_entry_row" },
            sessionId = requireNotNull(row[1]) { "visit_entry_row" },
            itemId = requireNotNull(row[2]) { "visit_entry_row" },
            itemName = requireNotNull(row[3]) { "visit_entry_row" },
            kind = requireNotNull(VisitEntryKind.fromStored(row[4])) { "visit_entry_row" },
            occurredAtUtc = Instant.parse(requireNotNull(row[5]) { "visit_entry_row" }),
            gestureId = requireNotNull(row[6]) { "visit_entry_row" },
        ).also { it.validate() }
    }

    private fun decode(row: List<String?>): VisitSession {
        require(row.size == 10) { "visit_row" }
        return VisitSession(
            id = requireNotNull(row[0]) { "visit_row" },
            target = VisitTarget(requireNotNull(row[1]) { "visit_row" }, requireNotNull(row[2]) { "visit_row" }),
            state = requireNotNull(VisitSessionState.fromStored(row[3])) { "visit_row" },
            localDate = requireNotNull(row[4]) { "visit_row" },
            timeZoneId = requireNotNull(row[5]) { "visit_row" },
            createdAtUtc = Instant.parse(requireNotNull(row[6]) { "visit_row" }),
            updatedAtUtc = Instant.parse(requireNotNull(row[7]) { "visit_row" }),
            startedAtUtc = row[8]?.let(Instant::parse),
            finishedAtUtc = row[9]?.let(Instant::parse),
        ).also { it.validate() }
    }

    companion object {
        const val APPLICATION_ID = 1_095_779_923
        const val DATABASE_NAME = "apf-visit-sessions.db"

        /** Newest schema version this build can open (IMP-032). */
        const val CURRENT_VERSION = 3
        private const val selectSql =
            "SELECT id,target_kind,target_id,state,local_date,time_zone_id,created_at_utc," +
                "updated_at_utc,started_at_utc,finished_at_utc FROM visit_session"

        private val schemaV1 = listOf(
            "PRAGMA application_id = $APPLICATION_ID",
            "CREATE TABLE visit_session (\n" +
                "    id TEXT PRIMARY KEY,\n" +
                "    target_kind TEXT NOT NULL CHECK (target_kind = 'park'),\n" +
                "    target_id TEXT NOT NULL CHECK (length(target_id) BETWEEN 1 AND 96),\n" +
                "    state TEXT NOT NULL CHECK (state IN ('draft','active','paused','finished')),\n" +
                "    local_date TEXT NOT NULL CHECK (length(local_date) = 10),\n" +
                "    time_zone_id TEXT NOT NULL CHECK (length(time_zone_id) BETWEEN 1 AND 64),\n" +
                "    created_at_utc TEXT NOT NULL,\n" +
                "    updated_at_utc TEXT NOT NULL,\n" +
                "    started_at_utc TEXT,\n" +
                "    finished_at_utc TEXT\n" +
                ")",
            // At most one open session in the whole database, enforced by
            // SQLite itself even if two writers race past the store check.
            "CREATE UNIQUE INDEX visit_session_single_open ON visit_session ((1)) WHERE state <> 'finished'",
            "PRAGMA user_version = 1",
        )

        // IMP-029: ride occurrences. UNIQUE(session_id, gesture_id) is the
        // durable dedup of one intentional tap; distinct gestures of the
        // same item stay distinct rows (two intentional rides count twice).
        // Kept in the schema chain: a v2 database holds its rides here and
        // the v3 step copies them into the journal, table untouched.
        private val schemaV2 = listOf(
            "CREATE TABLE visit_ride (\n" +
                "    id TEXT PRIMARY KEY,\n" +
                "    session_id TEXT NOT NULL,\n" +
                "    item_id TEXT NOT NULL CHECK (length(item_id) BETWEEN 1 AND 96),\n" +
                "    item_name TEXT NOT NULL CHECK (length(item_name) BETWEEN 1 AND 200),\n" +
                "    occurred_at_utc TEXT NOT NULL,\n" +
                "    gesture_id TEXT NOT NULL,\n" +
                "    UNIQUE (session_id, gesture_id)\n" +
                ")",
            "CREATE INDEX visit_ride_by_session ON visit_ride (session_id, occurred_at_utc)",
            "PRAGMA user_version = 2",
        )

        private const val entrySelectSql =
            "SELECT id,session_id,item_id,item_name,kind,occurred_at_utc,gesture_id FROM visit_journal"

        // IMP-030: the journal. Every entry carries its explicit kind;
        // the CHECK keeps a stored kind inside the locally recordable
        // typology, and only kind `ride` ever feeds the ride counter.
        // The copy from `visit_ride` stamps every pre-IMP-030 occurrence
        // as `ride`, which is exactly what it was recorded as.
        private val schemaV3 = listOf(
            "CREATE TABLE visit_journal (\n" +
                "    id TEXT PRIMARY KEY,\n" +
                "    session_id TEXT NOT NULL,\n" +
                "    item_id TEXT NOT NULL CHECK (length(item_id) BETWEEN 1 AND 96),\n" +
                "    item_name TEXT NOT NULL CHECK (length(item_name) BETWEEN 1 AND 200),\n" +
                "    kind TEXT NOT NULL CHECK (kind IN ('ride','show','meal','shop','service')),\n" +
                "    occurred_at_utc TEXT NOT NULL,\n" +
                "    gesture_id TEXT NOT NULL,\n" +
                "    UNIQUE (session_id, gesture_id)\n" +
                ")",
            "CREATE INDEX visit_journal_by_session ON visit_journal (session_id, occurred_at_utc)",
            "INSERT INTO visit_journal (id, session_id, item_id, item_name, kind, occurred_at_utc, gesture_id)\n" +
                "    SELECT id, session_id, item_id, item_name, 'ride', occurred_at_utc, gesture_id FROM visit_ride",
            "PRAGMA user_version = 3",
        )
    }
}
