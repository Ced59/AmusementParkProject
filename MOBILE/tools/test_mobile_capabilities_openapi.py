import unittest

from verify_mobile_capabilities import verify


def fixture():
    flag = {"type": "object", "properties": {
        "key": {"type": "string"}, "isEnabled": {"type": "boolean"},
    }}
    flags = {"type": "array", "items": {"$ref": "#/components/schemas/Flag"}}
    fields = {name: {"type": "integer", "format": "int32"} for name in
              ("contractVersion", "minimumPackSchema", "maximumPackSchema", "ttlSeconds")}
    fields.update({
        "minimumAppVersion": {"type": "string"},
        "maintenance": {"type": "boolean"},
        "catalogEnabled": {"type": "boolean"},
        "flags": flags,
    })

    def operation(schema):
        return {"get": {"responses": {"200": {
            "content": {"application/json": {"schema": schema}}
        }}}}

    mobile = operation({"$ref": "#/components/schemas/Policy"})
    mobile["get"]["responses"].update({"304": {}, "503": {}})
    return {
        "paths": {"/public/capabilities": operation(flags), "/public/mobile-capabilities": mobile},
        "components": {"schemas": {"Flag": flag, "Policy": {"type": "object", "properties": fields}}},
    }


class CapabilityContractTests(unittest.TestCase):
    def test_legacy_and_mobile_contracts(self):
        verify(fixture())

    def test_legacy_envelope_is_breaking(self):
        document = fixture()
        document["paths"]["/public/capabilities"] = document["paths"]["/public/mobile-capabilities"]
        with self.assertRaises(ValueError):
            verify(document)

    def test_mobile_missing_or_wrong_type_fails(self):
        document = fixture()
        del document["components"]["schemas"]["Policy"]["properties"]["maintenance"]
        with self.assertRaises(KeyError):
            verify(document)
        document = fixture()
        document["components"]["schemas"]["Policy"]["properties"]["ttlSeconds"] = {"type": "string"}
        with self.assertRaises(ValueError):
            verify(document)

    def test_mobile_missing_conditional_response_fails(self):
        document = fixture()
        del document["paths"]["/public/mobile-capabilities"]["get"]["responses"]["304"]
        with self.assertRaises(ValueError):
            verify(document)


if __name__ == "__main__":
    unittest.main()
