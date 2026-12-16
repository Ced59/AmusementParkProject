namespace AmusementPark.Application.Features.OfflinePacks.Models;

/// <summary>A remotely dispatched mutation might still complete after the caller has stopped waiting.</summary>
public sealed class OfflinePackUncertainMutationException() : IOException("pack_cleanup_result_unknown")
{
}
