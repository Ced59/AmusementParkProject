import hashlib
import tempfile
import unittest
from pathlib import Path
from sign_dev_apk import sha256, require_digest, validate_badging, validate_certificates

class DevSigningTests(unittest.TestCase):
    def test_hash(self):
        with tempfile.TemporaryDirectory() as folder:
            path = Path(folder) / "fixture"
            path.write_bytes(b"fixture")
            self.assertEqual(sha256(path), hashlib.sha256(b"fixture").hexdigest())

    def test_hash_validation(self):
        self.assertEqual(require_digest("A" * 64), "a" * 64)
        for value in ("", "a" * 63, "g" * 64):
            with self.assertRaises(ValueError):
                require_digest(value)

    def test_release_identity_and_version(self):
        validate_badging("package: name='fun.amusementparks.dev' versionCode='3' versionName='0.0.1'", 3, '0.0.1')
        with self.assertRaises(ValueError):
            validate_badging("package: name='fun.amusementparks.dev' versionCode='3' versionName='0.0.2'", 3, '0.0.1')
        for package in ("fun.amusementparks", "fun.amusementparks.dev.debug", "com.amusementparks.spike"):
            with self.assertRaises(ValueError):
                validate_badging(f"package: name='{package}' versionCode='3'", 3)
        with self.assertRaises(ValueError):
            validate_badging("package: name='fun.amusementparks.dev' versionCode='2'", 3)
        with self.assertRaises(ValueError):
            validate_badging("package: name='fun.amusementparks.dev' versionCode='3'\napplication-debuggable", 3)

    def test_exact_single_signer(self):
        digest = "a" * 64
        report = "Signer #1 certificate SHA-256 digest: " + digest
        validate_certificates(report, digest)
        for output in ("", report.replace(digest, "b" * 64), report + "\nSigner #2 certificate SHA-256 digest: " + digest):
            with self.assertRaises(ValueError):
                validate_certificates(output, digest)

if __name__ == "__main__":
    unittest.main()
