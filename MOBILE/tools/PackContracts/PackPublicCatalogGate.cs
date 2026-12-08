using System;
using System.Text.Json;

namespace Apf.Mobile.PackContracts;

/// <summary>Gate for the minimal public park record. Caller establishes eligibility from
/// authoritative catalogue metadata, not from claims in the projected record.
/// </summary>
public static class PackPublicCatalogGate
{
    public static void Validate(JsonElement record, JsonElement schema, string expectedParkId,
        string expectedLocale, string? resolvedLocale, bool sourceVisible, bool offlineRightConfirmed)
    {
        PackContractReader.Require(sourceVisible && offlineRightConfirmed, "source_eligibility");
        PackContractReader.Require(resolvedLocale is not null && resolvedLocale == expectedLocale, "source_locale");
        PackSchemaValidator.Validate(record, schema);
        PackContractReader.Require(record.GetProperty("parkId").GetString() == expectedParkId &&
            !string.IsNullOrWhiteSpace(record.GetProperty("name").GetString()), "catalog_scope");
    }
}
