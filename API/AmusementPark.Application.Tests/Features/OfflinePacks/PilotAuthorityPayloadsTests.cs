using System.Text;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class PilotAuthorityPayloadsTests
{
    // 32 zero bytes, canonical base64url.
    private const string Nonce = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA";

    [Fact]
    public void UtcPayloadIsExactLinesWithTrailingLf()
    {
        DateTimeOffset instant = new(2026, 12, 17, 11, 0, 0, 120, TimeSpan.Zero);
        string payload = Encoding.ASCII.GetString(PilotAuthorityPayloads.Utc(Nonce, instant, instant));
        Assert.Equal("APF-PILOT-UTC-V1\n" + Nonce + "\n2026-12-17T11:00:00.120Z\n2026-12-17T11:00:00.120Z\n", payload);
        DateTimeOffset whole = new(2026, 12, 17, 11, 0, 0, TimeSpan.Zero);
        Assert.Contains("2026-12-17T11:00:00Z\n", Encoding.ASCII.GetString(
            PilotAuthorityPayloads.Utc(Nonce, whole, whole.AddMilliseconds(1000))));
        Assert.Throws<FormatException>(() =>
            PilotAuthorityPayloads.Utc(Nonce, whole, whole.AddMilliseconds(1001)));
    }

    [Fact]
    public void WithdrawalsPayloadIsExactAndBounded()
    {
        DateTimeOffset issued = new(2026, 12, 17, 11, 0, 0, TimeSpan.Zero);
        string payload = Encoding.ASCII.GetString(PilotAuthorityPayloads.Withdrawals(
            Nonce, "le-fleury", 1, issued, issued.AddMinutes(15), new[] { "r1", "r2" }));
        Assert.Equal("APF-PILOT-WITHDRAWALS-V1\n" + Nonce
            + "\nle-fleury\nfr\nessential\n1\n2026-12-17T11:00:00Z\n2026-12-17T11:15:00Z\nr1\nr2\n", payload);
        Assert.Throws<FormatException>(() => PilotAuthorityPayloads.Withdrawals(
            Nonce, "le-fleury", 0, issued, issued.AddMinutes(15), Array.Empty<string>()));
        Assert.Throws<FormatException>(() => PilotAuthorityPayloads.Withdrawals(
            Nonce, "le-fleury", 1, issued, issued.AddMinutes(16), Array.Empty<string>()));
        Assert.Throws<FormatException>(() => PilotAuthorityPayloads.Withdrawals(
            Nonce, "le-fleury", 1, issued, issued.AddMinutes(15), new[] { "r2", "r1" }));
        Assert.Throws<FormatException>(() => PilotAuthorityPayloads.Withdrawals(
            Nonce, "le-fleury", 1, issued, issued.AddMinutes(15),
            Enumerable.Range(0, 129).Select(index => "r" + index.ToString("000")).ToArray()));
    }

    [Theory]
    [InlineData("")]
    [InlineData("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA")]
    [InlineData("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA")]
    [InlineData("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA=")]
    [InlineData("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA+")]
    [InlineData("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAB")]
    public void NonceMustBeCanonical32Bytes(string nonce)
    {
        Assert.False(PilotAuthorityPayloads.IsCanonicalNonce(nonce));
        Assert.True(PilotAuthorityPayloads.IsCanonicalNonce(Nonce));
    }
}
