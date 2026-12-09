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
        self.assertEqual(db.execute("PRAGMA user_version").fetchone()[0], 1)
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
        db = self.database("local-registry-v1.sql", "registry.db")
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


if __name__ == "__main__":
    unittest.main()
