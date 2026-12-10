using AmusementPark.WebAPI.Responses;
using Xunit;

namespace AmusementPark.WebAPI.Tests.Responses;

public sealed class OfflinePackTransferPlannerTests
{
    private static readonly string Digest = new('a', 64);
    private static readonly string ETag = "\"" + Digest + "\"";

    [Theory]
    [InlineData("bytes=2-4", 2, 3, "bytes 2-4/10")]
    [InlineData("bytes=2-", 2, 8, "bytes 2-9/10")]
    [InlineData("bytes=-3", 7, 3, "bytes 7-9/10")]
    [InlineData("bytes=-99", 0, 10, "bytes 0-9/10")]
    [InlineData("bytes=8-99", 8, 2, "bytes 8-9/10")]
    [InlineData("BYTES=0-0", 0, 1, "bytes 0-0/10")]
    public void SingleRangePlansExactRepresentation(string range, long offset, long count, string contentRange)
    {
        OfflinePackTransferPlan plan = OfflinePackTransferPlanner.Plan(10, Digest, false, range, ETag);
        Assert.Equal(new OfflinePackTransferPlan(206, offset, count, ETag, contentRange, true), plan);
    }

    [Theory]
    [InlineData("bytes=10-")]
    [InlineData("bytes=4-2")]
    [InlineData("bytes=-0")]
    [InlineData("bytes=-")]
    [InlineData("bytes=0-1,4-5")]
    [InlineData("bytes=+1-2")]
    [InlineData("bytes=1- 2")]
    [InlineData("bytes=9223372036854775808-")]
    [InlineData("bytes=0-9223372036854775808")]
    [InlineData("bytes=0--1")]
    public void InvalidOrUnsatisfiableByteRangeDoesNotOpenBody(string range)
    {
        Assert.Equal(new OfflinePackTransferPlan(416, 0, 0, ETag, "bytes */10", false),
            OfflinePackTransferPlanner.Plan(10, Digest, false, range, null));
    }

    [Fact]
    public void HeadIgnoresRangeAndNeverWritesBody()
    {
        Assert.Equal(new OfflinePackTransferPlan(200, 0, 10, ETag, null, false),
            OfflinePackTransferPlanner.Plan(10, Digest, true, "bytes=2-4", ETag));
    }

    [Theory]
    [InlineData("W/\"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa\"")]
    [InlineData("\"old\"")]
    [InlineData("Tue, 08 Dec 2026 00:00:00 GMT")]
    [InlineData("")]
    public void NonMatchingOrWeakIfRangeRestartsFullResponse(string ifRange)
    {
        Assert.Equal(new OfflinePackTransferPlan(200, 0, 10, ETag, null, true),
            OfflinePackTransferPlanner.Plan(10, Digest, false, "bytes=2-4", ifRange));
    }

    [Fact]
    public void MissingRangeUnsupportedUnitAndAbsentValidator()
    {
        Assert.Equal(200, OfflinePackTransferPlanner.Plan(10, Digest, false, null, ETag).StatusCode);
        Assert.Equal(200, OfflinePackTransferPlanner.Plan(10, Digest, false, "items=2-4", null).StatusCode);
        Assert.Equal(206, OfflinePackTransferPlanner.Plan(10, Digest, false, "bytes=2-4", null).StatusCode);
        Assert.Equal(416, OfflinePackTransferPlanner.Plan(10, Digest, false, "bytes=" + new string('1', 130), null).StatusCode);
    }

    [Fact]
    public void LongMaximumDoesNotOverflowAndInvalidMetadataIsRejected()
    {
        OfflinePackTransferPlan plan = OfflinePackTransferPlanner.Plan(long.MaxValue, Digest, false, "bytes=0-", null);
        Assert.Equal(long.MaxValue, plan.ContentLength);
        Assert.Throws<ArgumentOutOfRangeException>(() => OfflinePackTransferPlanner.Plan(0, Digest, false, null, null));
        Assert.Throws<ArgumentException>(() => OfflinePackTransferPlanner.Plan(10, "invalid", false, null, null));
    }

    [Theory]
    [InlineData(false, false)]
    [InlineData(true, false)]
    [InlineData(false, true)]
    [InlineData(true, true)]
    public void MatchingConditionalHeaderTakesPrecedenceOverRange(bool head, bool weak)
    {
        string validator = weak ? "W/" + ETag : ETag;
        Assert.Equal(new OfflinePackTransferPlan(304, 0, 10, ETag, null, false),
            OfflinePackTransferPlanner.Plan(10, Digest, head, "bytes=999-", null, validator));
    }

    [Fact]
    public void ConditionalListAndWildcardSupportWeakComparisonWithoutOpeningBody()
    {
        Assert.Equal(304, OfflinePackTransferPlanner.Plan(10, Digest, false, "bytes=2-4", ETag, "*").StatusCode);
        Assert.Equal(304, OfflinePackTransferPlanner.Plan(10, Digest, false, null, null,
            " \"old,tag\", W/" + ETag + "\t ").StatusCode);
        Assert.Equal(206, OfflinePackTransferPlanner.Plan(10, Digest, false, "bytes=2-4", null, "\"old\"").StatusCode);
    }

    [Fact]
    public void MalformedOrOversizedConditionalListNeverProduces304()
    {
        string[] invalid = new[]
        {
            ETag + ",", ETag + ", *", ETag + ", bad", ETag + " junk",
            "w/" + ETag, ETag + ", \"unclosed", ETag + ", \"space tag\"",
            ETag + new string(' ', 1024),
            string.Join(",", Enumerable.Repeat(ETag, 17))
        };
        foreach (string value in invalid)
        {
            Assert.Equal(200, OfflinePackTransferPlanner.Plan(10, Digest, false, null, null, value).StatusCode);
        }
    }
}
