using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Application.Features.Parks.Services;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Infrastructure.Configuration.Images;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Images;
using AmusementPark.Infrastructure.Persistence.Mongo.Documents.Parks;
using AmusementPark.Infrastructure.Persistence.Mongo.Mappers;
using AmusementPark.Infrastructure.Services.Images;
using Minio;
using Minio.DataModel;
using Minio.DataModel.Args;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>Read-only projection of public catalogue media. Prefer existing small JPEG variants,
/// never regenerate a variant, download an external URL or copy private/user/comment media.</summary>
public sealed class MinioOfflinePackMediaReader(IMongoDatabase database, MongoDbSettings mongo,
    IMinioClient client, MinioImageStorageSettings images) : IOfflinePackMediaReader
{
    public async Task<IReadOnlyList<OfflinePackMediaAsset>> ReadAsync(OfflinePackCatalogProjection projection,
        string locale, CancellationToken cancellationToken)
    {
        string parkId = projection.Park.Id;
        if (!projection.Park.IsPubliclyDiscoverable() || !projection.Park.Status.IsOpenToVisitors())
        {
            throw new FormatException("pack_media_park");
        }
        string[] itemIds = projection.Items.Select(x => x.Id).ToArray();
        IMongoCollection<ImageDocument> collection = database.GetCollection<ImageDocument>(mongo.ImagesCollectionName);
        FilterDefinitionBuilder<ImageDocument> f = Builders<ImageDocument>.Filter;
        FilterDefinition<ImageDocument> owners = (f.Eq(x => x.OwnerType, ImageOwnerType.Park) & f.Eq(x => x.OwnerId, parkId)
                & f.In(x => x.Category, new[] { ImageCategory.Logo, ImageCategory.Park }))
            | (f.Eq(x => x.OwnerType, ImageOwnerType.ParkItem) & f.In(x => x.OwnerId, itemIds)
                & f.In(x => x.Category, new[] { ImageCategory.Logo, ImageCategory.ParkItem }));
        List<ImageDocument> records = await collection.Find(owners & f.Eq(x => x.IsPublished, true)
                & f.Eq(x => x.DraftOwnerId, null) & f.Eq(x => x.PendingCommentId, null))
            .Project<ImageDocument>(Builders<ImageDocument>.Projection.Include(x => x.Id).Include(x => x.Path)
                .Include(x => x.OwnerType).Include(x => x.OwnerId).Include(x => x.Credits).Include(x => x.IsCurrent))
            .SortByDescending(x => x.IsCurrent).ThenBy(x => x.Id)
            .Limit(OfflinePackMediaPolicy.MaximumImages).ToListAsync(cancellationToken);
        List<OfflinePackMediaAsset> result = new List<OfflinePackMediaAsset>();
        foreach (ImageDocument image in records)
        {
            cancellationToken.ThrowIfCancellationRequested();
            string path = RequireStorageKey(image.Path);
            string id = OfflinePackMediaPolicy.RequireSegment(image.Id);
            (string Key, string Type)[] variants = new[]
            {
                (MinioImageBinaryStorage.GetResponsiveVariantObjectName(path, 640, "jpg"), "image/jpeg"),
                (MinioImageBinaryStorage.GetResponsiveVariantObjectName(path, 320, "jpg"), "image/jpeg"),
                (path + ".jpg", "image/jpeg"), (path + ".png", "image/png")
            };
            foreach ((string key, string type) in variants)
            {
                byte[]? bytes = await ReadBoundedAsync(key, type, cancellationToken);
                if (bytes is null)
                {
                    continue;
                }
                string prefix = image.OwnerType == ImageOwnerType.Park ? "images/park/" :
                    "images/items/" + OfflinePackMediaPolicy.RequireSegment(image.OwnerId!) + "/";
                if (image.Credits.Count > 16)
                {
                    throw new FormatException("pack_media_credits");
                }
                IEnumerable<string> credits = image.Credits.Select(x => x.Value).Where(x => !string.IsNullOrWhiteSpace(x))
                    .Distinct(StringComparer.Ordinal).OrderBy(x => x, StringComparer.Ordinal);
                string credit = string.Join(" / ", credits);
                if (credit.Length == 0)
                {
                    credit = "APF — crédit non renseigné sur la fiche publique";
                }
                result.Add(new(id, prefix + id + "." + OfflinePackMediaPolicy.Extension(type), "image", type, credit, bytes));
                break;
            }
        }

        // One latest visible local plan matching the requested locale or language-neutral.
        // No claim of plan readiness for an externally linked or oversized document.
        ParkDocument? park = await database.GetCollection<ParkDocument>(mongo.ParksCollectionName)
            .Find(x => x.Id == parkId && x.IsVisible && x.Status == ParkStatus.Operating
                && x.AdminReviewStatus != AdminReviewStatus.NotRelevant)
            .Project<ParkDocument>(Builders<ParkDocument>.Projection.Include(x => x.OfficialMaps))
            .FirstOrDefaultAsync(cancellationToken);
        if (park is null)
        {
            throw new FormatException("pack_media_park");
        }
        if (park.OfficialMaps.Count > 128)
        {
            throw new FormatException("pack_media_plans");
        }

        // Match the existing public map handler before selecting or opening a local binary.
        ParkOfficialMap? plan = park.OfficialMaps.Select(x => x.ToDomain())
            .Where(x => x.IsPubliclyDisplayable() && !string.IsNullOrWhiteSpace(x.StorageKey)
                && ParkOfficialMapStorageKeys.BelongsTo(x.StorageKey, parkId, x.Id)
                && (x.LanguageCode == locale || string.IsNullOrWhiteSpace(x.LanguageCode))
                && x.ContentType is "application/pdf" or "image/jpeg" or "image/png")
            .OrderByDescending(x => x.Year).ThenBy(x => x.Id, StringComparer.Ordinal).FirstOrDefault();
        if (plan is not null)
        {
            string id = OfflinePackMediaPolicy.RequireSegment(plan.Id);
            string type = plan.ContentType!;
            byte[]? bytes = await ReadBoundedAsync(RequireStorageKey(plan.StorageKey), type, cancellationToken);
            if (bytes is not null)
            {
                result.Add(new(id, "plans/" + id + "." + OfflinePackMediaPolicy.Extension(type), "plan", type,
                    projection.Park.Name + " — plan officiel publié sur APF", bytes));
            }
        }
        OfflinePackMediaPolicy.Validate(result);
        return result;
    }

    private static string RequireStorageKey(string? key)
    {
        if (string.IsNullOrWhiteSpace(key) || key.Length > 512 || key.StartsWith('/') || key.Contains('\\')
            || key.Contains(':') || key.Split('/').Any(s => s is "" or "." or ".."))
        {
            throw new FormatException("pack_media_storage_key");
        }
        return key;
    }

    private async Task<byte[]?> ReadBoundedAsync(string key, string type, CancellationToken cancellationToken)
    {
        try
        {
            ObjectStat stat = await client.StatObjectAsync(new StatObjectArgs().WithBucket(images.Bucket).WithObject(key), cancellationToken);
            if (stat.Size is <= 0 or > OfflinePackStorageLimits.MaximumObjectBytes || stat.ContentType != type)
            {
                return null;
            }
            byte[]? result = null;
            await client.GetObjectAsync(new GetObjectArgs().WithBucket(images.Bucket).WithObject(key)
                .WithCallbackStream(async (stream, token) =>
                {
                    byte[] bytes = new byte[(int)stat.Size];
                    await stream.ReadExactlyAsync(bytes, token);
                    if (await stream.ReadAsync(new byte[1], token) != 0)
                    {
                        throw new FormatException("pack_media_changed");
                    }
                    result = bytes;
                }), cancellationToken);
            return result ?? throw new FormatException("pack_media_read");
        }
        catch (Minio.Exceptions.ObjectNotFoundException)
        {
            return null;
        }
    }
}
