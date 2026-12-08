using System;
using System.Collections.Generic;
using System.Globalization;
using System.Linq;
using System.Text.RegularExpressions;

namespace Apf.Mobile.PackContracts;

/// <summary>Semantic constraints beyond the trusted v1 schema. Call after schema validation,
/// before signing or after verifying a manifest. No storage, network or installation.
/// </summary>
public static class PackManifestValidator
{
    private static readonly Regex VersionPattern = new(@"\A(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\z");
    private static readonly Dictionary<string, (string Suffix, string Mime)> Formats = new(StringComparer.Ordinal)
    {
        ["json-gzip"] = (".json.gz", "application/gzip"),
        ["ndjson-gzip"] = (".ndjson.gz", "application/gzip"),
        ["png"] = (".png", "image/png"),
        ["jpeg"] = (".jpg", "image/jpeg"),
        ["pdf"] = (".pdf", "application/pdf"),
        ["mbtiles"] = (".mbtiles", "application/vnd.sqlite3")
    };

    public static void ValidateNewRevision(PackManifestV1 m, PackValidationContext context)
    {
        Require(context.ClockTrusted && context.LastAcceptedSequence >= 0, "policy");
        Require(m.ParkId == context.ParkId && m.Locale == context.Locale && m.Tier == context.Tier, "scope");
        Require(m.RevisionSequence > context.LastAcceptedSequence && !context.RevokedRevisionIds.Contains(m.RevisionId), "revision");
        var androidMin = ParseVersion(m.Compatibility.Android.MinApp);
        var androidMax = ParseVersion(m.Compatibility.Android.MaxApp);
        var iosMin = ParseVersion(m.Compatibility.Ios.MinApp);
        var iosMax = ParseVersion(m.Compatibility.Ios.MaxApp);
        Require(androidMin <= androidMax && iosMin <= iosMax, "range");
        var app = ParseVersion(context.AppVersion);
        Require(context.Platform switch
        {
            "android" => androidMin <= app && app <= androidMax,
            "ios" => iosMin <= app && app <= iosMax,
            _ => false
        }, "app_version");
        Require(m.Compatibility.RequiredCapabilities.All(context.Capabilities.Contains), "capability");
        Require(!m.FallbackLocales.Contains(m.Locale, StringComparer.Ordinal), "fallback_locale");

        var created = Instant(m.CreatedAtUtc);
        var published = Instant(m.PublishedAtUtc);
        var expires = Instant(m.ExpiresAtUtc);
        Require(created <= published && published <= context.NowUtc && context.NowUtc < expires, "freshness");
        var sourceIds = Unique(m.Sources.Select(x => x.Id), "duplicate_source");
        var rightsIds = Unique(m.Rights.Select(x => x.Id), "duplicate_right");
        _ = Unique(m.Chunks.Select(x => x.Id), "duplicate_chunk");
        _ = Unique(m.Chunks.Select(x => x.Path), "duplicate_path");
        Require(m.Sources.All(s => !string.IsNullOrWhiteSpace(s.Publisher)), "source");
        foreach (var right in m.Rights)
        {
            Require(sourceIds.Contains(right.SourceId) && right.Offline &&
                !string.IsNullOrWhiteSpace(right.Attribution), "rights");
            Require(Instant(right.VerifiedAtUtc) <= published && Instant(right.ExpiresAtUtc) >= expires, "rights_time");
        }

        long transfer = 0, expanded = 0;
        var roles = new HashSet<string>(StringComparer.Ordinal);
        foreach (var c in m.Chunks)
        {
            Require(rightsIds.Contains(c.RightId), "chunk_right");
            Require(RoleAllows(c.Role, c.Format) && Formats.TryGetValue(c.Format, out _), "role_format");
            var format = Formats[c.Format];
            Require(c.Path.EndsWith(format.Suffix, StringComparison.Ordinal) && c.ContentType == format.Mime, "format");
            Require(c.ETagCompatible(), "etag");
            if (!c.Format.EndsWith("-gzip", StringComparison.Ordinal))
                Require(c.ExpandedBytes == c.TransferBytes, "uncompressed_size");
            Require(m.Tier != "essential" || c.Role is not ("plan" or "image"), "essential_media");
            transfer = checked(transfer + c.TransferBytes);
            expanded = checked(expanded + c.ExpandedBytes);
            roles.Add(c.Role);
        }
        Require(transfer == m.TotalTransferBytes && expanded == m.TotalExpandedBytes, "totals");
        Require(m.RequiredFreeBytes >= checked(transfer + expanded), "free_space");

        var r = m.Readiness;
        var v = m.ValidityByDataType;
        Require(r.Catalog && !r.Live && !r.Routing, "catalog");
        var categories = new (string Name, bool Ready, string? Until)[]
        {
            ("catalog", r.Catalog, v.Catalog), ("map", r.Map, v.Map), ("plan", r.Plan, v.Plan),
            ("hours", r.Hours, v.Hours), ("pricing", r.Pricing, v.Pricing),
            ("restrictions", r.Restrictions, v.Restrictions)
        };
        foreach (var (name, ready, until) in categories)
        {
            Require(ready == roles.Contains(name) && ready == (until is not null), "readiness");
            if (until is not null)
            {
                var expiry = Instant(until);
                Require(published < expiry && context.NowUtc < expiry && expiry <= expires, "validity_time");
            }
        }
        Require(m.Compatibility.RequiredCapabilities.All(c => categories.Any(x => x.Name == c && x.Ready)), "capability_readiness");
    }

    private static bool ETagCompatible(this PackManifestV1ChunksItem chunk) =>
        chunk.Etag == "\"" + chunk.Sha256 + "\"";

    private static bool RoleAllows(string role, string format) => role switch
    {
        "catalog" or "zones" or "items" or "points" or "hours" or "pricing" or "restrictions" =>
            format is "json-gzip" or "ndjson-gzip",
        "map" => format == "mbtiles",
        "plan" => format is "png" or "jpeg" or "pdf",
        "image" => format is "png" or "jpeg",
        _ => false
    };

    private static HashSet<string> Unique(IEnumerable<string> values, string code)
    {
        var set = new HashSet<string>(StringComparer.Ordinal);
        foreach (var value in values) Require(set.Add(value), code);
        return set;
    }

    private static Version ParseVersion(string value)
    {
        Require(VersionPattern.IsMatch(value), "version");
        return Version.Parse(value);
    }

    private static DateTimeOffset Instant(string value)
    {
        Require(DateTimeOffset.TryParseExact(value, "yyyy-MM-dd'T'HH:mm:ss'Z'", CultureInfo.InvariantCulture,
            DateTimeStyles.AssumeUniversal | DateTimeStyles.AdjustToUniversal, out var instant), "date");
        return instant;
    }

    private static void Require(bool condition, string code) => PackContractReader.Require(condition, code);
}
