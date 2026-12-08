namespace AmusementPark.WebAPI.Contracts.FeatureFlags;

public sealed record PublicMobileCapabilitiesDto(
    int ContractVersion,
    string MinimumAppVersion,
    int MinimumPackSchema,
    int MaximumPackSchema,
    bool Maintenance,
    bool CatalogEnabled,
    int TtlSeconds,
    IReadOnlyCollection<PublicFeatureCapabilityDto> Flags);
