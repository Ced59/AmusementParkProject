using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Text;
using System.Text.Json;
using System.Text.RegularExpressions;

namespace Apf.Mobile.PackContracts;

/// <summary>Validates the deliberately limited schema subset used by the versioned v1 contract.
/// The schema must be a trusted, bundled contract, never a document supplied by the pack.
/// </summary>
public static class PackSchemaValidator
{
    private static readonly HashSet<string> Keywords = new(StringComparer.Ordinal)
    {
        "$schema", "$id", "title", "type", "additionalProperties", "properties", "required",
        "const", "enum", "minLength", "maxLength", "pattern", "format", "minimum", "maximum",
        "items", "minItems", "maxItems", "uniqueItems", "anyOf"
    };

    public static void Validate(JsonElement value, JsonElement schema)
    {
        Require(schema.EnumerateObject().All(p => Keywords.Contains(p.Name)), "schema_keyword");
        if (schema.TryGetProperty("anyOf", out var choices))
        {
            foreach (var choice in choices.EnumerateArray())
            {
                try { Validate(value, choice); return; }
                catch (FormatException) { }
            }
            throw PackContractReader.Invalid("union");
        }
        if (schema.TryGetProperty("const", out var constant))
            Require(JsonElement.DeepEquals(value, constant) && value.ValueKind == constant.ValueKind, "const");
        if (schema.TryGetProperty("enum", out var options))
            Require(options.EnumerateArray().Any(option => option.ValueKind == value.ValueKind &&
                JsonElement.DeepEquals(option, value)), "enum");
        if (schema.TryGetProperty("type", out var type))
        {
            switch (type.GetString())
            {
                case "object":
                    Require(value.ValueKind == JsonValueKind.Object && !schema.GetProperty("additionalProperties").GetBoolean(), "object");
                    var properties = schema.GetProperty("properties");
                    var required = schema.GetProperty("required").EnumerateArray().Select(x => x.GetString()!).ToHashSet(StringComparer.Ordinal);
                    var names = value.EnumerateObject().Select(x => x.Name).ToArray();
                    Require(names.Length == required.Count && required.SetEquals(names) &&
                        required.SetEquals(properties.EnumerateObject().Select(x => x.Name)), "members");
                    foreach (var field in properties.EnumerateObject()) Validate(value.GetProperty(field.Name), field.Value);
                    break;
                case "array":
                    Require(value.ValueKind == JsonValueKind.Array, "array");
                    var length = value.GetArrayLength();
                    Require(length >= schema.GetProperty("minItems").GetInt32() && length <= schema.GetProperty("maxItems").GetInt32(), "array_size");
                    foreach (var item in value.EnumerateArray()) Validate(item, schema.GetProperty("items"));
                    if (schema.TryGetProperty("uniqueItems", out var unique) && unique.GetBoolean())
                    {
                        var items = value.EnumerateArray().ToArray();
                        for (var i = 0; i < items.Length; i++)
                            for (var j = 0; j < i; j++) Require(!JsonElement.DeepEquals(items[i], items[j]), "unique");
                    }
                    break;
                case "integer":
                    Require(value.ValueKind == JsonValueKind.Number && value.TryGetInt64(out _), "integer");
                    var number = value.GetInt64();
                    Require(number >= schema.GetProperty("minimum").GetInt64() && number <= schema.GetProperty("maximum").GetInt64(), "integer_range");
                    break;
                case "boolean":
                    Require(value.ValueKind is JsonValueKind.True or JsonValueKind.False, "boolean");
                    break;
                case "null":
                    Require(value.ValueKind == JsonValueKind.Null, "null");
                    break;
                case "string":
                    Require(value.ValueKind == JsonValueKind.String, "string");
                    var text = value.GetString()!;
                    var count = text.EnumerateRunes().Count();
                    if (schema.TryGetProperty("minLength", out var minimum)) Require(count >= minimum.GetInt32(), "string_length");
                    if (schema.TryGetProperty("maxLength", out var maximum)) Require(count <= maximum.GetInt32(), "string_length");
                    if (schema.TryGetProperty("pattern", out var pattern))
                    {
                        var expression = pattern.GetString()!;
                        // Use the entire matched string; .NET $ can also match before a final newline.
                        var match = Regex.Match(text, expression, RegexOptions.CultureInvariant, TimeSpan.FromMilliseconds(100));
                        Require(match.Success && match.Index == 0 && match.Length == text.Length, "pattern");
                    }
                    break;
                default:
                    throw PackContractReader.Invalid("schema_type");
            }
        }
        if (schema.TryGetProperty("format", out var format))
        {
            Require(format.GetString() == "date-time", "schema_format");
            Require(DateTimeOffset.TryParseExact(value.GetString(), "yyyy-MM-dd'T'HH:mm:ss'Z'", CultureInfo.InvariantCulture,
                DateTimeStyles.AssumeUniversal | DateTimeStyles.AdjustToUniversal, out _), "date");
        }
    }

    private static void Require(bool condition, string code) => PackContractReader.Require(condition, code);
}
