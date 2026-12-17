"""Isolated SQLite contract tests; no mobile OS or production proof."""
import sqlite3
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / "contracts" / "packs"
DIGEST = "a" * 64
EXPIRY = "2026-12-09T00:00:00Z"


class LocalPackSqliteTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.directory = Path(self.temp.name)

    def database(self, schema, filename):
        db = sqlite3.connect(self.directory / filename)
        self.addCleanup(db.close)
        db.executescript((ROOT / schema).read_text(encoding="utf-8"))
        self.assertEqual(db.execute("PRAGMA foreign_keys").fetchone()[0], 1)
        self.assertEqual(db.execute("PRAGMA user_version").fetchone()[0],
                         2 if "registry-v2" in schema else 1)
        return db

    def catalog(self):
        db = self.database("local-catalog-v1.sql", "catalog.db")
        db.execute("INSERT INTO pack_identity VALUES (1,?,?,?,?,?,?,?)",
                   ("fixture", "r1", 1, "fr", "essential", DIGEST, EXPIRY))
        db.execute("INSERT INTO park VALUES (1,?)", ("Parc fictif",))
        db.execute("INSERT INTO zone VALUES (?,?,?)", ("z1", "Zone 1", 1))
        db.executemany("INSERT INTO item VALUES (?,?,?,?,?)",
                       [(f"ride-{n:04d}", f"Attraction {n:04d}", "z1", "Attraction", "RollerCoaster")
                        for n in range(900)])
        db.commit()
        return db

    def test_generated_kotlin_ddl_matches_canonical_sql(self):
        from generate_local_catalog_sql import DEST, generated
        self.assertEqual(DEST.read_bytes(), generated().encode("utf-8"))

    def test_generated_registry_ddl_matches_canonical_sql(self):
        from generate_local_registry_sql import DEST, generated
        self.assertEqual(DEST.read_bytes(), generated().encode("utf-8"))

    def test_catalog_bounds_relations_and_indexed_read_only_queries(self):
        db = self.catalog()
        self.assertEqual(db.execute("PRAGMA integrity_check").fetchone(), ("ok",))
        self.assertEqual(db.execute("PRAGMA foreign_key_check").fetchall(), [])
        sql = "SELECT id,name FROM item WHERE zone_id=? AND category=? ORDER BY name COLLATE BINARY,id LIMIT ?"
        args = ("z1", "Attraction", 25)
        plan = db.execute("EXPLAIN QUERY PLAN " + sql, args).fetchall()
        self.assertTrue(any("item_zone_category_name" in row[3] for row in plan), plan)
        self.assertFalse(any("TEMP B-TREE" in row[3] for row in plan), plan)
        self.assertEqual(len(db.execute(sql, args).fetchall()), 25)
        for statement, values in [
            ("INSERT INTO item VALUES (?,?,?,?,?)", ("bad", "Bad", "missing", "Attraction", "Other")),
            ("INSERT INTO item_point VALUES (?,?,?,?)", ("missing", "entrance", 50, 3)),
            ("INSERT INTO item_point VALUES (?,?,?,?)", ("ride-0000", "position", 90000001, 3)),
        ]:
            with self.assertRaises(sqlite3.IntegrityError):
                db.execute(statement, values)
        # Reopen as a read-only database, never just trust an UI-level no-edit policy.
        ro = sqlite3.connect((self.directory / "catalog.db").as_uri() + "?mode=ro", uri=True)
        self.addCleanup(ro.close)
        self.assertEqual(ro.execute("SELECT COUNT(*) FROM item").fetchone(), (900,))
        with self.assertRaises(sqlite3.OperationalError):
            ro.execute("DELETE FROM item")

    def test_registry_atomic_switch_and_independent_private_database(self):
        db = self.database("local-registry-v2.sql", "registry.db")
        journal = sqlite3.connect(self.directory / "anonymous.db")
        self.addCleanup(journal.close)
        journal.execute("CREATE TABLE fixture_private (id INTEGER PRIMARY KEY)")
        journal.execute("INSERT INTO fixture_private VALUES (1)")
        journal.commit()
        key = ("fixture", "fr", "essential")
        def revision(n):
            db.execute("INSERT INTO pack_revision VALUES (?,?,?,?,?,?,?,0)",
                       (*key, n, f"r{n}", DIGEST, EXPIRY))
        revision(1)
        db.execute("INSERT INTO pack_scope VALUES (?,?,?,1,1,NULL)", key)
        db.commit()
        try:
            with db:
                revision(2)
                db.execute("UPDATE pack_scope SET high_water=2,active_sequence=2,previous_sequence=1")
                raise RuntimeError("interruption before commit")
        except RuntimeError:
            pass
        self.assertEqual(db.execute("SELECT high_water,active_sequence,previous_sequence FROM pack_scope").fetchone(), (1,1,None))
        self.assertEqual(db.execute("SELECT COUNT(*) FROM pack_revision").fetchone(), (1,))
        with db:
            revision(2)
            db.execute("UPDATE pack_scope SET high_water=2,active_sequence=2,previous_sequence=1")
        self.assertEqual(db.execute("PRAGMA foreign_key_check").fetchall(), [])
        reopened = sqlite3.connect(self.directory / "registry.db")
        self.addCleanup(reopened.close)
        self.assertEqual(reopened.execute("SELECT high_water,active_sequence,previous_sequence FROM pack_scope").fetchone(), (2,2,1))
        with self.assertRaises(sqlite3.IntegrityError):
            db.execute("UPDATE pack_scope SET high_water=1,active_sequence=1,previous_sequence=NULL")
        with db:
            db.execute("UPDATE pack_revision SET revoked=1 WHERE revision_sequence=2")
        with self.assertRaises(sqlite3.IntegrityError):
            db.execute("UPDATE pack_revision SET revoked=0")
        with db:
            db.execute("UPDATE pack_scope SET active_sequence=NULL,previous_sequence=NULL")
        self.assertEqual(db.execute("SELECT high_water FROM pack_scope").fetchone(), (2,))
        self.assertEqual(journal.execute("SELECT COUNT(*) FROM fixture_private").fetchone(), (1,))
        self.assertNotEqual(db.execute("PRAGMA application_id").fetchone()[0], 1095779907)

    def test_removal_keeps_revocation_history_and_is_scope_bounded(self):
        db = self.database("local-registry-v2.sql", "registry.db")
        private = sqlite3.connect(self.directory / "private.db")
        self.addCleanup(private.close)
        private.execute("CREATE TABLE journal_ref (id TEXT PRIMARY KEY, park_id TEXT, item_id TEXT)")
        private.execute("CREATE TABLE outbox (id TEXT PRIMARY KEY, payload TEXT)")
        private.execute("INSERT INTO journal_ref VALUES ('j1','fixture','ride-1')")
        private.execute("INSERT INTO outbox VALUES ('event-1','pending')")
        private.commit()
        for locale in ("fr", "en"):
            for n in (1, 2):
                db.execute("INSERT INTO pack_revision VALUES (?,?,?,?,?,?,?,?)",
                           ("fixture", locale, "essential", n, f"r{n}", DIGEST, EXPIRY, int(n == 2)))
            db.execute("INSERT INTO pack_scope VALUES (?,?,?,2,1,NULL)",
                       ("fixture", locale, "essential"))
        db.commit()
        sql = "UPDATE pack_scope SET active_sequence=NULL,previous_sequence=NULL WHERE park_id=? AND locale=? AND tier=?"
        key = ("fixture", "fr", "essential")
        with self.assertRaises(RuntimeError):
            with db:
                db.execute(sql, key)
                raise RuntimeError("interruption before detach commit")
        self.assertEqual(db.execute("SELECT active_sequence FROM pack_scope WHERE locale='fr'").fetchone(), (1,))
        with db:
            db.execute(sql, key)
        self.assertEqual(db.execute("SELECT high_water,active_sequence,previous_sequence FROM pack_scope WHERE locale='fr'").fetchone(), (2,None,None))
        self.assertEqual(db.execute("SELECT high_water,active_sequence FROM pack_scope WHERE locale='en'").fetchone(), (2,1))
        self.assertEqual(db.execute("SELECT revision_sequence,revoked FROM pack_revision WHERE locale='fr' ORDER BY revision_sequence").fetchall(), [(1,0),(2,1)])
        self.assertEqual(private.execute("SELECT * FROM journal_ref").fetchall(), [("j1","fixture","ride-1")])
        self.assertEqual(private.execute("SELECT * FROM outbox").fetchall(), [("event-1","pending")])
        self.assertEqual(db.execute("PRAGMA foreign_key_check").fetchall(), [])



    def test_registry_v2_visit_lease_bounds_and_immutability(self):
        db = self.database("local-registry-v2.sql", "lease.db")
        key = ("fixture", "fr", "essential")
        db.execute("INSERT INTO pack_revision VALUES (?,?,?,?,?,?,?,0)",
                   (*key, 1, "r1", DIGEST, EXPIRY))
        db.execute("INSERT INTO pack_scope VALUES (?,?,?,1,1,NULL)", key)
        lease = (*key, 1, "r1", DIGEST, "b" * 64, "2026-12-08T00:00:00Z", EXPIRY,
                 7, "2026-12-08T00:00:00Z")
        with db:
            db.execute("INSERT INTO pack_visit_lease VALUES (?,?,?,?,?,?,?,?,?,?,?)", lease)
        # Expiry beyond the catalog, substituted identity: refused by trigger.
        for bad in [lease[:8] + ("2027-01-01T00:00:00Z",) + lease[9:],
                    lease[:4] + ("other",) + lease[5:],
                    lease[:5] + ("c" * 64,) + lease[6:]]:
            with self.assertRaises(sqlite3.IntegrityError):
                with db:
                    db.execute("DELETE FROM pack_visit_lease")
                    db.execute("INSERT INTO pack_visit_lease VALUES (?,?,?,?,?,?,?,?,?,?,?)", bad)
            self.assertEqual(db.execute("SELECT COUNT(*) FROM pack_visit_lease").fetchone(), (1,))
        # Only monotone last_seen may change.
        with db:
            db.execute("UPDATE pack_visit_lease SET last_seen_utc='2026-12-09T00:00:00Z'")
        with self.assertRaises(sqlite3.IntegrityError):
            with db:
                db.execute("UPDATE pack_visit_lease SET last_seen_utc='2026-12-08T00:00:00Z'")
        with self.assertRaises(sqlite3.IntegrityError):
            with db:
                db.execute("UPDATE pack_visit_lease SET expires_utc='2027-01-01T00:00:00Z'")



    def test_registry_v2_lease_clock_canonicalizes_legacy_spellings(self):
        # Mirror of the canonicalizing expression used by the lease_immutable
        # trigger and by the registry touch: fixed nine fractional digits.
        def canon(value):
            return ("(CASE WHEN length({v}) = 20 THEN substr({v},1,19) || '.000000000Z' "
                    "ELSE substr({v},1,19) || '.' || "
                    "substr(substr({v},21,length({v})-21) || '000000000',1,9) || 'Z' END)"
                    ).format(v=value)
        db = self.database("local-registry-v2.sql", "lease-clock.db")
        for legacy, expected in [
                ("2026-12-09T00:00:00Z", "2026-12-09T00:00:00.000000000Z"),
                ("2026-12-09T00:00:00.5Z", "2026-12-09T00:00:00.500000000Z"),
                ("2026-12-09T00:00:00.123456789Z", "2026-12-09T00:00:00.123456789Z")]:
            self.assertEqual(
                db.execute(f"SELECT {canon('?')}", (legacy,) * 5).fetchone(), (expected,))
        # Canonical order is chronological within the same second, where the
        # legacy spelling ordered whole-second after fractional ('Z' > '.').
        ordered = ["2026-12-09T00:00:00Z", "2026-12-09T00:00:00.000000001Z",
                   "2026-12-09T00:00:00.5Z", "2026-12-09T00:00:01Z"]
        canonical = [db.execute(f"SELECT {canon('?')}", (v,) * 5).fetchone()[0]
                     for v in ordered]
        self.assertEqual(canonical, sorted(canonical))
        self.assertNotEqual(ordered, sorted(ordered))

        key = ("fixture", "fr", "essential")
        db.execute("INSERT INTO pack_revision VALUES (?,?,?,?,?,?,?,0)",
                   (*key, 1, "r1", DIGEST, EXPIRY))
        db.execute("INSERT INTO pack_scope VALUES (?,?,?,1,1,NULL)", key)
        # Legacy whole-second last_seen at the expiry second.
        lease = (*key, 1, "r1", DIGEST, "b" * 64, "2026-12-08T00:00:00Z", EXPIRY,
                 7, EXPIRY)
        with db:
            db.execute("INSERT INTO pack_visit_lease VALUES (?,?,?,?,?,?,?,?,?,?,?)", lease)
        touch = ("UPDATE pack_visit_lease SET last_seen_utc=? WHERE park_id=? AND locale=? "
                 f"AND tier=? AND {canon('last_seen_utc')} < {canon('?')}")
        # Fractional observation in the same second is recorded, not dropped.
        with db:
            db.execute(touch, ("2026-12-09T00:00:00.500000000Z", *key,
                               *("2026-12-09T00:00:00.500000000Z",) * 5))
        self.assertEqual(db.execute("SELECT last_seen_utc FROM pack_visit_lease").fetchone(),
                         ("2026-12-09T00:00:00.500000000Z",))
        # A whole-second touch in that second must not lower the bound, and
        # the trigger refuses lowering it directly in any spelling.
        with db:
            db.execute(touch, (EXPIRY, *key, *(EXPIRY,) * 5))
        self.assertEqual(db.execute("SELECT last_seen_utc FROM pack_visit_lease").fetchone(),
                         ("2026-12-09T00:00:00.500000000Z",))
        for lowered in (EXPIRY, "2026-12-09T00:00:00.25Z",
                        "2026-12-08T23:59:59.999999999Z"):
            with self.assertRaises(sqlite3.IntegrityError):
                with db:
                    db.execute("UPDATE pack_visit_lease SET last_seen_utc=?", (lowered,))
        # Raising within the same second in a legacy short spelling is allowed.
        with db:
            db.execute("UPDATE pack_visit_lease SET last_seen_utc='2026-12-09T00:00:00.75Z'")
        self.assertEqual(db.execute("SELECT last_seen_utc FROM pack_visit_lease").fetchone(),
                         ("2026-12-09T00:00:00.75Z",))

    def test_registry_v1_to_v2_migration_is_additive_without_retroactive_lease(self):
        db = self.database("local-registry-v1.sql", "migrate.db")
        key = ("fixture", "fr", "essential")
        db.execute("INSERT INTO pack_revision VALUES (?,?,?,?,?,?,?,0)",
                   (*key, 1, "r1", DIGEST, EXPIRY))
        db.execute("INSERT INTO pack_scope VALUES (?,?,?,1,1,NULL)", key)
        db.commit()
        v2 = (ROOT / "local-registry-v2.sql").read_text(encoding="utf-8")
        lease_ddl = v2[v2.index("CREATE TABLE pack_visit_lease"):]
        with db:
            db.executescript(lease_ddl)
            db.execute("PRAGMA user_version = 2")
        self.assertEqual(db.execute("PRAGMA user_version").fetchone(), (2,))
        self.assertEqual(db.execute("SELECT COUNT(*) FROM pack_visit_lease").fetchone(), (0,))
        trigger = db.execute(
            "SELECT sql FROM sqlite_master WHERE type='trigger' AND name='lease_immutable'"
        ).fetchone()[0]
        self.assertIn("length(NEW.last_seen_utc) = 20", trigger)
        self.assertIn("length(OLD.last_seen_utc) = 20", trigger)
        self.assertEqual(db.execute("SELECT high_water,active_sequence FROM pack_scope").fetchone(), (1, 1))
        self.assertEqual(db.execute("PRAGMA foreign_key_check").fetchall(), [])


if __name__ == "__main__":
    unittest.main()
