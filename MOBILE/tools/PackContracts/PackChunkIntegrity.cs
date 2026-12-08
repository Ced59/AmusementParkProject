using System;
using System.IO;
using System.IO.Compression;
using System.Security.Cryptography;

namespace Apf.Mobile.PackContracts;

/// <summary>Checks transferred bytes in a single pass. No output, paths, network or installation.
/// A future downloader must retain verified bytes immutably before reading or decompressing.
/// </summary>
public static class PackChunkIntegrity
{
    public static void VerifyTransfer(Stream source, PackManifestV1ChunksItem chunk)
    {
        PackContractReader.Require(chunk.TransferBytes is > 0 and <= 50_000_000, "chunk_size");
        using var hash = IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
        var buffer = new byte[32 * 1024];
        long read = 0;
        while (true)
        {
            var n = source.Read(buffer, 0, (int)Math.Min(buffer.Length, chunk.TransferBytes - read + 1));
            if (n == 0) break;
            read += n;
            PackContractReader.Require(read <= chunk.TransferBytes, "chunk_size");
            hash.AppendData(buffer, 0, n);
        }
        PackContractReader.Require(read == chunk.TransferBytes, "chunk_size");
        PackContractReader.Require(Convert.ToHexString(hash.GetHashAndReset()).ToLowerInvariant() == chunk.Sha256, "chunk_hash");
    }

    /// <summary>Bounded fixture/contract validation after transfer authentication; never writes
    /// expanded data. Streaming import, cancellation and staging belong to IMP-018/019.</summary>
    public static void VerifyGzipExpansion(Stream verifiedSource, PackManifestV1ChunksItem chunk)
    {
        PackContractReader.Require(chunk.Format is "json-gzip" or "ndjson-gzip" &&
            chunk.ExpandedBytes is > 0 and <= 150_000_000, "chunk_format");
        using var gzip = new GZipStream(verifiedSource, CompressionMode.Decompress, leaveOpen: true);
        var buffer = new byte[32 * 1024];
        long read = 0;
        while (true)
        {
            var n = gzip.Read(buffer, 0, (int)Math.Min(buffer.Length, chunk.ExpandedBytes - read + 1));
            if (n == 0) break;
            read += n;
            PackContractReader.Require(read <= chunk.ExpandedBytes, "expansion_size");
        }
        PackContractReader.Require(read == chunk.ExpandedBytes, "expansion_size");
    }
}
