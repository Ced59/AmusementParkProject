"""Run the real API metadata exporter and verify deterministic public projection."""
import base64
import gzip
import json
import subprocess
import sys
from pathlib import Path

from project_openapi import encode, project
from generate_catalog_models import generate

MOBILE = Path(__file__).resolve().parents[1]
ROOT = MOBILE.parent
OUT = MOBILE / "tools" / "build" / "openapi"


def run(*args, **kwargs):
    return subprocess.run(args, cwd=ROOT, check=True, timeout=600, **kwargs)


def main():
    OUT.mkdir(parents=True, exist_ok=True)
    raw = OUT / "raw.json"
    commit = run("git", "rev-parse", "HEAD", capture_output=True, text=True).stdout.strip()
    run(sys.executable, "-m", "unittest", "discover", "-s", str(MOBILE / "tools"), "-p", "test_*openapi.py")
    run("dotnet", "run", "--project", str(MOBILE / "tools" / "OpenApiExport"), "--configuration", "Release", "--no-launch-profile", "--", str(raw))
    run(sys.executable, str(MOBILE / "tools" / "project_openapi.py"), str(raw), str(OUT), "--commit", commit)
    projected = (OUT / "catalog.openapi.json").read_bytes()
    if projected != encode(project(json.loads(raw.read_bytes()))):
        raise RuntimeError("Projection is not reproducible")
    models = generate(json.loads(projected)).encode("utf-8")
    if models != generate(json.loads(projected)).encode("utf-8"):
        raise RuntimeError("Kotlin model generation is not reproducible")
    (OUT / "CatalogModels.kt").write_bytes(models)
    generated_baseline = MOBILE / "shared" / "src" / "commonMain" / "kotlin" / "apf" / "mobile" / "infrastructure" / "contract" / "CatalogModels.kt"
    if generated_baseline.exists() and generated_baseline.read_bytes() != models:
        raise RuntimeError("Generated Kotlin models differ from the committed models")
    # The first verified export is collected from the bounded CI log before the baseline is committed.
    # Never emit the complete raw document (which also contains unrelated routes).
    baseline = MOBILE / "contracts" / "catalog.openapi.json"
    if baseline.exists() and baseline.read_bytes() != projected:
        raise RuntimeError("Catalogue OpenAPI differs from the versioned baseline; review the contract diff")
    provenance = (OUT / "provenance.json").read_text(encoding="utf-8")
    print("APF_OPENAPI_PROVENANCE " + json.dumps(json.loads(provenance), sort_keys=True))
    payload = base64.b64encode(gzip.compress(projected, mtime=0)).decode("ascii")
    if len(payload) > 262144:
        raise RuntimeError("Projected contract evidence exceeds the log limit")
    for start in range(0, len(payload), 2048):
        print(f"APF_OPENAPI_CHUNK {start // 2048:04d} {payload[start:start + 2048]}")
    print(f"APF_OPENAPI_END {(len(payload) + 2047) // 2048}")
    print("Baseline compared" if baseline.exists() else "Initial export only: baseline not yet versioned")


if __name__ == "__main__":
    main()
