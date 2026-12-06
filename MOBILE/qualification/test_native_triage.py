import datetime
import unittest
from native_triage import evaluate, INVENTORY_SHA, KNOWN, EXPIRES

class HistoricalNativeTriageTests(unittest.TestCase):
    def report(self):
        results = {c: {"status": "findings", "ids": list(v[1])} for c, v in KNOWN.items()}
        results.update({f"{n:040x}": {"status": "no_matches", "ids": []} for n in range(40)})
        sources = [{"commit": c} for c in results]
        sources += sources[:33]
        return {"input_sha256": INVENTORY_SHA, "sources": sources, "results": results}

    def test_exact_baseline_preserves_all_advisories_and_does_not_approve_release(self):
        actual = evaluate(self.report(), EXPIRES)
        self.assertEqual(actual["historical_fixture_evidence"], "reviewed-with-limitations")
        self.assertEqual(actual["production_native_qualification"], "not-established")
        self.assertEqual(len(actual["findings"]), 28)
        self.assertEqual(actual["errors"], [])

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
