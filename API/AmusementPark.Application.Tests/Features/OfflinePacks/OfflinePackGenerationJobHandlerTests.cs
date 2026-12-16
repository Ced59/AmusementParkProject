using System.Security.Cryptography;
using System.Text.Json;
using AmusementPark.Application.Features.BackgroundJobs.Models;
using AmusementPark.Application.Features.OfflinePacks.Models;
using AmusementPark.Application.Features.OfflinePacks.Ports;
using AmusementPark.Application.Features.OfflinePacks.Services;
using Apf.Mobile.PackContracts;
using Moq;
using Xunit;

namespace AmusementPark.Application.Tests.Features.OfflinePacks;

public sealed class OfflinePackGenerationJobHandlerTests
{
    [Fact]
    public async Task Disabled_DoesNotTouchDependencies()
    {
        Mock<IOfflinePackSource> source = new Mock<IOfflinePackSource>(MockBehavior.Strict);
        Mock<IOfflinePackSigner> signer = new Mock<IOfflinePackSigner>(MockBehavior.Strict);
        Mock<IOfflinePackTrustProvider> trust = new Mock<IOfflinePackTrustProvider>(MockBehavior.Strict);
        Mock<IOfflinePackObjectStore> store = new Mock<IOfflinePackObjectStore>(MockBehavior.Strict);
        Mock<IOfflinePackPublicationStore> publications = new Mock<IOfflinePackPublicationStore>(MockBehavior.Strict);
        OfflinePackGenerationJobHandler handler = new OfflinePackGenerationJobHandler(new(), source.Object, new(), signer.Object,
            trust.Object, store.Object, publications.Object, new Mock<IOfflinePackAdmissionLedger>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackGenerationLock>(MockBehavior.Strict).Object);
        DurableBackgroundJobHandlerResult result = await handler.HandleAsync(Context(Request()), CancellationToken.None);
        Assert.Equal("pack_disabled", result.ErrorCode);
        Assert.Equal(1, handler.Definition.MaximumConcurrency);
        Assert.Equal(DurableBackgroundJobWorkload.Heavy, handler.Definition.Workload);
    }

    [Theory]
    [InlineData(true, false, false, false, false, false)]
    [InlineData(false, false, false, false, false, false)]
    [InlineData(true, true, false, false, false, false)]
    [InlineData(true, false, true, false, false, false)]
    [InlineData(true, false, false, true, false, false)]
    [InlineData(true, true, false, true, false, false)]
    [InlineData(true, false, false, true, true, false)]
    [InlineData(true, false, false, false, false, true)]
    public async Task CommitOnlyAfterSignedObjectsAndCurrentSource(bool current, bool failSecondObject, bool alreadyCommitted, bool extended, bool revokeDuringUpload, bool failCommit)
    {
        OfflinePackBuildInput input = OfflinePackBuilderTests.Fixture() with
        { ProjectionSha256 = new string('a', 64), ApprovalStamp = new string('b', 64) };
        if (extended)
        {
            input = input with { Projection = OfflinePackProjectionCodecTests.Fixture() with { Park = input.Park } };
        }
        OfflinePackBuildRequest request = Request();
        using ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
        PackTrustedKey entry = new PackTrustedKey("test-key", key.ExportSubjectPublicKeyInfo(),
            input.ValidationContext.NowUtc.AddDays(-1), input.ValidationContext.NowUtc.AddDays(1));
        PackTrustSnapshot snapshot = new PackTrustSnapshot(new[] { entry }, Array.Empty<string>(), entry.NotAfterUtc);
        Mock<IOfflinePackSource> source = new Mock<IOfflinePackSource>();
        Mock<IOfflinePackSigner> signer = new Mock<IOfflinePackSigner>();
        Mock<IOfflinePackTrustProvider> trust = new Mock<IOfflinePackTrustProvider>();
        Mock<IOfflinePackObjectStore> store = new Mock<IOfflinePackObjectStore>();
        Mock<IOfflinePackPublicationStore> publications = new Mock<IOfflinePackPublicationStore>();
        List<string> events = new List<string>();
        publications.Setup(x => x.IsCommittedAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(alreadyCommitted);
        source.Setup(x => x.LoadAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(input);
        source.Setup(x => x.RevalidateAsync(request, It.IsAny<string?>(), It.IsAny<PackManifestV1>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync(() => { events.Add("current"); return current ? input.ValidationContext : null; });
        signer.Setup(x => x.SignAsync(It.IsAny<ReadOnlyMemory<byte>>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync((ReadOnlyMemory<byte> payload, CancellationToken _) => new PackEnvelopeV1
            {
                KeyId = entry.Id, Algorithm = "ES256-P1363", PayloadBase64Url = PackContractReader.EncodeBase64Url(payload.Span),
                SignatureBase64Url = PackContractReader.EncodeBase64Url(key.SignData(payload.ToArray(),
                    HashAlgorithmName.SHA256, DSASignatureFormat.IeeeP1363FixedFieldConcatenation))
            });
        trust.SetupSequence(x => x.GetAsync(It.IsAny<CancellationToken>()))
            .ReturnsAsync(snapshot).ReturnsAsync(revokeDuringUpload
                ? new PackTrustSnapshot(new[] { entry }, new[] { entry.Id }, entry.NotAfterUtc) : snapshot);
        store.Setup(x => x.PutVerifiedAsync(It.IsAny<ReadOnlyMemory<byte>>(), It.IsAny<string>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync((ReadOnlyMemory<byte> bytes, string mime, CancellationToken _) =>
            {
                events.Add(mime);
                if (failSecondObject && mime == "application/json")
                {
                    throw new IOException("synthetic outage");
                }
                string hash = Convert.ToHexString(SHA256.HashData(bytes.Span)).ToLowerInvariant();
                return new OfflinePackObjectReference("v1/sha256/" + hash[..2] + "/" + hash, hash, bytes.Length);
            });
        publications.Setup(x => x.TryCommitAsync(It.IsAny<OfflinePackPublication>(), It.IsAny<CancellationToken>()))
            .ReturnsAsync((OfflinePackPublication publication, CancellationToken _) =>
            {
                if (failCommit)
                {
                    throw new IOException("synthetic commit outage");
                }
                Assert.Equal(input.ProjectionSha256, publication.ProjectionSha256);
                Assert.Equal(input.ApprovalStamp, publication.ApprovalStamp);
                events.Add("commit");
                return true;
            });
        Mock<IOfflinePackAdmissionLedger> admission = new Mock<IOfflinePackAdmissionLedger>();
        admission.Setup(x => x.IsReservedAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(!alreadyCommitted);
        admission.Setup(x => x.ReleaseCommittedAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(true);
        Mock<IOfflinePackGenerationLock> mutex = new Mock<IOfflinePackGenerationLock>();
        OfflinePackTestLockHandle handle = new OfflinePackTestLockHandle();
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(handle);
        OfflinePackGenerationJobHandler handler = new OfflinePackGenerationJobHandler(new(true), source.Object, new(), signer.Object,
            trust.Object, store.Object, publications.Object, admission.Object, mutex.Object);
        if (failSecondObject || failCommit)
        {
            await Assert.ThrowsAsync<IOException>(() => handler.HandleAsync(Context(request), CancellationToken.None));
            // A commit failure happens after source revalidation, unlike an upload failure.
            Assert.Equal(
                Enumerable.Repeat("application/gzip", extended ? 4 : 1)
                    .Concat(failCommit ? new[] { "application/json", "current" } : new[] { "application/json" }),
                events);
        }
        else
        {
            DurableBackgroundJobHandlerResult result = await handler.HandleAsync(Context(request), CancellationToken.None);
            if (alreadyCommitted)
            {
                Assert.Equal(DurableBackgroundJobHandlerOutcome.Succeeded, result.Outcome);
                Assert.Empty(events);
                source.Verify(x => x.LoadAsync(It.IsAny<OfflinePackBuildRequest>(), It.IsAny<CancellationToken>()), Times.Never);
            }
            else if (!current)
            {
                Assert.Equal("pack_source_changed", result.ErrorCode);
                Assert.Equal(new[] { "application/gzip", "application/json", "current" }, events);
            }
            else if (revokeDuringUpload)
            {
                Assert.NotEqual(DurableBackgroundJobHandlerOutcome.Succeeded, result.Outcome);
                Assert.DoesNotContain("commit", events);
            }
            else
            {
                Assert.Equal(DurableBackgroundJobHandlerOutcome.Succeeded, result.Outcome);
                Assert.Equal(Enumerable.Repeat("application/gzip", extended ? 4 : 1).Concat(new[] { "application/json", "current", "commit" }), events);
            }
        }
        // An uncertain dispatched mutation retains the writer mutex until operator
        // recovery, so orphan cleanup can never run alongside it.
        Assert.Equal(failSecondObject || failCommit ? 0 : 1, handle.DisposeCount);
        admission.Verify(x => x.ReleaseCommittedAsync(request, It.IsAny<CancellationToken>()),
            alreadyCommitted || current && !failSecondObject && !failCommit && !revokeDuringUpload ? Times.Once() : Times.Never());
        publications.Verify(x => x.TryCommitAsync(It.IsAny<OfflinePackPublication>(), It.IsAny<CancellationToken>()),
            current && !failSecondObject && !alreadyCommitted && !revokeDuringUpload ? Times.Once() : Times.Never());
    }

    [Fact]
    public async Task BusyGlobalLockNeverLoadsOrWritesPack()
    {
        OfflinePackBuildRequest request = Request();
        Mock<IOfflinePackAdmissionLedger> admission = new Mock<IOfflinePackAdmissionLedger>();
        admission.Setup(x => x.IsReservedAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(true);
        Mock<IOfflinePackGenerationLock> mutex = new Mock<IOfflinePackGenerationLock>();
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync((IAsyncDisposable?)null);
        OfflinePackGenerationJobHandler handler = new OfflinePackGenerationJobHandler(new(true),
            new Mock<IOfflinePackSource>(MockBehavior.Strict).Object, new(),
            new Mock<IOfflinePackSigner>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackTrustProvider>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackObjectStore>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackPublicationStore>(MockBehavior.Strict).Object, admission.Object, mutex.Object);
        DurableBackgroundJobHandlerResult result = await handler.HandleAsync(Context(request), CancellationToken.None);
        Assert.Equal("pack_generation_busy", result.ErrorCode);
    }

    [Theory]
    [InlineData(true)]
    [InlineData(false)]
    public async Task CommittedReplayWithoutReservationNeverRegenerates(bool releaseSucceeds)
    {
        OfflinePackBuildRequest request = Request();
        Mock<IOfflinePackAdmissionLedger> admission = new(MockBehavior.Strict);
        admission.Setup(x => x.ReleaseCommittedAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(releaseSucceeds);
        Mock<IOfflinePackPublicationStore> publications = new(MockBehavior.Strict);
        publications.Setup(x => x.IsCommittedAsync(request, It.IsAny<CancellationToken>())).ReturnsAsync(true);
        Mock<IOfflinePackGenerationLock> mutex = new(MockBehavior.Strict);
        OfflinePackTestLockHandle handle = new();
        mutex.Setup(x => x.TryAcquireAsync(It.IsAny<CancellationToken>())).ReturnsAsync(handle);
        OfflinePackGenerationJobHandler handler = new(new(true),
            new Mock<IOfflinePackSource>(MockBehavior.Strict).Object, new(),
            new Mock<IOfflinePackSigner>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackTrustProvider>(MockBehavior.Strict).Object,
            new Mock<IOfflinePackObjectStore>(MockBehavior.Strict).Object, publications.Object, admission.Object, mutex.Object);
        if (releaseSucceeds)
        {
            Assert.Equal(DurableBackgroundJobHandlerOutcome.Succeeded,
                (await handler.HandleAsync(Context(request), CancellationToken.None)).Outcome);
        }
        else
        {
            await Assert.ThrowsAsync<InvalidOperationException>(() => handler.HandleAsync(Context(request), CancellationToken.None));
        }
        Assert.Equal(1, handle.DisposeCount);
        admission.Verify(x => x.ReleaseCommittedAsync(request, It.IsAny<CancellationToken>()), Times.Once);
        admission.VerifyNoOtherCalls();
    }

    [Fact]
    public async Task CancellationDuringObjectWriteRetainsMutexAndNeverCommits()
    {
        OfflinePackBuildRequest request = Request();
        OfflinePackBuildInput input = OfflinePackBuilderTests.Fixture() with
        { ProjectionSha256 = new string('a', 64), ApprovalStamp = new string('b', 64) };
        using ECDsa key = ECDsa.Create(ECCurve.NamedCurves.nistP256);
        PackTrustedKey entry = new PackTrustedKey("fixture-key", key.ExportSubjectPublicKeyInfo(),
            input.ValidationContext.NowUtc.AddDays(-1), input.ValidationContext.NowUtc.AddDays(1));
        PackTrustSnapshot snapshot = new PackTrustSnapshot(new[] { entry }, Array.Empty<string>(), entry.NotAfterUtc);
        using CancellationTokenSource cancellation = new CancellationTokenSource();
        CancellationToken token = cancellation.Token;
        Mock<IOfflinePackSource> source = new Mock<IOfflinePackSource>(MockBehavior.Strict);
        source.Setup(x => x.LoadAsync(request, token)).ReturnsAsync(input);
        Mock<IOfflinePackSigner> signer = new Mock<IOfflinePackSigner>();
        signer.Setup(x => x.SignAsync(It.IsAny<ReadOnlyMemory<byte>>(), token))
            .ReturnsAsync((ReadOnlyMemory<byte> payload, CancellationToken _) => new PackEnvelopeV1
            {
                KeyId = entry.Id, Algorithm = "ES256-P1363",
                PayloadBase64Url = PackContractReader.EncodeBase64Url(payload.Span),
                SignatureBase64Url = PackContractReader.EncodeBase64Url(key.SignData(payload.ToArray(),
                    HashAlgorithmName.SHA256, DSASignatureFormat.IeeeP1363FixedFieldConcatenation))
            });
        Mock<IOfflinePackTrustProvider> trust = new Mock<IOfflinePackTrustProvider>();
        trust.Setup(x => x.GetAsync(token)).ReturnsAsync(snapshot);
        Mock<IOfflinePackObjectStore> store = new Mock<IOfflinePackObjectStore>(MockBehavior.Strict);
        store.Setup(x => x.PutVerifiedAsync(It.IsAny<ReadOnlyMemory<byte>>(), "application/gzip", token))
            .Returns((ReadOnlyMemory<byte> _, string _, CancellationToken ct) =>
            {
                cancellation.Cancel();
                return Task.FromCanceled<OfflinePackObjectReference>(ct);
            });
        Mock<IOfflinePackPublicationStore> publications = new Mock<IOfflinePackPublicationStore>(MockBehavior.Strict);
        publications.Setup(x => x.IsCommittedAsync(request, token)).ReturnsAsync(false);
        Mock<IOfflinePackAdmissionLedger> admission = new Mock<IOfflinePackAdmissionLedger>();
        admission.Setup(x => x.IsReservedAsync(request, token)).ReturnsAsync(true);
        Mock<IOfflinePackGenerationLock> mutex = new Mock<IOfflinePackGenerationLock>();
        OfflinePackTestLockHandle handle = new OfflinePackTestLockHandle();
        mutex.Setup(x => x.TryAcquireAsync(token)).ReturnsAsync(handle);
        OfflinePackGenerationJobHandler handler = new OfflinePackGenerationJobHandler(new(true), source.Object, new(), signer.Object,
            trust.Object, store.Object, publications.Object, admission.Object, mutex.Object);

        await Assert.ThrowsAnyAsync<OperationCanceledException>(() => handler.HandleAsync(Context(request), token));
        Assert.Equal(0, handle.DisposeCount);
        publications.Verify(x => x.TryCommitAsync(It.IsAny<OfflinePackPublication>(), It.IsAny<CancellationToken>()), Times.Never());
        store.Verify(x => x.PutVerifiedAsync(It.IsAny<ReadOnlyMemory<byte>>(), "application/json", It.IsAny<CancellationToken>()), Times.Never());
    }

    private static OfflinePackBuildRequest Request() => new("fixture-park", "fixture-r1", 1, "fr", "essential");
    private static DurableBackgroundJobExecutionContext Context(OfflinePackBuildRequest request) =>
        new("fixture-job", 1, JsonSerializer.SerializeToElement(request), null, 1, null);
}
