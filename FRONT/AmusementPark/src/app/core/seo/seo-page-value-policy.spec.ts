import {
  INDEXABLE_PARK_ITEM_CATEGORIES,
  MINIMUM_INDEXABLE_COLLECTION_ENTRIES,
  MINIMUM_INDEXABLE_IMAGE_GALLERY_ENTRIES,
  MINIMUM_INDEXABLE_PARK_ITEM_DESCRIPTION_LENGTH,
  MINIMUM_WEATHER_FORECAST_DAYS,
  PARK_ITEM_TECHNICAL_CHARACTERISTIC_FIELDS,
  ParkItemSeoValueSignals,
  ParkItemTechnicalCharacteristicsSource,
  hasParkItemTechnicalCharacteristics,
  isCommentThreadIndexable,
  isHistoryTimelineIndexable,
  isParkImageGalleryPageIndexable,
  isParkItemCategoryIndexable,
  isParkItemClosedDefinitively,
  isParkItemImageGalleryPageIndexable,
  isParkItemIndexable,
  isParkItemListPageIndexable,
  isParkMapPageIndexable,
  isParkOpeningHoursIndexable,
  isParkZoneIndexable,
  isParkZoneListIndexable,
  isReferenceIndexable,
  isWeatherForecastIndexable,
  measureLocalizedDescriptionLengths,
  measureNormalizedDescriptionLength,
  measureParkItemDescriptionLengths,
  resolveIndexableHistoryTimelineLanguages,
  resolveIndexableParkItemLanguages,
  resolveIndexableParkZoneLanguages,
  resolveIndexableParkZoneListLanguages,
  resolveIndexableReferenceLanguages
} from './seo-page-value-policy';

describe('seo-page-value-policy', () => {
  it('exposes the frozen thresholds shared with the API policy', () => {
    expect(MINIMUM_INDEXABLE_IMAGE_GALLERY_ENTRIES).toBe(3);
    expect(MINIMUM_INDEXABLE_COLLECTION_ENTRIES).toBe(2);
    expect(MINIMUM_INDEXABLE_PARK_ITEM_DESCRIPTION_LENGTH).toBe(300);
    expect(MINIMUM_WEATHER_FORECAST_DAYS).toBe(1);
    expect(INDEXABLE_PARK_ITEM_CATEGORIES).toEqual(['Attraction', 'Show', 'Animal']);
  });

  it.each([
    [5, 300, true],
    [4, 300, false],
    [5, 299, false],
    [0, 0, false]
  ])('indexes a park zone only with five items and a real description (%s items, %s chars)', (itemCount: number, descriptionLength: number, expected: boolean) => {
    expect(isParkZoneIndexable(itemCount, descriptionLength)).toBe(expected);
  });

  it.each([
    [2, true],
    [1, false],
    [0, false]
  ])('indexes a park zone list only with two indexable zones (%s)', (indexableZoneCount: number, expected: boolean) => {
    expect(isParkZoneListIndexable(indexableZoneCount)).toBe(expected);
  });

  it('resolves zone, zone list, reference and history languages from per-language lengths', () => {
    const languages: string[] = ['en', 'fr', 'de'];

    expect(resolveIndexableParkZoneLanguages(5, { fr: 320, de: 300 }, languages)).toEqual(['fr', 'de']);
    expect(resolveIndexableParkZoneLanguages(4, { fr: 320 }, languages)).toEqual([]);
    expect(resolveIndexableParkZoneListLanguages({ fr: 2, en: 1 }, languages)).toEqual(['fr']);
    expect(resolveIndexableReferenceLanguages(3, { en: 300 }, languages)).toEqual(['en']);
    expect(resolveIndexableReferenceLanguages(2, { en: 300 }, languages)).toEqual([]);
    expect(resolveIndexableHistoryTimelineLanguages(2, { de: 300 }, '/de/park/park-1/demo/history', languages)).toEqual(['de']);
    expect(resolveIndexableHistoryTimelineLanguages(2, { de: 300 }, '/de/park/park-1/demo/history?page=2', languages)).toEqual([]);
    expect(resolveIndexableHistoryTimelineLanguages(1, { de: 300 }, '/de/park/park-1/demo/history', languages)).toEqual([]);
  });

  it.each([
    [3, 300, true],
    [2, 300, false],
    [3, 299, false]
  ])('indexes a reference only with three links and a real description (%s links, %s chars)', (linkCount: number, descriptionLength: number, expected: boolean) => {
    expect(isReferenceIndexable(linkCount, descriptionLength)).toBe(expected);
  });

  it.each([
    [3, true],
    [2, false],
    [0, false]
  ])('indexes a comment thread only from three comments (%s)', (commentCount: number, expected: boolean) => {
    expect(isCommentThreadIndexable(commentCount)).toBe(expected);
  });

  it.each([
    [true, true],
    [false, false]
  ])('indexes opening hours only when schedule data exists (%s)', (hasScheduleData: boolean, expected: boolean) => {
    expect(isParkOpeningHoursIndexable(hasScheduleData)).toBe(expected);
  });

  it.each([
    [2, 300, '/fr/park/park-1/demo/history', true],
    [2, 299, '/fr/park/park-1/demo/history', false],
    [1, 600, '/fr/park/park-1/demo/history', false],
    [2, 300, '/fr/park/park-1/demo/history?page=2', false]
  ])('indexes a history timeline only with two events and substantive summaries (%s events, %s chars)', (eventCount: number, summaryLength: number, url: string, expected: boolean) => {
    expect(isHistoryTimelineIndexable(eventCount, summaryLength, url)).toBe(expected);
  });

  it('measures localized description lengths under the neutral helper name', () => {
    expect(measureLocalizedDescriptionLengths([
      { languageCode: 'fr', value: new Array(301).join('a') },
      { languageCode: 'en', value: 'short' }
    ])).toEqual({ fr: 300, en: 5 });
  });

  it('never indexes park image galleries, item image galleries, park maps or park item lists', () => {
    expect(isParkImageGalleryPageIndexable()).toBe(false);
    expect(isParkItemImageGalleryPageIndexable()).toBe(false);
    expect(isParkMapPageIndexable()).toBe(false);
    expect(isParkItemListPageIndexable()).toBe(false);
  });

  it.each([
    [0, false],
    [1, true],
    [7, true]
  ])('indexes a weather page only when a forecast is available (%s days)', (forecastDayCount: number, expected: boolean) => {
    expect(isWeatherForecastIndexable(forecastDayCount)).toBe(expected);
  });

  it.each([
    ['Attraction', true],
    ['Show', true],
    ['Animal', true],
    ['Restaurant', false],
    ['Shop', false],
    ['Service', false],
    ['Transport', false],
    ['Hotel', false],
    ['Other', false]
  ])('only accepts experience categories (%s)', (category: string, expected: boolean) => {
    expect(isParkItemCategoryIndexable(category)).toBe(expected);
  });

  it('returns false without details or without any frozen technical field', () => {
    expect(hasParkItemTechnicalCharacteristics(null)).toBe(false);
    expect(hasParkItemTechnicalCharacteristics(undefined)).toBe(false);
    expect(hasParkItemTechnicalCharacteristics({})).toBe(false);
    expect(hasParkItemTechnicalCharacteristics({ model: '  ' })).toBe(false);
  });

  it('counts every frozen technical field', () => {
    for (const field of PARK_ITEM_TECHNICAL_CHARACTERISTIC_FIELDS) {
      const details: Record<string, string | number> = {};
      details[field] = field.endsWith('Id') || field.endsWith('Type') || field === 'model' ? 'value' : 1;
      expect(hasParkItemTechnicalCharacteristics(details as ParkItemTechnicalCharacteristicsSource), field).toBe(true);
    }
  });

  it.each([
    ['ClosedDefinitively', true],
    ['closed definitively', true],
    ['PermanentlyClosed', true],
    ['definitively-closed', true],
    ['fermé définitivement', true],
    ['Removed', false],
    ['dismantled', false],
    ['Operating', false],
    [null, false]
  ])('mirrors the API closed-definitively status (%s)', (status: string | null, expected: boolean) => {
    expect(isParkItemClosedDefinitively(status)).toBe(expected);
  });

  it('applies every indexability threshold per language', () => {
    const signals: ParkItemSeoValueSignals = buildSignals();

    expect(isParkItemIndexable(signals, 'fr')).toBe(true);
    expect(isParkItemIndexable(signals, 'en')).toBe(false);
    expect(isParkItemIndexable({ ...signals, category: 'Restaurant' }, 'fr')).toBe(false);
    expect(isParkItemIndexable({ ...signals, category: 'Service' }, 'fr')).toBe(false);
    expect(isParkItemIndexable({ ...signals, isPublishable: false }, 'fr')).toBe(false);
    expect(isParkItemIndexable({ ...signals, hasPhoto: false, hasTechnicalCharacteristics: false }, 'fr')).toBe(false);
    expect(isParkItemIndexable({ ...signals, hasPhoto: false }, 'fr')).toBe(true);
    expect(isParkItemIndexable({ ...signals, hasTechnicalCharacteristics: false }, 'fr')).toBe(true);
    expect(isParkItemIndexable({ ...signals, status: 'ClosedDefinitively' }, 'fr')).toBe(false);
    expect(isParkItemIndexable({ ...signals, status: 'Removed' }, 'fr')).toBe(true);
    expect(isParkItemIndexable({ ...signals, adminReviewStatus: 'NotRelevant' }, 'fr')).toBe(false);
    expect(resolveIndexableParkItemLanguages(signals, ['en', 'fr', 'de'])).toEqual(['fr']);
  });

  it.each([
    [null, 0],
    ['', 0],
    ['   ', 0],
    ['<p>Bonjour   le\n\tmonde</p>', 16],
    ['&lt;p&gt;Bonjour&lt;/p&gt;', 7],
    ['Caf&eacute; &amp; th&eacute;', 10],
    ['a&nbsp;&nbsp;b', 3],
    ['&#233;t&#xE9;', 3],
    ['&#128512;', 2],
    ['&inconnue;', 10],
    ['&#0;', 4],
    ['&#xD800;', 8],
    ['  <h2>Titre</h2>  <p>Texte</p>  ', 11]
  ])('normalizes description length like the API (%s)', (value: string | null, expected: number) => {
    expect(measureNormalizedDescriptionLength(value)).toBe(expected);
  });

  it('measures exact languages without fallback and keeps the first occurrence', () => {
    const lengths: Record<string, number> = measureParkItemDescriptionLengths([
      { languageCode: ' FR ', value: 'a'.repeat(300) },
      { languageCode: 'fr', value: 'b'.repeat(900) },
      { languageCode: 'EN', value: 'c'.repeat(299) },
      { languageCode: ' ', value: 'd'.repeat(900) }
    ]);

    expect(lengths).toEqual({ fr: 300, en: 299 });
    expect(measureParkItemDescriptionLengths(null)).toEqual({});
    expect(measureParkItemDescriptionLengths(undefined)).toEqual({});
  });
});

function buildSignals(): ParkItemSeoValueSignals {
  return {
    category: 'Attraction',
    isPublishable: true,
    hasPhoto: true,
    hasTechnicalCharacteristics: true,
    descriptionLengthByLanguage: { fr: 300, en: 299 },
    status: 'Operating',
    adminReviewStatus: 'Validated'
  };
}
