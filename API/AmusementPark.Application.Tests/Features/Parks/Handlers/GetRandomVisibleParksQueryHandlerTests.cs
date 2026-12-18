using AmusementPark.Application.Common.Requests;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.Parks.Handlers;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.Parks.Queries;
using AmusementPark.Application.Features.Parks.Results;
using AmusementPark.Core.Domain.Images;
using AmusementPark.Core.Domain.Parks;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.Parks.Handlers;

public sealed class GetRandomVisibleParksQueryHandlerTests
{
    [Fact]
    public async Task HandleAsync_EnrichesParksWithPublishedParkPhotoAndNullFallback()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Mock<IImageRepository> imageRepository = new Mock<IImageRepository>(MockBehavior.Strict);
        Park parkWithPhoto = new Park { Id = "park-photo", Name = "Park with photo", IsVisible = true };
        Park parkWithoutPhoto = new Park { Id = "park-logo-only", Name = "Park without photo", IsVisible = true };
        IReadOnlyCollection<Park> parks = new[] { parkWithPhoto, parkWithoutPhoto };

        parkRepository
            .Setup(repository => repository.GetRandomVisibleAsync(4, ClosedEntityFilter.OpenOnly, It.IsAny<CancellationToken>()))
            .ReturnsAsync(parks);
        imageRepository
            .Setup(repository => repository.GetMainImageIdsByOwnersAsync(
                ImageOwnerType.Park,
                It.Is<IReadOnlyCollection<string>>(ids => ids.SequenceEqual(new[] { "park-photo", "park-logo-only" })),
                ImageCategory.Park,
                true,
                It.IsAny<CancellationToken>()))
            .ReturnsAsync(new Dictionary<string, string> { ["park-photo"] = "published-photo" });

        GetRandomVisibleParksQueryHandler handler = new GetRandomVisibleParksQueryHandler(
            parkRepository.Object,
            imageRepository.Object);

        ApplicationResult<IReadOnlyCollection<ParkListResult>> result = await handler.HandleAsync(
            new GetRandomVisibleParksQuery(4, ClosedEntityFilter.OpenOnly));

        Assert.True(result.IsSuccess);
        Assert.Equal(new[] { "park-photo", "park-logo-only" }, result.Value!.Select(static item => item.Park.Id));
        Assert.Equal("published-photo", result.Value!.First().PhotoImageId);
        Assert.Null(result.Value!.Last().PhotoImageId);
        parkRepository.VerifyAll();
        imageRepository.VerifyAll();
    }

    [Fact]
    public async Task HandleAsync_WithoutImageRepositoryKeepsNullPhoto()
    {
        Mock<IParkRepository> parkRepository = new Mock<IParkRepository>(MockBehavior.Strict);
        Park park = new Park { Id = "park-1", Name = "Park", IsVisible = true };

        parkRepository
            .Setup(repository => repository.GetRandomVisibleAsync(4, ClosedEntityFilter.OpenOnly, It.IsAny<CancellationToken>()))
            .ReturnsAsync(new[] { park });

        GetRandomVisibleParksQueryHandler handler = new GetRandomVisibleParksQueryHandler(parkRepository.Object);

        ApplicationResult<IReadOnlyCollection<ParkListResult>> result = await handler.HandleAsync(
            new GetRandomVisibleParksQuery(0, ClosedEntityFilter.OpenOnly));

        Assert.True(result.IsSuccess);
        Assert.Null(result.Value!.Single().PhotoImageId);
        parkRepository.VerifyAll();
    }
}
