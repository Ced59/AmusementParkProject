import unittest
from project_openapi import encode, project, references


class ProjectionTests(unittest.TestCase):
    def fixture(self):
        return {
            "openapi": "3.1.0", "info": {"title": "test", "version": "v1"},
            "security": [{"Bearer": []}],
            "paths": {
                "/Parks": {"get": {"responses": {"200": {"content": {"application/json": {
                    "schema": {"$ref": "#/components/schemas/Page"}}}}}}, "post": {}},
                "/Parks/{id}/detail-summary": {"get": {"responses": {"200": {
                    "content": {"application/json": {"schema": {"$ref": "#/components/schemas/Park"}}}}}}},
                "/Search": {"get": {"responses": {"200": {"content": {"application/json": {
                    "schema": {"$ref": "#/components/schemas/SearchPage"}}}}}}},
                "/standalone-attractions/{id}": {"get": {"responses": {"200": {
                    "content": {"application/json": {"schema": {"$ref": "#/components/schemas/Standalone"}}}}}}},
                "/Parks/{parkId}/opening-hours": {"get": {"responses": {"200": {
                    "content": {"application/json": {"schema": {"$ref": "#/components/schemas/Hours"}}}}}}},
                "/Parks/{parkId}/pricing": {"get": {"responses": {"200": {
                    "content": {"application/json": {"schema": {"$ref": "#/components/schemas/Pricing"}}}}}}},
                "/Park-items/{id}": {"get": {"responses": {"200": {
                    "content": {"application/json": {"schema": {"$ref": "#/components/schemas/Item"}}}}}}},
                "/Park-items/park/{parkId}": {"get": {"responses": {"200": {
                    "content": {"application/json": {"schema": {"$ref": "#/components/schemas/ItemPage"}}}}}}},
                "/Parks/geo-search": {"get": {"responses": {"200": {"content": {"application/json": {
                    "schema": {"$ref": "#/components/schemas/Page"}}}}}}},
                "/Parks/map-visible": {"get": {"responses": {"200": {"content": {"application/json": {
                    "schema": {"type": "array", "items": {"$ref": "#/components/schemas/MapPoint"}}}}}}}},
                "/admin": {"get": {}},
            },
            "components": {"schemas": {
                "Page": {"type": "object", "properties": {"data": {"type": "array", "items": {"$ref": "#/components/schemas/Park"}}}},
                "Park": {"type": "object", "properties": {"name": {"type": ["string", "null"]}}},
                "SearchPage": {"type": "object", "properties": {"data": {"type": "array", "items": {"$ref": "#/components/schemas/SearchHit"}}}},
                "SearchHit": {"type": "object", "properties": {"title": {"type": ["string", "null"]}}},
                "Standalone": {"type": "object", "properties": {"name": {"type": ["string", "null"]}}},
                "Hours": {"type": "object", "properties": {"park": {"$ref": "#/components/schemas/Park"}}},
                "Pricing": {"type": "object", "properties": {"park": {"$ref": "#/components/schemas/Park"}}},
                "Item": {"type": "object", "properties": {"park": {"$ref": "#/components/schemas/Park"}}},
                "ItemPage": {"type": "object", "properties": {"data": {"type": "array", "items": {"$ref": "#/components/schemas/Item"}}}},
                "MapPoint": {"type": "object", "properties": {"name": {"type": ["string", "null"]}}},
                "Admin": {"type": "object"},
            }, "securitySchemes": {"Bearer": {"type": "http", "scheme": "bearer"}}},
        }

    def test_exact_routes_and_reference_closure(self):
        projected = project(self.fixture())
        self.assertEqual(set(projected["paths"]), {"/api/parks", "/api/parks/{id}/detail-summary",
                                                   "/api/search", "/api/standalone-attractions/{id}",
                                                   "/api/parks/{parkId}/opening-hours",
                                                   "/api/parks/{parkId}/pricing",
                                                   "/api/park-items/{id}",
                                                   "/api/park-items/park/{parkId}",
                                                   "/api/parks/geo-search",
                                                   "/api/parks/map-visible"})
        self.assertEqual(set(projected["paths"]["/api/parks"]), {"get"})
        self.assertEqual(set(projected["components"]["schemas"]),
                         {"Page", "Park", "SearchPage", "SearchHit", "Standalone",
                          "Hours", "Pricing", "Item", "ItemPage", "MapPoint"})
        self.assertEqual(projected["security"], [{"Bearer": []}])
        self.assertEqual(set(projected["components"]["securitySchemes"]), {"Bearer"})
        self.assertEqual(encode(projected), encode(project(self.fixture())))

    def test_missing_route_fails(self):
        document = self.fixture()
        del document["paths"]["/Parks"]
        with self.assertRaises(ValueError):
            project(document)

    def test_already_prefixed_route_is_not_silently_accepted(self):
        document = self.fixture()
        document["paths"]["/api/Parks"] = document["paths"].pop("/Parks")
        with self.assertRaises(ValueError):
            project(document)

    def test_missing_component_fails(self):
        document = self.fixture()
        del document["components"]["schemas"]["Park"]
        with self.assertRaises(KeyError):
            project(document)

    def test_external_reference_fails(self):
        with self.assertRaises(ValueError):
            list(references({"$ref": "https://example.invalid/schema"}))

    def test_cyclic_reference_terminates(self):
        document = self.fixture()
        document["components"]["schemas"]["Park"]["properties"]["parent"] = {"$ref": "#/components/schemas/Park"}
        self.assertEqual(set(project(document)["components"]["schemas"]),
                         {"Page", "Park", "SearchPage", "SearchHit", "Standalone",
                          "Hours", "Pricing", "Item", "ItemPage", "MapPoint"})


if __name__ == "__main__":
    unittest.main()
