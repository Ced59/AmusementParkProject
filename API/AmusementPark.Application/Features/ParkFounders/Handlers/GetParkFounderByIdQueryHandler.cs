using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.ParkFounders.Ports;
using AmusementPark.Application.Features.ParkFounders.Queries;
using AmusementPark.Application.Features.ParkFounders.Results;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.ParkFounders.Handlers;

/// <summary>
/// Handler de récupération d'un park founder par identifiant.
/// </summary>
public sealed class GetParkFounderByIdQueryHandler : IQueryHandler<GetParkFounderByIdQuery, ApplicationResult<ParkFounderResult>>
{
    private readonly IParkFounderRepository repository;
    private readonly IParkRepository parkRepository;

    /// <summary>
    /// Initialise une nouvelle instance de la classe <see cref="GetParkFounderByIdQueryHandler"/>.
    /// </summary>
    public GetParkFounderByIdQueryHandler(IParkFounderRepository repository, IParkRepository parkRepository)
    {
        this.repository = repository;
        this.parkRepository = parkRepository;
    }

    /// <inheritdoc />
    public async Task<ApplicationResult<ParkFounderResult>> HandleAsync(GetParkFounderByIdQuery query, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(query.Id))
        {
            return ApplicationResult<ParkFounderResult>.Failure(ApplicationError.NotFound("park-founder.not-found", "Park founder not exists"));
        }

        ParkFounder? entity = await this.repository.GetByIdAsync(query.Id, cancellationToken);
        if (entity is null)
        {
            return ApplicationResult<ParkFounderResult>.Failure(ApplicationError.NotFound("park-founder.not-found", "Park founder not exists"));
        }

        IReadOnlyCollection<string> parkIds = await this.parkRepository.GetParkIdsByFounderIdAsync(query.Id, cancellationToken);
        int parkCount = 0;
        if (parkIds.Count > 0)
        {
            IReadOnlyCollection<Park> parks = await this.parkRepository.GetByIdsAsync(parkIds, cancellationToken);
            parkCount = parks.Count(static park => park.IsPubliclyDiscoverable());
        }

        return ApplicationResult<ParkFounderResult>.Success(ParkFounderResult.FromEntity(entity, parkCount));
    }
}
