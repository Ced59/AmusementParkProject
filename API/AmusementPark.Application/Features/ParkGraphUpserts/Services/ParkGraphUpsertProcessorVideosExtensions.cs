using System.Text.Json;
using AmusementPark.Application.Common.Contracts;
using AmusementPark.Application.Errors;
using AmusementPark.Application.Features.ParkGraphUpserts.Results;
using AmusementPark.Application.Features.Videos.Commands;
using AmusementPark.Application.Features.Videos.Contracts;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.Videos;
using AmusementPark.Core.Localization;

namespace AmusementPark.Application.Features.ParkGraphUpserts.Services;

internal static class ParkGraphUpsertProcessorVideosExtensions
{
    internal static async Task ProcessVideosAsync(this ParkGraphUpsertProcessor processorContext, JsonElement root, Park park, Dictionary<string, string> itemKeys, ParkGraphUpsertResult result, bool apply, CancellationToken cancellationToken)
    {
        JsonElement? videos = ParkGraphUpsertProcessorJsonReadingExtensions.GetArray(root, "videos");
        if (videos is null || videos.Value.GetArrayLength() == 0)
        {
            return;
        }

        if (processorContext.videoRepository is null || processorContext.createVideoCommandHandler is null || processorContext.updateVideoCommandHandler is null)
        {
            result.Errors.Add("Vidéos du graphe parc non traitées : le support des vidéos n'est pas disponible dans ce contexte de traitement.");
            return;
        }

        IReadOnlyCollection<ParkItem> parkItems = await processorContext.parkItemRepository.GetByParkIdAsync(park.Id, true, cancellationToken);
        HashSet<string> parkItemIds = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        Dictionary<string, string> videoItemKeys = new Dictionary<string, string>(itemKeys, StringComparer.OrdinalIgnoreCase);
        foreach (ParkItem parkItem in parkItems)
        {
            parkItemIds.Add(parkItem.Id);
            if (!videoItemKeys.ContainsKey(parkItem.Id))
            {
                videoItemKeys[parkItem.Id] = parkItem.Id;
            }

            string? itemNameKey = ParkGraphUpsertProcessorImagesExtensions.BuildItemNameKey(parkItem.Name);
            if (itemNameKey is not null && !videoItemKeys.ContainsKey(itemNameKey))
            {
                videoItemKeys[itemNameKey] = parkItem.Id;
            }
        }

        foreach (string itemId in itemKeys.Values)
        {
            parkItemIds.Add(itemId);
        }

        HashSet<string> processedVideoIds = new HashSet<string>(StringComparer.OrdinalIgnoreCase);
        foreach (JsonElement patch in videos.Value.EnumerateArray())
        {
            if (patch.ValueKind != JsonValueKind.Object)
            {
                result.Errors.Add("Entrée videos ignorée : chaque vidéo doit être un objet JSON.");
                continue;
            }

            await processorContext.ProcessVideoPatchAsync(patch, park, videoItemKeys, parkItemIds, processedVideoIds, result, apply, cancellationToken);
        }
    }

    internal static async Task ProcessVideoPatchAsync(this ParkGraphUpsertProcessor processorContext, JsonElement patch, Park park, Dictionary<string, string> itemKeys, HashSet<string> parkItemIds, HashSet<string> processedVideoIds, ParkGraphUpsertResult result, bool apply, CancellationToken cancellationToken)
    {
        string? videoId = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "videoId") ?? ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "id");
        string? entityKey = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "key") ?? ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "ownerKey");
        if (!string.IsNullOrWhiteSpace(videoId))
        {
            if (!processedVideoIds.Add(videoId))
            {
                result.Errors.Add($"Vidéo '{videoId}' ignorée : elle apparaît plusieurs fois dans le même document.");
                return;
            }

            Video? existing = await processorContext.videoRepository!.GetByIdAsync(videoId, cancellationToken);
            if (existing is null)
            {
                ParkGraphUpsertChange missingChange = ParkGraphUpsertProcessorResolutionExtensions.BuildEntityChange("Video", videoId, entityKey, videoId, "Skipped", "videoId");
                result.Changes.Add(missingChange);
                result.Errors.Add($"Vidéo '{videoId}' introuvable : la mise à jour exige un identifiant de vidéo existant.");
                return;
            }

            if (!ParkGraphUpsertProcessorVideosExtensions.VideoBelongsToPark(existing, park, parkItemIds))
            {
                ParkGraphUpsertChange foreignChange = ParkGraphUpsertProcessorResolutionExtensions.BuildEntityChange("Video", existing.Id, entityKey, existing.Title, "Skipped", "videoId");
                result.Changes.Add(foreignChange);
                result.Errors.Add($"Vidéo '{existing.Id}' refusée : elle n'appartient pas au parc cible '{park.Id}'.");
                return;
            }

            await processorContext.ProcessVideoUpdateAsync(patch, existing, park, itemKeys, parkItemIds, entityKey, result, apply, cancellationToken);
            return;
        }

        await processorContext.ProcessVideoCreationAsync(patch, park, itemKeys, parkItemIds, entityKey, result, apply, cancellationToken);
    }

    internal static async Task ProcessVideoUpdateAsync(this ParkGraphUpsertProcessor processorContext, JsonElement patch, Video existing, Park park, Dictionary<string, string> itemKeys, HashSet<string> parkItemIds, string? entityKey, ParkGraphUpsertResult result, bool apply, CancellationToken cancellationToken)
    {
        ParkGraphUpsertChange change = ParkGraphUpsertProcessorResolutionExtensions.BuildEntityChange("Video", existing.Id, entityKey, existing.Title, "Updated", "videoId");
        VideoOwnerType ownerType = existing.OwnerType;
        string ownerId = existing.OwnerId ?? string.Empty;
        if (ParkGraphUpsertProcessorVideosExtensions.HasOwnerPatch(patch))
        {
            if (!ParkGraphUpsertProcessorVideosExtensions.TryResolveVideoOwner(patch, park, itemKeys, out VideoOwnerType resolvedOwnerType, out string? resolvedOwnerId) || string.IsNullOrWhiteSpace(resolvedOwnerId))
            {
                result.Changes.Add(change);
                result.Errors.Add($"Vidéo '{existing.Id}' refusée : le propriétaire demandé n'a pas pu être résolu dans le parc cible.");
                return;
            }

            if (resolvedOwnerType == VideoOwnerType.ParkItem && !parkItemIds.Contains(resolvedOwnerId))
            {
                result.Changes.Add(change);
                result.Errors.Add($"Vidéo '{existing.Id}' refusée : l'élément propriétaire '{resolvedOwnerId}' n'appartient pas au parc cible.");
                return;
            }

            ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "ownerType", existing.OwnerType.ToString(), resolvedOwnerType.ToString());
            ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "ownerId", existing.OwnerId, resolvedOwnerId);
            ownerType = resolvedOwnerType;
            ownerId = resolvedOwnerId;
        }

        VideoWriteModel writeModel = new VideoWriteModel
        {
            OriginalUrl = ParkGraphUpsertProcessorVideosExtensions.PatchVideoString(patch, "originalUrl", existing.OriginalUrl, change) ?? string.Empty,
            OwnerType = ownerType,
            OwnerId = ownerId,
            Type = ParkGraphUpsertProcessorVideosExtensions.PatchVideoEnum(patch, "type", existing.Type, change),
            Title = ParkGraphUpsertProcessorVideosExtensions.PatchVideoString(patch, "title", existing.Title, change),
            Description = ParkGraphUpsertProcessorVideosExtensions.PatchVideoString(patch, "description", existing.Description, change),
            CreatorName = ParkGraphUpsertProcessorVideosExtensions.PatchVideoString(patch, "creatorName", existing.CreatorName, change),
            CreatorUrl = ParkGraphUpsertProcessorVideosExtensions.PatchVideoString(patch, "creatorUrl", existing.CreatorUrl, change),
            ThumbnailUrl = ParkGraphUpsertProcessorVideosExtensions.PatchVideoString(patch, "thumbnailUrl", existing.ThumbnailUrl, change),
            Duration = ParkGraphUpsertProcessorVideosExtensions.PatchVideoDuration(patch, existing.Duration, change),
            PublishedAtUtc = ParkGraphUpsertProcessorVideosExtensions.PatchVideoDate(patch, "publishedAtUtc", existing.PublishedAtUtc, change),
            LanguageCodes = ParkGraphUpsertProcessorVideosExtensions.PatchVideoStringList(patch, "languageCodes", existing.LanguageCodes, change),
            Titles = ParkGraphUpsertProcessorVideosExtensions.PatchVideoLocalizedTexts(patch, "titles", existing.Titles, change),
            Descriptions = ParkGraphUpsertProcessorVideosExtensions.PatchVideoLocalizedTexts(patch, "descriptions", existing.Descriptions, change),
            TagIds = ParkGraphUpsertProcessorVideosExtensions.PatchVideoStringList(patch, "tagIds", existing.TagIds, change),
            IsPublished = ParkGraphUpsertProcessorVideosExtensions.PatchVideoBool(patch, "isPublished", existing.IsPublished, change),
        };

        change.ChangeType = change.Fields.Count == 0 ? "Unchanged" : "Updated";
        result.Changes.Add(change);
        if (!apply || change.Fields.Count == 0)
        {
            return;
        }

        ApplicationResult<Video> updateResult = await processorContext.updateVideoCommandHandler!.HandleAsync(new UpdateVideoCommand(existing.Id, writeModel), cancellationToken);
        if (!updateResult.IsSuccess)
        {
            change.ChangeType = "Skipped";
            result.Errors.Add($"Mise à jour de la vidéo '{existing.Id}' refusée : {ParkGraphUpsertProcessorVideosExtensions.FirstErrorMessage(updateResult)}");
        }
    }

    internal static async Task ProcessVideoCreationAsync(this ParkGraphUpsertProcessor processorContext, JsonElement patch, Park park, Dictionary<string, string> itemKeys, HashSet<string> parkItemIds, string? entityKey, ParkGraphUpsertResult result, bool apply, CancellationToken cancellationToken)
    {
        string? originalUrl = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "originalUrl");
        string displayName = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "title") ?? originalUrl ?? "Video";
        ParkGraphUpsertChange change = ParkGraphUpsertProcessorResolutionExtensions.BuildEntityChange("Video", null, entityKey, displayName, "Created", "originalUrl");
        if (string.IsNullOrWhiteSpace(originalUrl) || !Uri.TryCreate(originalUrl, UriKind.Absolute, out Uri? originalUri) || (originalUri.Scheme != Uri.UriSchemeHttp && originalUri.Scheme != Uri.UriSchemeHttps))
        {
            change.ChangeType = "Skipped";
            result.Changes.Add(change);
            result.Errors.Add("Création de vidéo refusée : originalUrl doit être une URL http(s) absolue.");
            return;
        }

        if (!ParkGraphUpsertProcessorVideosExtensions.TryResolveVideoOwner(patch, park, itemKeys, out VideoOwnerType ownerType, out string? ownerId) || string.IsNullOrWhiteSpace(ownerId))
        {
            change.ChangeType = "Skipped";
            result.Changes.Add(change);
            result.Errors.Add("Création de vidéo refusée : le propriétaire n'a pas pu être résolu dans le parc cible.");
            return;
        }

        if (ownerType == VideoOwnerType.ParkItem && !parkItemIds.Contains(ownerId))
        {
            change.ChangeType = "Skipped";
            result.Changes.Add(change);
            result.Errors.Add($"Création de vidéo refusée : l'élément propriétaire '{ownerId}' n'appartient pas au parc cible.");
            return;
        }

        List<LocalizedText> titles = ParkGraphUpsertProcessorLocalizedTextExtensions.ReadLocalizedTexts(ParkGraphUpsertProcessorJsonReadingExtensions.GetArray(patch, "titles"));
        List<LocalizedText> descriptions = ParkGraphUpsertProcessorLocalizedTextExtensions.ReadLocalizedTexts(ParkGraphUpsertProcessorJsonReadingExtensions.GetArray(patch, "descriptions"));
        List<string> languageCodes = ParkGraphUpsertProcessorLocalizedTextExtensions.ReadStringArray(ParkGraphUpsertProcessorJsonReadingExtensions.GetArray(patch, "languageCodes"));
        List<string> tagIds = ParkGraphUpsertProcessorLocalizedTextExtensions.ReadStringArray(ParkGraphUpsertProcessorJsonReadingExtensions.GetArray(patch, "tagIds"));
        int? durationSeconds = ParkGraphUpsertProcessorJsonReadingExtensions.ReadInt(patch, "durationSeconds");
        VideoWriteModel writeModel = new VideoWriteModel
        {
            OriginalUrl = originalUrl,
            OwnerType = ownerType,
            OwnerId = ownerId,
            Type = ParkGraphUpsertProcessorJsonReadingExtensions.ReadEnum(patch, "type", VideoType.Other),
            Title = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "title"),
            Description = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "description"),
            CreatorName = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "creatorName"),
            CreatorUrl = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "creatorUrl"),
            ThumbnailUrl = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "thumbnailUrl"),
            Duration = durationSeconds.HasValue ? TimeSpan.FromSeconds(durationSeconds.Value) : null,
            PublishedAtUtc = ParkGraphUpsertProcessorJsonReadingExtensions.ReadDate(patch, "publishedAtUtc"),
            LanguageCodes = languageCodes,
            Titles = ParkGraphUpsertProcessorLocalizedTextExtensions.ToLocalizedTextValues(titles),
            Descriptions = ParkGraphUpsertProcessorLocalizedTextExtensions.ToLocalizedTextValues(descriptions),
            TagIds = tagIds,
            IsPublished = ParkGraphUpsertProcessorJsonReadingExtensions.ReadBool(patch, "isPublished") ?? true,
        };

        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "originalUrl", null, writeModel.OriginalUrl);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "ownerType", null, writeModel.OwnerType.ToString());
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "ownerId", null, writeModel.OwnerId);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "type", null, writeModel.Type.ToString());
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "title", null, writeModel.Title);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "description", null, writeModel.Description);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "creatorName", null, writeModel.CreatorName);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "creatorUrl", null, writeModel.CreatorUrl);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "thumbnailUrl", null, writeModel.ThumbnailUrl);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "durationSeconds", null, writeModel.Duration?.TotalSeconds);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "publishedAtUtc", null, writeModel.PublishedAtUtc);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "languageCodes", null, string.Join(",", writeModel.LanguageCodes));
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "tagIds", null, string.Join(",", writeModel.TagIds));
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "isPublished", null, writeModel.IsPublished);
        ParkGraphUpsertProcessorLocalizedTextExtensions.AddLocalizedTextChanges(change, "titles", Array.Empty<LocalizedText>(), titles);
        ParkGraphUpsertProcessorLocalizedTextExtensions.AddLocalizedTextChanges(change, "descriptions", Array.Empty<LocalizedText>(), descriptions);
        result.Changes.Add(change);
        if (!apply)
        {
            return;
        }

        ApplicationResult<Video> createResult = await processorContext.createVideoCommandHandler!.HandleAsync(new CreateVideoCommand(writeModel), cancellationToken);
        if (!createResult.IsSuccess || createResult.Value is null)
        {
            change.ChangeType = "Skipped";
            result.Errors.Add($"Création de la vidéo '{writeModel.OriginalUrl}' refusée : {ParkGraphUpsertProcessorVideosExtensions.FirstErrorMessage(createResult)}");
            return;
        }

        change.EntityId = createResult.Value.Id;
    }

    internal static bool HasOwnerPatch(JsonElement patch)
    {
        return ParkGraphUpsertProcessorJsonReadingExtensions.HasProperty(patch, "ownerType") || ParkGraphUpsertProcessorJsonReadingExtensions.HasProperty(patch, "ownerId") || ParkGraphUpsertProcessorJsonReadingExtensions.HasProperty(patch, "ownerKey");
    }

    internal static bool TryResolveVideoOwner(JsonElement patch, Park park, Dictionary<string, string> itemKeys, out VideoOwnerType ownerType, out string? ownerId)
    {
        ownerType = VideoOwnerType.None;
        ownerId = null;
        string? ownerKey = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "ownerKey");
        string? requestedOwnerId = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, "ownerId");
        VideoOwnerType requestedOwnerType = ParkGraphUpsertProcessorJsonReadingExtensions.ReadEnum(patch, "ownerType", VideoOwnerType.None);
        if (string.Equals(ownerKey, "park", StringComparison.OrdinalIgnoreCase))
        {
            ownerType = VideoOwnerType.Park;
            ownerId = park.Id;
            return true;
        }

        if (requestedOwnerType == VideoOwnerType.Park)
        {
            if (!string.IsNullOrWhiteSpace(requestedOwnerId) && !string.Equals(requestedOwnerId, park.Id, StringComparison.OrdinalIgnoreCase))
            {
                return false;
            }

            ownerType = VideoOwnerType.Park;
            ownerId = park.Id;
            return true;
        }

        if (requestedOwnerType == VideoOwnerType.ParkItem)
        {
            if (!string.IsNullOrWhiteSpace(requestedOwnerId))
            {
                ownerType = VideoOwnerType.ParkItem;
                ownerId = requestedOwnerId;
                return true;
            }

            if (ParkGraphUpsertProcessorImagesExtensions.TryResolveOwnerKey(ownerKey, itemKeys, ParkGraphUpsertProcessorImagesExtensions.BuildItemNameKey(ownerKey), out string? resolvedItemId))
            {
                ownerType = VideoOwnerType.ParkItem;
                ownerId = resolvedItemId;
                return true;
            }

            return false;
        }

        if (!string.IsNullOrWhiteSpace(ownerKey))
        {
            if (ParkGraphUpsertProcessorImagesExtensions.TryResolveOwnerKey(ownerKey, itemKeys, ParkGraphUpsertProcessorImagesExtensions.BuildItemNameKey(ownerKey), out string? resolvedItemId))
            {
                ownerType = VideoOwnerType.ParkItem;
                ownerId = resolvedItemId;
                return true;
            }

            return false;
        }

        if (!string.IsNullOrWhiteSpace(requestedOwnerId))
        {
            ownerType = string.Equals(requestedOwnerId, park.Id, StringComparison.OrdinalIgnoreCase) ? VideoOwnerType.Park : VideoOwnerType.ParkItem;
            ownerId = requestedOwnerId;
            return true;
        }

        ownerType = VideoOwnerType.Park;
        ownerId = park.Id;
        return true;
    }

    internal static bool VideoBelongsToPark(Video video, Park park, HashSet<string> parkItemIds)
    {
        if (video.OwnerType == VideoOwnerType.Park)
        {
            return string.Equals(video.OwnerId, park.Id, StringComparison.OrdinalIgnoreCase);
        }

        if (video.OwnerType == VideoOwnerType.ParkItem && !string.IsNullOrWhiteSpace(video.OwnerId))
        {
            return parkItemIds.Contains(video.OwnerId);
        }

        return false;
    }

    internal static async Task<bool> VideoBelongsToParkAsync(this ParkGraphUpsertProcessor processorContext, Video video, Park park, CancellationToken cancellationToken)
    {
        if (video.OwnerType == VideoOwnerType.Park)
        {
            return string.Equals(video.OwnerId, park.Id, StringComparison.OrdinalIgnoreCase);
        }

        if (video.OwnerType == VideoOwnerType.ParkItem && !string.IsNullOrWhiteSpace(video.OwnerId))
        {
            ParkItem? ownerItem = await processorContext.parkItemRepository.GetByIdAsync(video.OwnerId, true, cancellationToken);
            return string.Equals(ownerItem?.ParkId, park.Id, StringComparison.Ordinal);
        }

        return false;
    }

    internal static async Task<List<Video>> LoadVideosForOwnersAsync(this ParkGraphUpsertProcessor processorContext, IReadOnlyCollection<string> ownerIds, CancellationToken cancellationToken)
    {
        return await ParkGraphVideoExportLoader.LoadAsync(processorContext.videoRepository, ownerIds, cancellationToken);
    }

    internal static string? PatchVideoString(JsonElement patch, string propertyName, string? current, ParkGraphUpsertChange change)
    {
        if (!ParkGraphUpsertProcessorJsonReadingExtensions.HasProperty(patch, propertyName))
        {
            return current;
        }

        string? next = ParkGraphUpsertProcessorJsonReadingExtensions.ReadString(patch, propertyName);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, propertyName, current, next);
        return next;
    }

    internal static T PatchVideoEnum<T>(JsonElement patch, string propertyName, T current, ParkGraphUpsertChange change)
        where T : struct, Enum
    {
        if (!ParkGraphUpsertProcessorJsonReadingExtensions.HasProperty(patch, propertyName))
        {
            return current;
        }

        T next = ParkGraphUpsertProcessorJsonReadingExtensions.ReadEnum(patch, propertyName, current);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, propertyName, current.ToString(), next.ToString());
        return next;
    }

    internal static bool PatchVideoBool(JsonElement patch, string propertyName, bool current, ParkGraphUpsertChange change)
    {
        if (!ParkGraphUpsertProcessorJsonReadingExtensions.HasProperty(patch, propertyName))
        {
            return current;
        }

        bool next = ParkGraphUpsertProcessorJsonReadingExtensions.ReadBool(patch, propertyName) ?? current;
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, propertyName, current, next);
        return next;
    }

    internal static DateTime? PatchVideoDate(JsonElement patch, string propertyName, DateTime? current, ParkGraphUpsertChange change)
    {
        if (!ParkGraphUpsertProcessorJsonReadingExtensions.HasProperty(patch, propertyName))
        {
            return current;
        }

        DateTime? next = ParkGraphUpsertProcessorJsonReadingExtensions.ReadDate(patch, propertyName);
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, propertyName, current, next);
        return next;
    }

    internal static TimeSpan? PatchVideoDuration(JsonElement patch, TimeSpan? current, ParkGraphUpsertChange change)
    {
        if (!ParkGraphUpsertProcessorJsonReadingExtensions.HasProperty(patch, "durationSeconds"))
        {
            return current;
        }

        int? seconds = ParkGraphUpsertProcessorJsonReadingExtensions.ReadInt(patch, "durationSeconds");
        TimeSpan? next = seconds.HasValue ? TimeSpan.FromSeconds(seconds.Value) : null;
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, "durationSeconds", current?.TotalSeconds, next?.TotalSeconds);
        return next;
    }

    internal static List<string> PatchVideoStringList(JsonElement patch, string propertyName, IReadOnlyCollection<string> current, ParkGraphUpsertChange change)
    {
        if (!ParkGraphUpsertProcessorJsonReadingExtensions.HasProperty(patch, propertyName))
        {
            return current.ToList();
        }

        List<string> next = ParkGraphUpsertProcessorLocalizedTextExtensions.ReadStringArray(ParkGraphUpsertProcessorJsonReadingExtensions.GetArray(patch, propertyName));
        ParkGraphUpsertProcessorResolutionExtensions.AddChange(change, propertyName, string.Join(",", current), string.Join(",", next));
        return next;
    }

    internal static IReadOnlyCollection<LocalizedTextValue> PatchVideoLocalizedTexts(JsonElement patch, string propertyName, IReadOnlyCollection<LocalizedText> current, ParkGraphUpsertChange change)
    {
        if (!ParkGraphUpsertProcessorJsonReadingExtensions.HasProperty(patch, propertyName))
        {
            return ParkGraphUpsertProcessorLocalizedTextExtensions.ToLocalizedTextValues(current);
        }

        List<LocalizedText> merged = ParkGraphUpsertProcessorLocalizedTextExtensions.PatchLocalizedTexts(current, ParkGraphUpsertProcessorJsonReadingExtensions.GetArray(patch, propertyName), false, change, propertyName);
        return ParkGraphUpsertProcessorLocalizedTextExtensions.ToLocalizedTextValues(merged);
    }

    internal static string FirstErrorMessage(ApplicationResult result)
    {
        foreach (ApplicationError error in result.Errors)
        {
            if (!string.IsNullOrWhiteSpace(error.Message))
            {
                return error.Message;
            }
        }

        return "erreur inconnue du traitement vidéo.";
    }
}
