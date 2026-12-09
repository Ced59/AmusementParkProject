using System.Text.RegularExpressions;

namespace AmusementPark.Application.Features.OfflinePacks.Models;

public static class OfflinePackStorageLimits
{
    public const int MaximumObjectBytes = 256 * 1024;
    public const int MaximumObjects = 512;
    public const long MaximumReservedBytes = 128L * 1024 * 1024;
    private static readonly Regex Digest = new(@"\A[a-f0-9]{64}\z", RegexOptions.CultureInvariant);

    public static bool IsValid(string sha256, long bytes) =>
        sha256 is not null && Digest.IsMatch(sha256) && bytes is > 0 and <= MaximumObjectBytes;
}
