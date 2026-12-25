import type { MockedObject } from 'vitest';
import { Park } from '@app/models/parks/park';
import { ParkStatus } from '@app/models/parks/park-status';
import { CountryDisplayService } from '@shared/services/countries/country-display.service';
import { NaturalTextTruncatorService } from '@shared/services/text/natural-text-truncator.service';

import { mapParkToCardModel } from './park-card.mapper';

describe('mapParkToCardModel', () => {
  function createPark(overrides: Partial<Park> = {}): Park {
    return {
      id: 'park-1',
      name: ' Test Park ',
      countryCode: ' be ',
      city: ' Brussels ',
      street: ' Street ',
      postalCode: '1000',
      latitude: 50.12345,
      longitude: 3.98765,
      currentLogoImageId: ' logo-1 ',
      webSiteUrl: ' https://park.test ',
      descriptions: [
        { languageCode: 'en', value: '<p>Hello <strong>world</strong></p>' },
      ],
      ...overrides,
    };
  }

  it('maps public card fields with localized country names and compact description', () => {
    const countryDisplayService: MockedObject<CountryDisplayService> = {
      resolveLocalizedCountryName: vi
        .fn()
        .mockName('CountryDisplayService.resolveLocalizedCountryName'),
    } as unknown as MockedObject<CountryDisplayService>;
    countryDisplayService.resolveLocalizedCountryName.mockReturnValue(
      'Belgium',
    );

    const result = mapParkToCardModel(
      createPark(),
      'en',
      countryDisplayService,
    );

    expect(result.id).toBe('park-1');
    expect(result.name).toBe('Test Park');
    expect(result.countryCode).toBe('be');
    expect(result.locationLine).toBe('Brussels · Belgium');
    expect(result.addressLine).toBe('Street, 1000, Brussels');
    expect(result.coordinatesLine).toBe('50.123, 3.988');
    expect(result.shortDescription).toBe('Hello world');
    expect(result.status).toBe('Operating');
    expect(result.isClosedDefinitively).toBe(false);
  });

  it('maps the representative photo and falls back to null without one', () => {
    expect(
      mapParkToCardModel(createPark({ photoImageId: ' photo-1 ' }), 'en')
        .photoImageId,
    ).toBe('photo-1');
    expect(mapParkToCardModel(createPark(), 'en').photoImageId).toBeNull();
    expect(
      mapParkToCardModel(createPark({ photoImageId: '  ' }), 'en')
        .photoImageId,
    ).toBeNull();
  });

  it('marks permanently closed parks for public cards', () => {
    const result = mapParkToCardModel(
      createPark({ status: 'ClosedDefinitively' }),
      'en',
    );

    expect(result.status).toBe('ClosedDefinitively');
    expect(result.isClosedDefinitively).toBe(true);
  });

  it.each([
    ['Planned', 'parks.statuses.planned', false],
    ['UnderConstruction', 'parks.statuses.underConstruction', false],
    ['Operating', 'parks.statuses.operating', true],
    ['TemporarilyClosed', 'parks.statuses.temporarilyClosed', false],
    ['ClosedDefinitively', 'parks.statuses.closedDefinitively', false],
    ['Cancelled', 'parks.statuses.cancelled', false],
  ] as const)(
    'maps the %s lifecycle badge and visitability',
    (status: ParkStatus, statusLabelKey: string | null, isOpenToVisitors: boolean) => {
      const result = mapParkToCardModel(createPark({ status }), 'en');

      expect(result.status).toBe(status);
      expect(result.statusLabelKey).toBe(statusLabelKey);
      expect(result.isOpenToVisitors).toBe(isOpenToVisitors);
    },
  );

  it('returns null coordinate fields when coordinates are not finite', () => {
    const result = mapParkToCardModel(
      createPark({ latitude: Number.NaN, longitude: Number.POSITIVE_INFINITY }),
      'en',
    );

    expect(result.latitude).toBeNull();
    expect(result.longitude).toBeNull();
    expect(result.coordinatesLine).toBeNull();
  });

  it('truncates long descriptions and returns null for empty descriptions', () => {
    const longDescription: string = 'a'.repeat(200);
    const textTruncator: NaturalTextTruncatorService =
      new NaturalTextTruncatorService();

    expect(
      mapParkToCardModel(
        createPark({
          descriptions: [{ languageCode: 'en', value: longDescription }],
        }),
        'en',
        null,
        textTruncator,
      ).shortDescription,
    ).toBe(`${'a'.repeat(137)}...`);
    expect(
      mapParkToCardModel(createPark({ descriptions: [] }), 'en')
        .shortDescription,
    ).toBeNull();
  });

  it('maps category counters in display order with their count labels', () => {
    const result = mapParkToCardModel(
      createPark({
        countsByCategory: [
          { category: 'Service', count: 3 },
          { category: 'Attraction', count: 26 },
          { category: 'Restaurant', count: 5 },
        ],
      }),
      'en',
    );

    expect(result.metrics.map((metric) => metric.category)).toEqual([
      'Attraction',
      'Restaurant',
      'Service',
    ]);
    expect(result.metrics.map((metric) => metric.count)).toEqual([26, 5, 3]);
    // The label keys point at the home counts plural groups, like the
    // featured park mapper builds them.
    expect(result.metrics[0].labelKey).toBe('home.counts.attraction');
    expect(result.metrics[1].labelKey).toBe('home.counts.restaurant');
    expect(result.metrics[2].labelKey).toBe('home.counts.service');
  });

  it('omits absent, null and zero category counters instead of showing them', () => {
    expect(mapParkToCardModel(createPark(), 'en').metrics).toEqual([]);
    expect(
      mapParkToCardModel(createPark({ countsByCategory: null }), 'en').metrics,
    ).toEqual([]);
    const metrics = mapParkToCardModel(
      createPark({
        countsByCategory: [
          { category: 'Attraction', count: 0 },
          { category: 'Hotel', count: 2 },
        ],
      }),
      'en',
    ).metrics;
    expect(metrics).toHaveLength(1);
    expect(metrics[0].category).toBe('Hotel');
    expect(metrics[0].count).toBe(2);
    expect(metrics[0].labelKey).toBe('home.counts.hotel');
  });
});
