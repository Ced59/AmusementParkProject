using System.Security.Cryptography;
using System.Text;
using System.Text.RegularExpressions;
using AmusementPark.Application.Features.OfflinePacks.Models;
using Apf.Mobile.PackContracts;
using AmusementPark.Core.OfflinePacks.Readiness;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Owner editorial attestation of 2026-12-08 for public APF catalogue media.
/// This is an internal distribution policy, not an asserted third-party licence.
/// The exact media bytes/credits remain bound to the independent revision approval.</summary>
public static class OfflinePackMediaPolicy
{
    public const int MaximumImages = OfflinePackInventoryPolicy.MaximumImages;
    public const int MaximumPlans = OfflinePackInventoryPolicy.MaximumPlans;
    public const int MaximumAssets = OfflinePackInventoryPolicy.MaximumAssets;
    public const string ProofRef = "apf-public-media-policy-20261208";
    private static readonly Regex Segment = new(@"\A[a-z0-9][a-z0-9_-]{0,63}\z", RegexOptions.CultureInvariant);
    private static readonly Regex MediaPath = new(@"\A(?:images/park/[a-z0-9][a-z0-9_-]{0,63}\.(?:jpg|png)|images/items/[a-z0-9][a-z0-9_-]{0,63}/[a-z0-9][a-z0-9_-]{0,63}\.(?:jpg|png)|plans/[a-z0-9][a-z0-9_-]{0,63}\.(?:jpg|png|pdf))\z", RegexOptions.CultureInvariant);

    public static bool IsPath(string path) => path is not null && MediaPath.IsMatch(path);
    public static string RequireSegment(string id) => id is not null && Segment.IsMatch(id)
        ? id : throw new FormatException("pack_media_id");

    public static string Extension(string contentType) => contentType switch
    {
        "image/jpeg" => "jpg", "image/png" => "png", "application/pdf" => "pdf",
        _ => throw new FormatException("pack_media_type")
    };

    public static void Validate(IReadOnlyList<OfflinePackMediaAsset> assets)
    {
        if (assets.Count > MaximumAssets || assets.Count(x => x.Role == "image") > MaximumImages
            || assets.Count(x => x.Role == "plan") > MaximumPlans
            || assets.Select(x => x.Path).Distinct(StringComparer.Ordinal).Count() != assets.Count)
        {
            throw new FormatException("pack_media_limit");
        }
        foreach (OfflinePackMediaAsset asset in assets)
        {
            _ = RequireSegment(asset.PublicId);
            if (!IsPath(asset.Path) || !asset.Path.EndsWith("/" + asset.PublicId + "." + Extension(asset.ContentType), StringComparison.Ordinal)
                || asset.Role != (asset.Path.StartsWith("plans/", StringComparison.Ordinal) ? "plan" : "image")
                || string.IsNullOrWhiteSpace(asset.Attribution) || asset.Attribution.Length > 500
                || asset.Bytes.Length is <= 0 or > OfflinePackStorageLimits.MaximumObjectBytes
                || !HasExpectedHeader(asset.Bytes, asset.ContentType))
            {
                throw new FormatException("pack_media_invalid");
            }
        }
    }

    public static void ValidateOwners(OfflinePackCatalogProjection projection, IReadOnlyList<OfflinePackMediaAsset> assets)
    {
        Validate(assets);
        HashSet<string> itemIds = projection.Items.Select(x => x.Id).ToHashSet(StringComparer.Ordinal);
        foreach (OfflinePackMediaAsset asset in assets)
        {
            if (asset.Path.StartsWith("images/items/", StringComparison.Ordinal)
                && !itemIds.Contains(asset.Path.Split('/')[2]))
            {
                throw new FormatException("pack_media_owner");
            }
        }
    }

    private static bool HasExpectedHeader(byte[] bytes, string type) => type switch
    {
        "image/jpeg" => bytes.Length >= 4 && bytes[0] == 0xff && bytes[1] == 0xd8 && bytes[2] == 0xff,
        "image/png" => bytes.AsSpan().StartsWith(new byte[] { 137, 80, 78, 71, 13, 10, 26, 10 }),
        "application/pdf" => bytes.AsSpan().StartsWith("%PDF-"u8),
        _ => false
    };

    public static string Identity(OfflinePackMediaAsset asset) =>
        "media-" + Convert.ToHexString(SHA256.HashData(Encoding.UTF8.GetBytes(asset.Path))).ToLowerInvariant();

    public static PackManifestV1SourcesItem Source(OfflinePackMediaAsset asset) => new()
    {
        Id = Identity(asset), Publisher = "Amusement Parks Fun", PublicRef = asset.PublicId
    };

    public static PackManifestV1RightsItem Right(OfflinePackMediaAsset asset, PackManifestV1 template) => new()
    {
        Id = Identity(asset), SourceId = Identity(asset), LicenseId = "apf-editorial-attestation",
        Attribution = asset.Attribution, ProofRef = ProofRef, Offline = true, Transformation = false,
        // The current pack-level approval attests the exact snapshot and its validity window.
        VerifiedAtUtc = template.PublishedAtUtc, ExpiresAtUtc = template.ExpiresAtUtc
    };
}
