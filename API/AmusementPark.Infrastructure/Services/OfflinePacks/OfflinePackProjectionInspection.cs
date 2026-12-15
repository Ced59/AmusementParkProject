using AmusementPark.Application.Features.OfflinePacks.Services;
using AmusementPark.Infrastructure.Configuration.Mongo;
using AmusementPark.Infrastructure.Persistence.Mongo.Repositories;
using Microsoft.Extensions.Configuration;
using MongoDB.Driver;

namespace AmusementPark.Infrastructure.Services.OfflinePacks;

/// <summary>Explicit local command only. No host start, Mongo initialization, write,
/// hosted service, MinIO access or signing material.</summary>
public static class OfflinePackProjectionInspection
{
    public static async Task<string?> ReadAsync(IConfiguration configuration, string parkId, CancellationToken cancellationToken)
    {
        MongoDbSettings settings = MongoDbSettings.Bind(configuration);
        if (string.IsNullOrWhiteSpace(settings.Url))
        {
            return null;
        }
        MongoClient client = new(settings.Url);
        IMongoDatabase db = client.GetDatabase(settings.DatabaseName).WithReadPreference(ReadPreference.Primary);
        OfflinePackCatalogReader reader = new(db, settings);
        return await new OfflinePackProjectionReport(reader).InspectAsync(parkId, cancellationToken);
    }
}
