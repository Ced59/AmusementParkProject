namespace AmusementPark.Application.Features.OfflinePacks.Models;

public sealed record OfflinePackStorageReservation(string Sha256, long Length)
{
    public string Key => $"v1/sha256/{Sha256[..2]}/{Sha256}";
}
