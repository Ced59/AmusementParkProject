using System.Globalization;
using System.Text;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Exact signed payloads of the mobile pilot protocol (IMP-021).
/// LF-separated ASCII lines with a trailing LF; instants in the canonical
/// Kotlin Instant form (UTC, Z, fractional seconds in groups of three).</summary>
public static class PilotAuthorityPayloads
{
    public static bool IsCanonicalNonce(string? nonce)
    {
        if (nonce is not { Length: 43 })
        {
            return false;
        }
        foreach (char character in nonce)
        {
            if (!char.IsAsciiLetterOrDigit(character) && character is not ('-' or '_'))
            {
                return false;
            }
        }
        try
        {
            byte[] decoded = DecodeBase64Url(nonce);
            return decoded.Length == 32 && EncodeBase64Url(decoded) == nonce;
        }
        catch (FormatException)
        {
            return false;
        }
    }

    public static byte[] Utc(string nonce, DateTimeOffset earliest, DateTimeOffset latest)
    {
        if (!IsCanonicalNonce(nonce) || latest < earliest
            || latest - earliest > TimeSpan.FromMilliseconds(1000))
        {
            throw new FormatException("pilot_utc_payload");
        }
        return Encoding.ASCII.GetBytes(string.Join('\n',
            "APF-PILOT-UTC-V1", nonce, FormatInstant(earliest), FormatInstant(latest), ""));
    }

    public static byte[] Withdrawals(string nonce, string parkId, long sequence,
        DateTimeOffset issued, DateTimeOffset expires, IReadOnlyList<string> revokedRevisionIds)
    {
        if (!IsCanonicalNonce(nonce) || sequence <= 0 || expires <= issued
            || expires - issued > TimeSpan.FromMinutes(15)
            || revokedRevisionIds.Count > 128)
        {
            throw new FormatException("pilot_withdrawals_payload");
        }
        for (int index = 1; index < revokedRevisionIds.Count; index++)
        {
            if (string.CompareOrdinal(revokedRevisionIds[index - 1], revokedRevisionIds[index]) >= 0)
            {
                throw new FormatException("pilot_withdrawals_payload");
            }
        }
        List<string> lines = new()
        {
            "APF-PILOT-WITHDRAWALS-V1", nonce, parkId, "fr", "essential",
            sequence.ToString(CultureInfo.InvariantCulture),
            FormatInstant(issued), FormatInstant(expires)
        };
        lines.AddRange(revokedRevisionIds);
        lines.Add("");
        return Encoding.ASCII.GetBytes(string.Join('\n', lines));
    }

    /// <summary>Canonical instant: whole seconds without fraction, otherwise
    /// millisecond precision with exactly three digits. Sub-millisecond
    /// precision is refused so the client re-serialization always matches.</summary>
    public static string FormatInstant(DateTimeOffset instant)
    {
        DateTimeOffset utc = instant.ToUniversalTime();
        if (utc.Ticks % TimeSpan.TicksPerMillisecond != 0)
        {
            throw new FormatException("pilot_instant_precision");
        }
        string seconds = utc.ToString("yyyy-MM-dd'T'HH:mm:ss", CultureInfo.InvariantCulture);
        return utc.Millisecond == 0
            ? seconds + "Z"
            : seconds + "." + utc.Millisecond.ToString("000", CultureInfo.InvariantCulture) + "Z";
    }

    public static string EncodeBase64Url(ReadOnlySpan<byte> bytes) =>
        Convert.ToBase64String(bytes).TrimEnd('=').Replace('+', '-').Replace('/', '_');

    public static byte[] DecodeBase64Url(string value)
    {
        string padded = value.Replace('-', '+').Replace('_', '/');
        padded = padded.PadRight((padded.Length + 3) / 4 * 4, '=');
        return Convert.FromBase64String(padded);
    }
}
