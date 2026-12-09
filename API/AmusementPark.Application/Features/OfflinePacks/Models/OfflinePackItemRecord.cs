namespace AmusementPark.Application.Features.OfflinePacks.Models;

public sealed record OfflinePackItemRecord(string Id, string Name, string? ZoneId, string Category, string Type);
