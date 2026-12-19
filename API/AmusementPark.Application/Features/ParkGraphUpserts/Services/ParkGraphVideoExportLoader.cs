using AmusementPark.Application.Common.Results;
using AmusementPark.Application.Features.Videos.Contracts;
using AmusementPark.Application.Features.Videos.Ports;
using AmusementPark.Core.Domain.Videos;

namespace AmusementPark.Application.Features.ParkGraphUpserts.Services;

internal static class ParkGraphVideoExportLoader
{
    internal const int PageSize = 100;

    internal static async Task<List<Video>> LoadAsync(IVideoRepository? videoRepository, IReadOnlyCollection<string> ownerIds, CancellationToken cancellationToken)
    {
        List<Video> videos = new List<Video>();
        if (videoRepository is null || ownerIds.Count == 0)
        {
            return videos;
        }

        VideoSearchCriteria criteria = new VideoSearchCriteria { OwnerIds = ownerIds };
        int page = 1;
        while (true)
        {
            PagedResult<Video> pageResult = await videoRepository.GetPageAsync(page, ParkGraphVideoExportLoader.PageSize, criteria, cancellationToken);
            videos.AddRange(pageResult.Items);
            if (pageResult.Items.Count == 0 || videos.Count >= pageResult.TotalItems)
            {
                return videos;
            }

            page++;
        }
    }
}
