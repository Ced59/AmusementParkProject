import unittest
from project_openapi import encode, project, references


class ProjectionTests(unittest.TestCase):
    def fixture(self):
        return {
            "openapi": "3.1.0", "info": {"title": "test", "version": "v1"},
            "security": [{"Bearer": []}],
            "paths": {
                "/api/Parks": {"get": {"responses": {"200": {"content": {"application/json": {
                    "schema": {"$ref": "#/components/schemas/Page"}}}}}}, "post": {}},
                "/api/Parks/{id}/detail-summary": {"get": {"responses": {"200": {
                    "content": {"application/json": {"schema": {"$ref": "#/components/schemas/Park"}}}}}}},
                "/api/admin": {"get": {}},
            },
            "components": {"schemas": {
                "Page": {"type": "object", "properties": {"data": {"type": "array", "items": {"$ref": "#/components/schemas/Park"}}}},
                "Park": {"type": "object", "properties": {"name": {"type": ["string", "null"]}}},
                "Admin": {"type": "object"},
            }, "securitySchemes": {"Bearer": {"type": "http", "scheme": "bearer"}}},
        }

    def test_exact_routes_and_reference_closure(self):
        projected = project(self.fixture())
        self.assertEqual(set(projected["paths"]), {"/api/Parks", "/api/Parks/{id}/detail-summary"})
        self.assertEqual(set(projected["paths"]["/api/Parks"]), {"get"})
        self.assertEqual(set(projected["components"]["schemas"]), {"Page", "Park"})
        self.assertEqual(projected["security"], [{"Bearer": []}])
        self.assertEqual(set(projected["components"]["securitySchemes"]), {"Bearer"})
        self.assertEqual(encode(projected), encode(project(self.fixture())))

    def test_missing_route_fails(self):
        document = self.fixture()
        del document["paths"]["/api/Parks"]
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
        self.assertEqual(set(project(document)["components"]["schemas"]), {"Page", "Park"})


if __name__ == "__main__":
    unittest.main()
