import { ImageCategory } from '@app/models/images/image-category';
import { ImageDto } from '@app/models/images/image-dto';
import { ImageOwnerType } from '@app/models/images/image-owner-type';
import { Park } from '@app/models/parks/park';

import { resolveWebsiteDisplayHost } from './park-detail-info.mapper';
import { mapParkToDetailViewModel } from './park-detail-view.mapper';

describe('mapParkToDetailViewModel lifecycle actions', () => {
  const operatingPark: Park = {
    id: 'park-1',
    name: 'Example Park',
    status: 'Operating',
    latitude: 48,
    longitude: 2
  };

  it('shows only the website host in the sidebar row while keeping the full link target', () => {
    const parkWithWebsite: Park = { ...operatingPark, webSiteUrl: 'https://www.europapark.de/fr/accueil' };
    const viewModel = mapParkToDetailViewModel(parkWithWebsite, 'fr', { countryName: 'Allemagne' });
    const websiteRow = viewModel.practicalRows.find((row) => row.labelKey === 'parks.fields.website');

    expect(websiteRow?.value).toBe('www.europapark.de');
    expect(websiteRow?.externalUrl).toBe('https://www.europapark.de/fr/accueil');
  });

  it('resolves website display hosts for common URL shapes', () => {
    expect(resolveWebsiteDisplayHost('https://www.europapark.de/fr')).toBe('www.europapark.de');
    expect(resolveWebsiteDisplayHost('http://le-fleury.fr')).toBe('le-fleury.fr');
    expect(resolveWebsiteDisplayHost('www.parc-exemple.fr/visite')).toBe('www.parc-exemple.fr');
    expect(resolveWebsiteDisplayHost('parc-exemple.fr')).toBe('parc-exemple.fr');
  });

  it('exposes the item map only when a public item is geolocated', () => {
    expect(mapParkToDetailViewModel(operatingPark, 'en', {}, { mappableItemsCount: 0 }).mapLink).toBeNull();
    expect(mapParkToDetailViewModel(operatingPark, 'en', {}, { mappableItemsCount: 1 }).mapLink).not.toBeNull();
    expect(mapParkToDetailViewModel(operatingPark, 'en', {}, { mappableItemsCount: 0, officialMapsCount: 1 }).mapLink).not.toBeNull();
  });

  it('keeps visit planning actions for operating parks only', () => {
    const plannedPark: Park = { ...operatingPark, status: 'Planned' };

    expect(mapParkToDetailViewModel(operatingPark, 'en').weatherLink).not.toBeNull();
    expect(mapParkToDetailViewModel(operatingPark, 'en').openingHoursLink).not.toBeNull();
    expect(mapParkToDetailViewModel(
      operatingPark,
      'en',
      {},
      {},
      [],
      [],
      [],
      null,
      false,
      false,
      false,
      true
    ).pricingLink).toEqual([
      '/', 'en', 'park', 'park-1', 'example-park', 'pricing'
    ]);
    expect(mapParkToDetailViewModel(plannedPark, 'en').weatherLink).toBeNull();
    expect(mapParkToDetailViewModel(plannedPark, 'en').openingHoursLink).toBeNull();
    expect(mapParkToDetailViewModel(plannedPark, 'en').pricingLink).toBeNull();
  });

  it('carries the opening hours and weather data flags through to the view model', () => {
    const defaultViewModel = mapParkToDetailViewModel(operatingPark, 'en');
    expect(defaultViewModel.hasOpeningHoursData).toBe(false);
    expect(defaultViewModel.hasWeatherForecast).toBe(false);

    const viewModelWithData = mapParkToDetailViewModel(
      operatingPark,
      'en',
      {},
      {},
      [],
      [],
      [],
      null,
      false,
      false,
      false,
      false,
      true,
      true
    );
    expect(viewModelWithData.hasOpeningHoursData).toBe(true);
    expect(viewModelWithData.hasWeatherForecast).toBe(true);
  });

  it('carries the weekly opening hours rules through to the view model, empty by default', () => {
    expect(mapParkToDetailViewModel(operatingPark, 'en').openingHoursWeeklyRules).toEqual([]);

    const weeklyRules = [{
      daysOfWeek: ['Saturday', 'Sunday'],
      isClosed: false,
      sortOrder: 1,
      timeRanges: [{ opensAt: '10:00', closesAt: '18:00', closesNextDay: false, lastAdmissionNextDay: false }],
    }];
    const viewModel = mapParkToDetailViewModel(
      operatingPark,
      'en',
      {},
      {},
      [],
      [],
      [],
      null,
      false,
      false,
      false,
      false,
      true,
      false,
      weeklyRules
    );
    expect(viewModel.openingHoursWeeklyRules).toEqual(weeklyRules);
  });

  it('uses a published park photo as hero and keeps the logo only as fallback', () => {
    const parkWithLogo: Park = { ...operatingPark, currentLogoImageId: 'logo-1' };
    const photo: ImageDto = {
      id: 'photo-1',
      category: ImageCategory.PARK,
      ownerType: ImageOwnerType.PARK,
      ownerId: 'park-1',
      isCurrent: false,
      isPublished: true,
      isWatermarked: false,
      width: 1200,
      height: 800,
      sizeInBytes: 1024,
      altTexts: [],
      captions: [],
      credits: [],
      tagIds: [],
      createdAt: '2026-12-17T00:00:00Z',
      updatedAt: '2026-12-17T00:00:00Z'
    };

    expect(mapParkToDetailViewModel(parkWithLogo, 'en', {}, {}, [photo]).heroImageId).toBe('photo-1');
    expect(mapParkToDetailViewModel(parkWithLogo, 'en').heroImageId).toBe('logo-1');
    expect(mapParkToDetailViewModel(
      parkWithLogo, 'en', {}, {}, [{ ...photo, category: ImageCategory.LOGO }]).heroImageId).toBe('logo-1');
  });

  it('does not expose pricing when the operating park has no current public offer', () => {
    expect(mapParkToDetailViewModel(operatingPark, 'en').pricingLink).toBeNull();
  });
});
