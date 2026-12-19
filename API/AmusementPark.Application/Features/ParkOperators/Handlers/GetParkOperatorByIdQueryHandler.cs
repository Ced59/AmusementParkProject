using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.ParkOperators.Ports;
using AmusementPark.Application.Features.ParkOperators.Queries;
using AmusementPark.Application.Features.ParkOperators.Results;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Core.Domain.Parks;

namespace AmusementPark.Application.Features.ParkOperators.Handlers;

/// <summary>
/// Handler de récupération d'un park operator par identifiant.
/// </summary>
public sealed class GetParkOperatorByIdQueryHandler : IQueryHandler<GetParkOperatorByIdQuery, ApplicationResult<ParkOperatorResult>>
{
    private readonly IParkOperatorRepository repository;
    private readonly IParkRepository parkRepository;

    /// <summary>
    /// Initialise une nouvelle instance de la classe <see cref="GetParkOperatorByIdQueryHandler"/>.
    /// </summary>
    public GetParkOperatorByIdQueryHandler(IParkOperatorRepository repository, IParkRepository parkRepository)
    {
        this.repository = repository;
        this.parkRepository = parkRepository;
    }

    /// <inheritdoc />
    public async Task<ApplicationResult<ParkOperatorResult>> HandleAsync(GetParkOperatorByIdQuery query, CancellationToken cancellationToken = default)
    {
        if (string.IsNullOrWhiteSpace(query.Id))
        {
            return ApplicationResult<ParkOperatorResult>.Failure(ApplicationError.NotFound("park-operator.not-found", "Park operator not exists"));
        }

        ParkOperator? entity = await this.repository.GetByIdAsync(query.Id, cancellationToken);
        if (entity is null)
        {
            return ApplicationResult<ParkOperatorResult>.Failure(ApplicationError.NotFound("park-operator.not-found", "Park operator not exists"));
        }

        IReadOnlyCollection<string> parkIds = await this.parkRepository.GetParkIdsByOperatorIdAsync(query.Id, cancellationToken);
        int parkCount = 0;
        if (parkIds.Count > 0)
        {
            IReadOnlyCollection<Park> parks = await this.parkRepository.GetByIdsAsync(parkIds, cancellationToken);
            parkCount = parks.Count(static park => park.IsPubliclyDiscoverable());
        }

        return ApplicationResult<ParkOperatorResult>.Success(ParkOperatorResult.FromEntity(entity, parkCount));
    }
}
