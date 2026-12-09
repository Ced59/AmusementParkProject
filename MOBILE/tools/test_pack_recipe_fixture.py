"""Check exact packaged Dev-only fixture provenance and bounds; JCA verifies signature in native tests."""
import base64
import gzip
import hashlib
import unittest
from pathlib import Path
from verify_pack_contract import parse_strict, semantic, instant, public_catalog

APP = Path(__file__).resolve().parents[1] / "androidApp" / "src"


class PackRecipeFixtureTest(unittest.TestCase):
    def test_exact_fixture_and_flavor_isolation(self):
        paths = list(APP.rglob("imp017-catalog-fixture.json"))
        self.assertEqual(paths, [APP / "dev/assets/imp017-catalog-fixture.json"])
        fixture = parse_strict(paths[0].read_bytes(), 16384)
        self.assertEqual(set(fixture), {"payload", "signature", "chunks"})
        payload = fixture["payload"].encode("utf-8")
        self.assertEqual(hashlib.sha256(payload).hexdigest(),
                         "9141320318d5b4a5f7db417a512b47ad2d11ecdb9582b66104d1be1d9bca59ba")
        manifest = parse_strict(payload)
        semantic(manifest, instant("2026-12-08T00:00:00Z"), "android", "0.2.0", {"catalog"},
                 expected_scope=("fixture-park", "fr", "essential"))
        self.assertEqual(set(fixture["chunks"]), {"catalog", "zones", "items", "points"})
        for chunk in manifest["chunks"]:
            value = fixture["chunks"][chunk["role"]]
            raw = base64.urlsafe_b64decode(value + "=" * (-len(value) % 4))
            self.assertLessEqual(len(raw), 1024)
            self.assertEqual(len(raw), chunk["transferBytes"])
            self.assertEqual(hashlib.sha256(raw).hexdigest(), chunk["sha256"])
            plain = gzip.decompress(raw)
            self.assertEqual(len(plain), chunk["expandedBytes"])
            data = parse_strict(plain)
            if chunk["role"] == "catalog":
                public_catalog(data, "fixture-park", "fr", "fr", True, True)
            else:
                self.assertIsInstance(data, list)
        for flavor in ("production", "staging"):
            provider = APP / flavor / "kotlin/apf/mobile/android/PackRecipeProvider.kt"
            self.assertIn("PackRecipeProbe? = null", provider.read_text(encoding="utf-8"))
