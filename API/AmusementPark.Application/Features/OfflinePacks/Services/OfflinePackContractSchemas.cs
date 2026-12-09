using System.Text.Json;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Exactly the versioned schemas shared with the mobile contract gate.</summary>
internal static class OfflinePackContractSchemas
{
    internal static JsonDocument Open(string name)
    {
        using Stream stream = typeof(OfflinePackContractSchemas).Assembly
            .GetManifestResourceStream("Apf.OfflinePacks." + name)
            ?? throw new InvalidOperationException("Missing offline pack schema");
        return JsonDocument.Parse(stream);
    }
}
