"""Bounded evidence collection, not a security or license certification. Python stdlib only."""
import argparse
import concurrent.futures
import datetime
import functools
import hashlib
import json
from pathlib import Path
import re
import sys
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET

BASELINE = "be9bcac9d8759779a261de9938c3b278c5ad73cf11d67ba0d5ac2170ccb41f3b"
COORD = re.compile(r"[A-Za-z0-9._+-]+:[A-Za-z0-9._+-]+:[A-Za-z0-9._+-]+")
OSV = "https://api.osv.dev/v1/querybatch"
CENTRAL = "https://repo.maven.apache.org/maven2/"
GOOGLE = "https://dl.google.com/dl/android/maven2/"
MAX_BYTES = 8 * 1024 * 1024
MAX_COMPONENTS = 500

def valid_coordinate(value):
    return bool(COORD.fullmatch(value)) and all(
        part not in (".", "..") and not part.startswith(".") for part in value.split(":"))

def read_graph(text, configuration):
    if not any(line.startswith(configuration + " - ") or line == configuration
               for line in text.splitlines()):
        raise ValueError("configuration absent")
    found = set()
    for line in text.splitlines():
        match = re.search(r"(?:\+---|\\---)\s+(.*)", line)
        if not match:
            continue
        item = match[1].strip()
        if "FAILED" in item or "(n)" in item:
            raise ValueError("unresolved dependency: " + item)
        if item.endswith(" (c)") or item.startswith("project "):
            continue
        item = item.removesuffix(" (*)")
        parts = item.split(" -> ")
        selected = parts[0]
        if len(parts) == 2:
            selected = parts[1] if ":" in parts[1] else ":".join(parts[0].split(":")[:2] + [parts[1]])
        if len(parts) > 2 or not valid_coordinate(selected):
            raise ValueError("unparsed dependency: " + item)
        found.add(selected)
    if not found or len(found) > MAX_COMPONENTS:
        raise ValueError("empty or oversized inventory")
    return sorted(found)

class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, *args, **kwargs):
        return None

def request(url, payload=None):
    if not any(url.startswith(base) for base in (CENTRAL, GOOGLE)) and url != OSV:
        raise ValueError("unexpected source")
    headers = {"User-Agent": "APF-mobile-qualification/1.0"}
    body = None
    if payload is not None:
        headers["Content-Type"] = "application/json"
        body = json.dumps(payload).encode()
    opener = urllib.request.build_opener(NoRedirect)
    with opener.open(urllib.request.Request(url, data=body, headers=headers), timeout=15) as response:
        data = response.read(MAX_BYTES + 1)
        if len(data) > MAX_BYTES:
            raise ValueError("response exceeds bound")
        return data

def osv_scan(coordinates, fetch=request):
    result = {}
    for start in range(0, len(coordinates), 50):
        batch = coordinates[start:start + 50]
        queries = []
        for coordinate in batch:
            group, name, version = coordinate.split(":")
            queries.append({"package": {"ecosystem": "Maven", "name": group + ":" + name}, "version": version})
        try:
            rows = json.loads(fetch(OSV, {"queries": queries}))["results"]
            if not isinstance(rows, list) or len(rows) != len(batch):
                raise ValueError("OSV result count mismatch")
            for coordinate, row in zip(batch, rows):
                if not isinstance(row, dict) or set(row) - {"vulns", "next_page_token"} or row.get("next_page_token"):
                    result[coordinate] = {"status": "unknown", "error": "invalid or paginated OSV response"}
                    continue
                vulnerabilities = row.get("vulns", [])
                if not isinstance(vulnerabilities, list) or any(
                    not isinstance(v, dict) or not isinstance(v.get("id"), str) or not v["id"]
                    for v in vulnerabilities):
                    result[coordinate] = {"status": "unknown", "error": "invalid OSV vulnerability list"}
                    continue
                result[coordinate] = {"status": "findings" if vulnerabilities else "no_matches",
                    "ids": sorted({v["id"] for v in vulnerabilities})}
        except Exception as exc:
            for coordinate in batch:
                result[coordinate] = {"status": "unknown", "error": type(exc).__name__}
    return result

@functools.lru_cache(maxsize=1500)
def pom(coordinate):
    if not valid_coordinate(coordinate):
        raise ValueError("invalid POM coordinate")
    group, name, version = coordinate.split(":")
    path = group.replace(".", "/") + "/" + name + "/" + version + "/" + name + "-" + version + ".pom"
    repositories = (GOOGLE, CENTRAL) if group.startswith("androidx.") else (CENTRAL, GOOGLE)
    for repo in repositories:
        url = repo + path
        try:
            body = request(url)
        except urllib.error.HTTPError as error:
            if error.code == 404:
                continue
            raise
        if b"<!DOCTYPE" in body.upper() or b"<!ENTITY" in body.upper():
            raise ValueError("unexpected XML declaration")
        root = ET.fromstring(body)
        for node in root.iter():
            node.tag = node.tag.split("}")[-1]
        if root.tag != "project":
            raise ValueError("unexpected POM root")
        return root, url, hashlib.sha256(body).hexdigest()
    raise ValueError("POM not found")

def license_metadata(coordinate, load=pom):
    chain = []
    current = coordinate
    try:
        for _ in range(5):
            if current in [item["coordinate"] for item in chain]:
                raise ValueError("POM parent cycle")
            root, url, sha = load(current)
            chain.append({"coordinate": current, "url": url, "sha256": sha})
            licenses = [{"name": (node.findtext("name") or "").strip(),
                         "url": (node.findtext("url") or "").strip()}
                        for node in root.findall("licenses/license")]
            if licenses and all(item["name"] and "${" not in item["name"] and
                                "${" not in item["url"] for item in licenses):
                return {"status": "declared", "licenses": licenses, "source_chain": chain}
            if licenses:
                raise ValueError("incomplete or unresolved license declaration")
            parent = root.find("parent")
            if parent is None:
                break
            current = ":".join(parent.findtext(tag) or "" for tag in ("groupId", "artifactId", "version"))
            if not valid_coordinate(current):
                raise ValueError("unresolved parent coordinate")
        return {"status": "unknown", "source_chain": chain, "error": "no resolved declaration"}
    except Exception as exc:
        return {"status": "unknown", "source_chain": chain, "error": type(exc).__name__}

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--inventory", type=Path, required=True)
    parser.add_argument("--configuration", help="Parse Gradle dependency report instead of GAV lines")
    parser.add_argument("--out", type=Path, required=True)
    parser.add_argument("--baseline", action="store_true")
    args = parser.parse_args()
    raw = args.inventory.read_bytes()
    if args.baseline and (args.configuration or hashlib.sha256(raw).hexdigest() != BASELINE):
        raise ValueError("historical Android inventory does not match verified digest")
    if args.configuration:
        coordinates = read_graph(raw.decode("utf-8"), args.configuration)
    else:
        coordinates = raw.decode("utf-8").splitlines()
        if (not coordinates or len(coordinates) > MAX_COMPONENTS or
                len(set(coordinates)) != len(coordinates) or not all(map(valid_coordinate, coordinates))):
            raise ValueError("invalid GAV inventory")
    if args.baseline and len(coordinates) != 170:
        raise ValueError("historical count mismatch")
    started = datetime.datetime.now(datetime.timezone.utc).isoformat()
    security = osv_scan(coordinates)
    with concurrent.futures.ThreadPoolExecutor(max_workers=4) as executor:
        licenses = dict(zip(coordinates, executor.map(license_metadata, coordinates)))
    rows = [{"coordinate": coordinate, "osv": security[coordinate], "pom": licenses[coordinate]}
            for coordinate in coordinates]
    summary = {"coordinates": len(rows),
               "osv_findings": sum(row["osv"]["status"] == "findings" for row in rows),
               "osv_unknown": sum(row["osv"]["status"] == "unknown" for row in rows),
               "pom_declared": sum(row["pom"]["status"] == "declared" for row in rows),
               "pom_unknown": sum(row["pom"]["status"] == "unknown" for row in rows)}
    report = {"started_utc": started, "finished_utc": datetime.datetime.now(datetime.timezone.utc).isoformat(),
              "candidate_source": "65a4c46a24babf4b532bd350d2742d903da8c9a2",
              "input_sha256": hashlib.sha256(raw).hexdigest(), "configuration": args.configuration,
              "summary": summary, "components": rows,
              "limits": "OSV Maven exact GAV only; missing database coverage, native code and POM license compliance require separate review."}
    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text(json.dumps(report, indent=2) + "\n", encoding="utf-8")
    print(json.dumps(summary, sort_keys=True))
    return 2 if summary["osv_unknown"] or summary["pom_unknown"] else 1 if summary["osv_findings"] else 0

if __name__ == "__main__":
    sys.exit(main())
