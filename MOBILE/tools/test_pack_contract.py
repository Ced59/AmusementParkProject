import copy
import unittest

from verify_pack_contract import ROOT, instant, parse_strict, semantic, verify_fixture, public_catalog


class PackContractTest(unittest.TestCase):
    def setUp(self):
        self.manifest = parse_strict((ROOT / "fixtures/manifest-v1.synthetic.json").read_bytes())

    def validate(self, m, **kwargs):
        semantic(m, instant("2026-12-08T00:00:00Z"), "android", "0.2.0", {"catalog"}, **kwargs)

    def test_fixture(self):
        verify_fixture()
        self.validate(self.manifest)

    def test_public_catalog_gate(self):
        record = {"parkId": "fixture-park", "isVisible": True, "name": "Fixture"}
        public_catalog(record, "fixture-park", "fr", "fr", True, True)
        for locale, visible, right in [(None, True, True), ("en", True, True), ("fr", False, True), ("fr", True, False)]:
            with self.assertRaises(ValueError):
                public_catalog(record, "fixture-park", "fr", locale, visible, right)
        for invalid in [dict(record, journal="private"), dict(record, isVisible=False),
                        dict(record, parkId="other"), dict(record, name=" ")]:
            with self.assertRaises(ValueError):
                public_catalog(invalid, "fixture-park", "fr", "fr", True, True)

    def test_duplicates(self):
        with self.assertRaises(ValueError):
            parse_strict(b'{"x":1,"x":2}')
        with self.assertRaises(ValueError):
            parse_strict(b'{"x":1,"\\u0078":2}')
        with self.assertRaises(ValueError):
            parse_strict(b'{"x":NaN}')

    def test_negative_mutations(self):
        mutations = [
            lambda m: m.update(userId="private"),
            lambda m: m.update(contractMajor=2),
            lambda m: m.update(locale="xx"),
            lambda m: m.update(fallbackLocales=["fr"]),
            lambda m: m.update(totalTransferBytes=1),
            lambda m: m.update(requiredFreeBytes=1),
            lambda m: m.update(expiresAtUtc="2026-12-02T00:00:00Z"),
            lambda m: m["chunks"][0].update(path="../catalog.json.gz"),
            lambda m: m["chunks"][0].update(path="https://evil.example/x.json.gz"),
            lambda m: m["chunks"][0].update(path="catalog.zip"),
            lambda m: m["chunks"][0].update(format="jpeg"),
            lambda m: m["chunks"][0].update(etag='"' + "b" * 64 + '"'),
            lambda m: m["chunks"][0].update(rightId="missing"),
            lambda m: m["rights"][0].update(offline=False),
            lambda m: m["rights"][0].update(expiresAtUtc="2026-12-03T00:00:00Z"),
            lambda m: m["readiness"].update(live=True),
            lambda m: m["readiness"].update(map=True),
            lambda m: m["validityByDataType"].update(catalog=None),
            lambda m: m["compatibility"]["android"].update(minApp="0.3.0"),
            lambda m: m["compatibility"].update(requiredCapabilities=["catalog", "map"]),
            lambda m: m["sources"].append(dict(m["sources"][0], publisher="other")),
            lambda m: m["chunks"].append(dict(m["chunks"][0], id="other")),
        ]
        for i, mutate in enumerate(mutations):
            with self.subTest(case=i):
                m = copy.deepcopy(self.manifest)
                mutate(m)
                with self.assertRaises(ValueError):
                    self.validate(m)

    def test_revision(self):
        with self.assertRaises(ValueError):
            self.validate(self.manifest, last_sequence=1)
        with self.assertRaises(ValueError):
            self.validate(self.manifest, revoked={"fixture-r1"})
        with self.assertRaises(ValueError):
            self.validate(self.manifest, clock_trusted=False)
        with self.assertRaises(ValueError):
            self.validate(self.manifest, expected_scope=("other", "fr", "essential"))


if __name__ == "__main__":
    unittest.main()
