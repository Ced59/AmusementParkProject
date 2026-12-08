using System.IO.Compression;
using System.Text.Json;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Core.Domain.Parks;
using Apf.Mobile.PackContracts;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackBuilderTests
{
    [Fact]
    public void Build_ProducesDeterministicVerifiedPublicBytes()
    {
        OfflinePackBuilder builder = new OfflinePackBuilder();
        OfflinePackBuildInput input = Fixture();
        OfflinePackArtifact first = builder.Build(input, CancellationToken.None);
        OfflinePackArtifact second = builder.Build(input, CancellationToken.None);
        Assert.Equal(first.ManifestPayload, second.ManifestPayload);
        Assert.Equal(first.CatalogChunk, second.CatalogChunk);
        PackManifestV1ChunksItem chunk = Assert.Single(first.Manifest.Chunks);
        Assert.Equal(first.CatalogChunk.Length, chunk.TransferBytes);
        Assert.False(first.Manifest.Readiness.Map);
        Assert.False(first.Manifest.Readiness.Plan);
        using MemoryStream compressed = new MemoryStream(first.CatalogChunk);
        PackChunkIntegrity.VerifyTransfer(compressed, chunk);
        compressed.Position = 0;
        using GZipStream gzip = new GZipStream(compressed, CompressionMode.Decompress);
        using JsonDocument document = JsonDocument.Parse(gzip);
        Assert.Equal(3, document.RootElement.EnumerateObject().Count());
        Assert.Equal("Parc synthétique", document.RootElement.GetProperty("name").GetString());
        Assert.True(document.RootElement.GetProperty("isVisible").GetBoolean());
    }

    [Fact]
    public void Build_ExtendedProjectionProducesFourVerifiedChunksAndStableManifest()
    {
        OfflinePackBuildInput input = Fixture();
        input = input with { Projection = OfflinePackProjectionCodecTests.Fixture() with { Park = input.Park } };
        OfflinePackBuilder builder = new OfflinePackBuilder();
        OfflinePackArtifact first = builder.Build(input, CancellationToken.None);
        OfflinePackArtifact second = builder.Build(input, CancellationToken.None);
        Assert.Equal(first.ManifestPayload, second.ManifestPayload);
        Assert.Equal(4, first.Manifest.Chunks.Count);
        Assert.Equal(first.Manifest.Chunks.Sum(x => x.TransferBytes), first.Manifest.TotalTransferBytes);
        Assert.Equal(first.Manifest.Chunks.Sum(x => x.ExpandedBytes), first.Manifest.TotalExpandedBytes);
        Assert.False(first.Manifest.Readiness.Map); // coordinates are not a map tile pack.
        foreach (OfflinePackChunkArtifact chunk in first.AdditionalChunks)
        {
            using MemoryStream stream = new MemoryStream(chunk.Bytes);
            PackChunkIntegrity.VerifyTransfer(stream, chunk.Descriptor);
            stream.Position = 0;
            PackChunkIntegrity.VerifyGzipExpansion(stream, chunk.Descriptor);
        }
    }

    [Fact]
    public void Build_RejectsHiddenClosedUnlicensedMissingLocaleAndCancelled()
    {
        OfflinePackBuilder builder = new OfflinePackBuilder();
        OfflinePackBuildInput input = Fixture();
        Assert.Throws<FormatException>(() => builder.Build(input with { ResolvedLocale = null }, CancellationToken.None));
        Assert.Throws<FormatException>(() => builder.Build(input with { ResolvedLocale = "en" }, CancellationToken.None));
        Assert.Throws<FormatException>(() => builder.Build(input with { OfflineRightConfirmed = false }, CancellationToken.None));
        Assert.Throws<FormatException>(() => builder.Build(input with { CatalogRightId = "unknown" }, CancellationToken.None));
        input.Park.IsVisible = false;
        Assert.Throws<FormatException>(() => builder.Build(input, CancellationToken.None));
        input.Park.IsVisible = true;
        input.Park.Status = ParkStatus.ClosedDefinitively;
        Assert.Throws<FormatException>(() => builder.Build(input, CancellationToken.None));
        Assert.Throws<OperationCanceledException>(() => builder.Build(Fixture(), new CancellationToken(true)));
    }

    internal static OfflinePackBuildInput Fixture()
    {
        using Stream stream = typeof(OfflinePackBuilderTests).Assembly.GetManifestResourceStream("Apf.OfflinePacks.SyntheticManifest")!;
        PackManifestV1 manifest = JsonSerializer.Deserialize<PackManifestV1>(stream)!;
        Park park = new Park { Id = manifest.ParkId, Name = "Parc synthétique", IsVisible = true, Status = ParkStatus.Operating };
        PackValidationContext context = new PackValidationContext(manifest.ParkId, "fr", "essential", "android", "0.2.0",
            new DateTimeOffset(2026, 12, 8, 0, 0, 0, TimeSpan.Zero), true,
            new HashSet<string> { "catalog" }, 0, new HashSet<string>());
        return new OfflinePackBuildInput(park, "fr", true, manifest.Rights[0].Id, manifest, context);
    }
}
