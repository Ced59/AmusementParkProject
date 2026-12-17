using System.Security.Cryptography;
using System.Text.RegularExpressions;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;

namespace AmusementPark.Infrastructure.Configuration.OfflinePacks;

/// <summary>Strict mounted authorities.json (in /run/apf-offline, beside the two
/// private keys utc-signing.der and withdrawals-signing.der). Disabled by
/// default; every field is validated even while disabled so a provisioned but
/// switched-off file cannot hide a malformed scope. The SPKI fields bind each
/// private key to the public key pinned in the mobile candidate material.</summary>
public sealed class PilotAuthoritiesSettings
{
    private static readonly Regex Id = new(@"\A[A-Za-z0-9][A-Za-z0-9_-]{0,95}\z", RegexOptions.Compiled);
    private static readonly Regex Version = new(
        @"\A(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\.(0|[1-9][0-9]{0,5})\z", RegexOptions.Compiled);

    public bool Enabled { get; set; }
    public string ParkId { get; set; } = "";
    public string AppVersion { get; set; } = "";
    public string UtcKeyId { get; set; } = "";
    public string WithdrawalsKeyId { get; set; } = "";
    public string UtcSpkiBase64Url { get; set; } = "";
    public string WithdrawalsSpkiBase64Url { get; set; } = "";
    public long WithdrawalSequence { get; set; }
    public string[] RevokedRevisionIds { get; set; } = Array.Empty<string>();

    internal void Validate()
    {
        if (!OfflinePackBuildRequest.IsValidScope(ParkId, "fr", "essential")
            || !Version.IsMatch(AppVersion)
            || !Id.IsMatch(UtcKeyId) || !Id.IsMatch(WithdrawalsKeyId)
            || UtcKeyId == WithdrawalsKeyId
            || UtcSpkiBase64Url == WithdrawalsSpkiBase64Url
            || !IsP256Spki(UtcSpkiBase64Url) || !IsP256Spki(WithdrawalsSpkiBase64Url)
            || WithdrawalSequence <= 0
            || RevokedRevisionIds is null || RevokedRevisionIds.Length > 128
            || RevokedRevisionIds.Any(id => id is null || !Id.IsMatch(id)))
        {
            throw new InvalidOperationException("Invalid mounted pilot authorities configuration.");
        }
        for (int index = 1; index < RevokedRevisionIds.Length; index++)
        {
            if (string.CompareOrdinal(RevokedRevisionIds[index - 1], RevokedRevisionIds[index]) >= 0)
            {
                throw new InvalidOperationException("Invalid mounted pilot authorities configuration.");
            }
        }
    }

    private static bool IsP256Spki(string value)
    {
        // 91-byte P-256 SPKI is exactly 122 base64url characters, no padding.
        if (value is not { Length: 122 })
        {
            return false;
        }
        try
        {
            byte[] bytes = PilotAuthorityPayloads.DecodeBase64Url(value);
            if (bytes.Length != 91 || PilotAuthorityPayloads.EncodeBase64Url(bytes) != value)
            {
                return false;
            }
            using ECDsa key = ECDsa.Create();
            key.ImportSubjectPublicKeyInfo(bytes, out int consumed);
            return consumed == bytes.Length && key.KeySize == 256
                && key.ExportParameters(false).Curve.Oid.Value == "1.2.840.10045.3.1.7"
                && key.ExportSubjectPublicKeyInfo().AsSpan().SequenceEqual(bytes);
        }
        catch (Exception)
        {
            return false;
        }
    }
}
