import json
import unittest
import xml.etree.ElementTree as ET
from pathlib import Path
import hashlib
from audit import BASELINE, license_metadata, osv_scan, read_graph

class EvidenceTests(unittest.TestCase):
    def test_exact_baseline(self):
        data = Path(__file__).with_name("android-0.0.3-10043.txt").read_bytes()
        self.assertEqual(hashlib.sha256(data).hexdigest(), BASELINE)
        self.assertEqual(len(data.splitlines()), 170)

    def test_gradle_graph(self):
        report = "test - Runtime\n+--- g:a:1 -> 2\n+--- g:b -> 3 (*)\n+--- g:b:3 (c)\n\\--- project :shared\n"
        self.assertEqual(read_graph(report, "test"), ["g:a:2", "g:b:3"])
        for bad in ["+--- g:a:1 FAILED", "+--- g:a", "+--- g:a:1 (n)"]:
            with self.assertRaises(ValueError):
                read_graph("test - Runtime\n" + bad, "test")
        with self.assertRaises(ValueError):
            read_graph("+--- g:a:1", "test")

    def test_osv_order_and_unknown(self):
        coords = ["g:a:1", "g:b:2", "g:c:3"]
        def fetch(url, payload):
            self.assertEqual([q["version"] for q in payload["queries"]], ["1", "2", "3"])
            return json.dumps({"results": [{}, {"vulns": [{"id": "GHSA-fixture"}]},
                                            {"next_page_token": "fixture"}]}).encode()
        result = osv_scan(coords, fetch)
        self.assertEqual([result[c]["status"] for c in coords], ["no_matches", "findings", "unknown"])
        self.assertTrue(all(v["status"] == "unknown" for v in osv_scan(coords, lambda *a: b'{"results":[]}').values()))

    def test_license_inheritance(self):
        child = "<project><parent><groupId>g</groupId><artifactId>p</artifactId><version>1</version></parent></project>"
        parent = "<project><licenses><license><name>Test License</name><url>https://example.invalid/license</url></license></licenses></project>"
        def load(coordinate):
            return ET.fromstring(parent if coordinate == "g:p:1" else child), "fixture", "fixture"
        result = license_metadata("g:a:1", load)
        self.assertEqual(result["status"], "declared")
        self.assertEqual(len(result["source_chain"]), 2)
        self.assertEqual(license_metadata("g:a:1", lambda c: (ET.fromstring(child), "", ""))["status"], "unknown")

if __name__ == "__main__":
    unittest.main()
