using System.Text.Json;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.Application.Features.OfflinePacks.Services;

/// <summary>Operator evidence, never an approval. Two bounded reads reduce accidental
/// drift during inspection but do not grant any authorization or replace a write fence.</summary>
public sealed class OfflinePackProjectionReport(IOfflinePackCatalogReader reader)
{
    public async Task<string?> InspectAsync(string parkId, CancellationToken cancellationToken)
    {
        cancellationToken.ThrowIfCancellationRequested();
        if (!OfflinePackBuildRequest.IsValidScope(parkId, "fr", "essential"))
        {
            return null;
        }
        OfflinePackCatalogProjection? first = await reader.ReadAsync(parkId, "fr", cancellationToken);
        if (first is null || first.Park.Id != parkId)
        {
            return null;
        }
        string digest = OfflinePackProjectionCodec.Fingerprint(first);
        cancellationToken.ThrowIfCancellationRequested();
        OfflinePackCatalogProjection? second = await reader.ReadAsync(parkId, "fr", cancellationToken);
        if (second is null || second.Park.Id != parkId || OfflinePackProjectionCodec.Fingerprint(second) != digest)
        {
            return null;
        }
        cancellationToken.ThrowIfCancellationRequested();
        return JsonSerializer.Serialize(new
        {
            schema = "apf-offline-projection-report-v1",
            parkId, locale = "fr", tier = "essential",
            projectionSha256 = digest,
            zones = second.Zones.Count, items = second.Items.Count, points = second.Points.Count
        });
    }
}
