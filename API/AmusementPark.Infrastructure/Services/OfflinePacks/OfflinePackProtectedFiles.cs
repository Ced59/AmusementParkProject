using System.Security.Cryptography;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>Read a bounded provisioned file. No secrets passed through configuration values,
/// job payloads or diagnostics. Deployment owns permissions and read-only mounts.</summary>
internal static class OfflinePackProtectedFiles
{
    internal static async Task<byte[]> ReadAsync(string path, int maximumBytes, CancellationToken cancellationToken)
    {
        if (!Path.IsPathFullyQualified(path))
        {
            throw new FormatException("pack_key_path");
        }
        await using FileStream stream = new FileStream(path, FileMode.Open, FileAccess.Read, FileShare.Read,
            4096, FileOptions.Asynchronous | FileOptions.SequentialScan);
        if (stream.Length is <= 0 || stream.Length > maximumBytes)
        {
            throw new FormatException("pack_key_size");
        }
        byte[] bytes = new byte[(int)stream.Length];
        try
        {
            await stream.ReadExactlyAsync(bytes, cancellationToken);
            if (stream.ReadByte() != -1)
            {
                throw new FormatException("pack_key_size");
            }
            return bytes;
        }
        catch
        {
            CryptographicOperations.ZeroMemory(bytes);
            throw;
        }
    }
}
