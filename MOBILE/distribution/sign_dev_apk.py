"""Sign only a previously verified APF Dev artifact. Run trusted code outside the PR checkout."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import subprocess

APP_ID = "fun.amusementparks.dev"


def sha256(path):
    digest = hashlib.sha256()
    with Path(path).open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def require_digest(value):
    if not re.fullmatch(r"[a-fA-F0-9]{64}", value):
        raise ValueError("Expected a SHA-256 digest")
    return value.lower()


def validate_badging(output, expected_code, expected_version=None):
    match = re.search(r"^package: name='([^']+)' versionCode='([^']+)'", output, re.MULTILINE)
    if not match or match.group(1) != APP_ID or match.group(2) != str(expected_code):
        raise ValueError("Unexpected APK package or versionCode")
    if expected_version is not None:
        version = re.search(r"^package: .*\bversionName='([^']+)'", output, re.MULTILINE)
        if not version or version.group(1) != expected_version:
            raise ValueError("Unexpected APK versionName")
    if re.search(r"^application-debuggable\b", output, re.MULTILINE):
        raise ValueError("Debuggable APK refused for the persistent Dev channel")


def validate_certificates(output, expected_digest):
    matches = re.findall(r"^Signer #\d+ certificate SHA-256 digest: ([a-fA-F0-9]{64})\s*$", output, re.MULTILINE)
    if len(matches) != 1 or matches[0].lower() != require_digest(expected_digest):
        raise ValueError("Unexpected APK signing certificate")


def tool_environment(signing=False):
    env = os.environ.copy()
    if not signing:
        for key in ("APF_DEV_STORE_PASSWORD", "APF_DEV_KEY_PASSWORD", "APF_DEV_KEYSTORE_BASE64"):
            env.pop(key, None)
    else:
        env.pop("APF_DEV_KEYSTORE_BASE64", None)
    return env


def run(args, capture=False, signing=False):
    return subprocess.run(
        [str(arg) for arg in args], check=True, text=True, env=tool_environment(signing),
        stdout=subprocess.PIPE if capture else None,
    ).stdout


def sign(args):
    input_path = Path(args.input).resolve(strict=True)
    output_path = Path(args.output).resolve()
    keystore = Path(args.keystore).resolve(strict=True)
    if input_path == output_path or output_path.exists() or keystore in (input_path, output_path):
        raise ValueError("Input, keystore and fresh output must be distinct")
    if not 1 <= args.version_code <= 2100000000:
        raise ValueError("Invalid Android versionCode")
    expected_hash = require_digest(args.input_sha256)
    expected_cert = require_digest(args.certificate_sha256)
    if sha256(input_path) != expected_hash:
        raise ValueError("Input artifact SHA-256 mismatch")
    for key in ("APF_DEV_STORE_PASSWORD", "APF_DEV_KEY_PASSWORD"):
        if not os.environ.get(key):
            raise ValueError("Missing protected signing credential")
    sdk = Path(args.build_tools).resolve(strict=True)
    apk_signer = sdk / "apksigner"
    aapt = sdk / "aapt"
    zipalign = sdk / "zipalign"
    validate_badging(run([aapt, "dump", "badging", input_path], capture=True), args.version_code, args.version_name)
    if subprocess.run([apk_signer, "verify", input_path], stdout=subprocess.DEVNULL,
                      stderr=subprocess.DEVNULL, env=tool_environment()).returncode == 0:
        raise ValueError("Input APK is already signed")
    run([zipalign, "-c", "-P", "16", "4", input_path])
    # Never pass actual password values on the command line or log them.
    try:
        run([apk_signer, "sign", "--ks", keystore, "--ks-key-alias", "apf-dev",
             "--ks-pass", "env:APF_DEV_STORE_PASSWORD", "--key-pass", "env:APF_DEV_KEY_PASSWORD",
             "--v4-signing-enabled", "false", "--out", output_path, input_path], signing=True)
        verify = run([apk_signer, "verify", "--verbose", "--print-certs", output_path], capture=True)
        validate_certificates(verify, expected_cert)
        validate_badging(run([aapt, "dump", "badging", output_path], capture=True), args.version_code, args.version_name)
        run([zipalign, "-c", "-P", "16", "4", output_path])
        print(json.dumps({"applicationId": APP_ID, "versionCode": args.version_code,
                          "inputSha256": expected_hash, "apkSha256": sha256(output_path),
                          "certificateSha256": expected_cert}))
    except BaseException:
        output_path.unlink(missing_ok=True)
        Path(str(output_path) + ".idsig").unlink(missing_ok=True)
        raise


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for key in ("input", "output", "keystore", "build-tools", "input-sha256", "certificate-sha256"):
        parser.add_argument("--" + key, required=True)
    parser.add_argument("--version-code", type=int, required=True)
    parser.add_argument("--version-name", required=True)
    sign(parser.parse_args())


if __name__ == "__main__":
    main()
