using System.Globalization;
using Microsoft.AspNetCore.Http;

namespace AmusementPark.WebAPI.Responses;

/// <summary>Plans a single immutable representation only AFTER fresh serving authorization.
/// Does not open a stream, acquire a lease or evaluate conditional GET (304).
/// No positive decision from this helper may bypass the caller's authorization fence.</summary>
public static class OfflinePackTransferPlanner
{
    private const int MaximumHeaderLength = 128;

    public static OfflinePackTransferPlan Plan(
        long size, string sha256, bool head, string? range, string? ifRange)
    {
        ArgumentOutOfRangeException.ThrowIfNegativeOrZero(size);
        ArgumentNullException.ThrowIfNull(sha256);
        if (sha256.Length != 64 || sha256.Any(c => c is not (>= '0' and <= '9' or >= 'a' and <= 'f')))
        {
            throw new ArgumentException("Expected a lowercase SHA-256 digest.", nameof(sha256));
        }

        string etag = "\"" + sha256 + "\"";
        OfflinePackTransferPlan full = new(StatusCodes.Status200OK, 0, size, etag, null, !head);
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
