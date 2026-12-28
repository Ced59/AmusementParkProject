import unittest
from generate_catalog_models import generate


class GeneratorTests(unittest.TestCase):
    def fixture(self):
        def obj(**properties):
            return {"type": "object", "properties": properties}

        def ref(name):
            return {"$ref": "#/components/schemas/" + name}

        def operation(schema):
            return {"get": {"responses": {"200": {
                "content": {"application/json": {"schema": schema}}
            }}}}

        string = {"type": ["string", "null"]}
        integer = {"type": ["integer", "null"], "format": "int32"}
        park = obj(id=string, name=string, isVisible={"type": "boolean"},
                   city=string, countryCode=string,
                   openingDate={"type": ["string", "null"], "format": "date-time"},
                   type={"type": "string", "enum": ["ThemePark"]},
                   status=ref("ParkStatus"), audienceClassification=ref("ParkAudience"))
        hit = obj(originalId=string, category=string, resourceType=string, title=string,
                  subtitle=string, description=string, city=string, countryCode=string,
                  logoImageId=string, attractionCount=integer, parkStatus=ref("ParkStatus"),
                  parentParkId=string, parentParkName=string)
        standalone = obj(id=string, name=string, isVisible={"type": "boolean"},
                         type=ref("ItemType"), subtype=string, city=string,
                         countryCode=string, websiteUrl=string,
                         descriptions={"type": "array", "items": ref("LocalizedTextDto")})
        return {
            "paths": {
                "/api/Parks": operation(ref("Page")),
                "/api/Parks/{id}/detail-summary": operation(ref("Detail")),
                "/api/Search": operation(ref("SearchPage")),
                "/api/standalone-attractions/{id}": operation(ref("Standalone")),
            },
            "components": {"schemas": {
                "Park": park,
                "Page": obj(data={"type": "array", "items": ref("Park")},
                            pagination=ref("Pagination")),
                "Pagination": obj(totalPages=integer, currentPage=integer),
                "Detail": obj(park=ref("Park"), stats=ref("Stats")),
                "Stats": obj(attractionCount=integer, showCount=integer,
                             restaurantCount=integer, shopCount=integer),
                "ParkStatus": {"type": "string", "enum": ["Operating"]},
                "ParkAudience": {"type": "string", "enum": ["International"]},
                "ItemType": {"type": "string", "enum": ["Attraction"]},
                "SearchPage": obj(data={"type": "array", "items": ref("SearchHit")},
                                  pagination=ref("Pagination")),
                "SearchHit": hit,
                "Standalone": standalone,
                "LocalizedTextDto": obj(languageCode={"type": "string"}, value=string),
            }}
        }

    def test_repeatable_models_and_safe_consumer_defaults(self):
        first = generate(self.fixture())
        self.assertEqual(first, generate(self.fixture()))
        self.assertIn("val isVisible: Boolean", first)
        self.assertIn("val city: String? = null", first)
        self.assertIn("val data: List<ParkDto>", first)
        self.assertIn("val attractionCount: Int? = null", first)
        self.assertIn("val status: String? = null", first)
        self.assertIn("val data: List<SearchHitDto>", first)
        self.assertIn("val websiteUrl: String? = null", first)
        self.assertIn("val descriptions: List<LocalizedTextDto> = emptyList()", first)

    def test_new_enum_value_keeps_wire_model_compatible(self):
        document = self.fixture()
        before = generate(document)
        document["components"]["schemas"]["Park"]["properties"]["type"]["enum"].append("FuturePark")
        self.assertEqual(before, generate(document))

    def test_missing_field_is_breaking(self):
        document = self.fixture()
        del document["components"]["schemas"]["Park"]["properties"]["id"]
        with self.assertRaises(KeyError):
            generate(document)

    def test_changed_type_is_breaking(self):
        document = self.fixture()
        document["components"]["schemas"]["Stats"]["properties"]["attractionCount"] = {"type": "string"}
        with self.assertRaises(ValueError):
            generate(document)

    def test_additive_field_does_not_change_models(self):
        document = self.fixture()
        before = generate(document)
        document["components"]["schemas"]["Park"]["properties"]["future"] = {"type": "string"}
        self.assertEqual(before, generate(document))


if __name__ == "__main__":
    unittest.main()
