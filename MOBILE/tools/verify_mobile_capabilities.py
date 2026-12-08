"""Check both capability wire contracts from the real API Swagger export."""
from generate_catalog_models import deref, property_of, require_type


def operation(document, route):
    matches = [path for path in document["paths"] if path.lower() == route]
    if len(matches) != 1:
        raise ValueError(f"Expected one capability route: {route}")
    return document["paths"][matches[0]]["get"]


def json_response(document, operation_value):
    response = deref(document, operation_value["responses"]["200"])
    return response["content"]["application/json"]["schema"]


def verify_flag(document, schema):
    require_type(document, schema, "object")
    require_type(document, property_of(document, schema, "key"), "string")
    require_type(document, property_of(document, schema, "isEnabled"), "boolean")


def verify(document):
    legacy = operation(document, "/public/capabilities")
    legacy_flags = require_type(document, json_response(document, legacy), "array")
    verify_flag(document, legacy_flags["items"])

    mobile = operation(document, "/public/mobile-capabilities")
    policy = json_response(document, mobile)
    require_type(document, policy, "object")
    for name in ("contractVersion", "minimumPackSchema", "maximumPackSchema", "ttlSeconds"):
        field = require_type(document, property_of(document, policy, name), "integer")
        if field.get("format") not in (None, "int32"):
            raise ValueError(f"Incompatible integer format: {name}")
    require_type(document, property_of(document, policy, "minimumAppVersion"), "string")
    for name in ("maintenance", "catalogEnabled"):
        require_type(document, property_of(document, policy, name), "boolean")
    flags = require_type(document, property_of(document, policy, "flags"), "array")
    verify_flag(document, flags["items"])
    for status in ("304", "503"):
        if status not in mobile["responses"]:
            raise ValueError(f"Missing capability response {status}")
