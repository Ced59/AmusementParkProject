import json
import unittest
from native_audit import collect

class NativeEvidenceTests(unittest.TestCase):
    def test_exact_commit_queries_deduplicate_and_preserve_unknown(self):
        a,b = "a"*40,"b"*40
        sources = [{"commit":a},{"commit":a},{"commit":b}]
        def fetch(url,payload):
            self.assertEqual(payload["queries"], [{"commit":a},{"commit":b}])
            return json.dumps({"results":[{"vulns":[{"id":"OSV-fixture"}]},{"next_page_token":"x"}]}).encode()
        result = collect(sources,fetch)
        self.assertEqual(result[a]["status"],"findings")
        self.assertEqual(result[b]["status"],"unknown")
        self.assertEqual(collect(sources,lambda *a: b'{"results":[]}')[a]["status"],"unknown")
    def test_invalid_commit(self):
        with self.assertRaises(ValueError):
            collect([{"commit":"not a commit"}])

if __name__ == "__main__":
    unittest.main()
