namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>Fail closed. No activation configuration is registered in this tranche.</summary>
public sealed record OfflinePackGenerationPolicy(bool Enabled = false);
