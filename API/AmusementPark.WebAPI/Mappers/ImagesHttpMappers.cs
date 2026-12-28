using System;
using System.Linq;
using AmusementPark.Application.Common.Contracts;
using AmusementPark.Application.Features.Images.Contracts;
using AmusementPark.Application.Features.Images.Results;
using AmusementPark.Core.Domain.Images;
using AmusementPark.WebAPI.Contracts.Images;
using AmusementPark.WebAPI.Contracts.Parks.Logos;

namespace AmusementPark.WebAPI.Mappers;

/// <summary>
/// Helpers de mapping HTTP pour la feature Images.
/// </summary>
internal static class ImagesHttpMappers
{
    public static ImageCategory ToDomain(this ImageCategoryDto value)
    {
        return value switch
        {
            ImageCategoryDto.AVATAR => ImageCategory.Avatar,
            ImageCategoryDto.LOGO => ImageCategory.Logo,
            ImageCategoryDto.PARK => ImageCategory.Park,
            ImageCategoryDto.PARK_ITEM => ImageCategory.ParkItem,
            ImageCategoryDto.OPERATOR => ImageCategory.Operator,
            ImageCategoryDto.MANUFACTURER => ImageCategory.Manufacturer,
            ImageCategoryDto.FOUNDER => ImageCategory.Founder,
            ImageCategoryDto.VIDEO_THUMBNAIL => ImageCategory.VideoThumbnail,
            ImageCategoryDto.STANDALONE_ATTRACTION => ImageCategory.StandaloneAttraction,
            ImageCategoryDto.COMMENT => ImageCategory.Comment,
            ImageCategoryDto.NEWS_ARTICLE => ImageCategory.NewsArticle,
            _ => ImageCategory.Park,
        };
    }

    public static ImageOwnerType ToDomain(this ImageOwnerTypeDto value)
    {
        return value switch
        {
            ImageOwnerTypeDto.PARK => ImageOwnerType.Park,
            ImageOwnerTypeDto.USER => ImageOwnerType.User,
            ImageOwnerTypeDto.PARK_ITEM => ImageOwnerType.ParkItem,
            ImageOwnerTypeDto.PARK_OPERATOR => ImageOwnerType.ParkOperator,
            ImageOwnerTypeDto.ATTRACTION_MANUFACTURER => ImageOwnerType.AttractionManufacturer,
            ImageOwnerTypeDto.PARK_FOUNDER => ImageOwnerType.ParkFounder,
            ImageOwnerTypeDto.VIDEO => ImageOwnerType.Video,
            ImageOwnerTypeDto.STANDALONE_ATTRACTION => ImageOwnerType.StandaloneAttraction,
            ImageOwnerTypeDto.COMMENT_DRAFT => ImageOwnerType.CommentDraft,
            ImageOwnerTypeDto.NEWS_ARTICLE => ImageOwnerType.NewsArticle,
            ImageOwnerTypeDto.COMMENT => ImageOwnerType.Comment,
            _ => ImageOwnerType.None,
        };
    }

    public static ImageCategory? ToOptionalDomain(this ImageCategoryDto? value)
    {
        return value.HasValue ? value.Value.ToDomain() : null;
    }

    public static ImageOwnerType? ToOptionalDomain(this ImageOwnerTypeDto? value)
    {
        return value.HasValue ? value.Value.ToDomain() : null;
    }

    public static bool TryParseImageCategoryDto(string value, out ImageCategoryDto category)
    {
        if (string.IsNullOrWhiteSpace(value))
        {
            category = ImageCategoryDto.PARK;
            return false;
        }

        if (string.Equals(value.Trim(), "ATTRACTION", StringComparison.OrdinalIgnoreCase))
        {
            category = ImageCategoryDto.PARK_ITEM;
            return true;
        }

        return Enum.TryParse(value, true, out category);
    }

    public static bool TryParseImageOwnerTypeDto(string value, out ImageOwnerTypeDto ownerType)
    {
        if (string.IsNullOrWhiteSpace(value))
        {
            ownerType = ImageOwnerTypeDto.NONE;
            return false;
        }

        if (string.Equals(value.Trim(), "ATTRACTION", StringComparison.OrdinalIgnoreCase))
        {
            ownerType = ImageOwnerTypeDto.PARK_ITEM;
            return true;
        }

        return Enum.TryParse(value, true, out ownerType);
    }

    public static ImageBulkMetadataUpdate ToApplication(this BulkImageMetadataUpdateDto value)
    {
        return new ImageBulkMetadataUpdate(
            value.IsPublished,
            value.Category.ToOptionalDomain(),
            value.AddTagIds,
            value.RemoveTagIds);
    }

    public static ImageCategoryDto ToHttp(this ImageCategory value)
    {
        return value switch
        {
            ImageCategory.Avatar => ImageCategoryDto.AVATAR,
            ImageCategory.Logo => ImageCategoryDto.LOGO,
            ImageCategory.Park => ImageCategoryDto.PARK,
            ImageCategory.ParkItem => ImageCategoryDto.PARK_ITEM,
            ImageCategory.Operator => ImageCategoryDto.OPERATOR,
            ImageCategory.Manufacturer => ImageCategoryDto.MANUFACTURER,
            ImageCategory.Founder => ImageCategoryDto.FOUNDER,
            ImageCategory.VideoThumbnail => ImageCategoryDto.VIDEO_THUMBNAIL,
            ImageCategory.StandaloneAttraction => ImageCategoryDto.STANDALONE_ATTRACTION,
            ImageCategory.Comment => ImageCategoryDto.COMMENT,
            ImageCategory.NewsArticle => ImageCategoryDto.NEWS_ARTICLE,
            _ => ImageCategoryDto.PARK,
        };
    }

    public static ImageOwnerTypeDto ToHttp(this ImageOwnerType value)
    {
        return value switch
        {
            ImageOwnerType.Park => ImageOwnerTypeDto.PARK,
            ImageOwnerType.User => ImageOwnerTypeDto.USER,
            ImageOwnerType.ParkItem => ImageOwnerTypeDto.PARK_ITEM,
            ImageOwnerType.ParkOperator => ImageOwnerTypeDto.PARK_OPERATOR,
            ImageOwnerType.AttractionManufacturer => ImageOwnerTypeDto.ATTRACTION_MANUFACTURER,
            ImageOwnerType.ParkFounder => ImageOwnerTypeDto.PARK_FOUNDER,
            ImageOwnerType.Video => ImageOwnerTypeDto.VIDEO,
            ImageOwnerType.StandaloneAttraction => ImageOwnerTypeDto.STANDALONE_ATTRACTION,
            ImageOwnerType.CommentDraft => ImageOwnerTypeDto.COMMENT_DRAFT,
            ImageOwnerType.Comment => ImageOwnerTypeDto.COMMENT,
            ImageOwnerType.NewsArticle => ImageOwnerTypeDto.NEWS_ARTICLE,
            _ => ImageOwnerTypeDto.NONE,
        };
    }

    public static ImageUploadRequest ToApplication(this ImageCreateDto value, FilePayload file)
    {
        return new ImageUploadRequest
        {
            Category = value.Category.ToDomain(),
            File = file,
            Description = value.Description,
            WithWatermark = value.WithWatermark,
        };
    }

    public static ImageUploadRequest ToApplication(this ParkDataEditorImageCreateDto value, FilePayload file)
    {
        return new ImageUploadRequest
        {
            Category = value.Category.ToDomain(),
            File = file,
            Description = value.Description,
            WithWatermark = value.WithWatermark,
            IsPublished = value.IsPublished,
        };
    }

    public static RemoteImageImportRequest ToApplication(this RemoteImageCreateDto value)
    {
        return new RemoteImageImportRequest
        {
            SourceUrl = value.SourceUrl,
            Category = value.Category.ToDomain(),
            OwnerType = value.OwnerType.ToDomain(),
            OwnerId = value.OwnerId,
            Description = value.Description,
            WithWatermark = value.WithWatermark,
            SetAsCurrent = value.SetAsCurrent,
        };
    }

    public static ImageMetadataUpdate ToApplication(this UpdateImageAssetRequest value, Image existing)
    {
        return new ImageMetadataUpdate
        {
            Description = value.Description,
            GeoLocation = value.GeoLocation == null ? null : new GeoPointValue(value.GeoLocation.Latitude, value.GeoLocation.Longitude),
            AltTexts = value.AltTexts.Select(static item => new LocalizedTextValue(item.LanguageCode, item.Value)).ToList(),
            Captions = value.Captions.Select(static item => new LocalizedTextValue(item.LanguageCode, item.Value)).ToList(),
            Credits = value.Credits.Select(static item => new LocalizedTextValue(item.LanguageCode, item.Value)).ToList(),
            TagIds = value.TagIds.Distinct(StringComparer.Ordinal).ToList(),
            Category = value.Category?.ToDomain() ?? existing.Category,
            OwnerType = value.OwnerType?.ToDomain(),
            OwnerId = value.OwnerId,
            IsCurrent = value.IsCurrent,
            IsPublished = value.IsPublished,
            SourceUrl = string.IsNullOrWhiteSpace(value.SourceUrl) ? existing.SourceUrl : value.SourceUrl,
        };
    }

    public static ImageTagWriteModel ToApplication(this CreateImageTagRequest value)
    {
        return new ImageTagWriteModel
        {
            Slug = value.Slug,
            Labels = value.Labels.Select(static item => new LocalizedTextValue(item.LanguageCode, item.Value)).ToList(),
            Descriptions = value.Descriptions.Select(static item => new LocalizedTextValue(item.LanguageCode, item.Value)).ToList(),
            IsActive = true,
        };
    }

    public static ImageTagWriteModel ToApplication(this UpdateImageTagRequest value)
    {
        return new ImageTagWriteModel
        {
            Slug = value.Slug,
            Labels = value.Labels.Select(static item => new LocalizedTextValue(item.LanguageCode, item.Value)).ToList(),
            Descriptions = value.Descriptions.Select(static item => new LocalizedTextValue(item.LanguageCode, item.Value)).ToList(),
            IsActive = value.IsActive,
        };
    }

    public static ImageCreatedDto ToHttp(this UploadedImageResult value)
    {
        return new ImageCreatedDto
        {
            Id = value.Image.Id,
            SavedListFile = value.SavedFiles,
            Category = value.Image.Category.ToHttp(),
            Latitude = value.Image.GeoLocation?.Latitude,
            Longitude = value.Image.GeoLocation?.Longitude,
            Width = value.Image.Width,
            Height = value.Image.Height,
            SizeInBytes = value.Image.SizeInBytes,
            IsWatermarked = value.Image.IsWatermarked,
            SourceUrl = value.Image.SourceUrl,
        };
    }

    public static ImageDto ToHttp(this Image value)
    {
        return new ImageDto
        {
            Id = value.Id,
            Category = value.Category.ToHttp(),
            OwnerType = value.OwnerType.ToHttp(),
            OwnerId = value.OwnerId,
            Path = value.Path,
            Description = value.Description,
            IsCurrent = value.IsCurrent,
            IsPublished = value.IsPublished,
            IsWatermarked = value.IsWatermarked,
            Width = value.Width,
            Height = value.Height,
            SizeInBytes = value.SizeInBytes,
            OriginalFileName = value.OriginalFileName,
            ContentType = value.ContentType,
            SourceUrl = value.SourceUrl,
            GeoLocation = value.GeoLocation == null
                ? null
                : new ImageGeoLocationDto
                {
                    Latitude = value.GeoLocation.Latitude,
                    Longitude = value.GeoLocation.Longitude,
                },
            ExifMetadata = value.ExifMetadata == null
                ? null
                : new ImageExifMetadataDto
                {
                    CameraMaker = value.ExifMetadata.CameraMaker,
                    CameraModel = value.ExifMetadata.CameraModel,
                    TakenOnUtc = value.ExifMetadata.TakenOnUtc,
                    Orientation = value.ExifMetadata.Orientation,
                    FocalLength = value.ExifMetadata.FocalLength,
                    Aperture = value.ExifMetadata.Aperture,
                    ExposureTime = value.ExifMetadata.ExposureTime,
                    Iso = value.ExifMetadata.Iso,
                },
            AltTexts = value.AltTexts.ToHttp(),
            Captions = value.Captions.ToHttp(),
            Credits = value.Credits.ToHttp(),
            TagIds = value.TagIds.ToList(),
            CreatedAt = value.CreatedAtUtc,
            UpdatedAt = value.UpdatedAtUtc,
        };
    }

    public static ImageTagDto ToHttp(this ImageTag value)
    {
        return new ImageTagDto
        {
            Id = value.Id,
            Slug = value.Slug,
            Labels = value.Labels.ToHttp(),
            Descriptions = value.Descriptions.ToHttp(),
            IsActive = value.IsActive,
            CreatedAt = value.CreatedAtUtc,
            UpdatedAt = value.UpdatedAtUtc,
        };
    }

    public static ParkItemImageDto ToHttp(this ParkItemImageResult value)
    {
        return new ParkItemImageDto
        {
            Image = value.Image.ToHttp(),
            Item = value.Item.ToHttp(),
        };
    }

    public static ParkLogoDto ToParkLogoHttp(this Image value)
    {
        return new ParkLogoDto
        {
            Id = value.Id,
            ParkId = value.OwnerId ?? string.Empty,
            ImageId = value.Id,
            Description = value.Description,
            IsCurrent = value.IsCurrent,
            CreatedAt = value.CreatedAtUtc,
        };
    }
}
