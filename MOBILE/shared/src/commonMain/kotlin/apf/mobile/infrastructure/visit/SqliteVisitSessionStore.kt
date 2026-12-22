package apf.mobile.infrastructure.visit

import apf.mobile.domain.VisitRide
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
 * (IMP-027), v1 -> v2 additive ride occurrences (IMP-029). Migrations only
 * ever ADD: a v1 database keeps its session rows untouched and gains the
 * empty `visit_ride` table. Known limit: a rollback build that only knows
 * v1 refuses a v2 database (its store requires `user_version = 1`); full
 * downgrade/integrity handling is IMP-032 territory. A partial unique
 * index on a constant expression guarantees at most one non-finished
 * session in the database itself, and every write runs in a transaction
 * that commits before the caller can announce it.
 */
internal class SqliteVisitSessionStore(private val db: LocalPackSqliteConnection) {
    init {
        require(!db.readOnly) { "visit_read_only" }
        val version = db.query("PRAGMA user_version", maximumRows = 1).singleOrNull()?.singleOrNull()
        if (version == "0") {
            require(db.query("SELECT name FROM sqlite_master LIMIT 1", maximumRows = 1).isEmpty()) {
                "visit_schema"
            }
            db.transaction {
                schemaV1.forEach { db.execute(it) }
                schemaV2.forEach { db.execute(it) }
            }
        } else if (version == "1") {
            // Additive v1 -> v2: existing sessions are preserved as-is.
            db.transaction {
                schemaV2.forEach { db.execute(it) }
            }
        }
        require(db.query("PRAGMA application_id", maximumRows = 1) == listOf(listOf(APPLICATION_ID.toString()))) {
            "visit_schema"
        }
        require(db.query("PRAGMA user_version", maximumRows = 1) == listOf(listOf("2"))) { "visit_schema" }
        require(db.query("PRAGMA quick_check(1)", maximumRows = 1) == listOf(listOf("ok"))) { "visit_integrity" }
    }

    fun close() = db.close()

    /** The single open session (draft/active/paused), or null. */
    fun current(): VisitSession? =
        db.query("$selectSql WHERE state <> 'finished' ORDER BY created_at_utc LIMIT 2", maximumRows = 2)
            .singleOrNull()?.let(::decode)

    fun byId(id: String): VisitSession? =
        db.query("$selectSql WHERE id=? LIMIT 2", listOf(id), 1).singleOrNull()?.let(::decode)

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

    /** All ride occurrences of [sessionId], chronological (insertion
     * order breaks ties so two rides in the same second stay stable). */
    fun rides(sessionId: String): List<VisitRide> =
        db.query("$rideSelectSql WHERE session_id=? ORDER BY occurred_at_utc, rowid", listOf(sessionId), 4096)
            .map(::decodeRide)

    fun rideById(id: String): VisitRide? =
        db.query("$rideSelectSql WHERE id=? LIMIT 2", listOf(id), 1).singleOrNull()?.let(::decodeRide)

    fun rideByGesture(sessionId: String, gestureId: String): VisitRide? =
        db.query("$rideSelectSql WHERE session_id=? AND gesture_id=? LIMIT 2",
            listOf(sessionId, gestureId), 1).singleOrNull()?.let(::decodeRide)

    /** Number of stored ride occurrences of [sessionId] (test support). */
    fun rideCount(sessionId: String): Int =
        db.query("SELECT COUNT(*) FROM visit_ride WHERE session_id=? LIMIT 1", listOf(sessionId), 1)
            .singleOrNull()?.singleOrNull()?.toIntOrNull() ?: error("visit_ride_count")

    /**
     * Inserts [ride] in one transaction. When the same gesture was already
     * recorded for the session (replay of one tap), returns the stored
     * occurrence unchanged instead of inserting: the store-level dedup,
     * also enforced by the UNIQUE(session_id, gesture_id) constraint if
     * two writers race. The commit happens before any return.
     */
    fun insertRide(ride: VisitRide): VisitRide {
        ride.validate()
        var stored: VisitRide? = null
        db.transaction {
            val existing = rideByGesture(ride.sessionId, ride.gestureId)
            if (existing != null) {
                stored = existing
            } else {
                db.execute(
                    "INSERT INTO visit_ride VALUES (?,?,?,?,?,?)",
                    listOf(ride.id, ride.sessionId, ride.itemId, ride.itemName,
                        ride.occurredAtUtc.toString(), ride.gestureId))
                stored = ride
            }
        }
        return checkNotNull(stored)
    }

    /** Deletes exactly the occurrence [id]; an unknown ID is an error and
     * deletes nothing. Returns the removed occurrence. */
    fun deleteRide(id: String): VisitRide {
        var removed: VisitRide? = null
        db.transaction {
            val existing = rideById(id) ?: error("visit_ride_missing")
            db.execute("DELETE FROM visit_ride WHERE id=?", listOf(id))
            removed = existing
        }
        return checkNotNull(removed)
    }

    private fun decodeRide(row: List<String?>): VisitRide {
        require(row.size == 6) { "visit_ride_row" }
        return VisitRide(
            id = requireNotNull(row[0]) { "visit_ride_row" },
            sessionId = requireNotNull(row[1]) { "visit_ride_row" },
            itemId = requireNotNull(row[2]) { "visit_ride_row" },
            itemName = requireNotNull(row[3]) { "visit_ride_row" },
            occurredAtUtc = Instant.parse(requireNotNull(row[4]) { "visit_ride_row" }),
            gestureId = requireNotNull(row[5]) { "visit_ride_row" },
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

        private const val rideSelectSql =
            "SELECT id,session_id,item_id,item_name,occurred_at_utc,gesture_id FROM visit_ride"

        // IMP-029: ride occurrences. UNIQUE(session_id, gesture_id) is the
        // durable dedup of one intentional tap; distinct gestures of the
        // same item stay distinct rows (two intentional rides count twice).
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
    }
}
