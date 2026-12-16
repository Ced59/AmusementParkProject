using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackCleanupServiceTests
{
    [Fact]
    public async Task UncertainDispatchRetainsWriterMutexUntilOperatorRecovery()
    {
        Mock<IOfflinePackMaintenanceFence> fence = new(MockBehavior.Strict);
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        OfflinePackTestLockHandle reader = new();
        OfflinePackTestLockHandle writer = new();
        fence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync(reader);
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(writer);
        OfflinePackStorageReservation item = new(new string('f', 64), 100);
        Mock<IOfflinePackCleanupInventory> inventory = new(MockBehavior.Strict);
        inventory.Setup(x => x.ReadPublicationsAsync(It.IsAny<CancellationToken>())).ReturnsAsync(Array.Empty<OfflinePackPublicationState>());
        inventory.Setup(x => x.ReadReservationsAsync(It.IsAny<CancellationToken>())).ReturnsAsync(new[] { item });
        Mock<IOfflinePackCleanupObjectStore> objects = new(MockBehavior.Strict);
        objects.Setup(x => x.ConfirmAbsentAfterDeleteAsync(item, It.IsAny<CancellationToken>()))
            .ThrowsAsync(new OfflinePackUncertainMutationException());
        OfflinePackCleanupService service = new(fence.Object, mutex.Object, inventory.Object, objects.Object);
        await Assert.ThrowsAsync<OfflinePackUncertainMutationException>(() => service.RunBatchAsync(CancellationToken.None));
        Assert.Equal(1, reader.DisposeCount);
        Assert.Equal(0, writer.DisposeCount);
        inventory.Verify(x => x.ReleaseAbsentAsync(item, It.IsAny<CancellationToken>()), Times.Never);
    }

    [Fact]
    public async Task NoReaderFenceMeansNoAccessToWritersOrStorage()
    {
        Mock<IOfflinePackMaintenanceFence> fence = new Mock<IOfflinePackMaintenanceFence>(MockBehavior.Strict);
        fence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync((IAsyncDisposable?)null);
        OfflinePackCleanupService service = new OfflinePackCleanupService(fence.Object,
            new Mock<IOfflinePackGenerationLock>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackCleanupInventory>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackCleanupObjectStore>(MockBehavior.Strict).Object);
        Assert.Null(await service.TryRunBatchAsync(CancellationToken.None));
    }

    [Fact]
    public async Task IncompletePublicationInventoryNeverTouchesStorageAndReleasesBothFences()
    {
        Mock<IOfflinePackMaintenanceFence> fence = new(MockBehavior.Strict);
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        OfflinePackTestLockHandle readerHandle = new();
        OfflinePackTestLockHandle writerHandle = new();
        fence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync(readerHandle);
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(writerHandle);
        Mock<IOfflinePackCleanupInventory> inventory = new(MockBehavior.Strict);
        inventory.Setup(x => x.ReadPublicationsAsync(It.IsAny<CancellationToken>()))
            .ThrowsAsync(new FormatException("fixture late cursor failure"));
        Mock<IOfflinePackCleanupObjectStore> objects = new(MockBehavior.Strict);
        OfflinePackCleanupService service = new(fence.Object, mutex.Object, inventory.Object, objects.Object);

        await Assert.ThrowsAsync<FormatException>(() => service.RunBatchAsync(CancellationToken.None));

        inventory.Verify(x => x.ReadReservationsAsync(It.IsAny<CancellationToken>()), Times.Never);
        inventory.Verify(x => x.ReleaseAbsentAsync(It.IsAny<OfflinePackStorageReservation>(), It.IsAny<CancellationToken>()), Times.Never);
        objects.VerifyNoOtherCalls();
        Assert.Equal(1, readerHandle.DisposeCount);
        Assert.Equal(1, writerHandle.DisposeCount);
    }

    [Fact]
    public async Task BusyWriterMutexNeverReadsInventoryOrTouchesStorage()
    {
        Mock<IOfflinePackMaintenanceFence> fence = new(MockBehavior.Strict);
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        OfflinePackTestLockHandle readerHandle = new();
        fence.Setup(x => x.TryEnterAsync(It.IsAny<CancellationToken>())).ReturnsAsync(readerHandle);
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync((IAsyncDisposable?)null);
        Mock<IOfflinePackCleanupInventory> inventory = new(MockBehavior.Strict);
        Mock<IOfflinePackCleanupObjectStore> objects = new(MockBehavior.Strict);
        OfflinePackCleanupService service = new(fence.Object, mutex.Object, inventory.Object, objects.Object);

        Assert.Equal(0, await service.RunBatchAsync(CancellationToken.None));

        inventory.VerifyNoOtherCalls();
        objects.VerifyNoOtherCalls();
        Assert.Equal(1, readerHandle.DisposeCount);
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
