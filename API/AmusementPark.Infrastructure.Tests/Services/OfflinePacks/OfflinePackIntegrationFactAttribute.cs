using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

/// <summary>Executed explicitly by the disposable CI fixture; never connect to external systems
/// during the ordinary test suite or when a developer has not opted in.</summary>
public sealed class OfflinePackIntegrationFactAttribute : FactAttribute
{
    public OfflinePackIntegrationFactAttribute()
    {
        if (Environment.GetEnvironmentVariable("APF_OFFLINE_FIXTURE_ENABLED") != "1")
        {
            Skip = "Requires the isolated disposable Mongo/MinIO fixture.";
        }
    }
}
