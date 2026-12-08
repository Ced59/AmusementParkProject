"""Reference v1 fixture/schema checks. Not an authenticated production reader."""
import base64
import datetime as dt
import gzip
import hashlib
import json
import re

from generate_pack_models import ROOT, verify_generated

MAX_PAYLOAD = 180000
FORMATS = {
    "json-gzip": (".json.gz", "application/gzip"),
    "ndjson-gzip": (".ndjson.gz", "application/gzip"),
    "png": (".png", "image/png"),
    "jpeg": (".jpg", "image/jpeg"),
    "pdf": (".pdf", "application/pdf"),
    "mbtiles": (".mbtiles", "application/vnd.sqlite3"),
}
ROLES = {
    "catalog": ("json-gzip", "ndjson-gzip"), "zones": ("json-gzip", "ndjson-gzip"),
    "items": ("json-gzip", "ndjson-gzip"), "points": ("json-gzip", "ndjson-gzip"),
    "hours": ("json-gzip", "ndjson-gzip"), "pricing": ("json-gzip", "ndjson-gzip"),
    "restrictions": ("json-gzip", "ndjson-gzip"), "map": ("mbtiles",),
    "plan": ("png", "jpeg", "pdf"), "image": ("png", "jpeg"),
}
GROUPS = {"catalog": {"catalog"}, "map": {"map"}, "plan": {"plan"},
          "hours": {"hours"}, "pricing": {"pricing"}, "restrictions": {"restrictions"}}


def require(condition, code):
    if not condition:
        raise ValueError(code)


def parse_strict(raw, limit=MAX_PAYLOAD):
    require(len(raw) <= limit, "size")
    # Python JSON is only the bounded build-time reference, not the device reader.
    def pairs(items):
        result = {}
        for k, v in items:
            require(k not in result, "duplicate_member")
            result[k] = v
        return result
    def invalid(_):
        raise ValueError("invalid_number")
    return json.loads(raw.decode("utf-8", errors="strict"), object_pairs_hook=pairs, parse_constant=invalid)


def instant(value):
    require(re.fullmatch(r"[0-9]{4}-[0-9]{2}-[0-9]{2}T[0-9]{2}:[0-9]{2}:[0-9]{2}Z", value) is not None, "date")
    return dt.datetime.fromisoformat(value[:-1] + "+00:00")


def shape(value, schema):
    """Only the subset emitted by the checked-in schemas; unknown keywords fail closed."""
    allowed = {"$schema", "$id", "title", "type", "additionalProperties", "properties", "required",
               "const", "enum", "minLength", "maxLength", "pattern", "format", "minimum", "maximum",
               "items", "minItems", "maxItems", "uniqueItems", "anyOf"}
    require(set(schema) <= allowed, "unknown_schema_keyword")
    if "anyOf" in schema:
        for choice in schema["anyOf"]:
            try:
                shape(value, choice)
                return
            except ValueError:
                pass
        raise ValueError("union")
    if "const" in schema:
        require(type(value) is type(schema["const"]) and value == schema["const"], "const")
    if "enum" in schema:
        require(any(type(value) is type(v) and value == v for v in schema["enum"]), "enum")
    kind = schema.get("type")
    if kind == "object":
        require(type(value) is dict and schema.get("additionalProperties") is False, "object")
        require(set(value) == set(schema["required"]) == set(schema["properties"]), "members")
        for key, child in schema["properties"].items():
            shape(value[key], child)
    elif kind == "array":
        require(type(value) is list and schema["minItems"] <= len(value) <= schema["maxItems"], "array")
        for item in value:
            shape(item, schema["items"])
        if schema.get("uniqueItems"):
            require(len({json.dumps(x, sort_keys=True) for x in value}) == len(value), "unique")
    elif kind == "integer":
        require(type(value) is int and schema["minimum"] <= value <= schema["maximum"], "integer")
    elif kind == "boolean":
        require(type(value) is bool, "boolean")
    elif kind == "string":
        require(type(value) is str and schema.get("minLength", 0) <= len(value) <= schema.get("maxLength", MAX_PAYLOAD), "string")
        if "pattern" in schema:
            require(re.fullmatch(schema["pattern"], value) is not None, "pattern")
    elif kind == "null":
        require(value is None, "null")
    elif kind is not None:
        raise ValueError("unknown_type")
    if schema.get("format") == "date-time":
        instant(value)
    elif "format" in schema:
        raise ValueError("unknown_format")


def by_id(items):
    result = {x["id"]: x for x in items}
    require(len(result) == len(items), "duplicate_id")
    return result


def semantic(m, now, platform, app, capabilities, *, last_sequence=0, revoked=(), expected_scope=None, clock_trusted=True):
    shape(m, parse_strict((ROOT / "manifest-v1.schema.json").read_bytes()))
    def version(s):
        require(re.fullmatch(r"(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})", s) is not None, "app_version")
        return tuple(map(int, s.split(".")))
    require(clock_trusted and last_sequence >= 0, "policy")
    if expected_scope is not None:
        require((m["parkId"], m["locale"], m["tier"]) == expected_scope, "scope")
    require(platform in ("android", "ios"), "platform")
    for p in ("android", "ios"):
        r = m["compatibility"][p]
        require(version(r["minApp"]) <= version(r["maxApp"]), "range")
    bounds = m["compatibility"][platform]
    require(version(bounds["minApp"]) <= version(app) <= version(bounds["maxApp"]), "app_version")
    require(set(m["compatibility"]["requiredCapabilities"]) <= set(capabilities), "capability")
    require(m["locale"] not in m["fallbackLocales"], "fallback_locale")
    require(m["revisionSequence"] > last_sequence and m["revisionId"] not in revoked, "revision")
    created, published, expires = (instant(m[x]) for x in ("createdAtUtc", "publishedAtUtc", "expiresAtUtc"))
    require(created <= published <= now < expires, "freshness")
    sources, rights, chunks = (by_id(m[x]) for x in ("sources", "rights", "chunks"))
    for source in sources.values():
        require(bool(source["publisher"].strip()), "source")
    for right in rights.values():
        require(right["sourceId"] in sources and bool(right["attribution"].strip()), "rights")
        require(instant(right["verifiedAtUtc"]) <= published and instant(right["expiresAtUtc"]) >= expires, "rights_time")
    require(len({c["path"] for c in chunks.values()}) == len(chunks), "duplicate_path")
    transfer = expanded = 0
    roles = set()
    for c in chunks.values():
        require(c["rightId"] in rights, "chunk_right")
        require(c["format"] in ROLES[c["role"]], "role_format")
        suffix, content_type = FORMATS[c["format"]]
        require(c["path"].endswith(suffix) and c["contentType"] == content_type, "format")
        require(c["etag"] == '"' + c["sha256"] + '"', "etag")
        if not c["format"].endswith("-gzip"):
            require(c["expandedBytes"] == c["transferBytes"], "uncompressed_size")
        require(m["tier"] != "essential" or c["role"] not in ("plan", "image"), "essential_media")
        transfer += c["transferBytes"]
        expanded += c["expandedBytes"]
        roles.add(c["role"])
    require(transfer == m["totalTransferBytes"] and expanded == m["totalExpandedBytes"], "totals")
    require(m["requiredFreeBytes"] >= transfer + expanded, "free_space")
    require(m["readiness"]["catalog"], "catalog")
    for category, group in GROUPS.items():
        ready = m["readiness"][category]
        require(ready == bool(group & roles), "readiness")
        expiry = m["validityByDataType"][category]
        require(ready == (expiry is not None), "validity")
        if ready:
            require(published < instant(expiry) <= expires and now < instant(expiry), "validity_time")
    require(all(m["readiness"][c] for c in m["compatibility"]["requiredCapabilities"]), "capability_readiness")


def public_catalog(record, park_id, expected_locale, resolved_locale, visible, offline_right):
    require(visible is True and offline_right is True, "source_eligibility")
    require(resolved_locale is not None and resolved_locale == expected_locale, "source_locale")
    shape(record, parse_strict((ROOT / "catalog-record-v1.schema.json").read_bytes()))
    require(record["parkId"] == park_id and bool(record["name"].strip()), "catalog_scope")


def verify_fixture():
    m = parse_strict((ROOT / "fixtures/manifest-v1.synthetic.json").read_bytes())
    semantic(m, instant("2026-12-08T00:00:00Z"), "android", "0.2.0", {"catalog"})
    c = m["chunks"][0]
    raw = base64.b64decode((ROOT / "fixtures/catalog.json.gz.base64").read_text().strip(), validate=True)
    require(len(raw) == c["transferBytes"] and hashlib.sha256(raw).hexdigest() == c["sha256"], "fixture_hash")
    # Only the small trusted local fixture is decompressed here; a production
    # reader must stream with an independently enforced expansion bound.
    require(len(raw) <= 1024, "fixture_bound")
    expanded = gzip.decompress(raw)
    require(len(expanded) == c["expandedBytes"], "fixture_expansion")
    catalog = parse_strict(expanded)
    public_catalog(catalog, m["parkId"], m["locale"], m["locale"], True, True)
    vector = parse_strict((ROOT / "fixtures/signature-v1.synthetic.json").read_bytes())
    require(hashlib.sha256((ROOT / "fixtures/manifest-v1.synthetic.json").read_bytes()).hexdigest() == vector["payloadSha256"], "signed_fixture_hash")
    verify_generated()


if __name__ == "__main__":
    verify_fixture()
