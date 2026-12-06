"""OSV commit queries on pinned upstream source trees; not binary coverage evidence."""
import argparse
import datetime
import hashlib
import json
from pathlib import Path
import re
import sys
from audit import request, OSV

def collect(sources, fetch=request):
    commits = sorted({item["commit"] for item in sources})
    if not 1 <= len(commits) <= 150 or any(not re.fullmatch(r"[a-f0-9]{40}", c) for c in commits):
        raise ValueError("invalid native commit inventory")
    results = {}
    for start in range(0, len(commits), 50):
        batch = commits[start:start+50]
        try:
            rows = json.loads(fetch(OSV, {"queries": [{"commit": c} for c in batch]}))["results"]
            if not isinstance(rows, list) or len(rows) != len(batch):
                raise ValueError("invalid OSV result count")
            for commit, row in zip(batch, rows):
                if not isinstance(row, dict) or set(row)-{"vulns", "next_page_token"} or row.get("next_page_token"):
                    results[commit] = {"status": "unknown", "error": "invalid or paginated result"}
                    continue
                vulnerabilities = row.get("vulns", [])
                if not isinstance(vulnerabilities, list) or any(
                    not isinstance(v, dict) or not isinstance(v.get("id"), str) or not v["id"] for v in vulnerabilities):
                    results[commit] = {"status": "unknown", "error": "invalid vulnerability list"}
                    continue
                results[commit] = {"status": "findings" if vulnerabilities else "no_matches",
                    "ids": sorted({v["id"] for v in vulnerabilities})}
        except Exception as exc:
            for commit in batch:
                results[commit] = {"status": "unknown", "error": type(exc).__name__}
    return results

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--inventory", type=Path, required=True)
    parser.add_argument("--out", type=Path, required=True)
    args = parser.parse_args()
    raw = args.inventory.read_bytes()
    sources = json.loads(raw)["sources"]
    result = collect(sources)
    summary = {"source_rows": len(sources), "unique_commits": len(result),
               "osv_findings": sum(v["status"] == "findings" for v in result.values()),
               "osv_unknown": sum(v["status"] == "unknown" for v in result.values())}
    report = {"utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
              "input_sha256": hashlib.sha256(raw).hexdigest(),
              "scope": "Upstream source gitlinks, including components not necessarily linked; OSV commit indexing coverage is not guaranteed. Not a binary SBOM or native license certification.",
              "summary": summary, "sources": sources, "results": result}
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(summary, sort_keys=True))
    return 2 if summary["osv_unknown"] else 1 if summary["osv_findings"] else 0

if __name__ == "__main__":
    sys.exit(main())
