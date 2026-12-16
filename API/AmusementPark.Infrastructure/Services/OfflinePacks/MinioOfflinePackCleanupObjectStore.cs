using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using Minio;
using Minio.DataModel;
using Minio.DataModel.Args;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>Separate maintenance identity. Caller must hold both exclusive fences and have
/// qualified an unversioned dedicated pack bucket. Never enumerates or deletes arbitrary keys.</summary>
public sealed class MinioOfflinePackCleanupObjectStore : IOfflinePackCleanupObjectStore
{
    private readonly IMinioClient client;
    private readonly string bucket;

    public MinioOfflinePackCleanupObjectStore(IMinioClient client, string privateBucket, string imageBucket)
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

    public async Task ConfirmAbsentAfterDeleteAsync(OfflinePackStorageReservation reservation, CancellationToken cancellationToken)
    {
        if (!OfflinePackStorageLimits.IsValid(reservation.Sha256, reservation.Length))
        {
            throw new FormatException("pack_cleanup_object");
        }
        try
        {
            ObjectStat stat = await client.StatObjectAsync(new StatObjectArgs().WithBucket(bucket).WithObject(reservation.Key), cancellationToken);
            if (stat.Size != reservation.Length)
            {
                throw new FormatException("pack_cleanup_size");
            }
        }
        catch (Minio.Exceptions.ObjectNotFoundException) { return; }
        cancellationToken.ThrowIfCancellationRequested();
        try
        {
            await client.RemoveObjectAsync(new RemoveObjectArgs().WithBucket(bucket).WithObject(reservation.Key), cancellationToken);
        }
        catch (Exception)
        {
            // A late DELETE must never race a later upload of the same content hash.
            throw new OfflinePackUncertainMutationException();
        }
        try
        {
            _ = await client.StatObjectAsync(new StatObjectArgs().WithBucket(bucket).WithObject(reservation.Key), cancellationToken);
        }
        catch (Minio.Exceptions.ObjectNotFoundException) { return; }
        throw new IOException("pack_cleanup_not_absent");
    }
}
