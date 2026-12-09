using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackCleanupServiceTests
{
    [Fact]
    public async Task NoReaderFenceMeansNoAccessToWritersOrStorage()
    {
        Mock<IOfflinePackMaintenanceFence> fence = new Mock<IOfflinePackMaintenanceFence>(MockBehavior.Strict);
        fence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync((IAsyncDisposable?)null);
        OfflinePackCleanupService service = new OfflinePackCleanupService(fence.Object,
            new Mock<IOfflinePackGenerationLock>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackCleanupInventory>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackCleanupObjectStore>(MockBehavior.Strict).Object);
        Assert.Equal(0, await service.RunBatchAsync(CancellationToken.None));
    }

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public async Task ReleaseBudgetOnlyAfterConfirmedAbsence(bool fail)
    {
        Mock<IOfflinePackMaintenanceFence> fence = new Mock<IOfflinePackMaintenanceFence>();
        Mock<IOfflinePackGenerationLock> mutex = new Mock<IOfflinePackGenerationLock>();
        OfflinePackTestLockHandle readerHandle = new OfflinePackTestLockHandle();
        OfflinePackTestLockHandle writerHandle = new OfflinePackTestLockHandle();
        fence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync(readerHandle);
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(writerHandle);
        OfflinePackStorageReservation item = new OfflinePackStorageReservation(new string('a',64), 100);
        Mock<IOfflinePackCleanupInventory> inventory = new Mock<IOfflinePackCleanupInventory>();
        inventory.Setup(x => x.ReadPublicationsAsync(It.IsAny<CancellationToken>())).ReturnsAsync(Array.Empty<OfflinePackPublicationState>());
        inventory.Setup(x => x.ReadReservationsAsync(It.IsAny<CancellationToken>())).ReturnsAsync(new[] { item });
        Mock<IOfflinePackCleanupObjectStore> objects = new Mock<IOfflinePackCleanupObjectStore>();
        List<string> events = new List<string>();
        objects.Setup(x => x.ConfirmAbsentAfterDeleteAsync(item, It.IsAny<CancellationToken>())).Returns(() =>
        {
            events.Add("delete");
            return fail ? Task.FromException(new IOException("fixture")) : Task.CompletedTask;
        });
        inventory.Setup(x => x.ReleaseAbsentAsync(item, It.IsAny<CancellationToken>()))
            .ReturnsAsync(() => { events.Add("release"); return true; });
        OfflinePackCleanupService service = new OfflinePackCleanupService(fence.Object, mutex.Object, inventory.Object, objects.Object);
        if (fail)
        {
            await Assert.ThrowsAsync<IOException>(() => service.RunBatchAsync(CancellationToken.None));
        }
        else
        {
            Assert.Equal(1, await service.RunBatchAsync(CancellationToken.None));
        }
        Assert.Equal(fail ? new[] { "delete" } : new[] { "delete", "release" }, events);
        Assert.Equal(1, readerHandle.DisposeCount);
        Assert.Equal(1, writerHandle.DisposeCount);
    }
}
