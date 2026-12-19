using System.Reflection;
using AmusementPark.Application.Features.Seo.Services;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Localization;
using Xunit;

namespace AmusementPark.Application.Tests.Features.Seo.Services;

public sealed class SeoPageValuePolicyTests
{
    [Theory]
    [InlineData(0, false)]
    [InlineData(1, false)]
    [InlineData(2, false)]
    [InlineData(3, true)]
    [InlineData(4, true)]
    public void IsImageGalleryIndexable_ShouldRequireAtLeastThreeImages(int imageCount, bool expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.IsImageGalleryIndexable(imageCount));
    }

    [Theory]
    [InlineData(0, false)]
    [InlineData(1, false)]
    [InlineData(2, true)]
    [InlineData(3, true)]
    public void IsCollectionIndexable_ShouldRequireAtLeastTwoEntries(int entryCount, bool expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.IsCollectionIndexable(entryCount));
    }

    [Fact]
    public void ParkImageGalleryPage_ShouldNeverBeIndexable()
    {
        Assert.False(SeoPageValuePolicy.IsParkImageGalleryPageIndexable());
    }

    [Fact]
    public void ParkItemImageGalleryPage_ShouldNeverBeIndexable()
    {
        Assert.False(SeoPageValuePolicy.IsParkItemImageGalleryPageIndexable());
    }

    [Fact]
    public void ParkMapPage_ShouldNeverBeIndexable()
    {
        Assert.False(SeoPageValuePolicy.IsParkMapPageIndexable());
    }

    [Fact]
    public void ParkItemListPage_ShouldNeverBeIndexable()
    {
        Assert.False(SeoPageValuePolicy.IsParkItemListPageIndexable());
    }

    [Theory]
    [InlineData(0, false)]
    [InlineData(1, true)]
    [InlineData(7, true)]
    public void IsWeatherForecastIndexable_ShouldRequireAtLeastOneForecastDay(int forecastDayCount, bool expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.IsWeatherForecastIndexable(forecastDayCount));
    }

    [Theory]
    [InlineData(ParkItemCategory.Attraction, true)]
    [InlineData(ParkItemCategory.Show, true)]
    [InlineData(ParkItemCategory.Animal, true)]
    [InlineData(ParkItemCategory.Restaurant, false)]
    [InlineData(ParkItemCategory.Shop, false)]
    [InlineData(ParkItemCategory.Service, false)]
    [InlineData(ParkItemCategory.Transport, false)]
    [InlineData(ParkItemCategory.Hotel, false)]
    [InlineData(ParkItemCategory.Other, false)]
    public void IsParkItemCategoryIndexable_ShouldOnlyAcceptExperienceCategories(ParkItemCategory category, bool expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.IsParkItemCategoryIndexable(category));
    }

    [Fact]
    public void HasParkItemTechnicalCharacteristics_WhenNoDetailsOrNoField_ShouldReturnFalse()
    {
        Assert.False(SeoPageValuePolicy.HasParkItemTechnicalCharacteristics(null));
        Assert.False(SeoPageValuePolicy.HasParkItemTechnicalCharacteristics(new AttractionDetails()));
        Assert.False(SeoPageValuePolicy.HasParkItemTechnicalCharacteristics(new AttractionDetails
        {
            Model = "  ",
            IsLaunched = true,
            IsIndoor = true,
            WaterExposureLevel = AttractionWaterExposureLevel.Soaking,
            AccessConditions = new List<AttractionAccessCondition> { new AttractionAccessCondition() },
        }));
    }

    [Fact]
    public void HasParkItemTechnicalCharacteristics_ForEachFrozenField_ShouldReturnTrue()
    {
        foreach (string field in SeoPageValuePolicy.ParkItemTechnicalCharacteristicFields)
        {
            AttractionDetails details = new AttractionDetails();
            string propertyName = char.ToUpperInvariant(field[0]) + field.Substring(1);
            PropertyInfo? property = typeof(AttractionDetails).GetProperty(propertyName);
            Assert.NotNull(property);
            Type propertyType = Nullable.GetUnderlyingType(property!.PropertyType) ?? property.PropertyType;
            // Branches explicites : un ternaire `double ? 1.5d : 1` boxe
            // toujours un Double, rejeté par SetValue sur les champs int?.
            object value;
            if (propertyType == typeof(string))
            {
                value = "value";
            }
            else if (propertyType == typeof(double))
            {
                value = 1.5d;
            }
            else
            {
                value = 1;
            }

            property.SetValue(details, value);

            Assert.True(
                SeoPageValuePolicy.HasParkItemTechnicalCharacteristics(details),
                $"Field {field} should count as a technical characteristic.");
        }
    }

    [Theory]
    [InlineData(ParkItemCategory.Attraction, true, true, false, 300, null, AdminReviewStatus.Validated, true)]
    [InlineData(ParkItemCategory.Show, true, false, true, 450, "Operating", AdminReviewStatus.Validated, true)]
    [InlineData(ParkItemCategory.Animal, true, true, true, 300, "Removed", AdminReviewStatus.Validated, true)]
    [InlineData(ParkItemCategory.Restaurant, true, true, true, 900, null, AdminReviewStatus.Validated, false)]
    [InlineData(ParkItemCategory.Service, true, true, true, 900, null, AdminReviewStatus.Validated, false)]
    [InlineData(ParkItemCategory.Attraction, false, true, true, 900, null, AdminReviewStatus.Validated, false)]
    [InlineData(ParkItemCategory.Attraction, true, false, false, 900, null, AdminReviewStatus.Validated, false)]
    [InlineData(ParkItemCategory.Attraction, true, true, false, 299, null, AdminReviewStatus.Validated, false)]
    [InlineData(ParkItemCategory.Attraction, true, true, false, 300, "ClosedDefinitively", AdminReviewStatus.Validated, false)]
    [InlineData(ParkItemCategory.Attraction, true, true, false, 300, "fermé définitivement", AdminReviewStatus.Validated, false)]
    [InlineData(ParkItemCategory.Attraction, true, true, false, 300, null, AdminReviewStatus.NotRelevant, false)]
    public void IsParkItemIndexable_ShouldApplyEveryThreshold(
        ParkItemCategory category,
        bool isPublishable,
        bool hasPhoto,
        bool hasTechnicalCharacteristics,
        int descriptionLength,
        string? status,
        AdminReviewStatus adminReviewStatus,
        bool expected)
    {
        bool result = SeoPageValuePolicy.IsParkItemIndexable(
            category,
            isPublishable,
            hasPhoto,
            hasTechnicalCharacteristics,
            descriptionLength,
            status,
            adminReviewStatus);

        Assert.Equal(expected, result);
    }

    [Theory]
    [InlineData(null, 0)]
    [InlineData("", 0)]
    [InlineData("   ", 0)]
    [InlineData("<p>Bonjour   le\n\tmonde</p>", 16)]
    [InlineData("&lt;p&gt;Bonjour&lt;/p&gt;", 7)]
    [InlineData("Caf&eacute; &amp; th&eacute;", 10)]
    [InlineData("a&nbsp;&nbsp;b", 3)]
    [InlineData("&#233;t&#xE9;", 3)]
    [InlineData("&#128512;", 2)]
    [InlineData("&inconnue;", 10)]
    [InlineData("&#0;", 4)]
    [InlineData("&#xD800;", 8)]
    [InlineData("  <h2>Titre</h2>  <p>Texte</p>  ", 11)]
    public void MeasureNormalizedDescriptionLength_ShouldNormalizeLikeTheFrontend(string? value, int expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.MeasureNormalizedDescriptionLength(value));
    }

    [Fact]
    public void MeasureParkItemDescriptionLengths_ShouldUseExactLanguageAndFirstOccurrence()
    {
        List<LocalizedText> descriptions = new List<LocalizedText>
        {
            new LocalizedText(" FR ", new string('a', 300)),
            new LocalizedText("fr", new string('b', 900)),
            new LocalizedText("EN", new string('c', 299)),
            new LocalizedText(" ", new string('d', 900)),
        };

        IReadOnlyDictionary<string, int> lengths = SeoPageValuePolicy.MeasureParkItemDescriptionLengths(descriptions);

        Assert.Equal(2, lengths.Count);
        Assert.Equal(300, lengths["fr"]);
        Assert.Equal(299, lengths["en"]);
        Assert.Empty(SeoPageValuePolicy.MeasureParkItemDescriptionLengths(null));
    }

    [Theory]
    [InlineData(5, 300, true)]
    [InlineData(4, 300, false)]
    [InlineData(5, 299, false)]
    [InlineData(0, 0, false)]
    public void IsParkZoneIndexable_ShouldRequireFiveItemsAndRealDescription(int publicItemCount, int descriptionLength, bool expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.IsParkZoneIndexable(publicItemCount, descriptionLength));
    }

    [Theory]
    [InlineData(2, true)]
    [InlineData(1, false)]
    [InlineData(0, false)]
    public void IsParkZoneListIndexable_ShouldRequireTwoIndexableZones(int indexableZoneCount, bool expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.IsParkZoneListIndexable(indexableZoneCount));
    }

    [Theory]
    [InlineData(3, 300, true)]
    [InlineData(2, 300, false)]
    [InlineData(3, 299, false)]
    public void IsReferenceIndexable_ShouldRequireThreeLinksAndRealDescription(int linkCount, int descriptionLength, bool expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.IsReferenceIndexable(linkCount, descriptionLength));
    }

    [Theory]
    [InlineData(3, true)]
    [InlineData(2, false)]
    [InlineData(0, false)]
    public void IsCommentThreadIndexable_ShouldRequireThreeComments(int commentCount, bool expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.IsCommentThreadIndexable(commentCount));
    }

    [Theory]
    [InlineData(true, true)]
    [InlineData(false, false)]
    public void IsParkOpeningHoursIndexable_ShouldOnlyRequireScheduleData(bool hasScheduleData, bool expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.IsParkOpeningHoursIndexable(hasScheduleData));
    }

    [Theory]
    [InlineData(2, 300, true)]
    [InlineData(2, 299, false)]
    [InlineData(1, 600, false)]
    [InlineData(0, 0, false)]
    public void IsHistoryTimelineIndexable_ShouldRequireTwoEventsAndSubstantiveSummaries(int eventCount, int summaryLength, bool expected)
    {
        Assert.Equal(expected, SeoPageValuePolicy.IsHistoryTimelineIndexable(eventCount, summaryLength));
    }

    [Fact]
    public void MeasureHistoryTimelineSummaryLengths_ShouldCumulatePerExactLanguage()
    {
        List<AmusementPark.Core.Domain.History.HistoryEvent> events = new List<AmusementPark.Core.Domain.History.HistoryEvent>
        {
            new AmusementPark.Core.Domain.History.HistoryEvent
            {
                Summaries = new List<LocalizedText>
                {
                    new LocalizedText("fr", new string('a', 200)),
                    new LocalizedText("en", new string('b', 100)),
                },
            },
            new AmusementPark.Core.Domain.History.HistoryEvent
            {
                Summaries = new List<LocalizedText>
                {
                    new LocalizedText(" FR ", new string('c', 150)),
                },
            },
            new AmusementPark.Core.Domain.History.HistoryEvent(),
        };

        IReadOnlyDictionary<string, int> lengths = SeoPageValuePolicy.MeasureHistoryTimelineSummaryLengths(events);

        Assert.Equal(350, lengths["fr"]);
        Assert.Equal(100, lengths["en"]);
        Assert.Empty(SeoPageValuePolicy.MeasureHistoryTimelineSummaryLengths(Array.Empty<AmusementPark.Core.Domain.History.HistoryEvent>()));
    }
}
