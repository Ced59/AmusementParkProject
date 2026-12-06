import datetime
import json
import unittest
from native_triage import evaluate, INVENTORY_PATH, INVENTORY_SHA, KNOWN, EXPIRES

class HistoricalNativeTriageTests(unittest.TestCase):
    def report(self):
        sources = json.loads(INVENTORY_PATH.read_bytes())["sources"]
        results = {row["commit"]: {"status": "no_matches", "ids": []} for row in sources}
        for c, v in KNOWN.items():
            results[c] = {"status": "findings", "ids": list(v[1])}
        return {"input_sha256": INVENTORY_SHA, "sources": sources, "results": results}

    def test_exact_baseline_preserves_all_advisories_and_does_not_approve_release(self):
        actual = evaluate(self.report(), EXPIRES)
        self.assertEqual(actual["historical_fixture_evidence"], "reviewed-with-limitations")
        self.assertEqual(actual["production_native_qualification"], "not-established")
        self.assertEqual(len(actual["findings"]), 28)
        self.assertEqual(actual["errors"], [])

    def test_same_cardinality_commit_substitution_blocks(self):
        report = self.report()
        old = next(c for c in report["results"] if c not in KNOWN)
        new = "f" * 40
        self.assertNotIn(new, report["results"])
        for row in report["sources"]:
            if row["commit"] == old:
                row["commit"] = new
        report["results"][new] = report["results"].pop(old)
        self.assertIn("source-rows-changed", evaluate(report, EXPIRES)["errors"])

    def test_path_or_repository_change_and_tampered_pinned_bytes_block(self):
        for field in ("tag", "path", "repository"):
            with self.subTest(field=field):
                report = self.report()
                report["sources"][0][field] += "-changed"
                self.assertIn("source-rows-changed", evaluate(report, EXPIRES)["errors"])
        self.assertIn("pinned-inventory-changed",
                      evaluate(self.report(), EXPIRES, INVENTORY_PATH.read_bytes() + b"\n")["errors"])

    def test_new_id_on_known_commit_blocks(self):
        report = self.report()
        report["results"][next(iter(KNOWN))]["ids"].append("CVE-new")
        self.assertTrue(evaluate(report, EXPIRES)["errors"])

    def test_unknown_changed_expired_or_missing_evidence_blocks(self):
        report = self.report()
        report["results"][next(iter(KNOWN))] = {"status": "unknown"}
        self.assertTrue(evaluate(report, EXPIRES)["errors"])
        report = self.report()
        report["input_sha256"] = "changed"
        self.assertTrue(evaluate(report, EXPIRES)["errors"])
        self.assertTrue(evaluate(self.report(), EXPIRES + datetime.timedelta(days=1))["errors"])
        report = self.report()
        del report["results"][next(iter(KNOWN))]
        self.assertTrue(evaluate(report, EXPIRES)["errors"])

if __name__ == "__main__":
    unittest.main()
