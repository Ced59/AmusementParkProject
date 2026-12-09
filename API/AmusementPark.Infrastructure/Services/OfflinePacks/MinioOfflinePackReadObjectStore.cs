using System.Security.Cryptography;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using Minio;
using Minio.DataModel;
using Minio.DataModel.Args;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>GET/HEAD only adapter. Must receive a separately scoped read-only MinIO identity.
/// The exact bounded object is verified before any bytes are exposed to HTTP. No S3 ETag
/// substitution for SHA-256, external URLs, writes, variants or unbounded streaming.</summary>
public sealed class MinioOfflinePackReadObjectStore : IOfflinePackReadObjectStore
{
    private readonly IMinioClient client;
    private readonly string bucket;

    public MinioOfflinePackReadObjectStore(IMinioClient client, string privateBucket, string imageBucket)
    {
        ArgumentNullException.ThrowIfNull(client);
        if (string.IsNullOrWhiteSpace(privateBucket) || string.IsNullOrWhiteSpace(imageBucket)
            || string.Equals(privateBucket, imageBucket, StringComparison.OrdinalIgnoreCase))
        {
            throw new ArgumentException("A distinct private pack bucket is required.");
        }
        this.client = client;
        bucket = privateBucket;
    }

    public async Task<byte[]?> ReadVerifiedAsync(OfflinePackObjectReference reference, string contentType,
        CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (!OfflinePackStorageLimits.IsValid(reference.Sha256, reference.Length)
            || reference.Key != $"v1/sha256/{reference.Sha256[..2]}/{reference.Sha256}"
            || contentType is not ("application/json" or "application/gzip" or "image/jpeg" or "image/png" or "application/pdf"))
        {
            return null;
        }
        try
        {
            ObjectStat stat = await client.StatObjectAsync(new StatObjectArgs().WithBucket(bucket)
                .WithObject(reference.Key), cancellationToken);
            if (stat.Size != reference.Length || stat.ContentType != contentType)
            {
                return null;
            }
            byte[] result = new byte[checked((int)reference.Length)];
            bool exact = false;
            await client.GetObjectAsync(new GetObjectArgs().WithBucket(bucket).WithObject(reference.Key)
                .WithCallbackStream(async (source, token) =>
                {
                    int read = 0;
                    while (read < result.Length)
                    {
                        int n = await source.ReadAsync(result.AsMemory(read), token);
                        if (n == 0)
                        {
                            return;
                        }
                        read += n;
                    }
                    byte[] extra = new byte[1];
                    exact = await source.ReadAsync(extra.AsMemory(), token) == 0;
                }), cancellationToken);
            return exact && Convert.ToHexString(SHA256.HashData(result)).ToLowerInvariant() == reference.Sha256
                ? result : null;
        }
        catch (Minio.Exceptions.ObjectNotFoundException)
        {
            return null;
        }
    }
}
