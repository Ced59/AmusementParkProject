using Apf.Mobile.PackContracts;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackMediaPolicyTests
{
    private static OfflinePackMediaAsset Image() => new("photo-1", "images/items/item1/photo-1.png", "image",
        "image/png", "Synthetic credit", Convert.FromBase64String("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jRZkAAAAASUVORK5CYII="));

    [Fact]
    public void CompletePackBindsExactPublicMediaAndCredits()
    {
        OfflinePackBuildInput input = OfflinePackBuilderTests.Fixture();
        OfflinePackCatalogProjection projection = OfflinePackProjectionCodecTests.Fixture() with { Park = input.Park };
        OfflinePackMediaAsset media = Image();
        OfflinePackMediaAsset plan = new OfflinePackMediaAsset("plan-1", "plans/plan-1.pdf", "plan", "application/pdf", "Synthetic plan",
            "%PDF-1.4\n%%EOF"u8.ToArray());
        OfflinePackBuildInput complete = input with
        {
            Projection = projection, Media = new[] { media, plan },
            ManifestTemplate = input.ManifestTemplate with { Tier = "complete", PublishedAtUtc = "2026-12-08T00:00:00Z" },
            ValidationContext = input.ValidationContext with { Tier = "complete" }
        };
        OfflinePackBuilder builder = new OfflinePackBuilder();
        OfflinePackArtifact artifact = builder.Build(complete, CancellationToken.None);
        Assert.Equal(6, artifact.Manifest.Chunks.Count);
        Assert.True(artifact.Manifest.Readiness.Plan);
        Assert.False(artifact.Manifest.Readiness.Map);
        Assert.Equal(artifact.Manifest.ExpiresAtUtc, artifact.Manifest.ValidityByDataType.Plan);
        OfflinePackChunkArtifact imageChunk = Assert.Single(artifact.AdditionalChunks, x => x.Descriptor.Role == "image");
        Assert.Equal(media.Bytes, imageChunk.Bytes);
        PackManifestV1RightsItem right = Assert.Single(artifact.Manifest.Rights, x => x.Id == imageChunk.Descriptor.RightId);
        Assert.Equal(media.Attribution, right.Attribution);
        Assert.False(right.Transformation);
        Assert.Equal(OfflinePackMediaPolicy.ProofRef, right.ProofRef);
        Assert.Equal(artifact.ManifestPayload, builder.Build(complete with { Media = new[] { plan, media } }, CancellationToken.None).ManifestPayload);
        Assert.NotEqual(OfflinePackProjectionCodec.Fingerprint(projection),
            OfflinePackProjectionCodec.Fingerprint(projection, new[] { media }));
        Assert.NotEqual(OfflinePackProjectionCodec.Fingerprint(projection, new[] { media }),
            OfflinePackProjectionCodec.Fingerprint(projection, new[] { media with { Attribution = "Changed" } }));
        Assert.Throws<FormatException>(() => builder.Build(complete with { Media = Array.Empty<OfflinePackMediaAsset>() }, CancellationToken.None));
        Assert.Throws<FormatException>(() => builder.Build(input with { Projection = projection, Media = new[] { media } }, CancellationToken.None));
    }

    [Fact]
    public void RejectsUnknownOwnerPathMismatchWrongFormatAndExcess()
    {
        OfflinePackCatalogProjection projection = OfflinePackProjectionCodecTests.Fixture();
        OfflinePackMediaAsset media = Image();
        Assert.Throws<FormatException>(() => OfflinePackMediaPolicy.ValidateOwners(projection, new[] { media with { Path = "images/items/hidden/photo-1.png" } }));
        Assert.Throws<FormatException>(() => OfflinePackMediaPolicy.Validate(new[] { media with { Path = "images/park/other.png" } }));
        Assert.Throws<FormatException>(() => OfflinePackMediaPolicy.Validate(new[] { media with { Bytes = "wrong"u8.ToArray() } }));
        Assert.Throws<FormatException>(() => OfflinePackMediaPolicy.Validate(Enumerable.Repeat(media, 10).ToArray()));
    }
}
