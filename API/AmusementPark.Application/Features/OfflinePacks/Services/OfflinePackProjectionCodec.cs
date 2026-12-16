using System.Security.Cryptography;
using System.Text.Json;
using System.Text.RegularExpressions;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Core.Domain.Parks;
using Apf.Mobile.PackContracts;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Deterministic allowlisted role payloads; bounds checked before serializing.
/// The pilot is deliberately limited to four small public metadata chunks.
/// No media, descriptions, hours, prices, user data or external map tiles.</summary>
public static class OfflinePackProjectionCodec
{
    public const int MaximumZones = 256;
    public const int MaximumItems = 1000;
    public const int MaximumPoints = 5257;
    public const int MaximumRoleBytes = 256 * 1024;
    private static readonly JsonSerializerOptions Wire = new(JsonSerializerDefaults.Web);
    private static readonly Regex Id = new(@"\A[A-Za-z0-9][A-Za-z0-9_-]{0,95}\z", RegexOptions.CultureInvariant);

    public static IReadOnlyDictionary<string, byte[]> Encode(OfflinePackCatalogProjection projection)
    {
        if (!projection.Park.IsPubliclyDiscoverable() || !projection.Park.Status.IsOpenToVisitors()
            || !ValidId(projection.Park.Id) || !ValidName(projection.Park.Name)
            || projection.Zones.Count > MaximumZones || projection.Items.Count > MaximumItems
            || projection.Points.Count > MaximumPoints)
        {
            throw new FormatException("projection_limit");
        }

        OfflinePackZoneRecord[] zones = projection.Zones.OrderBy(x => x.Id, StringComparer.Ordinal).ToArray();
        OfflinePackItemRecord[] items = projection.Items.OrderBy(x => x.Id, StringComparer.Ordinal).ToArray();
        OfflinePackPointRecord[] points = projection.Points.OrderBy(x => x.EntityKind, StringComparer.Ordinal)
            .ThenBy(x => x.EntityId, StringComparer.Ordinal).ThenBy(x => x.Kind, StringComparer.Ordinal).ToArray();
        HashSet<string> zoneIds = zones.Select(x => x.Id).ToHashSet(StringComparer.Ordinal);
        HashSet<string> itemIds = items.Select(x => x.Id).ToHashSet(StringComparer.Ordinal);
        if (zoneIds.Count != zones.Length || itemIds.Count != items.Length
            || zones.Any(x => !ValidId(x.Id) || !ValidName(x.Name))
            || items.Any(x => !ValidId(x.Id) || !ValidName(x.Name)
                || (x.ZoneId is not null && !zoneIds.Contains(x.ZoneId))
                || !Enum.TryParse<ParkItemCategory>(x.Category, out ParkItemCategory category) || category.ToString() != x.Category
                || !Enum.IsDefined(category)
                || !Enum.TryParse<ParkItemType>(x.Type, out ParkItemType type) || type.ToString() != x.Type || !Enum.IsDefined(type)))
        {
            throw new FormatException("projection_record");
        }
        if (points.Select(x => (x.EntityKind, x.EntityId, x.Kind)).Distinct().Count() != points.Length
            || points.Any(x => x.LatitudeE6 is < -90_000_000 or > 90_000_000
                || x.LongitudeE6 is < -180_000_000 or > 180_000_000
                // (0,0) is an absent coordinate, never a real position (IMP-002).
                || (x.LatitudeE6 == 0 && x.LongitudeE6 == 0)
                || !ValidPoint(x, projection.Park.Id, zoneIds, itemIds)))
        {
            throw new FormatException("projection_point");
        }

        Dictionary<string, byte[]> result = new Dictionary<string, byte[]>(StringComparer.Ordinal)
        {
            ["catalog"] = JsonSerializer.SerializeToUtf8Bytes(new { parkId = projection.Park.Id, isVisible = true, name = projection.Park.Name }, Wire),
            ["zones"] = JsonSerializer.SerializeToUtf8Bytes(zones, Wire),
            ["items"] = JsonSerializer.SerializeToUtf8Bytes(items, Wire),
            ["points"] = JsonSerializer.SerializeToUtf8Bytes(points, Wire)
        };
        if (result["catalog"].Length > OfflinePackBuilder.MaximumCatalogBytes
            || result.Values.Any(bytes => bytes.Length > MaximumRoleBytes))
        {
            throw new FormatException("projection_bytes");
        }
        foreach (string role in new[] { "zones", "items", "points" })
        {
            using JsonDocument document = JsonDocument.Parse(result[role]);
            using JsonDocument schema = OfflinePackContractSchemas.Open(role + "-records-v1.schema.json");
            PackSchemaValidator.Validate(document.RootElement, schema.RootElement);
        }
        return result;
    }

    /// <summary>Domain separated role/length/hash framing; approval binds the raw canonical bytes,
    /// not compression output or mutable source timestamps.</summary>
    public static string Fingerprint(OfflinePackCatalogProjection projection, IReadOnlyList<OfflinePackMediaAsset>? media = null)
    {
        IReadOnlyDictionary<string, byte[]> roles = Encode(projection);
        IEnumerable<string> frame = roles.OrderBy(x => x.Key, StringComparer.Ordinal).Select(x =>
            FormattableString.Invariant($"{x.Key}:{x.Value.Length}:{Convert.ToHexString(SHA256.HashData(x.Value))}"));
        List<string> lines = frame.ToList();
        if (media is { Count: > 0 })
        {
            OfflinePackMediaPolicy.ValidateOwners(projection, media);
            foreach (OfflinePackMediaAsset asset in media.OrderBy(x => x.Path, StringComparer.Ordinal))
            {
                byte[] metadata = JsonSerializer.SerializeToUtf8Bytes(new { asset.PublicId, asset.Path, asset.Role, asset.ContentType, asset.Attribution });
                lines.Add(FormattableString.Invariant($"media:{Convert.ToHexString(SHA256.HashData(metadata))}:{asset.Bytes.Length}:{Convert.ToHexString(SHA256.HashData(asset.Bytes))}"));
            }
        }
        return Convert.ToHexString(SHA256.HashData(System.Text.Encoding.UTF8.GetBytes(
            "apf-offline-projection-v1\n" + string.Join("\n", lines)))).ToLowerInvariant();
    }

    private static bool ValidId(string? value) => value is not null && Id.IsMatch(value);
    private static bool ValidName(string? value) => value is not null && value.Length <= 500 && !string.IsNullOrWhiteSpace(value);
    private static bool ValidPoint(OfflinePackPointRecord point, string parkId, HashSet<string> zones, HashSet<string> items) =>
        point.EntityKind switch
        {
            "park" => point.EntityId == parkId && point.Kind == "position",
            "zone" => zones.Contains(point.EntityId) && point.Kind == "position",
            "item" => items.Contains(point.EntityId) && point.Kind is "position" or "entrance" or "exit" or "fastPassEntrance" or "reducedMobilityEntrance",
            _ => false
        };
}
