using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;

namespace AmusementPark.WebAPI.Tests.Controllers;

public sealed class PilotAuthorityFixtureService : IPilotAuthorityService
{
    public bool Enabled { get; set; } = true;

    public Task<PilotAuthorityEnvelope?> SignUtcAsync(string nonce, CancellationToken cancellationToken) =>
        Task.FromResult(Enabled
            ? new PilotAuthorityEnvelope("cGF5bG9hZA", "c2lnbmF0dXJl")
            : null);

    public Task<PilotAuthorityEnvelope?> SignWithdrawalsAsync(string nonce, CancellationToken cancellationToken) =>
        SignUtcAsync(nonce, cancellationToken);
}
