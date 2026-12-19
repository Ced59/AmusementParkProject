using System;
using System.Collections.Generic;
using System.Linq;
using System.Threading;
using System.Threading.Tasks;
using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Common.Requests;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.ParkZones.Commands;
using AmusementPark.Application.Features.ParkZones.Queries;
using AmusementPark.Application.Features.ParkZones.Results;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.WebAPI.Contracts.Common;
using AmusementPark.WebAPI.Contracts.ParkZones;
using AmusementPark.WebAPI.Mappers;
using AmusementPark.WebAPI.Responses;
using AmusementPark.WebAPI.OutputCaching;
using AmusementPark.WebAPI.AdminPublicView;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.OutputCaching;
using AmusementPark.WebAPI.Authorization;
using AmusementPark.WebAPI.Filters;
using Microsoft.AspNetCore.Authorization;

namespace AmusementPark.WebAPI.Controllers;

/// <summary>
/// Contrôleur Clean Architecture de la feature ParkZones migrée en phase 7.
/// </summary>
[ApiController]
[Route("park-zones")]
[RequireActivatedUnblockedUser]
[Authorize(Roles = AuthorizationRoleGroups.Admin)]
[InvalidatesPublicCache(PublicCacheScope.Data)]
public sealed class ParkZonesController : ControllerBase
{
    private readonly IQueryHandler<GetParkZonesByParkIdQuery, ApplicationResult<IReadOnlyCollection<ParkZoneListResult>>> getParkZonesByParkIdQueryHandler;
    private readonly IQueryHandler<GetParkZoneByIdQuery, ApplicationResult<ParkZone>> getParkZoneByIdQueryHandler;
    private readonly IQueryHandler<GetParkExplorerQuery, ApplicationResult<ParkExplorerResult>> getParkExplorerQueryHandler;
    private readonly ICommandHandler<CreateParkZoneCommand, ApplicationResult<ParkZone>> createParkZoneCommandHandler;
    private readonly ICommandHandler<UpdateParkZoneCommand, ApplicationResult<ParkZone>> updateParkZoneCommandHandler;
    private readonly ICommandHandler<DeleteParkZoneCommand, ApplicationResult> deleteParkZoneCommandHandler;

    public ParkZonesController(
        IQueryHandler<GetParkZonesByParkIdQuery, ApplicationResult<IReadOnlyCollection<ParkZoneListResult>>> getParkZonesByParkIdQueryHandler,
        IQueryHandler<GetParkZoneByIdQuery, ApplicationResult<ParkZone>> getParkZoneByIdQueryHandler,
        IQueryHandler<GetParkExplorerQuery, ApplicationResult<ParkExplorerResult>> getParkExplorerQueryHandler,
        ICommandHandler<CreateParkZoneCommand, ApplicationResult<ParkZone>> createParkZoneCommandHandler,
        ICommandHandler<UpdateParkZoneCommand, ApplicationResult<ParkZone>> updateParkZoneCommandHandler,
        ICommandHandler<DeleteParkZoneCommand, ApplicationResult> deleteParkZoneCommandHandler)
    {
        this.getParkZonesByParkIdQueryHandler = getParkZonesByParkIdQueryHandler;
        this.getParkZoneByIdQueryHandler = getParkZoneByIdQueryHandler;
        this.getParkExplorerQueryHandler = getParkExplorerQueryHandler;
        this.createParkZoneCommandHandler = createParkZoneCommandHandler;
        this.updateParkZoneCommandHandler = updateParkZoneCommandHandler;
        this.deleteParkZoneCommandHandler = deleteParkZoneCommandHandler;
    }

    [HttpGet("park/{parkId}")]
    [OutputCache(PolicyName = ApiOutputCachePolicyNames.PublicDataMedium)]
    [AllowAnonymous]
    [ProducesResponseType(typeof(PagedResponseDto<ParkZoneDto>), StatusCodes.Status200OK)]
    public async Task<IActionResult> GetByParkIdAsync([FromRoute] string parkId, [FromQuery] PaginationRequestDto pagination, CancellationToken cancellationToken = default)
    {
        ApplicationResult<IReadOnlyCollection<ParkZoneListResult>> result = await this.getParkZonesByParkIdQueryHandler.HandleAsync(new GetParkZonesByParkIdQuery(parkId, this.UserCanSeeNonVisible()), cancellationToken);
        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        IReadOnlyCollection<ParkZoneListResult> orderedZones = result.Value
            .OrderBy(static result => result.Zone.SortOrder)
            .ThenBy(static result => result.Zone.Name, StringComparer.OrdinalIgnoreCase)
            .ToList();

        PagedResponseDto<ParkZoneDto> response = pagination.ToPagedResponse(orderedZones, static result => result.ToHttp());
        return this.Ok(response);
    }

    [HttpGet("{id}")]
    [OutputCache(PolicyName = ApiOutputCachePolicyNames.PublicDataMedium)]
    [AllowAnonymous]
    [ProducesResponseType(typeof(ParkZoneDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> GetByIdAsync([FromRoute] string id, CancellationToken cancellationToken = default)
    {
        ApplicationResult<ParkZone> result = await this.getParkZoneByIdQueryHandler.HandleAsync(new GetParkZoneByIdQuery(id, this.UserCanSeeNonVisible()), cancellationToken);
        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToHttp());
    }

    [HttpGet("park/{parkId}/explorer")]
    [OutputCache(PolicyName = ApiOutputCachePolicyNames.PublicDataMedium)]
    [AllowAnonymous]
    [ProducesResponseType(typeof(ParkExplorerDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> GetExplorerAsync([FromRoute] string parkId, [FromQuery] string? closedFilter = null, CancellationToken cancellationToken = default)
    {
        bool includeNonVisible = this.UserCanSeeNonVisible();
        ApplicationResult<ParkExplorerResult> result = await this.getParkExplorerQueryHandler.HandleAsync(new GetParkExplorerQuery(parkId, includeNonVisible, ParseClosedEntityFilter(closedFilter)), cancellationToken);
        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToHttp());
    }

    [HttpPost]
    [AdminAudit("park-zone.create", "ParkZone")]
    [ProducesResponseType(typeof(ParkZoneDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> CreateAsync([FromBody] ParkZoneCreateDto dto, CancellationToken cancellationToken = default)
    {
        ApplicationResult<ParkZone> result = await this.createParkZoneCommandHandler.HandleAsync(new CreateParkZoneCommand(dto.ToDomain()), cancellationToken);
        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToHttp());
    }

    [HttpPut("{id}")]
    [AdminAudit("park-zone.update", "ParkZone", TargetIdRouteKey = "id")]
    [ProducesResponseType(typeof(ParkZoneDto), StatusCodes.Status200OK)]
    public async Task<IActionResult> UpdateAsync([FromRoute] string id, [FromBody] ParkZoneUpdateDto dto, CancellationToken cancellationToken = default)
    {
        ApplicationResult<ParkZone> result = await this.updateParkZoneCommandHandler.HandleAsync(new UpdateParkZoneCommand(id, dto.ToDomain()), cancellationToken);
        if (!result.IsSuccess || result.Value is null)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(result.Value.ToHttp());
    }

    [HttpDelete("{id}")]
    [AdminAudit("park-zone.delete", "ParkZone", TargetIdRouteKey = "id")]
    [ProducesResponseType(typeof(bool), StatusCodes.Status200OK)]
    public async Task<IActionResult> DeleteAsync([FromRoute] string id, CancellationToken cancellationToken = default)
    {
        ApplicationResult result = await this.deleteParkZoneCommandHandler.HandleAsync(new DeleteParkZoneCommand(id), cancellationToken);
        if (!result.IsSuccess)
        {
            return this.ToActionResult(result);
        }

        return this.Ok(true);
    }

    private bool UserCanSeeNonVisible()
    {
        return this.HttpContext.UserCanSeeNonVisibleInPublicView();
    }

    private static ClosedEntityFilter ParseClosedEntityFilter(string? value)
    {
        return (value ?? string.Empty).Trim().ToLowerInvariant().Replace("-", string.Empty, StringComparison.Ordinal) switch
        {
            "all" or "includeclosed" or "withclosed" => ClosedEntityFilter.All,
            "closed" or "closedonly" or "onlyclosed" => ClosedEntityFilter.ClosedOnly,
            _ => ClosedEntityFilter.OpenOnly,
        };
    }
}
