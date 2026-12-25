using AmusementPark.Application.Common.Requests;
using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkItems.Contracts;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.ParkOpeningHours.Ports;
using AmusementPark.Application.Features.ParkPricing.Ports;
using AmusementPark.Application.Features.Parks.Contracts;
using AmusementPark.Application.Features.Parks.Handlers;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.Parks.Queries;
using AmusementPark.Application.Features.Parks.Results;
using AmusementPark.Application.Validation;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.Parks.Handlers;

public sealed class GetParksPageQueryHandlerTests
{
    [Fact]
    public async Task HandleAsync_WhenExactStatusIsProvided_ShouldUseSearchCriteriaAndIgnoreLegacyClosedFilter()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkOpeningHoursRepository> openingHoursRepository = new Mock<IParkOpeningHoursRepository>(MockBehavior.Strict);
        parkRepository
            .Setup(repository => repository.SearchAsync(
                It.Is<ParkSearchCriteria>(criteria => criteria.Status == ParkStatus.Planned),
                1,
                12,
                false,
                true,
                null,
                null,
                null,
                null,
                ClosedEntityFilter.All,
                It.IsAny<CancellationToken>(),
                ParkAdminSortField.Default,
                false))
            .ReturnsAsync(new PagedResult<Park>(Array.Empty<Park>(), 1, 12, 0));

        GetParksPageQueryHandler handler = new GetParksPageQueryHandler(
            parkRepository.Object,
            parkItemRepository.Object,
            openingHoursRepository.Object,
            new ParkOpeningHoursAdminStatusResolver(),
            new PagedQueryValidator());

        ApplicationResult<PagedResult<ParkListResult>> result = await handler.HandleAsync(
            new GetParksPageQuery(new PagedQuery(1, 12), IsVisible: true, Status: ParkStatus.Planned));

        Assert.True(result.IsSuccess);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyNoOtherCalls();
        openingHoursRepository.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task HandleAsync_WhenAudienceClassificationFilterIsProvided_ShouldPassItToRepository()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkOpeningHoursRepository> openingHoursRepository = new Mock<IParkOpeningHoursRepository>(MockBehavior.Strict);
        parkRepository
            .Setup(repository => repository.GetPageAsync(
                1,
                12,
                false,
                true,
                null,
                null,
                null,
                null,
                ClosedEntityFilter.OpenOnly,
                It.IsAny<CancellationToken>(),
                ParkAdminSortField.Default,
                false,
                ParkAudienceClassificationFilter.Unspecified))
            .ReturnsAsync(new PagedResult<Park>(Array.Empty<Park>(), 1, 12, 0));

        GetParksPageQueryHandler handler = new GetParksPageQueryHandler(
            parkRepository.Object,
            parkItemRepository.Object,
            openingHoursRepository.Object,
            new ParkOpeningHoursAdminStatusResolver(),
            new PagedQueryValidator());

        ApplicationResult<PagedResult<ParkListResult>> result = await handler.HandleAsync(
            new GetParksPageQuery(
                new PagedQuery(1, 12),
                IsVisible: true,
                AudienceClassificationFilter: ParkAudienceClassificationFilter.Unspecified));

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Equal(0, result.Value.TotalItems);

        parkRepository.VerifyAll();
        parkItemRepository.VerifyNoOtherCalls();
        openingHoursRepository.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task HandleAsync_WhenSortingByVisibleParkItems_ShouldSortCountsBeforePaging()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkOpeningHoursRepository> openingHoursRepository = new Mock<IParkOpeningHoursRepository>(MockBehavior.Strict);
        Mock<IParkPricingRepository> pricingRepository = new Mock<IParkPricingRepository>(MockBehavior.Strict);
        List<Park> parks = new List<Park>
        {
            CreatePark("park-a", "Alpha"),
            CreatePark("park-b", "Beta"),
            CreatePark("park-c", "Gamma"),
        };

        parkRepository
            .Setup(repository => repository.GetPageAsync(
                1,
                1,
                true,
                null,
                null,
                null,
                null,
                null,
                ClosedEntityFilter.All,
                It.IsAny<CancellationToken>(),
                ParkAdminSortField.Default,
                false,
                null))
            .ReturnsAsync(new PagedResult<Park>(parks.Take(1).ToList(), 1, 1, parks.Count));

        parkRepository
            .Setup(repository => repository.GetPageAsync(
                1,
                parks.Count,
                true,
                null,
                null,
                null,
                null,
                null,
                ClosedEntityFilter.All,
                It.IsAny<CancellationToken>(),
                ParkAdminSortField.Default,
                true,
                null))
            .ReturnsAsync(new PagedResult<Park>(parks, 1, parks.Count, parks.Count));

        parkItemRepository
            .Setup(repository => repository.GetVisibilityCountsByParkIdsAsync(
                It.Is<IReadOnlyCollection<string>>(parkIds => parkIds.SequenceEqual(new[] { "park-a", "park-b", "park-c" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Dictionary<string, ParkItemVisibilityCounts>
            {
                ["park-a"] = new ParkItemVisibilityCounts { TotalCount = 8, VisibleCount = 2 },
                ["park-b"] = new ParkItemVisibilityCounts { TotalCount = 4, VisibleCount = 4 },
                ["park-c"] = new ParkItemVisibilityCounts { TotalCount = 6, VisibleCount = 1 },
            });
        openingHoursRepository
            .Setup(repository => repository.GetSummariesByParkIdsAsync(
                It.Is<IReadOnlyCollection<string>>(parkIds => parkIds.SequenceEqual(new[] { "park-a", "park-b", "park-c" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Dictionary<string, ParkOpeningHoursScheduleSummary>(StringComparer.Ordinal));
        openingHoursRepository
            .Setup(repository => repository.GetPublicTextByParkIdsAsync(
                It.Is<IReadOnlyCollection<string>>(parkIds => parkIds.SequenceEqual(new[] { "park-a", "park-b", "park-c" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkOpeningHoursSchedule>());
        pricingRepository
            .Setup(repository => repository.GetPublicTextByParkIdsAsync(
                It.Is<IReadOnlyCollection<string>>(parkIds => parkIds.SequenceEqual(new[] { "park-a", "park-b", "park-c" })),
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<AmusementPark.Core.Domain.Parks.ParkPricing>());
        parkItemRepository
            .Setup(repository => repository.GetCountsByCategoryForParkIdsAsync(
                It.Is<IReadOnlyCollection<string>>(parkIds => parkIds.SequenceEqual(new[] { "park-a", "park-b", "park-c" })),
                true,
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Dictionary<string, IReadOnlyDictionary<ParkItemCategory, int>>(StringComparer.Ordinal));
        parkItemRepository
            .Setup(repository => repository.GetCountsByCategoryForParkIdsAsync(
                It.Is<IReadOnlyCollection<string>>(parkIds => parkIds.SequenceEqual(new[] { "park-a", "park-b", "park-c" })),
                true,
                ClosedEntityFilter.All,
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Dictionary<string, IReadOnlyDictionary<ParkItemCategory, int>>(StringComparer.Ordinal));
        parkItemRepository
            .Setup(repository => repository.GetByParkIdsAsync(
                It.Is<IReadOnlyCollection<string>>(parkIds => parkIds.SequenceEqual(new[] { "park-a", "park-b", "park-c" })),
                true,
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkItem>());

        GetParksPageQueryHandler handler = new GetParksPageQueryHandler(
            parkRepository.Object,
            parkItemRepository.Object,
            openingHoursRepository.Object,
            new ParkOpeningHoursAdminStatusResolver(),
            new PagedQueryValidator(),
            null,
            null,
            null,
            pricingRepository.Object);

        ApplicationResult<PagedResult<ParkListResult>> result = await handler.HandleAsync(
            new GetParksPageQuery(
                new PagedQuery(1, 2),
                IncludeHidden: true,
                ClosedFilter: ClosedEntityFilter.All,
                SortField: ParkAdminSortField.ParkItemsVisibleCount,
                SortDescending: true));

        Assert.True(result.IsSuccess);
        PagedResult<ParkListResult> page = Assert.IsType<PagedResult<ParkListResult>>(result.Value);
        Assert.Equal(new List<string> { "park-b", "park-a" }, page.Items.Select(static item => item.Park.Id ?? string.Empty).ToList());
        Assert.Equal(new List<int> { 4, 2 }, page.Items.Select(static item => item.ParkItemsVisibleCount ?? 0).ToList());
        Assert.Equal(3, page.TotalItems);

        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        openingHoursRepository.VerifyAll();
        pricingRepository.VerifyAll();
    }

    [Fact]
    public async Task HandleAsync_PublicPage_LoadsRepresentativePublishedPhotoPerPark()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkOpeningHoursRepository> openingHoursRepository = new Mock<IParkOpeningHoursRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);
        List<Park> parks = new List<Park> { CreatePark("park-a", "Alpha"), CreatePark("park-b", "Beta") };
        parkRepository
            .Setup(repository => repository.GetPageAsync(
                1, 12, false, null, null, null, null, null,
                ClosedEntityFilter.OpenOnly, It.IsAny<CancellationToken>(),
                ParkAdminSortField.Default, false, null))
            .ReturnsAsync(new PagedResult<Park>(parks, 1, 12, 2));
        imageRepository
            .Setup(repository => repository.GetMainImageIdsByOwnersAsync(
                ImageOwnerType.Park,
                It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "park-a", "park-b" })),
                ImageCategory.Park, true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Dictionary<string, string> { ["park-a"] = "photo-a" });
        parkItemRepository
            .Setup(repository => repository.GetCountsByCategoryForParkIdsAsync(
                It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "park-a", "park-b" })),
                false,
                ClosedEntityFilter.OpenOnly,
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Dictionary<string, IReadOnlyDictionary<ParkItemCategory, int>>(StringComparer.Ordinal));

        GetParksPageQueryHandler handler = new GetParksPageQueryHandler(
            parkRepository.Object,
            parkItemRepository.Object,
            openingHoursRepository.Object,
            new ParkOpeningHoursAdminStatusResolver(),
            new PagedQueryValidator(),
            null,
            imageRepository.Object);

        ApplicationResult<PagedResult<ParkListResult>> result = await handler.HandleAsync(
            new GetParksPageQuery(new PagedQuery(1, 12)));

        Assert.True(result.IsSuccess);
        Assert.Equal("photo-a", result.Value!.Items.First().PhotoImageId);
        Assert.Null(result.Value.Items.Last().PhotoImageId);
        Assert.Null(result.Value.Items.First().ParkItemsTotalCount);
        Assert.Null(result.Value.Items.First().CountsByCategory);
        parkRepository.VerifyAll();
        imageRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        openingHoursRepository.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task HandleAsync_PublicPage_ShouldPopulateCountsByCategoryWithOneBatchedCall()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IParkOpeningHoursRepository> openingHoursRepository = new Mock<IParkOpeningHoursRepository>(MockBehavior.Strict);
        List<Park> parks = new List<Park> { CreatePark("park-a", "Alpha"), CreatePark("park-b", "Beta") };
        parkRepository
            .Setup(repository => repository.GetPageAsync(
                1, 12, false, null, null, null, null, null,
                ClosedEntityFilter.OpenOnly, It.IsAny<CancellationToken>(),
                ParkAdminSortField.Default, false, null))
            .ReturnsAsync(new PagedResult<Park>(parks, 1, 12, 2));
        parkItemRepository
            .Setup(repository => repository.GetCountsByCategoryForParkIdsAsync(
                It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "park-a", "park-b" })),
                false,
                ClosedEntityFilter.OpenOnly,
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Dictionary<string, IReadOnlyDictionary<ParkItemCategory, int>>(StringComparer.Ordinal)
            {
                ["park-a"] = new Dictionary<ParkItemCategory, int>
                {
                    [ParkItemCategory.Attraction] = 26,
                    [ParkItemCategory.Restaurant] = 5,
                    [ParkItemCategory.Service] = 3,
                },
            });

        GetParksPageQueryHandler handler = new GetParksPageQueryHandler(
            parkRepository.Object,
            parkItemRepository.Object,
            openingHoursRepository.Object,
            new ParkOpeningHoursAdminStatusResolver(),
            new PagedQueryValidator());

        ApplicationResult<PagedResult<ParkListResult>> result = await handler.HandleAsync(
            new GetParksPageQuery(new PagedQuery(1, 12)));

        Assert.True(result.IsSuccess);
        ParkListResult first = result.Value!.Items.First();
        Assert.NotNull(first.CountsByCategory);
        Assert.Equal(26, first.CountsByCategory![ParkItemCategory.Attraction]);
        Assert.Equal(5, first.CountsByCategory[ParkItemCategory.Restaurant]);
        Assert.Equal(3, first.CountsByCategory[ParkItemCategory.Service]);
        Assert.Null(result.Value.Items.Last().CountsByCategory);
        parkItemRepository.Verify(
            repository => repository.GetCountsByCategoryForParkIdsAsync(
                It.IsAny<IReadOnlyCollection<string>>(),
                It.IsAny<bool>(),
                It.IsAny<ClosedEntityFilter>(),
                It.IsAny<CancellationToken>()),
            Times.Once);
        parkRepository.VerifyAll();
        parkItemRepository.VerifyAll();
        openingHoursRepository.VerifyNoOtherCalls();
    }

    private static Park CreatePark(string id, string name)
    {
        return new Park
        {
            Id = id,
            Name = name,
            IsVisible = true,
            AdminReviewStatus = AdminReviewStatus.Validated,
        };
    }
}
