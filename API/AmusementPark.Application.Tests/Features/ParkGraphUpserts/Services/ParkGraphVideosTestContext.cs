using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.Comments.Ports;
using AmusementPark.Application.Features.Images.Ports;
using AmusementPark.Application.Features.ParkGraphUpserts.Ports;
using AmusementPark.Application.Features.ParkGraphUpserts.Services;
using AmusementPark.Application.Features.ParkItems.Ports;
using AmusementPark.Application.Features.ParkZones.Ports;
using AmusementPark.Application.Features.Parks.Ports;
using AmusementPark.Application.Features.Search.Ports;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Application.Features.Videos.Commands;
using AmusementPark.Application.Features.Videos.Ports;
using AmusementPark.Core.Domain.Videos;
using Moq;

namespace AmusementPark.Application.Tests.Features.ParkGraphUpserts.Services;

internal sealed class ParkGraphVideosTestContext
{
    public ParkGraphVideosTestContext(
        ParkGraphUpsertProcessor processor,
        Mock<IParkRepository> parkRepository,
        Mock<IParkItemRepository> parkItemRepository,
        Mock<IParkZoneRepository> parkZoneRepository,
        Mock<IImageRepository> imageRepository,
        Mock<ICommentRepository> commentRepository,
        Mock<IVideoRepository> videoRepository,
        Mock<ICommandHandler<CreateVideoCommand, ApplicationResult<Video>>> createVideoHandler,
        Mock<ICommandHandler<UpdateVideoCommand, ApplicationResult<Video>>> updateVideoHandler,
        Mock<ICommandHandler<DeleteVideoCommand, ApplicationResult>> deleteVideoHandler,
        Mock<ISearchProjectionWriter> searchProjectionWriter,
        Mock<IParkGraphUpsertHistoryRepository> historyRepository,
        Mock<IPublicSeoUpdateNotifier> publicSeoUpdateNotifier)
    {
        this.Processor = processor;
        this.ParkRepository = parkRepository;
        this.ParkItemRepository = parkItemRepository;
        this.ParkZoneRepository = parkZoneRepository;
        this.ImageRepository = imageRepository;
        this.CommentRepository = commentRepository;
        this.VideoRepository = videoRepository;
        this.CreateVideoHandler = createVideoHandler;
        this.UpdateVideoHandler = updateVideoHandler;
        this.DeleteVideoHandler = deleteVideoHandler;
        this.SearchProjectionWriter = searchProjectionWriter;
        this.HistoryRepository = historyRepository;
        this.PublicSeoUpdateNotifier = publicSeoUpdateNotifier;
    }

    public ParkGraphUpsertProcessor Processor { get; }

    public Mock<IParkRepository> ParkRepository { get; }

    public Mock<IParkItemRepository> ParkItemRepository { get; }

    public Mock<IParkZoneRepository> ParkZoneRepository { get; }

    public Mock<IImageRepository> ImageRepository { get; }

    public Mock<ICommentRepository> CommentRepository { get; }

    public Mock<IVideoRepository> VideoRepository { get; }

    public Mock<ICommandHandler<CreateVideoCommand, ApplicationResult<Video>>> CreateVideoHandler { get; }

    public Mock<ICommandHandler<UpdateVideoCommand, ApplicationResult<Video>>> UpdateVideoHandler { get; }

    public Mock<ICommandHandler<DeleteVideoCommand, ApplicationResult>> DeleteVideoHandler { get; }

    public Mock<ISearchProjectionWriter> SearchProjectionWriter { get; }

    public Mock<IParkGraphUpsertHistoryRepository> HistoryRepository { get; }

    public Mock<IPublicSeoUpdateNotifier> PublicSeoUpdateNotifier { get; }

    public void VerifyAll()
    {
        this.ParkRepository.VerifyAll();
        this.ParkItemRepository.VerifyAll();
        this.ParkZoneRepository.VerifyAll();
        this.ImageRepository.VerifyAll();
        this.CommentRepository.VerifyAll();
        this.VideoRepository.VerifyAll();
        this.CreateVideoHandler.VerifyAll();
        this.UpdateVideoHandler.VerifyAll();
        this.DeleteVideoHandler.VerifyAll();
        this.SearchProjectionWriter.VerifyAll();
        this.HistoryRepository.VerifyAll();
        this.PublicSeoUpdateNotifier.VerifyAll();
    }
}
