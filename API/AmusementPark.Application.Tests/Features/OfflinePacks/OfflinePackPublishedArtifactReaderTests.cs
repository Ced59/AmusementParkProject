using System.Security.Cryptography;
using System.Text.Json;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Apf.Mobile.PackContracts;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackPublishedArtifactReaderTests
{
    [Theory]
    [InlineData("valid")]
    [InlineData("bad-payload")]
    [InlineData("bad-approval")]
    [InlineData("wrong-revision")]
    [InlineData("missing-reference")]
    [InlineData("extra-reference")]
    [InlineData("corrupt-envelope")]
    [InlineData("revoked-key")]
    [InlineData("old-client")]
    [InlineData("missing-chunk")]
    [InlineData("corrupt-chunk")]
    public async Task PublishedManifestAndChunksRequireExactCurrentBindingAndBytes(string scenario)
    {
        CancellationToken ct = CancellationToken.None;
        OfflinePackBuildInput input = OfflinePackBuilderTests.Fixture();
        input = input with { Projection = OfflinePackProjectionCodecTests.Fixture() with { Park = input.Park } };
        OfflinePackArtifact artifact = new OfflinePackBuilder().Build(input, ct);
        PackManifestV1 manifest = artifact.Manifest;
        OfflinePackBuildRequest request = new(manifest.ParkId, manifest.RevisionId, manifest.RevisionSequence, manifest.Locale, manifest.Tier);
        OfflinePackProjectionApproval approval = new(new string('a', 64), input.CatalogRightId,
            input.ManifestTemplate, input.ValidationContext with { LastAcceptedSequence = request.RevisionSequence - 1 });
        using ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
        PackTrustedKey entry = new("test-key", key.ExportSubjectPublicKeyInfo(),
            input.ValidationContext.NowUtc.AddDays(-1), input.ValidationContext.NowUtc.AddDays(1));
        PackTrustSnapshot snapshot = new(new[] { entry }, scenario == "revoked-key" ? new[] { entry.Id } : Array.Empty<string>(), entry.NotAfterUtc);
        byte[] envelope = JsonSerializer.SerializeToUtf8Bytes(new PackEnvelopeV1
        {
            KeyId = entry.Id, Algorithm = "ES256-P1363",
            PayloadBase64Url = PackContractReader.EncodeBase64Url(artifact.ManifestPayload),
            SignatureBase64Url = PackContractReader.EncodeBase64Url(key.SignData(artifact.ManifestPayload,
                HashAlgorithmName.SHA256, DSASignatureFormat.IeeeP1363FixedFieldConcatenation))
        });
        OfflinePackPublication publication = new(request, Ref(artifact.CatalogChunk), Ref(envelope), Hash(artifact.ManifestPayload))
        {
            ProjectionSha256 = approval.ProjectionSha256,
            ApprovalStamp = QualifiedOfflinePackSource.ComputeApprovalStamp(approval),
            AdditionalChunks = artifact.AdditionalChunks.Select(c => new OfflinePackPublishedChunk(c.Descriptor.Path, Ref(c.Bytes))).ToArray()
        };
        Dictionary<string, byte[]> stored = new(StringComparer.Ordinal)
        {
            [publication.Catalog.Key] = artifact.CatalogChunk, [publication.Envelope.Key] = envelope
        };
        foreach (OfflinePackChunkArtifact chunk in artifact.AdditionalChunks)
        {
            stored[Ref(chunk.Bytes).Key] = chunk.Bytes;
        }
        switch (scenario)
        {
            case "bad-payload":
                publication = publication with { PayloadSha256 = new string('b', 64) };
                break;
            case "bad-approval":
                publication = publication with { ApprovalStamp = new string('c', 64) };
                break;
            case "wrong-revision":
                publication = publication with { Request = request with { RevisionId = "other" } };
                break;
            case "missing-reference":
                publication = publication with { AdditionalChunks = publication.AdditionalChunks.Skip(1).ToArray() };
                break;
            case "extra-reference":
                publication = publication with { AdditionalChunks = publication.AdditionalChunks.Append(new("items.json.gz", publication.Catalog)).ToArray() };
                break;
            case "corrupt-envelope":
                stored[publication.Envelope.Key] = Corrupt(envelope);
                break;
            case "missing-chunk":
                stored.Remove(publication.Catalog.Key);
                break;
            case "corrupt-chunk":
                stored[publication.Catalog.Key] = Corrupt(artifact.CatalogChunk);
                break;
        }
        Mock<IOfflinePackReadObjectStore> store = new(MockBehavior.Strict);
        store.Setup(x => x.ReadVerifiedAsync(It.IsAny<OfflinePackObjectReference>(), It.IsAny<string>(), ct))
            .ReturnsAsync((OfflinePackObjectReference reference, string _, CancellationToken _) => stored.GetValueOrDefault(reference.Key));
        Mock<IOfflinePackTrustProvider> trust = new(MockBehavior.Strict);
        trust.Setup(x => x.GetAsync(ct)).ReturnsAsync(snapshot);
        Mock<TimeProvider> time = new();
        time.Setup(x => x.GetUtcNow()).Returns(input.ValidationContext.NowUtc);
        OfflinePackPublishedArtifactReader reader = new(store.Object, trust.Object, time.Object);
        OfflinePackVerifiedArtifact? verified = await reader.ReadManifestAsync(publication, approval, "android",
            scenario == "old-client" ? "0.0.1" : input.ValidationContext.AppVersion, input.ValidationContext.Capabilities, ct);
        if (scenario is not ("valid" or "missing-chunk" or "corrupt-chunk"))
        {
            Assert.Null(verified);
            return;
        }
        Assert.NotNull(verified);
        Assert.Equal(scenario == "valid", await reader.VerifyAllChunksAsync(verified!, ct));
        Assert.Null(await reader.ReadChunkAsync(verified!, "unknown", ct));
        if (scenario == "valid")
        {
            Assert.Equal(artifact.CatalogChunk, await reader.ReadChunkAsync(verified!, "catalog", ct));
            Assert.Equal(envelope, verified!.EnvelopeBytes);
        }
    }

    private static byte[] Corrupt(byte[] source)
    {
        byte[] copy = source.ToArray();
        copy[0] ^= 1;
        return copy;
    }

    private static string Hash(byte[] bytes) => Convert.ToHexString(SHA256.HashData(bytes)).ToLowerInvariant();

    private static OfflinePackObjectReference Ref(byte[] bytes)
    {
        string digest = Hash(bytes);
        return new($"v1/sha256/{digest[..2]}/{digest}", digest, bytes.Length);
    }
}
