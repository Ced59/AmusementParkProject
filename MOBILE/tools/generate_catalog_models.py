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
    matches = [path for path in document["paths"] if path.lower() == route.lower()]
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
    hours = response(document, "/api/parks/{parkId}/opening-hours")
    pricing = response(document, "/api/parks/{parkId}/pricing")
    item = response(document, "/api/park-items/{id}")
    items_page = response(document, "/api/park-items/park/{parkId}")
    geo = response(document, "/api/parks/geo-search")
    map_points = response(document, "/api/parks/map-visible")
    data = require_type(document, property_of(document, page, "data"), "array")
    list_park = data["items"]
    detail_park = property_of(document, detail, "park")
    pagination = property_of(document, page, "pagination")
    stats = property_of(document, detail, "stats")
    main_image = property_of(document, detail, "mainImage")
    search_data = require_type(document, property_of(document, search, "data"), "array")
    search_hit = search_data["items"]
    search_pagination = property_of(document, search, "pagination")
    require_type(document, search_pagination, "object")
    hours_days = require_type(document, property_of(document, hours, "days"), "array")
    hours_day = hours_days["items"]
    hours_rules = require_type(document, property_of(document, hours, "weeklyRules"), "array")
    hours_rule = hours_rules["items"]
    day_ranges = require_type(document, property_of(document, hours_day, "timeRanges"), "array")
    time_range = day_ranges["items"]
    admission = require_type(document, property_of(document, pricing, "admissionOffers"), "array")["items"]
    passes = require_type(document, property_of(document, pricing, "annualPasses"), "array")["items"]
    parking = require_type(document, property_of(document, pricing, "parkingOffers"), "array")["items"]
    credits = require_type(document, property_of(document, pricing, "creditOffers"), "array")["items"]
    credit_prices = property_of(document, credits, "prices")
    price_value = property_of(document, admission, "onlinePrice")
    item_details = property_of(document, item, "attractionDetails")
    item_conditions = require_type(document, property_of(document, item_details, "accessConditions"), "array")
    access_condition = item_conditions["items"]
    items_data = require_type(document, property_of(document, items_page, "data"), "array")
    items_item = items_data["items"]
    items_pagination = property_of(document, items_page, "pagination")
    require_type(document, items_pagination, "object")
    # IMP-036: geo-search reuses the park page envelope; map-visible is a
    # bare array of minimal map points.
    geo_data = require_type(document, property_of(document, geo, "data"), "array")
    geo_park = geo_data["items"]
    geo_pagination = property_of(document, geo, "pagination")
    require_type(document, geo_pagination, "object")
    map_points_array = require_type(document, map_points, "array")
    map_point = map_points_array["items"]
    if map_point.get("$ref") != "#/components/schemas/ParkMapPointDto":
        raise ValueError("Expected map points on the map-visible contract")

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
        # IMP-036: wire position of the park (0.0 when the park publishes
        # none, the server's own sentinel); the geo consumer validates the
        # range before placing a park around a search centre.
        ("latitude", "number", "Double = 0.0"),
        ("longitude", "number", "Double = 0.0"),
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
    # IMP-037: practical park page (opening hours, pricing) and item page
    # (technical facts, access conditions). Wire enums stay strings, prices
    # stay numbers in the contract currency; the consumer never converts.
    image_fields = [
        ("id", "string", "String?"),
    ]
    time_range_fields = [
        ("opensAt", "string", "String?"),
        ("closesAt", "string", "String?"),
        ("closesNextDay", "boolean", "Boolean"),
        ("lastAdmissionAt", "string", "String? = null"),
        ("lastAdmissionNextDay", "boolean", "Boolean = false"),
    ]
    opening_day_fields = [
        ("localDate", "string", "String?"),
        ("isClosed", "boolean", "Boolean"),
        ("isDefined", "boolean", "Boolean"),
    ]
    weekly_rule_fields = [
        ("isClosed", "boolean", "Boolean"),
    ]
    opening_hours_fields = [
        ("parkId", "string", "String?"),
        ("timeZoneId", "string", "String?"),
        ("sourceUrl", "string", "String? = null"),
        ("lastVerifiedAtUtc", "string", "String? = null"),
        ("fromDate", "string", "String?"),
        ("toDate", "string", "String?"),
        # Bounds of the whole published schedule, computed by the server
        # independently of the requested window; both null when the park
        # has never published any hours (IMP-037 recipe fix).
        ("firstDate", "string", "String? = null"),
        ("lastDate", "string", "String? = null"),
    ]
    price_value_fields = [
        ("mode", "string", "String?"),
        ("amount", "number", "Double? = null"),
        ("minimumAmount", "number", "Double? = null"),
        ("maximumAmount", "number", "Double? = null"),
    ]
    admission_offer_fields = [
        ("id", "string", "String? = null"),
        ("audienceCategory", "string", "String? = null"),
        ("validFrom", "string", "String? = null"),
        ("validTo", "string", "String? = null"),
        ("purchaseUrl", "string", "String? = null"),
    ]
    pass_offer_fields = [
        ("id", "string", "String? = null"),
        ("validFrom", "string", "String? = null"),
        ("validTo", "string", "String? = null"),
        ("purchaseUrl", "string", "String? = null"),
    ]
    parking_offer_fields = [
        ("id", "string", "String? = null"),
        ("validFrom", "string", "String? = null"),
        ("validTo", "string", "String? = null"),
        ("purchaseUrl", "string", "String? = null"),
    ]
    credit_prices_fields = [
        ("onlinePrice", "number", "Double? = null"),
        ("gatePrice", "number", "Double? = null"),
    ]
    credit_offer_fields = [
        ("id", "string", "String? = null"),
        ("quantity", "integer", "Int"),
        ("unitCode", "string", "String?"),
        ("validFrom", "string", "String? = null"),
        ("validTo", "string", "String? = null"),
        ("purchaseUrl", "string", "String? = null"),
    ]
    pricing_fields = [
        ("parkId", "string", "String?"),
        ("currencyCode", "string", "String?"),
        ("sourceUrl", "string", "String? = null"),
        ("purchaseUrl", "string", "String? = null"),
        ("lastVerifiedAtUtc", "string", "String? = null"),
    ]
    access_condition_fields = [
        ("value", "number", "Double? = null"),
        ("requiresAccompaniment", "boolean", "Boolean? = null"),
        ("minimumCompanionAge", "integer", "Int? = null"),
    ]
    attraction_details_fields = [
        ("model", "string", "String? = null"),
        ("status", "string", "String? = null"),
        ("materialType", "string", "String? = null"),
        ("seatingType", "string", "String? = null"),
        ("launchType", "string", "String? = null"),
        ("restraintType", "string", "String? = null"),
        ("isLaunched", "boolean", "Boolean? = null"),
        ("openingDate", "string", "String? = null"),
        ("closingDate", "string", "String? = null"),
        ("openingDateText", "string", "String? = null"),
        ("closingDateText", "string", "String? = null"),
        ("durationInSeconds", "integer", "Int? = null"),
        ("capacityPerHour", "integer", "Int? = null"),
        ("heightInMeters", "number", "Double? = null"),
        ("heightInFeet", "number", "Double? = null"),
        ("lengthInMeters", "number", "Double? = null"),
        ("lengthInFeet", "number", "Double? = null"),
        ("speedInKmH", "number", "Double? = null"),
        ("speedInMph", "number", "Double? = null"),
        ("dropInMeters", "number", "Double? = null"),
        ("dropInFeet", "number", "Double? = null"),
        ("inversionCount", "integer", "Int? = null"),
        ("trainCount", "integer", "Int? = null"),
        ("carsPerTrain", "integer", "Int? = null"),
        ("ridersPerVehicle", "integer", "Int? = null"),
        ("hasSingleRider", "boolean", "Boolean? = null"),
        ("hasFastPass", "boolean", "Boolean? = null"),
        ("isAccessibleForReducedMobility", "boolean", "Boolean? = null"),
        ("isIndoor", "boolean", "Boolean? = null"),
    ]
    item_fields = [
        ("id", "string", "String?"),
        ("parkId", "string", "String?"),
        ("name", "string", "String?"),
        ("isVisible", "boolean", "Boolean"),
        ("subtype", "string", "String? = null"),
        ("mainImageId", "string", "String? = null"),
    ]
    # IMP-036: minimal public map point. The wire position is a plain
    # number pair (the server only emits positioned parks); the consumer
    # validates the range before placing a point on the radar.
    map_point_fields = [
        ("id", "string", "String?"),
        ("name", "string", "String?"),
        ("countryCode", "string", "String? = null"),
        ("audienceClassification", "string", "String? = null"),
        ("status", "string", "String? = null"),
        ("city", "string", "String? = null"),
        ("street", "string", "String? = null"),
        ("postalCode", "string", "String? = null"),
        ("latitude", "number", "Double"),
        ("longitude", "number", "Double"),
        ("currentLogoImageId", "string", "String? = null"),
    ]

    def validate(schema, fields):
        require_type(document, schema, "object")
        for name, kind, _ in fields:
            field = require_type(document, property_of(document, schema, name), kind)
            if kind == "integer" and field.get("format") not in (None, "int32"):
                raise ValueError(f"Unsupported Kotlin Int format for {name}")
            if kind == "number" and field.get("format") not in (None, "double"):
                raise ValueError(f"Unsupported Kotlin Double format for {name}")

    def localized_array(schema, name, owner):
        entries = require_type(document, property_of(document, schema, name), "array")
        if entries["items"].get("$ref") != "#/components/schemas/LocalizedTextDto":
            raise ValueError(f"Expected localized texts for {name} on the {owner} contract")

    def ref_array(schema, name, target, owner):
        entries = require_type(document, property_of(document, schema, name), "array")
        if entries["items"].get("$ref") != f"#/components/schemas/{target}":
            raise ValueError(f"Expected {target} for {name} on the {owner} contract")

    def enum_field(schema, name, owner):
        if not nonnull(document, property_of(document, schema, name)).get("enum"):
            raise ValueError(f"Expected the {owner} {name} wire enum")

    validate(list_park, park_fields)
    validate(detail_park, park_fields)
    require_type(document, property_of(document, detail, "hasCurrentPricing"), "boolean")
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

    # IMP-037 contracts: main image, opening hours, pricing, park items.
    validate(main_image, image_fields)
    localized_array(main_image, "altTexts", "main image")
    validate(time_range, time_range_fields)
    validate(hours_day, opening_day_fields)
    validate(hours_rule, weekly_rule_fields)
    validate(hours, opening_hours_fields)
    if hours_days["items"].get("$ref") != "#/components/schemas/ParkOpeningHoursDayDto":
        raise ValueError("Expected calendar days on the opening hours contract")
    if hours_rules["items"].get("$ref") != "#/components/schemas/ParkOpeningHoursWeeklyRuleDto":
        raise ValueError("Expected weekly rules on the opening hours contract")
    for day_like in (hours_day, hours_rule):
        localized_array(day_like, "labels", "opening hours")
        localized_array(day_like, "reasons", "opening hours")
        ref_array(day_like, "timeRanges", "ParkOpeningHoursTimeRangeDto", "opening hours")
    rule_days = require_type(document, property_of(document, hours_rule, "daysOfWeek"), "array")
    require_type(document, rule_days["items"], "string")
    validate(price_value, price_value_fields)
    validate(admission, admission_offer_fields)
    validate(passes, pass_offer_fields)
    validate(parking, parking_offer_fields)
    validate(credits, credit_offer_fields)
    validate(credit_prices, credit_prices_fields)
    validate(pricing, pricing_fields)
    for offer, label_field in ((admission, "labels"), (passes, "names"), (parking, "labels"), (credits, "labels")):
        localized_array(offer, label_field, "pricing")
        localized_array(offer, "conditions", "pricing")
        for price_field in ("onlinePrice", "gatePrice"):
            if offer is credits:
                continue
            if property_of(document, offer, price_field).get("$ref") != "#/components/schemas/ParkPriceValueDto":
                raise ValueError(f"Expected price values for {price_field} on the pricing contract")
    if property_of(document, credits, "prices").get("$ref") != "#/components/schemas/ParkCreditOfferPricesDto":
        raise ValueError("Expected credit prices on the pricing contract")
    localized_array(pricing, "notes", "pricing")
    ref_array(pricing, "admissionOffers", "ParkAdmissionPriceOfferDto", "pricing")
    ref_array(pricing, "annualPasses", "ParkAnnualPassOfferDto", "pricing")
    ref_array(pricing, "parkingOffers", "ParkParkingPriceOfferDto", "pricing")
    ref_array(pricing, "creditOffers", "ParkCreditOfferDto", "pricing")
    ref_array(hours, "days", "ParkOpeningHoursDayDto", "opening hours")
    ref_array(hours, "weeklyRules", "ParkOpeningHoursWeeklyRuleDto", "opening hours")
    validate(item, item_fields)
    validate(items_item, item_fields)
    for item_schema in (item, items_item):
        enum_field(item_schema, "category", "park item")
        enum_field(item_schema, "type", "park item")
        localized_array(item_schema, "descriptions", "park item")
    if items_data["items"].get("$ref") != "#/components/schemas/ParkItemDto":
        raise ValueError("Expected park items on the by-park contract")
    validate(geo_park, park_fields)
    validate(map_point, map_point_fields)
    enum_field(map_point, "status", "map point")
    enum_field(map_point, "audienceClassification", "map point")
    validate(item_details, attraction_details_fields)
    enum_field(item_details, "waterExposureLevel", "attraction details")
    ref_array(item_details, "accessConditions", "AttractionAccessConditionDto", "attraction details")
    validate(access_condition, access_condition_fields)
    enum_field(access_condition, "type", "access condition")
    enum_field(access_condition, "unit", "access condition")
    for text_field in ("customTypeLabel", "label", "description"):
        localized_array(access_condition, text_field, "access condition")

    def model(name, fields):
        declarations = ",\n".join(f"    val {field}: {kotlin}" for field, _, kotlin in fields)
        return f"@Serializable\ninternal data class {name}(\n{declarations}\n)\n"

    localized_list = [("labels", "", "List<LocalizedTextDto> = emptyList()"),
                      ("reasons", "", "List<LocalizedTextDto> = emptyList()"),
                      ("timeRanges", "", "List<TimeRangeDto> = emptyList()")]
    offer_prices = [("onlinePrice", "", "PriceValueDto? = null"),
                    ("gatePrice", "", "PriceValueDto? = null")]
    offer_conditions = [("conditions", "", "List<LocalizedTextDto> = emptyList()")]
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
        model("DetailDto", [("park", "", "ParkDto"), ("stats", "", "StatsDto? = null"),
                            ("mainImage", "", "MainImageDto? = null"),
                            ("hasCurrentPricing", "", "Boolean = false")]),
        model("SearchHitDto", search_fields),
        model("SearchPageDto", [("data", "", "List<SearchHitDto>"), ("pagination", "", "PaginationDto? = null")]),
        model("LocalizedTextDto", localized_text_fields),
        model("StandaloneDto", standalone_fields + [("descriptions", "", "List<LocalizedTextDto> = emptyList()")]),
        model("MainImageDto", image_fields + [("altTexts", "", "List<LocalizedTextDto> = emptyList()")]),
        model("TimeRangeDto", time_range_fields),
        model("OpeningDayDto", opening_day_fields + localized_list),
        model("WeeklyRuleDto", [("daysOfWeek", "", "List<String> = emptyList()")] + weekly_rule_fields + localized_list),
        model("OpeningHoursDto", opening_hours_fields + [
            ("days", "", "List<OpeningDayDto> = emptyList()"),
            ("weeklyRules", "", "List<WeeklyRuleDto> = emptyList()")]),
        model("PriceValueDto", price_value_fields),
        model("AdmissionOfferDto", [("labels", "", "List<LocalizedTextDto> = emptyList()")] +
              admission_offer_fields + offer_prices + offer_conditions),
        model("AnnualPassOfferDto", [("names", "", "List<LocalizedTextDto> = emptyList()")] +
              pass_offer_fields + offer_prices + offer_conditions),
        model("ParkingOfferDto", [("labels", "", "List<LocalizedTextDto> = emptyList()")] +
              parking_offer_fields + offer_prices + offer_conditions),
        model("CreditPricesDto", credit_prices_fields),
        model("CreditOfferDto", [("labels", "", "List<LocalizedTextDto> = emptyList()")] +
              credit_offer_fields + [("prices", "", "CreditPricesDto? = null")] + offer_conditions),
        model("PricingDto", pricing_fields + [
            ("notes", "", "List<LocalizedTextDto> = emptyList()"),
            ("admissionOffers", "", "List<AdmissionOfferDto> = emptyList()"),
            ("annualPasses", "", "List<AnnualPassOfferDto> = emptyList()"),
            ("parkingOffers", "", "List<ParkingOfferDto> = emptyList()"),
            ("creditOffers", "", "List<CreditOfferDto>? = null")]),
        model("AccessConditionDto", [
            ("type", "", "String? = null"),
            ("customTypeLabel", "", "List<LocalizedTextDto>? = null"),
            ("value", "", "Double? = null"),
            ("unit", "", "String? = null"),
            ("requiresAccompaniment", "", "Boolean? = null"),
            ("minimumCompanionAge", "", "Int? = null"),
            ("label", "", "List<LocalizedTextDto>? = null"),
            ("description", "", "List<LocalizedTextDto>? = null")]),
        model("AttractionDetailsDto", attraction_details_fields + [
            ("waterExposureLevel", "", "String? = null"),
            ("accessConditions", "", "List<AccessConditionDto>? = null")]),
        model("ItemDto", [
            ("id", "", "String?"),
            ("parkId", "", "String?"),
            ("name", "", "String?"),
            ("isVisible", "", "Boolean"),
            ("category", "", "String?"),
            ("type", "", "String?"),
            ("subtype", "", "String? = null"),
            ("descriptions", "", "List<LocalizedTextDto> = emptyList()"),
            ("attractionDetails", "", "AttractionDetailsDto? = null"),
            ("mainImageId", "", "String? = null")]),
        model("ItemPageDto", [("data", "", "List<ItemDto>"), ("pagination", "", "PaginationDto? = null")]),
        model("MapPointDto", map_point_fields),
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
