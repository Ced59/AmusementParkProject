"""Bounded disposition of the historical IMP-006/007 native source scan, not a release gate."""
import argparse
import datetime
import hashlib
import json
from pathlib import Path
import sys

INVENTORY_SHA = "aa3281249cc6321ef3ac657a5b3ab9973dfe278e3d94dd0391e29e91a2ae1d9d"
INVENTORY_PATH = Path(__file__).with_name("maplibre-source-pins.json")
EXPIRES = datetime.date(2027, 1, 5)
SCOPE = "historical-0.0.3-10043-local-fixtures-only"
# Exact source commits and advisory IDs observed on 2026-12-06. No wildcard or future SDK approval.
KNOWN = {
    "30b7732565c4630263b43c34267a605a1511f794": ("test-target-likely", (
        "CVE-2025-46728", "CVE-2025-53628", "CVE-2025-53629", "CVE-2025-66570",
        "CVE-2025-66577", "CVE-2026-102944", "CVE-2026-21428", "CVE-2026-22776",
        "CVE-2026-28434", "CVE-2026-28435", "CVE-2026-29076", "CVE-2026-31870",
        "CVE-2026-32627", "CVE-2026-33745", "CVE-2026-34441", "CVE-2026-45352",
        "CVE-2026-45372", "CVE-2026-46527")),
    "42608f77f20749dd6ddc9e0536788eaad70ea4b5": ("controlled-font-input-only", (
        "CVE-2026-23865", "CVE-2026-50811", "CVE-2026-95512")),
    "a92c61f8456fa9731c0b000a2c6fc52a740c2be7": ("vulkan-not-selected", ("OSV-2024-460",)),
    "b145c6f3619619fb48715c479643e2f2e0e42d2d": ("render-test-target-likely", ("CVE-2022-36943",)),
    "c1eb66d4159fec311334aee5c0a59384491d3989": ("controlled-font-input-only", (
        "CVE-2026-113679", "CVE-2026-113680", "CVE-2026-22693", "OSV-2023-930")),
    "ce613c41372b23b1f51333815feb3edd87ef8a8b": ("windows-build-only", ("CVE-2026-34054",)),
}

def evaluate(report, today, inventory_bytes=None):
    errors, findings = [], []
    raw = INVENTORY_PATH.read_bytes() if inventory_bytes is None else inventory_bytes
    if hashlib.sha256(raw).hexdigest() != INVENTORY_SHA:
        errors.append("pinned-inventory-changed")
    if report.get("input_sha256") != INVENTORY_SHA:
        errors.append("inventory-changed")
    pinned_sources = json.loads(raw)["sources"]
    if report["sources"] != pinned_sources:
        errors.append("source-rows-changed")
    if today > EXPIRES:
        errors.append("disposition-expired")
    sources = report["sources"]
    results = report["results"]
    commits = {row["commit"] for row in pinned_sources}
    if len(sources) != 79 or len(commits) != 46 or set(results) != commits:
        errors.append("incomplete-inventory")
    for commit, row in sorted(results.items()):
        status = row.get("status")
        ids = row.get("ids")
        if status not in ("findings", "no_matches") or not isinstance(ids, list):
            errors.append(f"unknown:{commit}")
            continue
        if bool(ids) != (status == "findings") or any(not isinstance(i, str) or not i for i in ids):
            errors.append(f"invalid:{commit}")
            continue
        disposition, allowed = KNOWN.get(commit, ("unreviewed", ()))
        for advisory in sorted(set(ids)):
            known = advisory in allowed
            findings.append({"commit": commit, "id": advisory,
                             "disposition": disposition if known else "unreviewed"})
            if not known:
                errors.append(f"new:{commit}:{advisory}")
    return {"scope": SCOPE, "expires": EXPIRES.isoformat(),
            "historical_fixture_evidence": "blocked" if errors else "reviewed-with-limitations",
            "production_native_qualification": "not-established",
            "findings": findings, "errors": errors}

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--report", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    result = evaluate(json.loads(args.report.read_text(encoding="utf-8")),
                      datetime.datetime.now(datetime.timezone.utc).date())
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(result, sort_keys=True))
    return 1 if result["errors"] else 0

if __name__ == "__main__":
    sys.exit(main())
