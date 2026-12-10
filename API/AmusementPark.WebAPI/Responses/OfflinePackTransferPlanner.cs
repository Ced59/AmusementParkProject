using System.Globalization;
using Microsoft.AspNetCore.Http;

namespace AmusementPark.WebAPI.Responses;

/// <summary>Plans a single immutable representation only AFTER fresh serving authorization.
/// Does not open a stream, acquire a lease or establish permission to return 304.
/// No positive decision from this helper may bypass the caller's authorization fence.</summary>
public static class OfflinePackTransferPlanner
{
    private const int MaximumHeaderLength = 128;
    private const int MaximumConditionalHeaderLength = 1024;
    private const int MaximumConditionalTags = 16;

    public static OfflinePackTransferPlan Plan(
        long size, string sha256, bool head, string? range, string? ifRange, string? ifNoneMatch = null)
    {
        ArgumentOutOfRangeException.ThrowIfNegativeOrZero(size);
        ArgumentNullException.ThrowIfNull(sha256);
        if (sha256.Length != 64 || sha256.Any(c => c is not (>= '0' and <= '9' or >= 'a' and <= 'f')))
        {
            throw new ArgumentException("Expected a lowercase SHA-256 digest.", nameof(sha256));
        }

        string etag = "\"" + sha256 + "\"";
        OfflinePackTransferPlan full = new(StatusCodes.Status200OK, 0, size, etag, null, !head);
        // If-None-Match takes precedence over Range for GET/HEAD. The entire
        // bounded list must be valid, even if an earlier tag matches. Only invoke
        // after fresh authorization and a reader fence: 304 is a disclosure too.
        if (MatchesIfNoneMatch(ifNoneMatch, etag))
        {
            // ContentLength describes the full selected representation. The
            // HTTP adapter must not write a body (or a Content-Range) for 304.
            return new(StatusCodes.Status304NotModified, 0, size, etag, null, false);
        }

        // HEAD describes the complete representation; If-Range requires a strong exact ETag.
        if (head || range is null || (ifRange is not null && !string.Equals(ifRange, etag, StringComparison.Ordinal)))
        {
            return full;
        }

        // Unsupported range units are ignored. Invalid or multiple byte ranges are rejected;
        // multipart, date validators and unbounded integer parsing are deliberately unsupported.
        if (range.Length <= MaximumHeaderLength && range.IndexOf('=') > 0
            && !range.StartsWith("bytes=", StringComparison.OrdinalIgnoreCase))
        {
            return full;
        }
        if (range.Length > MaximumHeaderLength || !range.StartsWith("bytes=", StringComparison.OrdinalIgnoreCase)
            || !TryResolve(range.AsSpan(6), size, out long start, out long end))
        {
            return new(StatusCodes.Status416RangeNotSatisfiable, 0, 0, etag,
                FormattableString.Invariant($"bytes */{size}"), false);
        }

        return new(StatusCodes.Status206PartialContent, start, end - start + 1, etag,
            FormattableString.Invariant($"bytes {start}-{end}/{size}"), true);
    }

    private static bool MatchesIfNoneMatch(string? header, string etag)
    {
        if (header is null || header.Length > MaximumConditionalHeaderLength)
        {
            return false;
        }

        ReadOnlySpan<char> value = TrimOptionalWhitespace(header.AsSpan());
        if (value.SequenceEqual("*"))
        {
            return true;
        }

        bool matched = false;
        int tags = 0;
        while (!value.IsEmpty)
        {
            if (++tags > MaximumConditionalTags)
            {
                return false;
            }
            if (value.StartsWith("W/", StringComparison.Ordinal))
            {
                value = value[2..];
            }
            if (value.IsEmpty || value[0] != '"')
            {
                return false;
            }
            int closing = value[1..].IndexOf('"');
            if (closing < 0)
            {
                return false;
            }
            closing++;
            // etagc permits !, # through ~, and obs-text; excludes whitespace,
            // quotes and control characters. A comma inside quotes is legal.
            foreach (char character in value[1..closing])
            {
                if (character != '!' && character is not (>= '#' and <= '~' or >= '\u0080' and <= '\u00ff'))
                {
                    return false;
                }
            }
            matched |= value[..(closing + 1)].SequenceEqual(etag);
            value = TrimOptionalWhitespace(value[(closing + 1)..]);
            if (value.IsEmpty)
            {
                return matched;
            }
            if (value[0] != ',')
            {
                return false;
            }
            value = TrimOptionalWhitespace(value[1..]);
        }
        // Empty header or a trailing separator is not accepted.
        return false;
    }

    private static ReadOnlySpan<char> TrimOptionalWhitespace(ReadOnlySpan<char> value)
    {
        while (!value.IsEmpty && value[0] is ' ' or '\t')
        {
            value = value[1..];
        }
        while (!value.IsEmpty && value[^1] is ' ' or '\t')
        {
            value = value[..^1];
        }
        return value;
    }

    private static bool TryResolve(ReadOnlySpan<char> value, long size, out long start, out long end)
    {
        start = 0;
        end = size - 1;
        int separator = value.IndexOf('-');
        if (separator < 0 || value[(separator + 1)..].Contains('-'))
        {
            return false;
        }
        ReadOnlySpan<char> left = value[..separator];
        ReadOnlySpan<char> right = value[(separator + 1)..];
        if (left.IsEmpty)
        {
            if (!TryUnsigned(right, out long suffix) || suffix == 0)
            {
                return false;
            }
            start = size - Math.Min(size, suffix);
            return true;
        }

        if (!TryUnsigned(left, out start) || start >= size)
        {
            return false;
        }
        if (right.IsEmpty)
        {
            return true;
        }
        if (!TryUnsigned(right, out long requestedEnd) || requestedEnd < start)
        {
            return false;
        }
        end = Math.Min(size - 1, requestedEnd);
        return true;
    }

    private static bool TryUnsigned(ReadOnlySpan<char> value, out long number)
    {
        number = 0;
        if (value.IsEmpty || value.Length > 19)
        {
            return false;
        }
        foreach (char character in value)
        {
            if (character is < '0' or > '9')
            {
                return false;
            }
        }
        return long.TryParse(value, NumberStyles.None, CultureInfo.InvariantCulture, out number);
    }
}
