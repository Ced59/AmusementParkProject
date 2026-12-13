using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackEvictionServiceTests
{
    [Fact]
    public async Task NoReaderFenceMeansNoMutationOrInventory()
    {
        Mock<IOfflinePackMaintenanceFence> fence = new(MockBehavior.Strict);
        fence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync((IAsyncDisposable?)null);
        OfflinePackEvictionService service = new(fence.Object,
            new Mock<IOfflinePackGenerationLock>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackCleanupInventory>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackEvictionPermissionReader>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackEvictionStore>(MockBehavior.Strict).Object);
        Assert.False(await service.TryDetachOneAsync(CancellationToken.None));
    }

    [Fact]
    public async Task NoPermissionMeansNoInventoryOrDetachAndReleasesFences()
    {
        Mock<IOfflinePackMaintenanceFence> fence = new(MockBehavior.Strict);
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        OfflinePackTestLockHandle reader = new();
        OfflinePackTestLockHandle writer = new();
        fence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync(reader);
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(writer);
        Mock<IOfflinePackEvictionPermissionReader> policy = new(MockBehavior.Strict);
        policy.Setup(x => x.ReadPermittedAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(new HashSet<OfflinePackBuildRequest>());
        OfflinePackEvictionService service = new(fence.Object, mutex.Object,
            new Mock<IOfflinePackCleanupInventory>(MockBehavior.Strict).Object, policy.Object,
            new Mock<IOfflinePackEvictionStore>(MockBehavior.Strict).Object);
        Assert.False(await service.TryDetachOneAsync(CancellationToken.None));
        Assert.Equal(1, reader.DisposeCount);
        Assert.Equal(1, writer.DisposeCount);
    }
}
