using System.Security.Cryptography;
using System.Text;
using System.Text.Json;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Infrastructure.Configuration.OfflinePacks;
using AmusementPark.Infrastructure.Services.OfflinePacks;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class FilePilotAuthorityServiceTests
{
    private const string Nonce = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";

    [Fact]
    public async Task DisabledOrAbsentAuthoritiesFailClosed()
    {
        string directory = Directory.CreateTempSubdirectory("apf-pilot-").FullName;
        try
        {
            Assert.Null(OfflinePackGenerationConfiguration.ReadPilotAuthorities(directory));
            FilePilotAuthorityService absent = new(null, directory, TimeProvider.System);
            Assert.Null(await absent.SignUtcAsync(Nonce, CancellationToken.None));
            Assert.Null(await absent.SignWithdrawalsAsync(Nonce, CancellationToken.None));

            using ECDsa utc = ECDsa.Create(ECCurve.NamedCurves.nistP256);
            using ECDsa withdrawals = ECDsa.Create(ECCurve.NamedCurves.nistP256);
            PilotAuthoritiesSettings settings = Settings(utc, withdrawals, enabled: false);
            WriteMaterial(directory, utc, withdrawals, settings);
            PilotAuthoritiesSettings? read = OfflinePackGenerationConfiguration.ReadPilotAuthorities(directory);
            Assert.NotNull(read);
            Assert.False(read.Enabled);
            FilePilotAuthorityService disabled = new(read, directory, TimeProvider.System);
            Assert.Null(await disabled.SignUtcAsync(Nonce, CancellationToken.None));
            Assert.Null(await disabled.SignWithdrawalsAsync(Nonce, CancellationToken.None));
        }
        finally
        {
            Directory.Delete(directory, recursive: true);
        }
    }

    [Fact]
    public async Task EnabledAuthoritiesSignExactPayloadsWithDistinctKeys()
    {
        string directory = Directory.CreateTempSubdirectory("apf-pilot-").FullName;
        try
        {
            using ECDsa utc = ECDsa.Create(ECCurve.NamedCurves.nistP256);
            using ECDsa withdrawals = ECDsa.Create(ECCurve.NamedCurves.nistP256);
            PilotAuthoritiesSettings settings = Settings(utc, withdrawals, enabled: true);
            settings.RevokedRevisionIds = new[] { "r1" };
            WriteMaterial(directory, utc, withdrawals, settings);
            DateTimeOffset now = new(2026, 12, 17, 11, 0, 0, 120, TimeSpan.Zero);
            FilePilotAuthorityService service = new(
                OfflinePackGenerationConfiguration.ReadPilotAuthorities(directory),
                directory, new PilotAuthorityFixtureClock(now));

            PilotAuthorityEnvelope utcEnvelope = Assert.IsType<PilotAuthorityEnvelope>(
                await service.SignUtcAsync(Nonce, CancellationToken.None));
            byte[] utcPayload = PilotAuthorityPayloads.DecodeBase64Url(utcEnvelope.PayloadBase64Url);
            Assert.Equal("APF-PILOT-UTC-V1\n" + Nonce
                + "\n2026-12-17T11:00:00.120Z\n2026-12-17T11:00:00.120Z\n",
                Encoding.ASCII.GetString(utcPayload));
            byte[] utcSignature = PilotAuthorityPayloads.DecodeBase64Url(utcEnvelope.SignatureBase64Url);
            Assert.Equal(64, utcSignature.Length);
            Assert.True(utc.VerifyData(utcPayload, utcSignature, HashAlgorithmName.SHA256,
                DSASignatureFormat.IeeeP1363FixedFieldConcatenation));
            Assert.False(withdrawals.VerifyData(utcPayload, utcSignature, HashAlgorithmName.SHA256,
                DSASignatureFormat.IeeeP1363FixedFieldConcatenation));

            PilotAuthorityEnvelope withdrawalsEnvelope = Assert.IsType<PilotAuthorityEnvelope>(
                await service.SignWithdrawalsAsync(Nonce, CancellationToken.None));
            byte[] withdrawalsPayload = PilotAuthorityPayloads.DecodeBase64Url(
                withdrawalsEnvelope.PayloadBase64Url);
            Assert.Equal("APF-PILOT-WITHDRAWALS-V1\n" + Nonce
                + "\nfixture-park\nfr\nessential\n1\n2026-12-17T11:00:00Z\n2026-12-17T11:15:00Z\nr1\n",
                Encoding.ASCII.GetString(withdrawalsPayload));
            Assert.True(withdrawals.VerifyData(withdrawalsPayload,
                PilotAuthorityPayloads.DecodeBase64Url(withdrawalsEnvelope.SignatureBase64Url),
                HashAlgorithmName.SHA256, DSASignatureFormat.IeeeP1363FixedFieldConcatenation));
        }
        finally
        {
            Directory.Delete(directory, recursive: true);
        }
    }

    [Fact]
    public async Task MismatchedOrSharedKeysAreRefused()
    {
        string directory = Directory.CreateTempSubdirectory("apf-pilot-").FullName;
        try
        {
            using ECDsa utc = ECDsa.Create(ECCurve.NamedCurves.nistP256);
            using ECDsa withdrawals = ECDsa.Create(ECCurve.NamedCurves.nistP256);
            PilotAuthoritiesSettings settings = Settings(utc, withdrawals, enabled: true);
            WriteMaterial(directory, utc, withdrawals, settings);
            // Swap the private keys: SPKI binding must refuse to sign.
            WriteKey(Path.Combine(directory, "utc-signing.der"), withdrawals);
            FilePilotAuthorityService service = new(settings, directory, TimeProvider.System);
            await Assert.ThrowsAsync<CryptographicException>(
                () => service.SignUtcAsync(Nonce, CancellationToken.None));

            PilotAuthoritiesSettings shared = Settings(utc, utc, enabled: true);
            Assert.Throws<InvalidOperationException>(() => shared.Validate());
            PilotAuthoritiesSettings unsorted = Settings(utc, withdrawals, enabled: true);
            unsorted.RevokedRevisionIds = new[] { "r2", "r1" };
            Assert.Throws<InvalidOperationException>(() => unsorted.Validate());
            PilotAuthoritiesSettings zeroSequence = Settings(utc, withdrawals, enabled: true);
            zeroSequence.WithdrawalSequence = 0;
            Assert.Throws<InvalidOperationException>(() => zeroSequence.Validate());
        }
        finally
        {
            Directory.Delete(directory, recursive: true);
        }
    }

    [Fact]
    public void MalformedAuthoritiesFileIsRefusedAtStartup()
    {
        string directory = Directory.CreateTempSubdirectory("apf-pilot-").FullName;
        try
        {
            File.WriteAllText(Path.Combine(directory, "authorities.json"),
                "{\"Enabled\":true,\"Unknown\":1}");
            Assert.Throws<InvalidOperationException>(
                () => OfflinePackGenerationConfiguration.ReadPilotAuthorities(directory));
        }
        finally
        {
            Directory.Delete(directory, recursive: true);
        }
    }

    private static PilotAuthoritiesSettings Settings(ECDsa utc, ECDsa withdrawals, bool enabled) => new()
    {
        Enabled = enabled,
        ParkId = "fixture-park",
        AppVersion = "0.2.4",
        UtcKeyId = "pilot-utc-fixture",
        WithdrawalsKeyId = "pilot-withdrawals-fixture",
        UtcSpkiBase64Url = PilotAuthorityPayloads.EncodeBase64Url(utc.ExportSubjectPublicKeyInfo()),
        WithdrawalsSpkiBase64Url = PilotAuthorityPayloads.EncodeBase64Url(
            withdrawals.ExportSubjectPublicKeyInfo()),
        WithdrawalSequence = 1,
        RevokedRevisionIds = Array.Empty<string>()
    };

    private static void WriteMaterial(string directory, ECDsa utc, ECDsa withdrawals,
        PilotAuthoritiesSettings settings)
    {
        WriteKey(Path.Combine(directory, "utc-signing.der"), utc);
        WriteKey(Path.Combine(directory, "withdrawals-signing.der"), withdrawals);
        File.WriteAllText(Path.Combine(directory, "authorities.json"), JsonSerializer.Serialize(settings));
    }

    private static void WriteKey(string path, ECDsa key)
    {
        byte[] secret = key.ExportPkcs8PrivateKey();
        try
        {
            File.WriteAllBytes(path, secret);
        }
        finally
        {
            CryptographicOperations.ZeroMemory(secret);
        }
    }
}
