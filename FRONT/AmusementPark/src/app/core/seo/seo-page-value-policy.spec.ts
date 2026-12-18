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
  isParkImageGalleryPageIndexable,
  isParkItemCategoryIndexable,
  isParkItemClosedDefinitively,
  isParkItemImageGalleryPageIndexable,
  isParkItemIndexable,
  isParkItemListPageIndexable,
  isParkMapPageIndexable,
  isWeatherForecastIndexable,
  measureNormalizedDescriptionLength,
  measureParkItemDescriptionLengths,
  resolveIndexableParkItemLanguages
} from './seo-page-value-policy';

describe('seo-page-value-policy', () => {
  it('exposes the frozen thresholds shared with the API policy', () => {
    expect(MINIMUM_INDEXABLE_IMAGE_GALLERY_ENTRIES).toBe(3);
    expect(MINIMUM_INDEXABLE_COLLECTION_ENTRIES).toBe(2);
    expect(MINIMUM_INDEXABLE_PARK_ITEM_DESCRIPTION_LENGTH).toBe(300);
    expect(MINIMUM_WEATHER_FORECAST_DAYS).toBe(1);
    expect(INDEXABLE_PARK_ITEM_CATEGORIES).toEqual(['Attraction', 'Show', 'Animal']);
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
