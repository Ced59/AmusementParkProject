"""Generate the narrow APF Kotlin wire models from the exported OpenAPI catalogue.

The selection is the mobile consumer contract, not a second API specification.
Unsupported or missing schema information is an error, never guessed.
"""
import argparse
import json
from pathlib import Path


def deref(document, schema):
    seen = set()
    while "$ref" in schema:
        ref = schema["$ref"]
        if ref in seen or not ref.startswith("#/"):
            raise ValueError(f"Unresolvable schema reference {ref}")
        seen.add(ref)
        target = document
        for part in ref[2:].split("/"):
            target = target[part.replace("~1", "/").replace("~0", "~")]
        schema = {**target, **{key: value for key, value in schema.items() if key != "$ref"}}
    return schema


def nonnull(document, schema):
    schema = deref(document, schema)
    for key in ("anyOf", "oneOf"):
        if key in schema:
            choices = [deref(document, item) for item in schema[key]]
            values = [item for item in choices if item.get("type") != "null"]
            if len(values) != 1 or len(choices) != 2:
                raise ValueError(f"Unsupported union in {key}")
            schema = {**values[0], **{k: v for k, v in schema.items() if k != key}}
    return schema


def property_of(document, schema, name):
    schema = nonnull(document, schema)
    if name in schema.get("properties", {}):
        return schema["properties"][name]
    for part in schema.get("allOf", []):
        try:
            return property_of(document, part, name)
        except KeyError:
            pass
    raise KeyError(f"Missing property {name}")


def require_type(document, schema, expected):
    resolved = nonnull(document, schema)
    types = resolved.get("type")
    if isinstance(types, list):
        types = [item for item in types if item != "null"]
        types = types[0] if len(types) == 1 else types
    if types is None and ("properties" in resolved or "allOf" in resolved):
        types = "object"
    if types != expected:
        raise ValueError(f"Expected {expected}, got {types}")
    return resolved


def response(document, route):
    matches = [path for path in document["paths"] if path.lower() == route]
    if len(matches) != 1:
        raise ValueError(f"Expected one route {route}")
    operation = document["paths"][matches[0]]["get"]
    success = deref(document, operation["responses"]["200"])
    return success["content"]["application/json"]["schema"]


def generate(document):
    page = response(document, "/api/parks")
    detail = response(document, "/api/parks/{id}/detail-summary")
    search = response(document, "/api/search")
    standalone = response(document, "/api/standalone-attractions/{id}")
    data = require_type(document, property_of(document, page, "data"), "array")
    list_park = data["items"]
    detail_park = property_of(document, detail, "park")
    pagination = property_of(document, page, "pagination")
    stats = property_of(document, detail, "stats")
    search_data = require_type(document, property_of(document, search, "data"), "array")
    search_hit = search_data["items"]
    search_pagination = property_of(document, search, "pagination")
    require_type(document, search_pagination, "object")

    park_fields = [
        ("id", "string", "String?"),
        ("name", "string", "String?"),
        ("isVisible", "boolean", "Boolean"),
        ("city", "string", "String? = null"),
        ("countryCode", "string", "String? = null"),
        # Preserve date-time and enum wire values as strings; future enum values are legal.
        ("openingDate", "string", "String? = null"),
        ("type", "string", "String? = null"),
        ("status", "string", "String? = null"),
        ("audienceClassification", "string", "String? = null"),
    ]
    search_fields = [
        ("originalId", "string", "String?"),
        ("category", "string", "String?"),
        ("resourceType", "string", "String?"),
        ("title", "string", "String?"),
        ("subtitle", "string", "String? = null"),
        ("description", "string", "String? = null"),
        ("city", "string", "String? = null"),
        ("countryCode", "string", "String? = null"),
        ("logoImageId", "string", "String? = null"),
        ("attractionCount", "integer", "Int? = null"),
        # Preserve the park status wire enum as a string; future values are legal.
        ("parkStatus", "string", "String? = null"),
        ("parentParkId", "string", "String? = null"),
        ("parentParkName", "string", "String? = null"),
    ]
    standalone_fields = [
        ("id", "string", "String?"),
        ("name", "string", "String?"),
        ("isVisible", "boolean", "Boolean"),
        # Preserve the park item type wire enum as a string; future values are legal.
        ("type", "string", "String? = null"),
        ("subtype", "string", "String? = null"),
        ("city", "string", "String? = null"),
        ("countryCode", "string", "String? = null"),
        ("websiteUrl", "string", "String? = null"),
    ]
    localized_text_fields = [
        ("languageCode", "string", "String"),
        ("value", "string", "String? = null"),
    ]
    pagination_fields = [
        ("totalPages", "integer", "Int? = null"),
        ("currentPage", "integer", "Int? = null"),
    ]
    stats_fields = [(name, "integer", "Int? = null") for name in
                    ("attractionCount", "showCount", "restaurantCount", "shopCount")]

    def validate(schema, fields):
        require_type(document, schema, "object")
        for name, kind, _ in fields:
            field = require_type(document, property_of(document, schema, name), kind)
            if kind == "integer" and field.get("format") not in (None, "int32"):
                raise ValueError(f"Unsupported Kotlin Int format for {name}")

    validate(list_park, park_fields)
    validate(detail_park, park_fields)
    for park in (list_park, detail_park):
        if nonnull(document, property_of(document, park, "openingDate")).get("format") != "date-time":
            raise ValueError("Unexpected openingDate format")
        if not nonnull(document, property_of(document, park, "type")).get("enum"):
            raise ValueError("Expected the park type wire enum")
        if not nonnull(document, property_of(document, park, "status")).get("enum"):
            raise ValueError("Expected the park status wire enum")
        if not nonnull(document, property_of(document, park, "audienceClassification")).get("enum"):
            raise ValueError("Expected the park audience wire enum")
    validate(pagination, pagination_fields)
    validate(stats, stats_fields)
    validate(search_hit, search_fields)
    if not nonnull(document, property_of(document, search_hit, "parkStatus")).get("enum"):
        raise ValueError("Expected the search park status wire enum")
    validate(standalone, standalone_fields)
    if not nonnull(document, property_of(document, standalone, "type")).get("enum"):
        raise ValueError("Expected the standalone type wire enum")
    descriptions = require_type(document, property_of(document, standalone, "descriptions"), "array")
    localized_text = descriptions["items"]
    if localized_text.get("$ref") != "#/components/schemas/LocalizedTextDto":
        raise ValueError("Expected localized text descriptions on the standalone contract")
    validate(localized_text, localized_text_fields)

    def model(name, fields):
        declarations = ",\n".join(f"    val {field}: {kotlin}" for field, _, kotlin in fields)
        return f"@Serializable\ninternal data class {name}(\n{declarations}\n)\n"

    return "\n".join([
        "// Generated by MOBILE/tools/generate_catalog_models.py; do not edit.",
        "package apf.mobile.infrastructure.contract",
        "",
        "import kotlinx.serialization.Serializable",
        "",
        model("ParkDto", park_fields),
        model("PaginationDto", pagination_fields),
        model("StatsDto", stats_fields),
        model("PageDto", [("data", "", "List<ParkDto>"), ("pagination", "", "PaginationDto? = null")]),
        model("DetailDto", [("park", "", "ParkDto"), ("stats", "", "StatsDto? = null")]),
        model("SearchHitDto", search_fields),
        model("SearchPageDto", [("data", "", "List<SearchHitDto>"), ("pagination", "", "PaginationDto? = null")]),
        model("LocalizedTextDto", localized_text_fields),
        model("StandaloneDto", standalone_fields + [("descriptions", "", "List<LocalizedTextDto> = emptyList()")]),
    ])


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("spec", type=Path)
    parser.add_argument("output", type=Path)
    args = parser.parse_args()
    generated = generate(json.loads(args.spec.read_bytes()))
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_bytes(generated.encode("utf-8"))


if __name__ == "__main__":
    main()
