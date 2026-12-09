using System.Security.Cryptography;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using Minio;
using Minio.DataModel;
using Minio.DataModel.Args;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>Private, content-addressed MinIO adapter for the bounded first tranche.
/// A separately provisioned private bucket is required. No bucket creation, ACL changes,
/// public URL, delete or dependency registration in this lot.
/// </summary>
public sealed class MinioOfflinePackObjectStore : IOfflinePackObjectStore
{
    private readonly IOfflinePackStorageBudget budget;
    private readonly IMinioClient client;
    private readonly string bucket;

    public MinioOfflinePackObjectStore(IMinioClient client, string privateBucket, string imageBucket, IOfflinePackStorageBudget budget)
    {
        ArgumentNullException.ThrowIfNull(client);
        if (string.IsNullOrWhiteSpace(privateBucket) || string.IsNullOrWhiteSpace(imageBucket)
            || string.Equals(privateBucket, imageBucket, StringComparison.OrdinalIgnoreCase))
        {
            throw new ArgumentException("A distinct private pack bucket is required.");
        }
        this.budget = budget ?? throw new ArgumentNullException(nameof(budget));
        this.client = client;
        this.bucket = privateBucket;
    }

    public async Task<OfflinePackObjectReference> PutVerifiedAsync(
        ReadOnlyMemory<byte> bytes, string contentType, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (bytes.Length is <= 0 or > OfflinePackStorageLimits.MaximumObjectBytes ||
            contentType is not ("application/gzip" or "application/json" or "image/jpeg" or "image/png" or "application/pdf"))
        {
            throw new FormatException("pack_object_limit");
        }
        // Snapshot the bounded caller buffer so the bytes cannot change between hash and PUT.
        byte[] content = bytes.ToArray();
        string hash = Convert.ToHexString(SHA256.HashData(content)).ToLowerInvariant();
        string key = $"v1/sha256/{hash[..2]}/{hash}";
        if (!await budget.TryReserveAsync(hash, content.LongLength, cancellationToken))
        {
            throw new FormatException("pack_storage_quota");
        }
        try
        {
            ObjectStat stat = await client.StatObjectAsync(new StatObjectArgs().WithBucket(bucket).WithObject(key), cancellationToken);
            if (stat.Size != content.LongLength || stat.ContentType != contentType)
            {
                throw new FormatException("pack_object_metadata");
            }
        }
        catch (Minio.Exceptions.ObjectNotFoundException)
        {
            using MemoryStream stream = new MemoryStream(content, writable: false);
            await client.PutObjectAsync(new PutObjectArgs().WithBucket(bucket).WithObject(key)
                .WithStreamData(stream).WithObjectSize(content.LongLength).WithContentType(contentType),
                cancellationToken);
        }

        // Do not mistake the S3 ETag for SHA-256. Read back bounded bytes and verify.
        bool verified = false;
        await client.GetObjectAsync(new GetObjectArgs().WithBucket(bucket).WithObject(key)
            .WithCallbackStream(async (source, token) =>
            {
                using IncrementalHash digest = IncrementalHash.CreateHash(HashAlgorithmName.SHA256);
                byte[] buffer = new byte[32 * 1024];
                long total = 0;
                while (true)
                {
                    int count = await source.ReadAsync(buffer.AsMemory(0,
                        (int)Math.Min(buffer.Length, content.LongLength - total + 1)), token);
                    if (count == 0)
                    {
                        break;
                    }
                    total += count;
                    if (total > content.LongLength)
                    {
                        throw new FormatException("pack_object_size");
                    }
                    digest.AppendData(buffer, 0, count);
                }
                verified = total == content.LongLength &&
                    Convert.ToHexString(digest.GetHashAndReset()).ToLowerInvariant() == hash;
            }), cancellationToken);
        if (!verified)
        {
            throw new FormatException("pack_object_integrity");
        }
        return new OfflinePackObjectReference(key, hash, content.LongLength);
    }
}
