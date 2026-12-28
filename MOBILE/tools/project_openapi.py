"""Create a deterministic, public-catalog-only projection of an actual OpenAPI export."""
import argparse
import hashlib
import json
import re
from pathlib import Path

PUBLIC_PREFIX = "/api"  # FRONT/AmusementPark/server.ts strips this prefix before proxying.
ROUTES = ("/parks", "/parks/{id}/detail-summary", "/search", "/standalone-attractions/{id}",
          "/parks/{parkId}/opening-hours", "/parks/{parkId}/pricing",
          "/park-items/{id}", "/park-items/park/{parkId}",
          "/parks/geo-search", "/parks/map-visible")


def references(value):
    if isinstance(value, dict):
        for key, child in value.items():
            if key == "$ref":
                if not isinstance(child, str) or not child.startswith("#/components/"):
                    raise ValueError(f"Unsupported reference: {child}")
                yield child
            else:
                yield from references(child)
    elif isinstance(value, list):
        for child in value:
            yield from references(child)


def project(document):
    if not document["openapi"].startswith("3."):
        raise ValueError("Unsupported OpenAPI version")
    paths = {}
    for route in ROUTES:
        matches = [key for key in document["paths"] if key.lower() == route.lower()]
        if len(matches) != 1:
            raise ValueError(f"Expected one path: {route}")
        key = matches[0]
        item = document["paths"][key]
        operation = item["get"]
        selected = {"get": operation}
        if "parameters" in item:
            selected["parameters"] = item["parameters"]
        # Canonical public paths are derived from the actual controller paths.
        paths[PUBLIC_PREFIX + route] = selected
    result = {"openapi": document["openapi"], "info": document["info"], "paths": paths}
    # Preserve the source's declared security semantics; do not infer anonymity from Swagger.
    if "security" in document:
        result["security"] = document["security"]
    components = {}
    original = document.get("components", {})
    pending = list(references(paths))
    # Security requirements refer to scheme names without a JSON pointer.
    security_sets = [document.get("security", [])] + [item["get"].get("security", []) for item in paths.values()]
    for requirements in security_sets:
        for requirement in requirements:
            for name in requirement:
                components.setdefault("securitySchemes", {})[name] = original["securitySchemes"][name]
                pending.extend(references(original["securitySchemes"][name]))
    visited = set()
    while pending:
        ref = pending.pop()
        if ref in visited:
            continue
        visited.add(ref)
        parts = ref.split("/")
        if len(parts) != 4:
            raise ValueError(f"Unsupported component pointer: {ref}")
        kind, name = (part.replace("~1", "/").replace("~0", "~") for part in parts[2:])
        value = original[kind][name]
        components.setdefault(kind, {})[name] = value
        pending.extend(references(value))
    if components:
        result["components"] = components
    return result


def encode(value):
    return (json.dumps(value, ensure_ascii=False, sort_keys=True, indent=2) + "\n").encode("utf-8")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("raw", type=Path)
    parser.add_argument("output", type=Path)
    parser.add_argument("--commit", required=True)
    args = parser.parse_args()
    if not re.fullmatch(r"[a-f0-9]{40}", args.commit):
        parser.error("--commit requires the exact source SHA")
    raw = args.raw.read_bytes()
    result = encode(project(json.loads(raw)))
    args.output.mkdir(parents=True, exist_ok=True)
    (args.output / "catalog.openapi.json").write_bytes(result)
    (args.output / "provenance.json").write_bytes(encode({
        "sourceCommit": args.commit,
        "rawSha256": hashlib.sha256(raw).hexdigest(),
        "projectionSha256": hashlib.sha256(result).hexdigest(),
        "projectionVersion": 2,
        "publicPrefix": PUBLIC_PREFIX,
    }))


if __name__ == "__main__":
    main()
