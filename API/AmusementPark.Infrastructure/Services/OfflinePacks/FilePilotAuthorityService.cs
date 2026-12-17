using System.Security.Cryptography;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Infrastructure.Configuration.OfflinePacks;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>Signs pilot UTC and withdrawal payloads with two distinct mounted
/// P-256 keys. No settings or absent file means disabled (null, fail closed).
/// Keys are re-read per request from the read-only volume, never cached,
/// exported or logged; each key must match its pinned SPKI before signing.</summary>
public sealed class FilePilotAuthorityService(
    PilotAuthoritiesSettings? settings, string directory, TimeProvider time) : IPilotAuthorityService
{
    public async Task<PilotAuthorityEnvelope?> SignUtcAsync(string nonce, CancellationToken cancellationToken)
    {
        if (settings is not { Enabled: true })
        {
            return null;
        }
        DateTimeOffset earliest = TruncateToMillisecond(time.GetUtcNow());
        byte[] payload = PilotAuthorityPayloads.Utc(nonce, earliest, earliest);
        return await SignAsync(payload, "utc-signing.der", settings.UtcSpkiBase64Url, cancellationToken);
    }

    public async Task<PilotAuthorityEnvelope?> SignWithdrawalsAsync(string nonce, CancellationToken cancellationToken)
    {
        if (settings is not { Enabled: true })
        {
            return null;
        }
        // Whole-second issued/expires: canonical form, at most 15 minutes apart.
        DateTimeOffset issued = TruncateToSecond(time.GetUtcNow());
        byte[] payload = PilotAuthorityPayloads.Withdrawals(nonce, settings.ParkId,
            settings.WithdrawalSequence, issued, issued.AddMinutes(15), settings.RevokedRevisionIds);
        return await SignAsync(payload, "withdrawals-signing.der",
            settings.WithdrawalsSpkiBase64Url, cancellationToken);
    }

    private async Task<PilotAuthorityEnvelope> SignAsync(byte[] payload, string keyFileName,
        string expectedSpkiBase64Url, CancellationToken cancellationToken)
    {
        string path = Path.Combine(directory, keyFileName);
        if (new FileInfo(path).LinkTarget is not null)
        {
            throw new FormatException("pilot_key_path");
        }
        byte[] keyBytes = await OfflinePackProtectedFiles.ReadAsync(path, 4096, cancellationToken);
        try
        {
            using ECDsa key = ECDsa.Create();
            key.ImportPkcs8PrivateKey(keyBytes, out int consumed);
            if (consumed != keyBytes.Length || key.KeySize != 256
                || key.ExportParameters(false).Curve.Oid.Value != "1.2.840.10045.3.1.7"
                || PilotAuthorityPayloads.EncodeBase64Url(key.ExportSubjectPublicKeyInfo())
                    != expectedSpkiBase64Url)
            {
                throw new CryptographicException("pilot_signer_profile");
            }
            cancellationToken.ThrowIfCancellationRequested();
            byte[] signature = key.SignData(payload, HashAlgorithmName.SHA256,
                DSASignatureFormat.IeeeP1363FixedFieldConcatenation);
            if (signature.Length != 64)
            {
                throw new CryptographicException("pilot_signer_profile");
            }
            return new PilotAuthorityEnvelope(
                PilotAuthorityPayloads.EncodeBase64Url(payload),
                PilotAuthorityPayloads.EncodeBase64Url(signature));
        }
        finally
        {
            CryptographicOperations.ZeroMemory(keyBytes);
        }
    }

    private static DateTimeOffset TruncateToMillisecond(DateTimeOffset instant) =>
        new(instant.Ticks - instant.Ticks % TimeSpan.TicksPerMillisecond, TimeSpan.Zero);

    private static DateTimeOffset TruncateToSecond(DateTimeOffset instant) =>
        new(instant.Ticks - instant.Ticks % TimeSpan.TicksPerSecond, TimeSpan.Zero);
}
