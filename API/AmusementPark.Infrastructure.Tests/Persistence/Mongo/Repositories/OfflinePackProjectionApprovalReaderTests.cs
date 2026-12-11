using System.Text.Json;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Infrastructure.Persistence.Mongo.Repositories;
using Apf.Mobile.PackContracts;
using MongoDB.Bson;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Persistence.Mongo.Repositories;

public sealed class OfflinePackProjectionApprovalReaderTests
{
    [Fact]
    public void DemandIdentityComesOnlyFromExactApprovedScope()
    {
        OfflinePackDemandRequest scope = new("fixture-park", "fr", "essential");
        BsonDocument document = new()
        {
            { "_id", "v1:fixture-park:fr:essential" },
            { "approved", true },
            { "revisionId", "fixture-r2" },
            { "revisionSequence", 2L }
        };
        Assert.Equal(new OfflinePackBuildRequest("fixture-park", "fixture-r2", 2, "fr", "essential"),
            OfflinePackProjectionApprovalReader.DecodeDemandIdentity(document, scope));
        Assert.Null(OfflinePackProjectionApprovalReader.DecodeDemandIdentity(document, scope with { Locale = "en" }));
        Assert.Null(OfflinePackProjectionApprovalReader.DecodeDemandIdentity(document, scope with { ParkId = "bad:park" }));
        foreach (BsonValue invalid in new BsonValue[] { BsonNull.Value, new BsonString("2"), new BsonDouble(2), new BsonInt64(0), new BsonInt64((long)int.MaxValue + 1) })
        {
            BsonDocument altered = document.DeepClone().AsBsonDocument;
            altered["revisionSequence"] = invalid;
            Assert.Null(OfflinePackProjectionApprovalReader.DecodeDemandIdentity(altered, scope));
        }
        document["approved"] = new BsonArray { true };
        Assert.Null(OfflinePackProjectionApprovalReader.DecodeDemandIdentity(document, scope));
        document["approved"] = false;
        Assert.Null(OfflinePackProjectionApprovalReader.DecodeDemandIdentity(document, scope));
        document["approved"] = true;
        document["revisionId"] = "../other";
        Assert.Null(OfflinePackProjectionApprovalReader.DecodeDemandIdentity(document, scope));
    }

    [Fact]
    public void ApprovalBindsScopeRightsAndMonotoneRevision()
    {
        OfflinePackBuildRequest request = new OfflinePackBuildRequest("fixture-park", "fixture-r1", 1, "fr", "essential");
        using Stream stream = typeof(OfflinePackProjectionApprovalReaderTests).Assembly
            .GetManifestResourceStream("Apf.OfflinePacks.SyntheticManifest")!;
        PackManifestV1 manifest = JsonSerializer.Deserialize<PackManifestV1>(stream)!;
        DateTimeOffset now = new DateTimeOffset(2026, 12, 8, 0, 0, 0, TimeSpan.Zero);
        BsonDocument Approval(PackManifestV1 template) => new()
        {
            { "projectionSha256", new string('a',64) },
            { "rightId", template.Rights[0].Id },
            { "manifestTemplateJson", JsonSerializer.Serialize(template) },
            { "revokedRevisionIds", new BsonArray() }
        };
        BsonDocument valid = Approval(manifest);
        OfflinePackProjectionApproval decoded = Assert.IsType<OfflinePackProjectionApproval>(
            OfflinePackProjectionApprovalReader.Decode(valid, request, now, 0, "0.2.0"));
        Assert.Equal(now, decoded.ValidationContext.NowUtc);
        Assert.Equal(0, decoded.ValidationContext.LastAcceptedSequence);
        Assert.Null(OfflinePackProjectionApprovalReader.Decode(valid, request, now, 1, "0.2.0"));
        Assert.Null(OfflinePackProjectionApprovalReader.Decode(valid, request with { Locale = "en" }, now, 0, "0.2.0"));
        Assert.Null(OfflinePackProjectionApprovalReader.Decode(valid, request, now.AddYears(1), 0, "0.2.0"));
        BsonDocument unlicensed = Approval(manifest with
        { Rights = manifest.Rights.Select(r => r with { Transformation = false }).ToArray() });
        Assert.Null(OfflinePackProjectionApprovalReader.Decode(unlicensed, request, now, 0, "0.2.0"));
        valid["revokedRevisionIds"] = new BsonArray { request.RevisionId };
        Assert.Null(OfflinePackProjectionApprovalReader.Decode(valid, request, now, 0, "0.2.0"));
        valid["revokedRevisionIds"] = new BsonArray();
        valid["manifestTemplateJson"] = "{\"parkId\":\"a\",\"parkId\":\"b\"}";
        Assert.Null(OfflinePackProjectionApprovalReader.Decode(valid, request, now, 0, "0.2.0"));
        valid["manifestTemplateJson"] = new string('x', PackContractReader.MaxPayloadBytes + 1);
        Assert.Null(OfflinePackProjectionApprovalReader.Decode(valid, request, now, 0, "0.2.0"));
    }
}
