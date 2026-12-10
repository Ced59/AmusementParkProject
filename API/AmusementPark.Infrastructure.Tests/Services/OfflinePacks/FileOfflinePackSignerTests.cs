using System.Security.Cryptography;
using System.Text.Json;
using AmusementPark.Infrastructure.Services.OfflinePacks;
using Apf.Mobile.PackContracts;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class FileOfflinePackSignerTests
{
    [Fact]
    public async Task SignerUsesMountedKeyAndIndependentPinnedRegistry()
    {
        string directory = Directory.CreateTempSubdirectory("apf-pack-test-").FullName;
        try
        {
            using ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
            string keyPath = Path.Combine(directory, "test.der");
            string trustPath = Path.Combine(directory, "trust.json");
            byte[] secret = key.ExportPkcs8PrivateKey();
            try { await File.WriteAllBytesAsync(keyPath, secret); }
            finally { CryptographicOperations.ZeroMemory(secret); }
            DateTimeOffset now = DateTimeOffset.UtcNow;
            await File.WriteAllTextAsync(trustPath, JsonSerializer.Serialize(new
            {
                ValidUntilUtc = now.AddDays(1),
                Keys = new[] { new { Id = "test-key", SpkiBase64Url = PackContractReader.EncodeBase64Url(key.ExportSubjectPublicKeyInfo()),
                    NotBeforeUtc = now.AddDays(-1), NotAfterUtc = now.AddDays(1) } },
                Revoked = Array.Empty<string>()
            }));
            byte[] payload = "synthetic payload"u8.ToArray();
            FileOfflinePackSigner signer = new FileOfflinePackSigner("test-key", keyPath);
            PackEnvelopeV1 envelope = await signer.SignAsync(payload, CancellationToken.None);
            Assert.Equal(PackContractReader.EncodeBase64Url(payload), envelope.PayloadBase64Url);
            Assert.True(key.VerifyData(payload, PackContractReader.DecodeBase64Url(envelope.SignatureBase64Url, 86),
                HashAlgorithmName.SHA256, DSASignatureFormat.IeeeP1363FixedFieldConcatenation));
            Assert.NotNull(await new PinnedOfflinePackTrustProvider(trustPath).GetAsync(CancellationToken.None));
            await Assert.ThrowsAsync<FormatException>(() => new FileOfflinePackSigner("test-key", "relative.der")
                .SignAsync(payload, CancellationToken.None));
            await File.WriteAllTextAsync(trustPath, "{\"Keys\":[],\"Keys\":[]}");
            await Assert.ThrowsAsync<FormatException>(() => new PinnedOfflinePackTrustProvider(trustPath).GetAsync(CancellationToken.None));
            using ECDsa wrong = ECDsa.Create(ECCurve.NamedCurves.nistP384);
            byte[] wrongBytes = wrong.ExportPkcs8PrivateKey();
            try { await File.WriteAllBytesAsync(keyPath, wrongBytes); }
            finally { CryptographicOperations.ZeroMemory(wrongBytes); }
            await Assert.ThrowsAsync<CryptographicException>(() => signer.SignAsync(payload, CancellationToken.None));
        }
        finally { Directory.Delete(directory, recursive: true); }
    }
}
