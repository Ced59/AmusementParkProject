using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Infrastructure.Configuration.OfflinePacks;
using AmusementPark.Infrastructure.Services.OfflinePacks;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;

namespace AmusementPark.Infrastructure.DependencyInjection;

/// <summary>Pilot authorities read only the mounted /run/apf-offline volume in
/// production, like generation material. Everywhere else, and whenever
/// authorities.json is absent or disabled, the endpoints fail closed.</summary>
public static class PilotAuthorityServiceCollectionExtensions
{
    public static IServiceCollection AddPilotAuthorities(this IServiceCollection services,
        IConfiguration configuration, bool production)
    {
        bool mounted = production && configuration.GetValue<bool>("OfflinePacks:UseMountedGeneration");
        PilotAuthoritiesSettings? settings = mounted
            ? OfflinePackGenerationConfiguration.ReadPilotAuthorities()
            : null;
        services.AddSingleton<IPilotAuthorityService>(
            new FilePilotAuthorityService(settings, "/run/apf-offline", TimeProvider.System));
        return services;
    }
}
