using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.ParkZones.Handlers;
using AmusementPark.Application.Features.ParkZones.Ports;
using AmusementPark.Application.Features.ParkZones.Queries;
using AmusementPark.Application.Features.ParkZones.Results;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.ParkZones.Handlers;

public sealed class GetParkZonesByParkIdQueryHandlerTests
{
    [Fact]
    public async Task HandleAsync_WhenParkDoesNotExist_ShouldReturnFailure()
    {
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);

        parkRepository
            .Setup(repository => repository.GetByIdAsync("park-1", false, It.IsAny<CancellationToken>()))
            .ReturnsAsync((Park?)null);

        GetParkZonesByParkIdQueryHandler handler = new GetParkZonesByParkIdQueryHandler(parkZoneRepository.Object, parkRepository.Object, parkItemRepository.Object, imageRepository.Object);

        ApplicationResult<IReadOnlyCollection<ParkZoneListResult>> result = await handler.HandleAsync(new GetParkZonesByParkIdQuery("park-1"));

        Assert.False(result.IsSuccess);
    }

    [Fact]
    public async Task HandleAsync_WhenZonesHaveItemsWithPhotos_ShouldReturnFirstAlphabeticalItemPhotoPerZone()
    {
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);

        ParkZone firstZone = new ParkZone { Id = "zone-1", ParkId = "park-1", Name = "Zone 1" };
        ParkZone secondZone = new ParkZone { Id = "zone-2", ParkId = "park-1", Name = "Zone 2" };

        parkRepository
            .Setup(repository => repository.GetByIdAsync("park-1", false, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Park { Id = "park-1" });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { firstZone, secondZone });
        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", false, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[]
            {
                new ParkItem { Id = "item-z", ParkId = "park-1", ZoneId = "zone-1", Name = "Zebra ride", IsVisible = true },
                new ParkItem { Id = "item-a", ParkId = "park-1", ZoneId = "zone-1", Name = "Alpha coaster", IsVisible = true },
                new ParkItem { Id = "item-m", ParkId = "park-1", ZoneId = "zone-1", Name = "Middle shop", IsVisible = true },
                new ParkItem { Id = "item-b", ParkId = "park-1", ZoneId = "zone-2", Name = "Beta show", IsVisible = true },
                new ParkItem { Id = "item-hidden", ParkId = "park-1", ZoneId = "zone-2", Name = "Aaa hidden", IsVisible = false },
                new ParkItem { Id = "item-zoneless", ParkId = "park-1", ZoneId = null, Name = "Aaa zoneless", IsVisible = true },
            });
        imageRepository
            .Setup(repository => repository.GetMainImageIdsByOwnersAsync(
                ImageOwnerType.ParkItem,
                It.Is<IReadOnlyCollection<string>>(ownerIds => ownerIds.OrderBy(id => id, StringComparer.Ordinal).SequenceEqual(new[] { "item-a", "item-b", "item-m", "item-z" })),
                ImageCategory.ParkItem,
                true,
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Dictionary<string, string>
            {
                ["item-z"] = "image-z",
                ["item-m"] = "image-m",
                ["item-b"] = "image-b",
            });

        GetParkZonesByParkIdQueryHandler handler = new GetParkZonesByParkIdQueryHandler(parkZoneRepository.Object, parkRepository.Object, parkItemRepository.Object, imageRepository.Object);

        ApplicationResult<IReadOnlyCollection<ParkZoneListResult>> result = await handler.HandleAsync(new GetParkZonesByParkIdQuery("park-1"));

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        List<ParkZoneListResult> results = result.Value.ToList();
        Assert.Equal(2, results.Count);
        // Alpha coaster has no photo: the representative photo falls to the next
        // alphabetical item with a published photo (Middle shop), never a logo.
        Assert.Equal("image-m", results[0].PhotoImageId);
        Assert.Equal("image-b", results[1].PhotoImageId);
    }

    [Fact]
    public async Task HandleAsync_WhenZoneHasNoItemPhoto_ShouldReturnNullPhoto()
    {
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);

        ParkZone zone = new ParkZone { Id = "zone-1", ParkId = "park-1", Name = "Zone 1" };

        parkRepository
            .Setup(repository => repository.GetByIdAsync("park-1", false, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Park { Id = "park-1" });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { zone });
        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", false, It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkItem>());
        imageRepository
            .Setup(repository => repository.GetMainImageIdsByOwnersAsync(
                ImageOwnerType.ParkItem,
                It.IsAny<IReadOnlyCollection<string>>(),
                ImageCategory.ParkItem,
                true,
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Dictionary<string, string>());

        GetParkZonesByParkIdQueryHandler handler = new GetParkZonesByParkIdQueryHandler(parkZoneRepository.Object, parkRepository.Object, parkItemRepository.Object, imageRepository.Object);

        ApplicationResult<IReadOnlyCollection<ParkZoneListResult>> result = await handler.HandleAsync(new GetParkZonesByParkIdQuery("park-1"));

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        ParkZoneListResult single = Assert.Single(result.Value);
        Assert.Null(single.PhotoImageId);
    }

    [Fact]
    public async Task HandleAsync_WhenParkHasNoZone_ShouldReturnEmptyCollection()
    {
        Mock<IParkZoneRepository> parkZoneRepository = new Mock<IParkZoneRepository>(MockBehavior.Strict);
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IParkItemRepository> parkItemRepository = new Mock<IParkItemRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);

        parkRepository
            .Setup(repository => repository.GetByIdAsync("park-1", false, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Park { Id = "park-1" });
        parkZoneRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkZone>());
        parkItemRepository
            .Setup(repository => repository.GetByParkIdAsync("park-1", false, It.IsAny<CancellationToken>()))
            .ReturnsAsync(Array.Empty<ParkItem>());

        GetParkZonesByParkIdQueryHandler handler = new GetParkZonesByParkIdQueryHandler(parkZoneRepository.Object, parkRepository.Object, parkItemRepository.Object, imageRepository.Object);

        ApplicationResult<IReadOnlyCollection<ParkZoneListResult>> result = await handler.HandleAsync(new GetParkZonesByParkIdQuery("park-1"));

        Assert.True(result.IsSuccess);
        Assert.NotNull(result.Value);
        Assert.Empty(result.Value);
    }
}
