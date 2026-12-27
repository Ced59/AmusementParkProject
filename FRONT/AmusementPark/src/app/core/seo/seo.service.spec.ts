import { DOCUMENT } from '@angular/common';
import { TestBed } from '@angular/core/testing';

import { SeoService } from './seo.service';
import { SsrRedirectService } from '../ssr/ssr-redirect.service';
import { ParkDetailViewModel } from '@features/public/parks/models/park-detail-view.model';
import { ParkReferenceDetailViewModel } from '@features/public/parks/models/park-reference-detail-view.model';
import {
  ParkItemDetailSeoSignalsViewModel,
  ParkItemDetailViewModel
} from '@features/public/park-items/models/park-item-detail-view.model';
import {
  HistoryArticlePageViewModel,
  HistoryTimelinePageViewModel,
} from '@features/public/history/models/history-view.model';
import { StandaloneAttraction } from '@app/models/standalone-attractions/standalone-attraction';
import { Park } from '@app/models/parks/park';
import { ParkStatus } from '@app/models/parks/park-status';
import { ParkItem } from '@app/models/parks/park-item';
import { TechnicalPage } from '@app/models/technical-pages/technical-page';
import { VideoDto } from '@app/models/videos/video-dto';
import { VideoHostingProvider } from '@app/models/videos/video-hosting-provider';
import { VideoOwnerType } from '@app/models/videos/video-owner-type';
import { VideoType } from '@app/models/videos/video-type';
import { CommentThread } from '@app/models/comments/comment.models';

describe('SeoService', () => {
  let service: SeoService;
  let documentRef: Document;

  beforeEach(() => {
    TestBed.configureTestingModule({});

    service = TestBed.inject(SeoService);
    documentRef = TestBed.inject(DOCUMENT);
    clearManagedSeoTags();
  });

  afterEach(() => {
    clearManagedSeoTags();
  });

  it('applies dedicated locale-neutral metadata to the language entry page', () => {
    service.applyRouteDefaults('/');

    expect(documentRef.title).toBe('Choose your language · Choisis ta langue — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toContain('français');
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readMetaContent('meta[property="og:url"]')).toBe('http://localhost:4200/');
    expect(readMetaContent('meta[property="og:locale"]')).toBeNull();
    expect(readOpenGraphLocaleAlternates()).toEqual([]);
  });

  it('keeps private Park Fit criteria out of indexed and alternate pages', () => {
    service.applyParkFitSeo(
      'Trouve un parc adapté à ton groupe',
      'Compare les parcs sans enregistrer tes critères.',
      '/fr/park-fit'
    );

    expect(documentRef.title).toBe('Trouve un parc adapté à ton groupe');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,nofollow,noarchive');
    expect(readMetaContent('meta[name="googlebot"]')).toBe('noindex,nofollow,noarchive');
    expect(readCanonicalHref()).toBe('http://localhost:4200/fr/park-fit');
    expect(readOpenGraphLocaleAlternates()).toEqual([]);
  });

  it('adds a localized token-free breadcrumb to a private trip invitation', () => {
    service.applyRouteDefaults('/fr/trip-invitations/opaque-secret');

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,nofollow,noarchive');
    expect(readCanonicalHref()).toBe('http://localhost:4200/fr/trip-invitations');
    expect(JSON.stringify(readJsonLdScripts())).not.toContain('opaque-secret');
    expect(readBreadcrumbElements()).toEqual([
      expect.objectContaining({ position: 1, name: 'Accueil', item: 'http://localhost:4200/fr/home' }),
      expect.objectContaining({ position: 2, name: 'Invitation privée', item: 'http://localhost:4200/fr/trip-invitations' })
    ]);
  });

  it('adds localized parent breadcrumbs to the private Park Fit results page', () => {
    service.applyParkFitResultsSeo(
      'Résultats Park Fit',
      'Résultats expliqués.',
      '/fr/park-fit/results',
      'fr',
      'Accueil',
      'Park Fit',
      'Résultats'
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,nofollow,noarchive');
    expect(readOpenGraphLocaleAlternates()).toEqual([]);
    expect(readBreadcrumbElements()).toEqual([
      expect.objectContaining({ position: 1, name: 'Accueil', item: 'http://localhost:4200/fr/home' }),
      expect.objectContaining({ position: 2, name: 'Park Fit', item: 'http://localhost:4200/fr/park-fit' }),
      expect.objectContaining({ position: 3, name: 'Résultats', item: 'http://localhost:4200/fr/park-fit/results' })
    ]);
  });

  it('adds the complete private breadcrumb to the Park Fit comparison page', () => {
    service.applyParkFitComparisonSeo(
      'Comparaison Park Fit',
      'Compare les différences entre les parcs.',
      '/fr/park-fit/compare',
      'fr',
      'Accueil',
      'Park Fit',
      'Résultats',
      'Comparaison'
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,nofollow,noarchive');
    expect(readOpenGraphLocaleAlternates()).toEqual([]);
    expect(readBreadcrumbElements()).toEqual([
      expect.objectContaining({ position: 1, name: 'Accueil', item: 'http://localhost:4200/fr/home' }),
      expect.objectContaining({ position: 2, name: 'Park Fit', item: 'http://localhost:4200/fr/park-fit' }),
      expect.objectContaining({ position: 3, name: 'Résultats', item: 'http://localhost:4200/fr/park-fit/results' }),
      expect.objectContaining({ position: 4, name: 'Comparaison', item: 'http://localhost:4200/fr/park-fit/compare' })
    ]);
  });

  it('requests a permanent redirect when the requested park slug is wrong', () => {
    const parkId = '81643366-3581-44a0-8b9b-78d5dcd513cf';
    const park: ParkDetailViewModel = buildParkDetail({ name: 'Europa-Park' });
    const redirectSpy = vi.spyOn(TestBed.inject(SsrRedirectService), 'setPermanentRedirect');

    service.applyParkDetailSeo(park, 'fr', `/fr/park/${parkId}/slug-faux`, `/fr/park/${parkId}/europa-park`);

    expect(redirectSpy).toHaveBeenCalledTimes(1);
    expect(redirectSpy).toHaveBeenCalledWith(`http://localhost:4200/fr/park/${parkId}/europa-park`);
  });

  it('preserves content query parameters on the slug redirect of a historical snapshot', () => {
    const parkId = '81643366-3581-44a0-8b9b-78d5dcd513cf';
    const redirectSpy = vi.spyOn(TestBed.inject(SsrRedirectService), 'setPermanentRedirect');

    service.applyParkHistoricalSnapshotSeo(
      'Europa-Park en 2024',
      'Description du snapshot.',
      'Europa-Park',
      true,
      `/fr/park/${parkId}/slug-faux/history/2024?month=6&day=15`,
      `/fr/park/${parkId}/europa-park/history/2024`
    );

    expect(redirectSpy).toHaveBeenCalledTimes(1);
    expect(redirectSpy).toHaveBeenCalledWith(
      `http://localhost:4200/fr/park/${parkId}/europa-park/history/2024?month=6&day=15`
    );
  });

  it('drops tracking parameters from the slug redirect target while keeping content ones', () => {
    const parkId = '81643366-3581-44a0-8b9b-78d5dcd513cf';
    const park: ParkDetailViewModel = buildParkDetail({ name: 'Europa-Park' });
    const redirectSpy = vi.spyOn(TestBed.inject(SsrRedirectService), 'setPermanentRedirect');

    service.applyParkDetailSeo(
      park,
      'fr',
      `/fr/park/${parkId}/slug-faux?utm_source=mail&page=2`,
      `/fr/park/${parkId}/europa-park`
    );

    expect(redirectSpy).toHaveBeenCalledTimes(1);
    expect(redirectSpy).toHaveBeenCalledWith(`http://localhost:4200/fr/park/${parkId}/europa-park?page=2`);
  });

  it('does not request a redirect when the requested park slug is already canonical', () => {
    const parkId = '81643366-3581-44a0-8b9b-78d5dcd513cf';
    const park: ParkDetailViewModel = buildParkDetail({ name: 'Europa-Park' });
    const redirectSpy = vi.spyOn(TestBed.inject(SsrRedirectService), 'setPermanentRedirect');

    service.applyParkDetailSeo(park, 'fr', `/fr/park/${parkId}/europa-park?utm_source=mail`, `/fr/park/${parkId}/europa-park`);

    expect(redirectSpy).not.toHaveBeenCalled();
  });

  it('uses the park primary photo as the Open Graph image', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      primaryPhoto: {
        imageId: 'park-photo 1',
      } as ParkDetailViewModel['primaryPhoto'],
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/park-photo%201/social-preview-v2',
    );
    expect(readMetaContent('meta[property="og:image:secure_url"]')).toBe(
      'https://localhost:44391/images/binary/park-photo%201/social-preview-v2',
    );
    expect(readMetaContent('meta[property="og:image:width"]')).toBeNull();
    expect(readMetaContent('meta[property="og:image:height"]')).toBeNull();
    expect(readMetaContent('meta[property="og:image:type"]')).toBe('image/jpeg');
    expect(readMetaContent('meta[property="og:image:alt"]')).toBe('Demo Park');
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'https://localhost:44391/images/binary/park-photo%201/social-preview-v2',
    );
  });

  it('uses natural French prepositions for a park city and country', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      name: 'Denain Évasion',
      city: 'Denain',
      countryName: 'France',
      description: null,
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/denain-evasion');

    expect(readMetaContent('meta[property="og:title"]')).toBe(
      'Guide de Denain Évasion à Denain, en France — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[property="og:description"]')).toContain(
      'Denain Évasion à Denain, en France',
    );
  });

  it('advertises the existing park subpages in the park title and fallback description', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      description: null,
      openingHoursLink: ['/fr/park/park-1/demo-park/opening-hours'],
      pricingLink: ['/fr/park/park-1/demo-park/pricing'],
      weatherLink: ['/fr/park/park-1/demo-park/weather'],
      hasOpeningHoursData: true,
      hasWeatherForecast: true,
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    expect(documentRef.title).toBe(
      'Demo Park : horaires, tarifs et météo — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Découvre Demo Park : horaires, tarifs et météo, attractions, restaurants, hôtels et carte du parc.',
    );
  });

  it('advertises a single existing park subpage in the park title', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      openingHoursLink: ['/en/park/park-1/demo-park/opening-hours'],
      hasOpeningHoursData: true,
    });

    service.applyParkDetailSeo(park, 'en', '/en/park/park-1/demo-park');

    expect(documentRef.title).toBe('Demo Park: opening hours — Amusement Parks Fun');
  });

  it('does not advertise opening hours or weather when the park page has no such data', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      description: null,
      openingHoursLink: ['/fr/park/park-1/demo-park/opening-hours'],
      pricingLink: ['/fr/park/park-1/demo-park/pricing'],
      weatherLink: ['/fr/park/park-1/demo-park/weather'],
      hasOpeningHoursData: false,
      hasWeatherForecast: false,
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    expect(documentRef.title).toBe('Demo Park : tarifs — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Découvre Demo Park : tarifs, attractions, restaurants, hôtels et carte du parc.',
    );
  });

  it('keeps the location in the description when the title drops it to stay within the length budget', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      name: 'Denain Évasion',
      city: 'Denain',
      countryName: 'France',
      countryCode: 'FR',
      description: null,
      openingHoursLink: ['/fr/park/park-1/denain-evasion/opening-hours'],
      pricingLink: ['/fr/park/park-1/denain-evasion/pricing'],
      weatherLink: ['/fr/park/park-1/denain-evasion/weather'],
      hasOpeningHoursData: true,
      hasWeatherForecast: true,
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/denain-evasion');

    expect(documentRef.title).toBe(
      'Denain Évasion : horaires, tarifs et météo — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Découvre Denain Évasion à Denain, en France : horaires, tarifs et météo, attractions, restaurants, hôtels et carte du parc.',
    );
  });

  it('trims advertised subpages from the park title when the park name is long', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      name: 'Parc des Découvertes et des Merveilles',
      openingHoursLink: ['/fr/park/park-1/demo-park/opening-hours'],
      pricingLink: ['/fr/park/park-1/demo-park/pricing'],
      weatherLink: ['/fr/park/park-1/demo-park/weather'],
      hasOpeningHoursData: true,
      hasWeatherForecast: true,
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    expect(documentRef.title).toBe(
      'Parc des Découvertes et des Merveilles : horaires — Amusement Parks Fun',
    );
  });

  it('exposes the park primary photo as the park JSON-LD image', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      primaryPhoto: {
        imageId: 'park-photo 1',
      } as ParkDetailViewModel['primaryPhoto'],
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    const parkJsonLd: Record<string, unknown> | undefined = readJsonLdScripts().find(
      (value: Record<string, unknown>): boolean => value['name'] === park.name,
    );
    expect(parkJsonLd?.['image']).toBe(
      'https://localhost:44391/images/binary/park-photo%201',
    );
  });

  it('omits the park JSON-LD image when the park has no photo', () => {
    const park: ParkDetailViewModel = buildParkDetail();

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    const parkJsonLd: Record<string, unknown> | undefined = readJsonLdScripts().find(
      (value: Record<string, unknown>): boolean => value['name'] === park.name,
    );
    expect(parkJsonLd).toBeDefined();
    expect(parkJsonLd?.['image']).toBeUndefined();
  });

  it('publishes openingHoursSpecification built from the real weekly rules of the park', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      isOpenToVisitors: true,
      openingHoursWeeklyRules: [
        {
          daysOfWeek: ['Saturday', 'Sunday'],
          isClosed: false,
          sortOrder: 2,
          timeRanges: [{ opensAt: '10:00', closesAt: '18:00', closesNextDay: false, lastAdmissionNextDay: false }],
        },
        {
          daysOfWeek: ['friday', 'Monday', 'Wednesday', 'Tuesday', 'Thursday'],
          isClosed: false,
          sortOrder: 1,
          timeRanges: [{ opensAt: '09:30', closesAt: '19:00', closesNextDay: false, lastAdmissionNextDay: false }],
        },
        {
          daysOfWeek: ['Wednesday'],
          isClosed: true,
          sortOrder: 3,
          timeRanges: [],
        },
      ],
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    const parkJsonLd: Record<string, unknown> | undefined = readJsonLdScripts().find(
      (value: Record<string, unknown>): boolean => value['name'] === park.name,
    );
    expect(parkJsonLd?.['openingHoursSpecification']).toEqual([
      {
        '@type': 'OpeningHoursSpecification',
        dayOfWeek: ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday'],
        opens: '09:30',
        closes: '19:00',
      },
      {
        '@type': 'OpeningHoursSpecification',
        dayOfWeek: ['Saturday', 'Sunday'],
        opens: '10:00',
        closes: '18:00',
      },
    ]);
  });

  it('omits openingHoursSpecification when no weekly rule is usable', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      isOpenToVisitors: true,
      openingHoursWeeklyRules: [
        {
          daysOfWeek: ['Funday'],
          isClosed: false,
          sortOrder: 1,
          timeRanges: [{ opensAt: '09:00', closesAt: '18:00', closesNextDay: false, lastAdmissionNextDay: false }],
        },
        {
          daysOfWeek: ['Monday'],
          isClosed: false,
          sortOrder: 2,
          timeRanges: [{ opensAt: '9h00', closesAt: '18:00', closesNextDay: false, lastAdmissionNextDay: false }],
        },
        {
          daysOfWeek: ['Tuesday'],
          isClosed: true,
          sortOrder: 3,
          timeRanges: [{ opensAt: '09:00', closesAt: '18:00', closesNextDay: false, lastAdmissionNextDay: false }],
        },
      ],
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    const parkJsonLd: Record<string, unknown> | undefined = readJsonLdScripts().find(
      (value: Record<string, unknown>): boolean => value['name'] === park.name,
    );
    expect(parkJsonLd?.['openingHoursSpecification']).toBeUndefined();
  });

  it('omits openingHoursSpecification for a park that is not open to visitors', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      status: 'ClosedDefinitively',
      isOpenToVisitors: false,
      openingHoursWeeklyRules: [
        {
          daysOfWeek: ['Monday'],
          isClosed: false,
          sortOrder: 1,
          timeRanges: [{ opensAt: '09:00', closesAt: '18:00', closesNextDay: false, lastAdmissionNextDay: false }],
        },
      ],
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    const parkJsonLd: Record<string, unknown> | undefined = readJsonLdScripts().find(
      (value: Record<string, unknown>): boolean => value['name'] === park.name,
    );
    expect(parkJsonLd?.['openingHoursSpecification']).toBeUndefined();
  });

  it('publishes WebSite and Organization JSON-LD on the home page', () => {
    service.applyHomeSeo('fr', '/fr/home');

    const scripts: Array<Record<string, unknown>> = readJsonLdScripts();
    const website: Record<string, unknown> | undefined = scripts.find(
      (value: Record<string, unknown>): boolean => value['@type'] === 'WebSite',
    );
    const organization: Record<string, unknown> | undefined = scripts.find(
      (value: Record<string, unknown>): boolean => value['@type'] === 'Organization',
    );

    expect(website?.['name']).toBe('Amusement Parks Fun');
    expect(website?.['url']).toBe('http://localhost:4200/');
    expect(website?.['inLanguage']).toBe('fr');
    expect(organization?.['name']).toBe('Amusement Parks Fun');
    expect(organization?.['url']).toBe('http://localhost:4200/');
    expect(organization?.['logo']).toBe(
      'http://localhost:4200/assets/general-icon/logo-amusementpark.png',
    );
  });

  it('does not publish site JSON-LD on other static pages', () => {
    service.applyRouteDefaults('/fr/rankings');

    const scripts: Array<Record<string, unknown>> = readJsonLdScripts();
    expect(scripts.find(
      (value: Record<string, unknown>): boolean => value['@type'] === 'WebSite',
    )).toBeUndefined();
    expect(scripts.find(
      (value: Record<string, unknown>): boolean => value['@type'] === 'Organization',
    )).toBeUndefined();
  });

  it.each([
    ['Planned', 'projet annoncé'],
    ['UnderConstruction', 'en construction'],
    ['TemporarilyClosed', 'fermé temporairement'],
    ['ClosedDefinitively', 'fermé définitivement'],
    ['Cancelled', 'projet annulé'],
  ] as const)(
    'uses lifecycle-aware metadata for %s parks',
    (status: ParkStatus, expectedLabel: string) => {
      const park: ParkDetailViewModel = buildParkDetail({
        status,
        description: 'Viens profiter du parc ouvert tous les jours.',
      });

      service.applyParkDetailSeo(
        park,
        'fr',
        '/fr/park/park-1/demo-park',
      );

      expect(readMetaContent('meta[property="og:title"]')).toContain(
        expectedLabel,
      );
      expect(readMetaContent('meta[property="og:description"]')).toContain(
        expectedLabel,
      );
      expect(readMetaContent('meta[property="og:description"]')).not.toContain(
        'ouvert tous les jours',
      );

      const parkJsonLd: Record<string, unknown> | undefined = readJsonLdScripts().find(
        (value: Record<string, unknown>): boolean => value['name'] === park.name,
      );
      const expectedSchemaType: string = status === 'Planned'
        || status === 'UnderConstruction'
        || status === 'Cancelled'
        ? 'Place'
        : 'AmusementPark';

      expect(parkJsonLd?.['@type']).toBe(expectedSchemaType);
      expect(parkJsonLd?.['openingHours']).toBeUndefined();
      expect(parkJsonLd?.['openingHoursSpecification']).toBeUndefined();
      expect(parkJsonLd?.['additionalProperty']).toEqual({
        '@type': 'PropertyValue',
        name: 'lifecycleStatus',
        value: status,
      });
    },
  );

  it.each([
    ['weather', 'Météo indisponible'],
    ['openingHours', 'Horaires indisponibles'],
    ['pricing', 'Tarifs actuels indisponibles'],
  ] as const)('keeps unavailable %s pages noindex and canonicalized to the park detail', (feature, expectedTitle) => {
    service.applyParkUnavailableFeatureSeo(
      { name: 'Future Park', status: 'Planned' } as Park,
      feature,
      'fr',
      `/fr/park/park-1/future-park/${feature === 'weather' ? 'weather' : feature === 'pricing' ? 'pricing' : 'opening-hours'}`,
      null,
      '/fr/park/park-1/future-park',
    );

    expect(documentRef.title).toContain(expectedTitle);
    expect(readMetaContent('meta[name="description"]')).toContain('projet annoncé');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBe('http://localhost:4200/fr/park/park-1/future-park');
    expect(readOpenGraphLocaleAlternates()).toEqual([]);
    expect(readJsonLdScripts()).toEqual([]);
  });

  it('keeps the supplied description for an operating park', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      status: 'Operating',
      description: 'Description opérationnelle vérifiée.',
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    expect(readMetaContent('meta[property="og:description"]')).toBe(
      'Description opérationnelle vérifiée.',
    );
  });

  it('avoids saying a park is directly à a country in French', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      city: null,
      countryCode: 'FR',
      countryName: 'France',
      description: null,
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    expect(readMetaContent('meta[property="og:title"]')).toBe(
      'Guide de Demo Park en France — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[property="og:title"]')).not.toContain(
      ' à France',
    );
  });

  it('uses au for French park metadata in a masculine country', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      city: 'Montréal',
      countryCode: 'ca',
      countryName: 'Canada',
      description: null,
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    expect(readMetaContent('meta[property="og:title"]')).toBe(
      'Guide de Demo Park à Montréal, au Canada — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[property="og:description"]')).toContain(
      'Demo Park à Montréal, au Canada',
    );
  });

  it('uses aux for French park metadata in a plural country', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      city: 'Orlando',
      countryCode: 'US',
      countryName: 'États-Unis',
      description: null,
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    expect(readMetaContent('meta[property="og:title"]')).toBe(
      'Guide de Demo Park à Orlando, aux États-Unis — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[property="og:description"]')).toContain(
      'Demo Park à Orlando, aux États-Unis',
    );
  });

  it.each([
    { countryCode: 'MC', countryName: 'Monaco', expectedContext: 'à Monaco' },
    {
      countryCode: 'SG',
      countryName: 'Singapour',
      expectedContext: 'à Singapour',
    },
    {
      countryCode: 'BD',
      countryName: 'Bangladesh',
      expectedContext: 'au Bangladesh',
    },
    {
      countryCode: 'KZ',
      countryName: 'Kazakhstan',
      expectedContext: 'au Kazakhstan',
    },
    {
      countryCode: 'CV',
      countryName: 'Cap-Vert',
      expectedContext: 'au Cap-Vert',
    },
    {
      countryCode: 'WS',
      countryName: 'Samoa',
      expectedContext: 'aux Samoa',
    },
    {
      countryCode: 'DJ',
      countryName: 'Djibouti',
      expectedContext: 'à Djibouti',
    },
    {
      countryCode: 'BB',
      countryName: 'Barbade',
      expectedContext: 'à la Barbade',
    },
    {
      countryCode: 'BY',
      countryName: 'Biélorussie',
      expectedContext: 'en Biélorussie',
    },
    {
      countryCode: 'KI',
      countryName: 'Kiribati',
      expectedContext: 'aux Kiribati',
    },
    {
      countryCode: 'VA',
      countryName: 'État de la Cité du Vatican',
      expectedContext: 'à l’État de la Cité du Vatican',
    },
  ])(
    'uses $expectedContext for French park metadata',
    ({ countryCode, countryName, expectedContext }) => {
      const park: ParkDetailViewModel = buildParkDetail({
        city: null,
        countryCode,
        countryName,
        description: null,
      });

      service.applyParkDetailSeo(
        park,
        'fr',
        '/fr/park/park-1/demo-park',
      );

      expect(readMetaContent('meta[property="og:title"]')).toContain(
        `Demo Park ${expectedContext}`,
      );
      expect(readMetaContent('meta[property="og:description"]')).toContain(
        `Demo Park ${expectedContext}`,
      );
    },
  );

  it('uses neutral location context in other languages to avoid country grammar errors', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      city: 'Zürich',
      countryCode: 'CH',
      countryName: 'Schweiz',
      description: null,
    });

    service.applyParkDetailSeo(park, 'de', '/de/park/park-1/demo-park');

    expect(readMetaContent('meta[property="og:title"]')).toBe(
      'Parkprofil Demo Park — Zürich, Schweiz — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[property="og:description"]')).toContain(
      'Demo Park — Zürich, Schweiz',
    );
    expect(readMetaContent('meta[property="og:description"]')).not.toContain(
      'in Schweiz',
    );
  });

  it('uses the park item hero photo as the Open Graph image', () => {
    const detail: ParkItemDetailViewModel = buildParkItemDetail({
      heroPhoto: {
        imageId: 'item-photo-1',
      } as ParkItemDetailViewModel['heroPhoto'],
    });

    service.applyParkItemDetailSeo(
      detail,
      'fr',
      '/fr/park/park-1/demo-park/item/item-1/demo-item',
    );

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/item-photo-1/social-preview-v2',
    );
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'https://localhost:44391/images/binary/item-photo-1/social-preview-v2',
    );
  });

  it.each([
    ['fr', 'Starfish était un manège circulaire.'],
    ['de', 'Starfish war ein Rundfahrgeschäft.']
  ])('extracts the %s park item description from prose without repeating its heading', (language, prose) => {
    const detail: ParkItemDetailViewModel = buildParkItemDetail({
      name: 'Starfish',
      description: `<h2>Starfish</h2><p>${prose}</p>`
    });

    service.applyParkItemDetailSeo(detail, language, `/${language}/park/park-1/demo/item/item-1/starfish`);

    expect(readMetaContent('meta[name="description"]')).toBe(prose);
    expect(readMetaContent('meta[property="og:description"]')).toBe(prose);
    expect(readMetaContent('meta[name="twitter:description"]')).toBe(prose);
    expect(readJsonLdScripts().find(value => value['name'] === 'Starfish')?.['description']).toBe(prose);
  });

  it('extracts encoded rich park item prose for metadata and structured data', () => {
    const detail: ParkItemDetailViewModel = buildParkItemDetail({
      name: 'Starfish',
      description: '&lt;h2&gt;Starfish&lt;/h2&gt;&lt;p&gt;Starfish était un manège circulaire.&lt;/p&gt;'
    });

    service.applyParkItemDetailSeo(detail, 'fr', '/fr/park/park-1/demo/item/item-1/starfish');

    expect(readMetaContent('meta[name="description"]')).toBe('Starfish était un manège circulaire.');
    expect(readJsonLdScripts().find(value => value['name'] === 'Starfish')?.['description']).toBe('Starfish était un manège circulaire.');
  });

  it.each(['Planned', 'UnderConstruction', 'Cancelled'] as const)('keeps a %s park item generic', parkStatus => {
    const detail: ParkItemDetailViewModel = buildParkItemDetail({
      category: 'Attraction',
      parkName: 'Future Park',
      parkStatus,
      parkLink: ['/fr/park/park-1/future-park'],
      manufacturerName: 'Documented manufacturer',
    });

    service.applyParkItemDetailSeo(
      detail,
      'fr',
      '/fr/park/park-1/future-park/item/item-1/future-ride',
    );

    const itemJsonLd: Record<string, unknown> | undefined = readJsonLdScripts().find(
      (value: Record<string, unknown>): boolean => value['name'] === detail.name,
    );

    expect(itemJsonLd).toEqual({
      '@context': 'https://schema.org',
      '@type': 'Thing',
      name: detail.name,
      url: 'http://localhost:4200/fr/park/park-1/future-park/item/item-1/future-ride',
      description: detail.description,
    });
    const breadcrumb = readJsonLdScripts().find(value => value['@type'] === 'BreadcrumbList');
    expect(breadcrumb?.['itemListElement']).toContainEqual(expect.objectContaining({ name: 'Future Park' }));
  });

  it.each([
    ['fr', 'fr_FR'], ['en', 'en_US'], ['de', 'de_DE'], ['nl', 'nl_NL'],
    ['it', 'it_IT'], ['es', 'es_ES'], ['pl', 'pl_PL'], ['pt', 'pt_PT']
  ])('keeps a service noindex without alternates or JSON-LD while preserving localized SEO in %s', (language, locale) => {
    const path = `/${language}/park/park-1/beech-bend/item/item-1/lost-found`;
    const detail = buildParkItemDetail({
      category: 'Service', name: 'Lost & Found', parkName: 'Beech Bend',
      parkLink: [`/${language}/park/park-1/beech-bend`],
      description: 'Lost & Found is located at the main ticket gate.'
    });

    service.applyParkItemDetailSeo(detail, language, path);

    expect(readJsonLdScripts()).toEqual([]);
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readMetaContent('meta[name="description"]')).toBe(detail.description);
    expect(readMetaContent('meta[property="og:locale"]')).toBe(locale);
    expect(readMetaContent('meta[property="og:url"]')).toBe(`http://localhost:4200${path}`);
    expect(readCanonicalHref()).toBe(`http://localhost:4200${path}`);
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    if (language === 'en') {
      expect(documentRef.title).toBe('Guide to Lost & Found at Beech Bend — Amusement Parks Fun');
    }
  });

  it.each([
    ['Attraction', 'TouristAttraction'], ['Animal', 'Thing'], ['Show', 'Thing']
  ] as const)('uses the supplied %s category in entity JSON-LD for indexable items', (category, schemaType) => {
    service.applyParkItemDetailSeo(buildParkItemDetail({ category, manufacturerName: 'Recorded manufacturer' }), 'en', '/en/park/park-1/demo/item/item-1/demo');
    const itemJsonLd = readJsonLdScripts().find(value => value['name'] === 'Demo Item');
    expect(itemJsonLd).toMatchObject({ '@type': schemaType });
    expect(itemJsonLd).not.toHaveProperty('manufacturer');
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(9);
  });

  it.each(['Restaurant', 'Hotel', 'Shop', 'Service', 'Transport', 'Other'] as const)(
    'keeps a rich %s item noindex without alternates or JSON-LD',
    category => {
      service.applyParkItemDetailSeo(buildParkItemDetail({
        category, parkName: 'Old Park', parkStatus: 'ClosedDefinitively', manufacturerName: 'Recorded name', description: null
      }), 'en', '/en/park/park-1/old/item/item-1/demo');

      expect(readJsonLdScripts()).toEqual([]);
      expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
      expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
      expect(readCanonicalHref()).toBe('http://localhost:4200/en/park/park-1/old/item/item-1/demo');
    }
  );

  it('limits alternates to indexable languages and noindexes the other languages', () => {
    const detail: ParkItemDetailViewModel = buildParkItemDetail({
      seoSignals: buildParkItemSeoSignals({
        descriptionLengthByLanguage: { fr: 320, en: 120 }
      })
    });

    service.applyParkItemDetailSeo(detail, 'fr', '/fr/park/park-1/demo/item/item-1/demo');

    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    const alternates: HTMLLinkElement[] = Array.from(
      documentRef.head.querySelectorAll<HTMLLinkElement>('link[rel="alternate"]')
    );
    expect(alternates.map((link: HTMLLinkElement): string | null => link.getAttribute('hreflang')))
      .toEqual(['fr', 'x-default']);
    expect(alternates[1].href).toBe('http://localhost:4200/fr/park/park-1/demo/item/item-1/demo');

    service.applyParkItemDetailSeo(detail, 'en', '/en/park/park-1/demo/item/item-1/demo');

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(readJsonLdScripts()).toEqual([]);
  });

  it('limits zone, zone list, reference and history alternates to qualifying languages', () => {
    const readAlternateHreflangs = (): (string | null)[] => Array.from(
      documentRef.head.querySelectorAll<HTMLLinkElement>('link[rel="alternate"]')
    ).map((link: HTMLLinkElement): string | null => link.getAttribute('hreflang'));

    // Reference: real description only in French.
    service.applyParkReferenceSeo(
      buildParkReference({ linkCount: 3, descriptionLengthByLanguage: { fr: 320 } }),
      'fr',
      '/fr/park-operator/operator-1/demo-reference',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readAlternateHreflangs()).toEqual(['fr', 'x-default']);

    service.applyParkReferenceSeo(
      buildParkReference({ linkCount: 3, descriptionLengthByLanguage: { fr: 320 } }),
      'en',
      '/en/park-operator/operator-1/demo-reference',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);

    // Zone detail: real description only in French.
    service.applyParkZoneSeo(
      'Demo Park',
      'Old West',
      'fr',
      '/fr/park/park-1/demo-park/zone/zone-1/old-west',
      null,
      5,
      '/fr/park/park-1/demo-park/zone/zone-1/old-west',
      320,
      { fr: 320 },
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readAlternateHreflangs()).toEqual(['fr', 'x-default']);

    service.applyParkZoneSeo(
      'Demo Park',
      'Old West',
      'en',
      '/en/park/park-1/demo-park/zone/zone-1/old-west',
      null,
      5,
      '/en/park/park-1/demo-park/zone/zone-1/old-west',
      0,
      { fr: 320 },
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);

    // Zone list: two indexable zones only in French.
    service.applyParkZonesSeo(
      'Demo Park',
      'fr',
      '/fr/park/park-1/demo-park/zones',
      null,
      6,
      42,
      '/fr/park/park-1/demo-park/zones',
      2,
      { fr: 2 },
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readAlternateHreflangs()).toEqual(['fr', 'x-default']);

    service.applyParkZonesSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/zones',
      null,
      6,
      42,
      '/en/park/park-1/demo-park/zones',
      0,
      { fr: 2 },
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);

    // History timeline: substantive summaries only in French.
    service.applyHistoryTimelineSeo(
      buildHistoryTimeline({ summaryLengthsByLanguage: { fr: 300 } }),
      'fr',
      '/fr/park/park-1/mirapolis/history',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readAlternateHreflangs()).toEqual(['fr', 'x-default']);

    service.applyHistoryTimelineSeo(
      buildHistoryTimeline({ summaryLengthsByLanguage: { fr: 300 } }),
      'en',
      '/en/park/park-1/mirapolis/history',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
  });

  it.each([
    ['query string', buildParkItemSeoSignals(), '/fr/park/park-1/demo/item/item-1/demo?from=search'],
    ['not publishable', buildParkItemSeoSignals({ isPublishable: false }), '/fr/park/park-1/demo/item/item-1/demo'],
    ['no photo and no technical characteristics', buildParkItemSeoSignals({ hasPhoto: false, hasTechnicalCharacteristics: false }), '/fr/park/park-1/demo/item/item-1/demo'],
    ['closed definitively', buildParkItemSeoSignals({ status: 'ClosedDefinitively' }), '/fr/park/park-1/demo/item/item-1/demo'],
    ['not relevant', buildParkItemSeoSignals({ adminReviewStatus: 'NotRelevant' }), '/fr/park/park-1/demo/item/item-1/demo']
  ])('noindexes an attraction below the value threshold (%s)', (_label, seoSignals, url) => {
    service.applyParkItemDetailSeo(buildParkItemDetail({ seoSignals }), 'fr', url);

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(readJsonLdScripts()).toEqual([]);
  });

  it('keeps a removed attraction indexable like the sitemap', () => {
    service.applyParkItemDetailSeo(
      buildParkItemDetail({ seoSignals: buildParkItemSeoSignals({ status: 'Removed' }) }),
      'fr',
      '/fr/park/park-1/demo/item/item-1/demo'
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
  });

  it('preserves the lifecycle context of an established closed attraction', () => {
    service.applyParkItemDetailSeo(buildParkItemDetail({ category: 'Attraction', parkName: 'Old Park', parkStatus: 'ClosedDefinitively' }),
      'en', '/en/park/park-1/old/item/item-1/demo');
    expect(readJsonLdScripts().find(value => value['name'] === 'Demo Item')).toMatchObject({
      '@type': 'TouristAttraction', containedInPlace: { '@type': 'AmusementPark', name: 'Old Park' },
      additionalProperty: { '@type': 'PropertyValue', name: 'parentParkLifecycleStatus', value: 'ClosedDefinitively' }
    });
  });

  it('falls back to the site social image when the page has no main photo', () => {
    const park: ParkDetailViewModel = buildParkDetail({
      primaryPhoto: null,
    });

    service.applyParkDetailSeo(park, 'fr', '/fr/park/park-1/demo-park');

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'http://localhost:4200/assets/general-icon/logo-amusementpark.png',
    );
    expect(readMetaContent('meta[property="og:image:width"]')).toBe('1024');
    expect(readMetaContent('meta[property="og:image:height"]')).toBe('1024');
    expect(readMetaContent('meta[property="og:image:type"]')).toBe('image/png');
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'http://localhost:4200/assets/general-icon/logo-amusementpark.png',
    );
  });

  it('uses an explicit park item social image when no park photo is available', () => {
    service.applyParkDetailSeo(
      buildParkDetail({
        primaryPhoto: null,
        heroImageId: 'park-hero-1',
        logoImageId: 'park-logo-1',
      }),
      'fr',
      '/fr/park/park-1/demo-park',
      null,
      'item-photo-1',
    );

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/item-photo-1/social-preview-v2',
    );
  });

  it('never uses park hero or logo identifiers as social image fallbacks', () => {
    service.applyParkDetailSeo(
      buildParkDetail({
        primaryPhoto: null,
        heroImageId: 'park-hero-1',
        logoImageId: 'park-logo-1',
      }),
      'fr',
      '/fr/park/park-1/demo-park',
    );

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'http://localhost:4200/assets/general-icon/logo-amusementpark.png',
    );
  });

  it('removes stale social image dimensions when a responsive image replaces the fallback', () => {
    service.applyParkDetailSeo(
      buildParkDetail({ primaryPhoto: null }),
      'fr',
      '/fr/park/park-1/demo-park',
    );

    expect(readMetaContent('meta[property="og:image:width"]')).toBe('1024');
    expect(readMetaContent('meta[property="og:image:height"]')).toBe('1024');
    expect(readMetaContent('meta[property="og:image:type"]')).toBe('image/png');

    service.applyParkDetailSeo(
      buildParkDetail({
        primaryPhoto: {
          imageId: 'park-photo-1',
        } as ParkDetailViewModel['primaryPhoto'],
      }),
      'fr',
      '/fr/park/park-1/demo-park',
    );

    expect(readMetaContent('meta[property="og:image:width"]')).toBeNull();
    expect(readMetaContent('meta[property="og:image:height"]')).toBeNull();
    expect(readMetaContent('meta[property="og:image:type"]')).toBe('image/jpeg');
  });

  it('uses the park gallery photo as the Open Graph image without falling back to the park logo', () => {
    const park: Park = buildPark({
      currentLogoImageId: 'park-logo-1',
    });

    service.applyParkImagesSeo(
      park,
      'fr',
      '/fr/park/park-1/demo-park/photos',
      4,
      'gallery image 1',
    );

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/gallery%20image%201/social-preview-v2',
    );
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'https://localhost:44391/images/binary/gallery%20image%201/social-preview-v2',
    );
  });

  it('uses the park main photo when a park video has no thumbnail', () => {
    const video: VideoDto = buildVideo({
      thumbnailImageId: null,
      thumbnailUrl: null,
    });

    service.applyParkVideoSeo(
      video,
      buildPark(),
      'fr',
      '/fr/park/park-1/demo-park/videos/video-1/demo-video',
      'park-main-1',
    );

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/park-main-1/social-preview-v2',
    );
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'https://localhost:44391/images/binary/park-main-1/social-preview-v2',
    );
  });

  it('uses the park item main photo when a park item video has no thumbnail', () => {
    const video: VideoDto = buildVideo({
      ownerType: VideoOwnerType.PARK_ITEM,
      ownerId: 'item-1',
      thumbnailImageId: null,
      thumbnailUrl: null,
    });

    service.applyParkItemVideoSeo(
      video,
      buildParkItem(),
      buildPark(),
      'fr',
      '/fr/park/park-1/demo-park/item/item-1/demo-item/videos/video-1/demo-video',
      'item-main-1',
    );

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/item-main-1/social-preview-v2',
    );
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'https://localhost:44391/images/binary/item-main-1/social-preview-v2',
    );
  });

  it('uses the first video thumbnail before the park main photo on video lists', () => {
    service.applyParkVideosSeo(
      buildPark(),
      'fr',
      '/fr/park/park-1/demo-park/videos',
      2,
      'video-thumb-1',
      'park-main-1',
    );

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/video-thumb-1/social-preview-v2',
    );
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'https://localhost:44391/images/binary/video-thumb-1/social-preview-v2',
    );
  });

  it('uses the park item main photo instead of an external thumbnail URL on park item video lists', () => {
    service.applyParkItemVideosSeo(
      buildParkItem(),
      buildPark(),
      'fr',
      '/fr/park/park-1/demo-park/item/item-1/demo-item/videos',
      2,
      'https://cdn.example.com/thumb.jpg',
      'item-main-1',
    );

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/item-main-1/social-preview-v2',
    );
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'https://localhost:44391/images/binary/item-main-1/social-preview-v2',
    );
  });

  it('uses the park main photo instead of an external thumbnail URL on park video detail pages', () => {
    const video: VideoDto = buildVideo({
      thumbnailImageId: null,
      thumbnailUrl: 'https://cdn.example.com/thumb.jpg',
    });

    service.applyParkVideoSeo(
      video,
      buildPark(),
      'fr',
      '/fr/park/park-1/demo-park/videos/video-1/demo-video',
      'park-main-1',
    );

    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/park-main-1/social-preview-v2',
    );
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'https://localhost:44391/images/binary/park-main-1/social-preview-v2',
    );
  });

  it('uses localized French fallbacks for park item video social metadata', () => {
    const video: VideoDto = buildVideo({
      ownerType: VideoOwnerType.PARK_ITEM,
      ownerId: 'item-1',
      description: 'Watch this English fallback.',
      descriptions: [],
      thumbnailImageId: 'video-thumb-1',
    });

    service.applyParkItemVideoSeo(
      video,
      buildParkItem({ name: 'River Quest' }),
      buildPark({ name: 'Phantasialand' }),
      'fr',
      '/fr/park/park-1/phantasialand/item/item-1/river-quest/video/s/video-1/river-quest',
      'item-main-1',
    );

    expect(readMetaContent('meta[name="description"]')).toBe(
      'Regarde Demo video pour River Quest à Phantasialand.',
    );
    expect(readMetaContent('meta[property="og:description"]')).toBe(
      'Regarde Demo video pour River Quest à Phantasialand.',
    );
    expect(readMetaContent('meta[property="og:locale"]')).toBe('fr_FR');
    expect(readMetaContent('meta[property="og:url"]')).toBe(
      'http://localhost:4200/fr/park/park-1/phantasialand/item/item-1/river-quest/videos/video-1/river-quest',
    );
    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/video-thumb-1/social-preview-v2',
    );
    expect(readMetaContent('meta[property="og:image:alt"]')).toBe('Demo video');
    expect(readMetaContent('meta[name="twitter:image:alt"]')).toBe(
      'Demo video',
    );
  });

  it('uses explicit localized discovery terms for the French park content SEO', () => {
    service.applyParkItemsSeo(
      'Parc Démo',
      'fr',
      '/fr/park/park-1/parc-demo/items',
      null,
      null,
      191,
    );

    expect(documentRef.title).toBe(
      'Parc Démo : attractions et spectacles — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Découvre les 191 points d’intérêt répertoriés de Parc Démo : attractions, spectacles, restaurants, boutiques et points d’intérêt pratiques.',
    );
  });

  it('uses explicit discovery terms for the English park content SEO', () => {
    service.applyParkItemsSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/items',
      null,
      null,
      191,
    );

    expect(documentRef.title).toBe(
      'Demo Park: attractions, shows, restaurants and shops — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Demo Park has 191 listed points of interest to explore: attractions, shows, restaurants, shops and practical spots.',
    );
  });

  it('keeps the generic park content description when the item total is unknown', () => {
    service.applyParkItemsSeo(
      'Parc Démo',
      'fr',
      '/fr/park/park-1/parc-demo/items',
    );

    expect(readMetaContent('meta[name="description"]')).toBe(
      'Découvre les attractions, spectacles, restaurants, boutiques et points d’intérêt pratiques de Parc Démo.',
    );
  });

  it('shortens the park content title for long park names', () => {
    service.applyParkItemsSeo(
      'Parc des Merveilles Extraordinaires',
      'fr',
      '/fr/park/park-1/parc-des-merveilles-extraordinaires/items',
    );

    expect(documentRef.title).toBe(
      'Parc des Merveilles Extraordinaires : attractions et sp… — Amusement Parks Fun',
    );
    expect(documentRef.title.length).toBeLessThanOrEqual(78);
  });

  it('applies indexable localized metadata to park opening hours pages without duplicating language copy', () => {
    service.applyParkOpeningHoursSeo(
      'Parc Demo',
      'fr',
      '/fr/park/park-1/parc-demo/opening-hours',
      12,
    );

    const frenchTitle: string = documentRef.title;
    const frenchDescription: string | null = readMetaContent(
      'meta[name="description"]',
    );

    expect(frenchTitle).toBe(
      'Parc Demo : dates et horaires — Amusement Parks Fun',
    );
    expect(frenchDescription).toContain('Parc Demo');
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/park/park-1/parc-demo/opening-hours',
    );

    service.applyParkOpeningHoursSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/opening-hours?from=2026-07-01',
      12,
      null,
      '/en/park/park-1/demo-park/opening-hours',
    );

    expect(documentRef.title).toBe(
      'Demo Park: dates and opening hours — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[name="description"]')).not.toBe(
      frenchDescription,
    );
    expect(documentRef.title).not.toBe(frenchTitle);
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/en/park/park-1/demo-park/opening-hours',
    );
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('adds the real next opening day to the opening hours description', () => {
    service.applyParkOpeningHoursSeo(
      'Parc Demo',
      'fr',
      '/fr/park/park-1/parc-demo/opening-hours',
      60,
      null,
      null,
      true,
      { nextOpenLocalDate: '2026-07-04', nextOpenOpensAt: '10:00', nextOpenClosesAt: '18:00' },
    );

    const expectedDateLabel: string = new Intl.DateTimeFormat('fr', {
      weekday: 'long',
      day: 'numeric',
      month: 'long',
    }).format(new Date('2026-07-04T12:00:00'));

    expect(documentRef.title).toBe('Parc Demo : dates et horaires — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toBe(
      `Parcours les dates et horaires renseignés pour Parc Demo sur 60 jours, avec les ouvertures, fermetures et infos utiles. Prochaine ouverture : ${expectedDateLabel}.`,
    );
  });

  it('keeps the generic opening hours description without a next opening day', () => {
    service.applyParkOpeningHoursSeo(
      'Parc Demo',
      'fr',
      '/fr/park/park-1/parc-demo/opening-hours',
      60,
      null,
      null,
      true,
      { nextOpenLocalDate: null, nextOpenOpensAt: null, nextOpenClosesAt: null },
    );

    expect(readMetaContent('meta[name="description"]')).toBe(
      'Parcours les dates et horaires renseignés pour Parc Demo sur 60 jours, avec les ouvertures, fermetures et infos utiles.',
    );
  });

  it('adds the real forecast range and today temperatures to the weather description', () => {
    service.applyParkWeatherSeo(
      'Parc Demo',
      'fr',
      '/fr/park/park-1/parc-demo/weather',
      7,
      null,
      null,
      { todayMinCelsius: 12.4, todayMaxCelsius: 21.6 },
    );

    expect(documentRef.title).toBe('Parc Demo : météo à 7 jours — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Vérifie la météo de Parc Demo pour ta visite : prévisions à 7 jours, températures, pluie et vent. Aujourd\'hui : 12 °C à 22 °C.',
    );
  });

  it('adds the real lowest price and offer families to the pricing description', () => {
    service.applyParkPricingSeo(
      'Parc Démo',
      'fr',
      '/fr/park/park-1/parc-demo/pricing',
      3,
      null,
      null,
      { lowestAdmissionAmount: 49, currencyCode: 'EUR', annualPassCount: 2, parkingOfferCount: 1 },
    );

    const expectedPriceLabel: string = new Intl.NumberFormat('fr', {
      style: 'currency',
      currency: 'EUR',
      minimumFractionDigits: 0,
      maximumFractionDigits: 2,
    }).format(49);

    expect(readMetaContent('meta[name="description"]')).toBe(
      `Consulte les tarifs publiés de Parc Démo, en ligne et au guichet lorsqu'ils sont disponibles. Billets dès ${expectedPriceLabel}. Les pass annuels sont aussi détaillés.`,
    );
    expect(readMetaContent('meta[name="description"]')).not.toContain('parking');
  });

  it('adds real coverage counts to the park list description', () => {
    service.applyParkListSeo('fr', '/fr/parks', 1, { totalParks: 287, countryCount: 42 });

    expect(documentRef.title).toBe('Parcs de loisirs dans le monde — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toBe(
      '287 parcs d\'attractions, parcs aquatiques et zoos dans 42 pays : horaires, tarifs, météo et photos de chaque parc pour préparer ta visite.',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
  });

  it('keeps the generic park list description without coverage counts', () => {
    service.applyParkListSeo('fr', '/fr/parks', 1);

    expect(readMetaContent('meta[name="description"]')).toBe(
      'Explore les parcs d\'attractions, parcs aquatiques et zoos du monde entier : horaires, tarifs, météo, photos et attractions de chaque parc pour préparer ta visite.',
    );
  });

  it('applies indexable localized metadata and contextual breadcrumbs to park pricing pages', () => {
    service.applyParkPricingSeo(
      'Parc Démo',
      'fr',
      '/fr/park/park-1/parc-demo/pricing',
      3,
    );

    expect(documentRef.title).toBe(
      'Parc Démo : tarifs et billets — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[name="description"]')).toContain('Parc Démo');
    expect(readMetaContent('meta[name="description"]')).not.toContain('pass annuels');
    expect(readMetaContent('meta[name="description"]')).not.toContain('parkings');
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/park/park-1/parc-demo/pricing',
    );
    expect(readBreadcrumbNames()).toEqual([
      'Accueil',
      'Liste des parcs',
      'Parc Démo',
      'Tarifs et billets de Parc Démo',
    ]);

    service.applyParkPricingSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/pricing?campaign=spring',
      3,
      null,
      '/en/park/park-1/demo-park/pricing',
    );

    expect(documentRef.title).toBe(
      'Demo Park: prices and tickets — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/en/park/park-1/demo-park/pricing',
    );
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('keeps an empty park pricing page noindex', () => {
    service.applyParkPricingSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/pricing',
      0,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(readBreadcrumbElements()).toHaveLength(0);
  });

  it('keeps history timeline SEO titles and descriptions unique between public languages', () => {
    const cases: Array<{
      language: string;
      title: string;
      url: string;
    }> = [
      {
        language: 'fr',
        title: 'Histoire de Mirapolis',
        url: '/fr/park/park-1/mirapolis/history',
      },
      {
        language: 'en',
        title: 'Mirapolis history',
        url: '/en/park/park-1/mirapolis/history',
      },
      {
        language: 'de',
        title: 'Geschichte von Mirapolis',
        url: '/de/park/park-1/mirapolis/history',
      },
      {
        language: 'nl',
        title: 'Geschiedenis van Mirapolis',
        url: '/nl/park/park-1/mirapolis/history',
      },
      {
        language: 'it',
        title: 'Storia di Mirapolis',
        url: '/it/park/park-1/mirapolis/history',
      },
      {
        language: 'es',
        title: 'Historia de Mirapolis',
        url: '/es/park/park-1/mirapolis/history',
      },
      {
        language: 'pl',
        title: 'Historia Mirapolis',
        url: '/pl/park/park-1/mirapolis/history',
      },
      {
        language: 'pt',
        title: 'História de Mirapolis',
        url: '/pt/park/park-1/mirapolis/history',
      },
    ];
    const titles = new Set<string>();
    const descriptions = new Set<string>();

    for (const entry of cases) {
      service.applyHistoryTimelineSeo(
        buildHistoryTimeline({ title: entry.title }),
        entry.language,
        entry.url,
      );

      titles.add(documentRef.title);
      descriptions.add(readMetaContent('meta[name="description"]') ?? '');
      if (entry.language === 'fr') {
        expect(documentRef.title).toBe(
          'Histoire de Mirapolis — Amusement Parks Fun',
        );
      }
      expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
      expect(readCanonicalHref()).toBe(`http://localhost:4200${entry.url}`);
    }

    expect(titles.size).toBe(cases.length);
    expect(descriptions.size).toBe(cases.length);
  });

  it('keeps history timelines with fewer than two events out of the search index', () => {
    const timeline: HistoryTimelinePageViewModel = buildHistoryTimeline();

    service.applyHistoryTimelineSeo(
      buildHistoryTimeline({ events: timeline.events.slice(0, 1) }),
      'fr',
      '/fr/park/park-1/mirapolis/history',
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('keeps migrated pending-review timelines out of the search index even with several events', () => {
    service.applyHistoryTimelineSeo(
      buildHistoryTimeline({ hasDecisionSnapshots: false }),
      'fr',
      '/fr/park/park-1/mirapolis/history',
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('excludes pending-review events from structured data on a reviewed mixed timeline', () => {
    const timeline: HistoryTimelinePageViewModel = buildHistoryTimeline();
    service.applyHistoryTimelineSeo(
      buildHistoryTimeline({
        hasDecisionSnapshots: true,
        events: [
          { ...timeline.events[0], isDecisionEligible: false },
          { ...timeline.events[1], isDecisionEligible: true },
        ],
      }),
      'fr',
      '/fr/park/park-1/mirapolis/history',
    );

    const itemList: Record<string, unknown> | undefined = readJsonLdScripts().find(
      (entry: Record<string, unknown>): boolean => entry['@type'] === 'ItemList',
    );
    const items: Array<Record<string, unknown>> = itemList?.['itemListElement'] as Array<Record<string, unknown>>;
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(itemList?.['numberOfItems']).toBe(1);
    expect(items).toHaveLength(1);
    expect(items[0]?.['name']).toBe(timeline.events[1]?.title);
  });

  it('keeps exploratory historical lineages canonical but outside the search index', () => {
    service.applyHistoricalLineageSeo(
      'Liens historiques de l’attraction',
      'Découvre les liens historiques explicites et leurs sources.',
      '/fr/history/lineages/park-1/parkitem/internal-id/wrong-slug?from=timeline',
      '/fr/history/lineages/park-1/parkitem/internal-id/le-grand-huit'
    );

    expect(documentRef.title).toBe('Liens historiques de l’attraction — Amusement Parks Fun');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/history/lineages/park-1/parkitem/internal-id/le-grand-huit'
    );
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('indexes documented key-year snapshots with localized alternates and structured data', () => {
    service.applyParkHistoricalSnapshotSeo(
      'Mirapolis en 1988',
      'Découvre le parc et ses attractions en 1988 à partir de faits documentés.',
      'Mirapolis',
      true,
      '/fr/park/park-1/mirapolis/history/1988?month=6',
      '/fr/park/park-1/mirapolis/history/1988'
    );

    expect(documentRef.title).toBe('Mirapolis en 1988 — Amusement Parks Fun');
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/park/park-1/mirapolis/history/1988'
    );
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).not.toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(1);
  });

  it('canonicalizes exploratory snapshot dates to the year while keeping them out of the index', () => {
    service.applyParkHistoricalSnapshotSeo(
      'Mirapolis en juin 1988',
      'Reconstitution exploratoire du parc en juin 1988.',
      'Mirapolis',
      false,
      '/fr/park/park-1/mirapolis/history/1988?month=6',
      '/fr/park/park-1/mirapolis/history/1988'
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/park/park-1/mirapolis/history/1988'
    );
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('keeps historical comparisons canonical but outside the search index', () => {
    service.applyHistoryComparisonSeo(
      'Mirapolis : comparaison historique 1988–1991',
      'Compare les deux époques à partir des preuves publiées.',
      '/fr/park/park-1/mirapolis/history/compare/1988/1991?from=timeline',
      '/fr/park/park-1/mirapolis/history/compare/1988/1991'
    );

    expect(documentRef.title).toBe(
      'Mirapolis : comparaison historique 1988–1991 — Amusement Parks Fun'
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/park/park-1/mirapolis/history/compare/1988/1991'
    );
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('adds park item context and image fallbacks to history timeline social metadata', () => {
    service.applyHistoryTimelineSeo(
      buildHistoryTimeline({
        entityType: 'ParkItem',
        title: 'Histoire de Le Nitro',
        ownerName: 'Le Nitro',
        park: buildPark({
          name: 'Dennlys Parc',
          currentLogoImageId: 'dennlys-logo-1',
        }),
        parkItem: buildParkItem({
          name: 'Le Nitro',
          mainImageId: 'nitro-photo-1',
        }),
        events: [
          {
            ...buildHistoryTimeline().events[0],
            entityType: 'ParkItem',
            ownerName: 'Le Nitro',
            contextParkName: 'Dennlys Parc',
            parkItemName: 'Le Nitro',
            mainImageId: null,
            mainImage: null,
          },
        ],
      }),
      'fr',
      '/fr/park/park-1/dennlys-parc/item/item-1/le-nitro/history',
    );

    expect(documentRef.title).toBe(
      'Histoire de Le Nitro - Dennlys Parc — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[property="og:title"]')).toBe(
      'Histoire de Le Nitro - Dennlys Parc — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[property="og:title"]')).not.toContain(
      'Chronologie',
    );
    expect(readMetaContent('meta[property="og:title"]')).not.toContain(
      'historique',
    );
    expect(readMetaContent('meta[property="og:description"]')).toContain(
      'Le Nitro - Dennlys Parc',
    );
    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/nitro-photo-1/social-preview-v2',
    );
    expect(readMetaContent('meta[property="og:image:alt"]')).toBe(
      'Le Nitro - Dennlys Parc',
    );
  });

  it('adds pagination context to history timeline metadata and canonical URLs', () => {
    service.applyHistoryTimelineSeo(
      buildHistoryTimeline({
        pagination: {
          totalItems: 60,
          totalPages: 3,
          currentPage: 2,
          itemsPerPage: 24,
        },
        pageRanges: [
          {
            page: 1,
            label: '1980-1989',
            startYear: 1980,
            endYear: 1989,
            eventCount: 24,
            isCurrent: false,
          },
          {
            page: 2,
            label: '1990-1999',
            startYear: 1990,
            endYear: 1999,
            eventCount: 24,
            isCurrent: true,
          },
          {
            page: 3,
            label: '2000-2005',
            startYear: 2000,
            endYear: 2005,
            eventCount: 12,
            isCurrent: false,
          },
        ],
      }),
      'fr',
      '/fr/park/park-1/mirapolis/history/page/99?includeParkItems=true',
      '/fr/park/park-1/mirapolis/history/page/2',
    );

    expect(documentRef.title).toContain('page 2, 1990-1999');
    expect(readMetaContent('meta[name="description"]')).toContain(
      'Page 2 : repères 1990-1999.',
    );
    expect(readMetaContent('meta[property="og:description"]')).toContain(
      'Page 2 : repères 1990-1999.',
    );
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/park/park-1/mirapolis/history/page/2',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
  });

  it('builds standalone article breadcrumbs without an artificial park', () => {
    const path = '/fr/attraction/standalone-1/dreamfly-porto/history/event-1/premiers-vols';
    service.applyHistoryArticleSeo(buildHistoryArticle({
      title: 'Les premiers vols', ownerName: 'DreamFly Porto', park: null, parkItem: null, contextPark: null,
      standaloneAttraction: { id: 'standalone-1', name: 'DreamFly Porto' } as StandaloneAttraction
    }), 'fr', path, path);
    const text = Array.from(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).map(node => node.textContent).join('');
    expect(text).toContain('DreamFly Porto');
    expect(text).toContain('Histoire de DreamFly Porto');
    expect(text).not.toContain('/fr/parks');
    expect(text).not.toContain('"name":"Park"');
    expect(readCanonicalHref()).toBe('http://localhost:4200' + path);
    expect(readMetaContent('meta[property="og:type"]')).toBe('article');
  });

  it('applies article Open Graph metadata to history articles and resets the type on regular pages', () => {
    service.applyHistoryArticleSeo(
      buildHistoryArticle({
        title: 'Opening of Mirapolis',
        summary: 'Article detaille sur l ouverture de Mirapolis.',
        mainImageId: 'history-photo-1',
      }),
      'fr',
      '/fr/park/park-1/mirapolis/history/event-1/opening',
    );

    expect(readMetaContent('meta[property="og:type"]')).toBe('article');
    expect(readMetaContent('meta[property="og:title"]')).toContain(
      'Opening of Mirapolis',
    );
    expect(readMetaContent('meta[property="og:title"]')).not.toContain(
      'Article historique',
    );
    expect(readMetaContent('meta[property="og:title"]')).toContain(
      'Article : Opening of Mirapolis',
    );
    expect(readMetaContent('meta[property="og:description"]')).toBe(
      'Article detaille sur l ouverture de Mirapolis.',
    );
    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/history-photo-1/social-preview-v2',
    );
    expect(readMetaContent('meta[property="og:image:alt"]')).toBe(
      'Opening of Mirapolis',
    );
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'https://localhost:44391/images/binary/history-photo-1/social-preview-v2',
    );

    service.applyParkDetailSeo(
      buildParkDetail(),
      'fr',
      '/fr/park/park-1/demo-park',
    );

    expect(readMetaContent('meta[property="og:type"]')).toBe('website');
  });

  it('publishes a complete Article JSON-LD with the site organization as author and publisher', () => {
    service.applyHistoryArticleSeo(
      buildHistoryArticle({ mainImageId: 'history-photo-1' }),
      'fr',
      '/fr/park/park-1/mirapolis/history/event-1/opening',
    );

    const articleJsonLd: Record<string, unknown> | undefined = readJsonLdScripts().find(
      (value: Record<string, unknown>): boolean => value['@type'] === 'Article',
    );
    expect(articleJsonLd?.['headline']).toBe('Opening of Mirapolis');
    expect(articleJsonLd?.['mainEntityOfPage']).toBe(
      'http://localhost:4200/fr/park/park-1/mirapolis/history/event-1/opening',
    );
    expect(articleJsonLd?.['datePublished']).toBe('2026-01-01T00:00:00Z');
    expect(articleJsonLd?.['dateModified']).toBe('2026-01-02T00:00:00Z');
    expect(articleJsonLd?.['author']).toEqual({
      '@type': 'Organization',
      name: 'Amusement Parks Fun',
      url: 'http://localhost:4200/',
    });
    expect(articleJsonLd?.['publisher']).toEqual({
      '@type': 'Organization',
      name: 'Amusement Parks Fun',
      url: 'http://localhost:4200/',
      logo: {
        '@type': 'ImageObject',
        url: 'http://localhost:4200/assets/general-icon/logo-amusementpark.png',
      },
    });
    expect(String(articleJsonLd?.['image'])).toContain('history-photo-1');
  });

  it('adds park item context and image fallbacks to history article social metadata', () => {
    const baseArticle: HistoryArticlePageViewModel = buildHistoryArticle();

    service.applyHistoryArticleSeo(
      buildHistoryArticle({
        title: 'Arret de Nitro',
        summary: '',
        ownerName: 'Le Nitro',
        park: buildPark({
          name: 'Dennlys Parc',
          currentLogoImageId: 'dennlys-logo-1',
        }),
        parkItem: buildParkItem({
          name: 'Le Nitro',
          mainImageId: 'nitro-photo-1',
        }),
        contextPark: buildPark({
          name: 'Dennlys Parc',
          currentLogoImageId: 'dennlys-logo-1',
        }),
        mainImageId: null,
        mainImage: null,
        event: {
          ...baseArticle.event,
          entityType: 'ParkItem',
          ownerId: 'item-1',
          parkId: 'park-1',
          parkItemId: 'item-1',
          contextParkId: 'park-1',
        },
      }),
      'fr',
      '/fr/park/park-1/dennlys-parc/item/item-1/le-nitro/history/event-1/arret-de-nitro',
    );

    expect(readMetaContent('meta[property="og:title"]')).toContain(
      'Arret de Nitro - Le Nitro - Dennlys Parc',
    );
    expect(readMetaContent('meta[property="og:title"]')).not.toContain(
      'Article historique',
    );
    expect(readMetaContent('meta[property="og:description"]')).toBe(
      'Article sur Le Nitro - Dennlys Parc, autour de 1987.',
    );
    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/nitro-photo-1/social-preview-v2',
    );
    expect(readMetaContent('meta[property="og:image:alt"]')).toBe(
      'Arret de Nitro - Le Nitro - Dennlys Parc',
    );
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'https://localhost:44391/images/binary/nitro-photo-1/social-preview-v2',
    );
  });

  it('emits managed Open Graph locale alternates for localized public pages', () => {
    service.applyParkDetailSeo(
      buildParkDetail(),
      'fr',
      '/fr/park/park-1/demo-park',
    );

    expect(readMetaContent('meta[property="og:locale"]')).toBe('fr_FR');
    expect(readOpenGraphLocaleAlternates()).toEqual([
      'en_US',
      'es_ES',
      'de_DE',
      'it_IT',
      'pl_PL',
      'nl_NL',
      'pt_PT',
    ]);

    service.applyParkDetailSeo(
      buildParkDetail(),
      'en',
      '/en/park/park-1/demo-park',
    );

    expect(readMetaContent('meta[property="og:locale"]')).toBe('en_US');
    expect(readOpenGraphLocaleAlternates()).toEqual([
      'fr_FR',
      'es_ES',
      'de_DE',
      'it_IT',
      'pl_PL',
      'nl_NL',
      'pt_PT',
    ]);
  });

  it('keeps missing dynamic public routes noindex without canonical or social metadata', () => {
    service.applyParkDetailSeo(
      buildParkDetail({
        primaryPhoto: {
          imageId: 'park-photo-1',
        } as ParkDetailViewModel['primaryPhoto'],
      }),
      'fr',
      '/fr/park/park-1/demo-park',
    );

    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/park/park-1/demo-park',
    );
    expect(readMetaContent('meta[property="og:title"]')).toContain('Demo Park');

    service.applyRouteDefaults(
      '/fr/park/00000000-0000-0000-0000-000000000000/parc-manquant',
    );

    // While the park page resolves its entity, the transient state stays
    // noindex without canonical or social metadata, but no longer claims
    // "page not found": the page applies the not-found SEO itself only when
    // the park is genuinely missing.
    expect(documentRef.title).toBe('Amusement Parks Fun');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readMetaContent('meta[name="googlebot"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBeNull();
    expect(readMetaContent('meta[property="og:title"]')).toBeNull();
    expect(readMetaContent('meta[property="og:image"]')).toBeNull();
    expect(readMetaContent('meta[name="twitter:title"]')).toBeNull();
    expect(readOpenGraphLocaleAlternates()).toEqual([]);
  });

  it('keeps the not-found title for unknown public route shapes', () => {
    service.applyRouteDefaults('/fr/section-inconnue/quelque-chose');

    expect(documentRef.title).toBe('Page introuvable — Amusement Parks Fun');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
  });

  it('gives the design preview its own title while keeping it noindex', () => {
    service.applyRouteDefaults('/fr/design-preview');

    expect(documentRef.title).toBe('Vitrine du nouveau design — Amusement Parks Fun');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBeNull();
  });

  it('uses the neutral transient title for every dynamic public detail route family', () => {
    const dynamicPaths: readonly string[] = [
      '/fr/park/park-1/demo-park',
      '/fr/park/park-1/demo-park/opening-hours',
      '/fr/park/park-1/demo-park/item/item-1/demo-item',
      '/fr/attraction/attraction-1/demo-attraction',
      '/fr/park-operator/operator-1/demo-operator',
      '/fr/park-founder/founder-1/demo-founder',
      '/fr/park-manufacturer/manufacturer-1/demo-manufacturer',
      '/fr/history/lineages/park-1/park/park-1/demo-park',
      '/fr/park-fit/results',
    ];

    for (const path of dynamicPaths) {
      service.applyRouteDefaults(path);
      expect(documentRef.title, path).toBe('Amusement Parks Fun');
      expect(readMetaContent('meta[name="robots"]'), path).toBe('noindex,follow');
    }
  });

  it('keeps static route titles and descriptions distinct across public languages', () => {
    const languages: readonly string[] = [
      'en',
      'fr',
      'de',
      'nl',
      'it',
      'es',
      'pl',
      'pt',
    ];
    const routeCases: Array<{
      name: string;
      path: string;
    }> = [
      { name: 'home', path: 'home' },
      { name: 'parks', path: 'parks' },
      { name: 'sitemap', path: 'sitemap' },
      { name: 'rankings', path: 'rankings' },
      { name: 'technical', path: 'technical' },
      { name: 'manufacturers', path: 'manufacturers' },
      { name: 'about', path: 'about' },
      { name: 'contact', path: 'contact' },
      { name: 'versions', path: 'versions' },
      { name: 'privacy', path: 'privacy' },
      { name: 'not found', path: 'not-found' },
      { name: 'account', path: 'profile' },
      { name: 'admin', path: 'admin' },
    ];

    for (const routeCase of routeCases) {
      const titles: string[] = [];
      const descriptions: string[] = [];

      for (const language of languages) {
        service.applyRouteDefaults(`/${language}/${routeCase.path}`);

        titles.push(documentRef.title);
        descriptions.push(readMetaContent('meta[name="description"]') ?? '');
      }

      expect(new Set(titles).size, `${routeCase.name} title`).toBe(
        languages.length,
      );
      expect(new Set(descriptions).size, `${routeCase.name} description`).toBe(
        languages.length,
      );
    }
  });

  it('keeps dynamic detail titles and descriptions distinct when entity names are shared across languages', () => {
    const languages: readonly string[] = [
      'en',
      'fr',
      'de',
      'nl',
      'it',
      'es',
      'pl',
      'pt',
    ];
    const localizedTimelineTitles: Record<string, string> = {
      en: 'Mirapolis history',
      fr: 'Histoire de Mirapolis',
      de: 'Geschichte von Mirapolis',
      nl: 'Geschiedenis van Mirapolis',
      it: 'Storia di Mirapolis',
      es: 'Historia de Mirapolis',
      pl: 'Historia Mirapolis',
      pt: 'História de Mirapolis',
    };
    const cases: Array<{
      name: string;
      apply: (language: string) => void;
    }> = [
      {
        name: 'park detail',
        apply: (language: string): void =>
          service.applyParkDetailSeo(
            buildParkDetail({
              description: null,
              city: 'Bruehl',
              countryName: 'Germany',
            }),
            language,
            `/${language}/park/park-1/demo-park`,
          ),
      },
      {
        name: 'park item detail',
        apply: (language: string): void =>
          service.applyParkItemDetailSeo(
            buildParkItemDetail({ description: null, parkName: 'Demo Park' }),
            language,
            `/${language}/park/park-1/demo-park/item/item-1/demo-item`,
          ),
      },
      {
        name: 'park video detail',
        apply: (language: string): void =>
          service.applyParkVideoSeo(
            buildVideo({ description: null, descriptions: [], titles: [] }),
            buildPark({ name: 'Demo Park' }),
            language,
            `/${language}/park/park-1/demo-park/videos/video-1/demo-video`,
          ),
      },
      {
        name: 'park item video detail',
        apply: (language: string): void =>
          service.applyParkItemVideoSeo(
            buildVideo({
              ownerType: VideoOwnerType.PARK_ITEM,
              ownerId: 'item-1',
              description: null,
              descriptions: [],
              titles: [],
            }),
            buildParkItem({ name: 'Demo Item' }),
            buildPark({ name: 'Demo Park' }),
            language,
            `/${language}/park/park-1/demo-park/item/item-1/demo-item/videos/video-1/demo-video`,
          ),
      },
      {
        name: 'technical detail',
        apply: (language: string): void =>
          service.applyTechnicalPageSeo(
            buildTechnicalPage({
              titles: [{ languageCode: 'en', value: 'Lap bar' }],
              summaries: [],
            }),
            language,
            `/${language}/technical/lap-bar`,
          ),
      },
      {
        name: 'history timeline',
        apply: (language: string): void =>
          service.applyHistoryTimelineSeo(
            buildHistoryTimeline({ title: localizedTimelineTitles[language] }),
            language,
            `/${language}/park/park-1/mirapolis/history`,
          ),
      },
      {
        name: 'history article',
        apply: (language: string): void =>
          service.applyHistoryArticleSeo(
            buildHistoryArticle({ title: 'Opening', summary: '' }),
            language,
            `/${language}/park/park-1/mirapolis/history/event-1/opening`,
          ),
      },
    ];

    for (const routeCase of cases) {
      const titles: string[] = [];
      const descriptions: string[] = [];

      for (const language of languages) {
        routeCase.apply(language);

        titles.push(documentRef.title);
        descriptions.push(readMetaContent('meta[name="description"]') ?? '');
      }

      expect(new Set(titles).size, `${routeCase.name} title`).toBe(
        languages.length,
      );
      expect(new Set(descriptions).size, `${routeCase.name} description`).toBe(
        languages.length,
      );
    }
  });

  it('keeps Open Graph titles and descriptions distinct across languages for shareable public pages', () => {
    const languages: readonly string[] = [
      'en',
      'fr',
      'de',
      'nl',
      'it',
      'es',
      'pl',
      'pt',
    ];
    const localizedArticleTitles: Record<string, string> = {
      en: 'Opening of Mirapolis',
      fr: 'Ouverture de Mirapolis',
      de: 'Eröffnung von Mirapolis',
      nl: 'Opening van Mirapolis',
      it: 'Apertura di Mirapolis',
      es: 'Apertura de Mirapolis',
      pl: 'Otwarcie Mirapolis',
      pt: 'Abertura de Mirapolis',
    };
    const cases: Array<{
      name: string;
      apply: (language: string) => void;
    }> = [
      {
        name: 'park images',
        apply: (language: string): void =>
          service.applyParkImagesSeo(
            buildPark({ name: 'Demo Park', countryCode: 'FR' }),
            language,
            `/${language}/park/park-1/demo-park/images`,
            4,
            'park-image-1',
          ),
      },
      {
        name: 'park item images',
        apply: (language: string): void =>
          service.applyParkItemImagesSeo(
            buildParkItem({ name: 'Demo Item' }),
            buildPark({ name: 'Demo Park', countryCode: 'FR' }),
            language,
            `/${language}/park/park-1/demo-park/item/item-1/demo-item/images`,
            4,
            'item-image-1',
          ),
      },
      {
        name: 'park videos',
        apply: (language: string): void =>
          service.applyParkVideosSeo(
            buildPark({ name: 'Demo Park', countryCode: 'FR' }),
            language,
            `/${language}/park/park-1/demo-park/videos`,
            3,
            'video-thumb-1',
            'park-image-1',
          ),
      },
      {
        name: 'park item videos',
        apply: (language: string): void =>
          service.applyParkItemVideosSeo(
            buildParkItem({ name: 'Demo Item' }),
            buildPark({ name: 'Demo Park', countryCode: 'FR' }),
            language,
            `/${language}/park/park-1/demo-park/item/item-1/demo-item/videos`,
            3,
            'video-thumb-1',
            'item-image-1',
            'park-image-1',
          ),
      },
      {
        name: 'park map',
        apply: (language: string): void =>
          service.applyParkMapSeo(
            buildPark({ name: 'Demo Park', countryCode: 'FR' }),
            language,
            `/${language}/park/park-1/demo-park/map`,
            'park-image-1',
          ),
      },
      {
        name: 'park weather',
        apply: (language: string): void =>
          service.applyParkWeatherSeo(
            'Demo Park',
            language,
            `/${language}/park/park-1/demo-park/weather`,
            7,
            'park-image-1',
          ),
      },
      {
        name: 'park opening hours',
        apply: (language: string): void =>
          service.applyParkOpeningHoursSeo(
            'Demo Park',
            language,
            `/${language}/park/park-1/demo-park/opening-hours`,
            30,
            'park-image-1',
          ),
      },
      {
        name: 'park zones',
        apply: (language: string): void =>
          service.applyParkZonesSeo(
            'Demo Park',
            language,
            `/${language}/park/park-1/demo-park/zones`,
            'park-image-1',
            5,
            42,
          ),
      },
      {
        name: 'park zone',
        apply: (language: string): void =>
          service.applyParkZoneSeo(
            'Demo Park',
            'Old West',
            language,
            `/${language}/park/park-1/demo-park/zone/zone-1/old-west`,
            'park-image-1',
            12,
          ),
      },
      {
        name: 'history timeline',
        apply: (language: string): void =>
          service.applyHistoryTimelineSeo(
            buildHistoryTimeline({ title: localizedArticleTitles[language] }),
            language,
            `/${language}/park/park-1/mirapolis/history`,
          ),
      },
      {
        name: 'history article',
        apply: (language: string): void =>
          service.applyHistoryArticleSeo(
            buildHistoryArticle({
              title: localizedArticleTitles[language],
              summary: '',
            }),
            language,
            `/${language}/park/park-1/mirapolis/history/event-1/opening`,
          ),
      },
      {
        name: 'park reference',
        apply: (language: string): void =>
          service.applyParkReferenceSeo(
            buildParkReference({
              id: 'manufacturer-1',
              kind: 'manufacturer',
              name: 'Ride Technic',
              attractionsPagination: {
                totalItems: 4,
              } as ParkReferenceDetailViewModel['attractionsPagination'],
            }),
            language,
            `/${language}/park-manufacturer/manufacturer-1/ride-technic`,
          ),
      },
    ];

    for (const routeCase of cases) {
      const titles: string[] = [];
      const descriptions: string[] = [];

      for (const language of languages) {
        routeCase.apply(language);

        titles.push(readMetaContent('meta[property="og:title"]') ?? '');
        descriptions.push(
          readMetaContent('meta[property="og:description"]') ?? '',
        );
      }

      expect(new Set(titles).size, `${routeCase.name} og:title`).toBe(
        languages.length,
      );
      expect(
        new Set(descriptions).size,
        `${routeCase.name} og:description`,
      ).toBe(languages.length);
    }
  });

  it('localizes opening hours breadcrumb JSON-LD with contextual German labels', () => {
    service.applyParkOpeningHoursSeo(
      'Phantasialand',
      'de',
      '/de/park/park-1/phantasialand/opening-hours',
      12,
    );

    expect(readBreadcrumbNames()).toEqual([
      'Startseite',
      'Parkliste',
      'Phantasialand',
      'Öffnungszeiten von Phantasialand',
    ]);
  });

  it('uses contextual French video breadcrumb JSON-LD labels', () => {
    service.applyParkVideoSeo(
      buildVideo({ title: 'La Catapulte offride' }),
      buildPark({ name: 'Le Fleury' }),
      'fr',
      '/fr/park/park-1/le-fleury/videos/video-1/la-catapulte-offride',
    );

    expect(readBreadcrumbNames()).toEqual([
      'Accueil',
      'Liste des parcs',
      'Le Fleury',
      'Vidéos de Le Fleury',
      'La Catapulte offride',
    ]);
  });

  it('normalizes legacy park video URLs before building breadcrumb JSON-LD items', () => {
    service.applyParkVideoSeo(
      buildVideo({ title: 'Demo video' }),
      buildPark({ name: 'Demo Park' }),
      'fr',
      '/fr/park/park-1/demo-park/video/s/video-1/demo-video',
    );

    expect(readBreadcrumbUrls()).toEqual([
      'http://localhost:4200/fr/home',
      'http://localhost:4200/fr/parks',
      'http://localhost:4200/fr/park/park-1/demo-park',
      'http://localhost:4200/fr/park/park-1/demo-park/videos',
      'http://localhost:4200/fr/park/park-1/demo-park/videos/video-1/demo-video',
    ]);
  });

  it('normalizes legacy park item video URLs before building breadcrumb JSON-LD items', () => {
    service.applyParkItemVideoSeo(
      buildVideo({
        ownerType: VideoOwnerType.PARK_ITEM,
        ownerId: 'item-1',
        title: 'Demo item video',
      }),
      buildParkItem({ name: 'Demo Item' }),
      buildPark({ name: 'Demo Park' }),
      'fr',
      '/fr/park/park-1/demo-park/item/item-1/demo-item/video/s/video-1/demo-video',
    );

    expect(readBreadcrumbUrls()).toEqual([
      'http://localhost:4200/fr/home',
      'http://localhost:4200/fr/parks',
      'http://localhost:4200/fr/park/park-1/demo-park',
      'http://localhost:4200/fr/park/park-1/demo-park/item/item-1/demo-item',
      'http://localhost:4200/fr/park/park-1/demo-park/item/item-1/demo-item/videos',
      'http://localhost:4200/fr/park/park-1/demo-park/item/item-1/demo-item/videos/video-1/demo-video',
    ]);
  });

  it('uses a clean canonical route for stale park zone slugs', () => {
    service.applyParkZoneSeo(
      'Europa-Park',
      'Monaco themed area',
      'en',
      '/en/park/park-1/europa-park/zone/zone-1/monaco',
      null,
      12,
      '/en/park/park-1/europa-park/zone/zone-1/monaco-themed-area',
    );

    expect(documentRef.title).toBe(
      'Monaco themed area at Europa-Park — Amusement Parks Fun',
    );
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/en/park/park-1/europa-park/zone/zone-1/monaco-themed-area',
    );
    expect(readMetaContent('meta[name="description"]')).toContain(
      '12 listed points of interest',
    );
  });

  it('localizes park zone list metadata', () => {
    service.applyParkZonesSeo(
      'Phantasialand',
      'fr',
      '/fr/park/park-1/phantasialand/zones',
      null,
      6,
      42,
    );

    expect(documentRef.title).toBe('Zones de Phantasialand — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toContain('6 zones');
    expect(readMetaContent('meta[name="description"]')).toContain(
      '42 points d’intérêt répertoriés',
    );
  });

  it('applies specific metadata to public park reference detail pages', () => {
    service.applyParkReferenceSeo(
      buildParkReference({
        id: 'manufacturer-1',
        kind: 'manufacturer',
        name: 'Ride Technic',
        legalName: 'Ride Technic GmbH',
        attractionsPagination: {
          totalItems: 4,
        } as ParkReferenceDetailViewModel['attractionsPagination'],
      }),
      'fr',
      '/fr/park-manufacturer/manufacturer-1/old-slug',
      '/fr/park-manufacturer/manufacturer-1/ride-technic',
    );

    expect(documentRef.title).toBe(
      'Ride Technic, constructeur — Amusement Parks Fun',
    );
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/park-manufacturer/manufacturer-1/ride-technic',
    );
    expect(readMetaContent('meta[name="description"]')).toContain(
      '4 attractions liées',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
  });

  it('uses available attraction specs in fallback descriptions', () => {
    service.applyParkItemDetailSeo(
      buildParkItemDetail({
        description: null,
        parkName: 'Phantasialand',
        manufacturerName: 'Vekoma',
        modelName: 'Flying Coaster',
        zoneName: 'Rookburgh',
        spotlightRows: [{ labelKey: 'speed', value: '78 km/h' }],
        accessConditions: [
          {
            metrics: [
              {
                labelKey: 'height',
                value: '1.30 m',
                helperKey: null,
                iconClass: 'pi pi-ruler',
              },
            ],
          },
        ] as ParkItemDetailViewModel['accessConditions'],
      }),
      'fr',
      '/fr/park/park-1/phantasialand/item/item-1/fly',
      '/fr/park/park-1/phantasialand/item/item-1/f-l-y',
    );

    const description: string | null = readMetaContent(
      'meta[name="description"]',
    );

    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/park/park-1/phantasialand/item/item-1/f-l-y',
    );
    expect(description).toContain('Vekoma');
    expect(description).toContain('Flying Coaster');
    expect(description).toContain('78 km/h');
  });

  it('applies indexable localized metadata to the public rankings page', () => {
    service.applyRouteDefaults('/fr/rankings');

    expect(documentRef.title).toBe('Classements — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Découvre les parcs, attractions, restaurants, hôtels et services les plus régulièrement appréciés des visiteurs.',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
  });

  it('applies indexable localized metadata and alternates to the rating methodology', () => {
    service.applyRouteDefaults('/fr/rankings/methodology/ratings-2026-01');

    expect(documentRef.title).toBe('Comment les classements sont calculés — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toContain('score bayésien');
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readCanonicalHref()).toBe('http://localhost:4200/fr/rankings/methodology/ratings-2026-01');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(9);
  });

  it('keeps parameterized rankings out of the index', () => {
    service.applyRouteDefaults('/fr/rankings?category=Attraction&page=2');

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBe('http://localhost:4200/fr/rankings');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('applies indexable localized metadata to the public technical pages list', () => {
    service.applyRouteDefaults('/fr/technical');

    expect(documentRef.title).toBe('Dossiers techniques - Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Explore les lifts, retenues, trains, matériaux et autres systèmes techniques des attractions.',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readMetaContent('meta[property="og:locale"]')).toBe('fr_FR');
  });

  it('applies localized metadata to a technical detail page', () => {
    service.applyTechnicalPageSeo(
      buildTechnicalPage(),
      'fr',
      '/fr/technical/lap-bar',
    );

    expect(documentRef.title).toBe(
      'Dossier technique : Lap bar - Amusement Parks Fun',
    );
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Explication technique de la lap bar.',
    );
    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/images/binary/technical-photo-1/social-preview-v2',
    );
    expect(readMetaContent('meta[property="og:url"]')).toBe(
      'http://localhost:4200/fr/technical/lap-bar',
    );
  });

  it('applies indexable localized metadata to the public manufacturers page', () => {
    service.applyRouteDefaults('/fr/manufacturers');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBeNull();
    service.applyManufacturersListSeo('fr', '/fr/manufacturers', 1);

    expect(documentRef.title).toBe(
      "Constructeurs d'attractions — Amusement Parks Fun",
    );
    expect(readMetaContent('meta[name="description"]')).toBe(
      "Parcours les constructeurs d'attractions et de coasters avec leur fiche publique, leur histoire et leurs liens utiles.",
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
  });

  it('keeps the public HTML sitemap noindex without a canonical until its content is validated', () => {
    service.applyRouteDefaults('/fr/sitemap');

    expect(documentRef.title).toBe('Plan du site - Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Explore le plan public d’Amusement Parks Fun avec les parcs, cartes interactives, dossiers techniques et pages de référence.',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(readCanonicalHref()).toBeNull();
  });

  it('indexes the resolved sitemap root with its real language alternates', () => {
    service.applyPublicSitemapSeo('fr', [], 1, []);

    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(readMetaContent('meta[name="googlebot"]')).toBe('index,follow');
    expect(readCanonicalHref()).toBe('http://localhost:4200/fr/sitemap');
    expect(readMetaContent('meta[property="og:locale"]')).toBe('fr_FR');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"][hreflang]')).toHaveLength(9);
    for (const language of ['fr', 'en', 'de', 'es', 'it', 'nl', 'pt', 'pl']) {
      expect(documentRef.head.querySelector(`link[hreflang="${language}"]`)?.getAttribute('href')).toBe(`http://localhost:4200/${language}/sitemap`);
    }
  });

  it('gives a resolved branch page its own canonical, contextual copy and breadcrumbs', () => {
    service.applyPublicSitemapSeo('fr', ['parks', 'park:park-1'], 2, ['Parcs', 'Parc Démo']);

    const canonical: string = 'http://localhost:4200/fr/sitemap?node=parks%2Fpark:park-1&page=2';
    expect(readCanonicalHref()).toBe(canonical);
    expect(readMetaContent('meta[property="og:url"]')).toBe(canonical);
    expect(documentRef.title).toBe('Parcs · Parc Démo — Plan du site · Page 2 — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toContain('Parcs · Parc Démo');
    expect(readMetaContent('meta[name="description"]')).toContain('Page 2.');
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(readBreadcrumbElements()).toEqual([
      expect.objectContaining({ name: 'Plan du site', item: 'http://localhost:4200/fr/sitemap' }),
      expect.objectContaining({ name: 'Parcs', item: 'http://localhost:4200/fr/sitemap?node=parks' }),
      expect.objectContaining({ name: 'Parc Démo', item: 'http://localhost:4200/fr/sitemap?node=parks%2Fpark:park-1' }),
      expect.objectContaining({ name: 'Page 2', item: canonical })
    ]);
  });

  it.each([
    ['en', 'Page'], ['fr', 'Page'], ['de', 'Seite'], ['es', 'Página'],
    ['it', 'Pagina'], ['nl', 'Pagina'], ['pt', 'Página'], ['pl', 'Strona']
  ])('localizes sitemap pagination in %s', (language: string, pageLabel: string) => {
    service.applyPublicSitemapSeo(language, ['parks'], 2, ['Bellewaerde']);
    expect(documentRef.title).toContain(`${pageLabel} 2`);
    expect(readMetaContent('meta[name="description"]')).toContain(`${pageLabel} 2.`);
    expect(readCanonicalHref()).toBe(`http://localhost:4200/${language}/sitemap?node=parks&page=2`);
  });

  it('clears resolved sitemap metadata while another sitemap location awaits validation', () => {
    service.applyPublicSitemapSeo('fr', ['parks'], 2, ['Parcs']);
    service.applyRouteDefaults('/fr/sitemap?node=unknown');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBeNull();
    expect(readMetaContent('meta[property="og:url"]')).toBeNull();
    expect(readJsonLdScripts()).toEqual([]);
  });

  it('keeps filtered park list variants out of the search index', () => {
    service.applyParkListSeo('fr', '/fr/parks?search=test');

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBeNull();
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('keeps the unfiltered park list indexable', () => {
    service.applyParkListSeo('fr', '/fr/parks', 1);

    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).not.toHaveLength(0);
  });

  it.each(['fr', 'en', 'de', 'nl', 'it', 'es', 'pl', 'pt'])('gives validated parks page 2 its own canonical in %s', language => {
    service.applyParkListSeo(language, `/${language}/parks?page=2`, 2);
    const canonical = `http://localhost:4200/${language}/parks?page=2`;
    expect(readCanonicalHref()).toBe(canonical);
    expect(readMetaContent('meta[property="og:url"]')).toBe(canonical);
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(readJsonLdScripts()[0]).toMatchObject({
      '@type': 'BreadcrumbList',
      itemListElement: [expect.objectContaining({ item: `http://localhost:4200/${language}/home` }), expect.objectContaining({ item: `http://localhost:4200/${language}/parks` }), expect.objectContaining({ item: canonical })]
    });
  });

  it('normalizes page one and removes metadata while a page awaits validation', () => {
    service.applyParkListSeo('fr', '/fr/parks?page=1', 1);
    expect(readCanonicalHref()).toBe('http://localhost:4200/fr/parks');
    service.applyRouteDefaults('/fr/parks?page=2');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBeNull();
    expect(readJsonLdScripts()).toEqual([]);
    service.applyParkListSeo('fr', '/fr/parks?page=2', 1);
    expect(readCanonicalHref()).toBeNull();
  });

  it('treats a tracking variant of a validated parks page as the page itself', () => {
    service.applyParkListSeo('fr', '/fr/parks?page=2&utm_source=mail', 2);
    expect(readCanonicalHref()).toBe('http://localhost:4200/fr/parks?page=2');
    expect(readMetaContent('meta[property="og:url"]')).toBe('http://localhost:4200/fr/parks?page=2');
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(readJsonLdScripts()[0]).toMatchObject({
      '@type': 'BreadcrumbList',
      itemListElement: [expect.objectContaining({ item: 'http://localhost:4200/fr/home' }), expect.objectContaining({ item: 'http://localhost:4200/fr/parks' }), expect.objectContaining({ item: 'http://localhost:4200/fr/parks?page=2' })]
    });
  });

  it.each(['fr', 'en', 'de', 'nl', 'it', 'es', 'pl', 'pt'])('gives validated manufacturers page 2 its own canonical in %s', language => {
    service.applyManufacturersListSeo(language, `/${language}/manufacturers?page=2`, 2);
    const canonical = `http://localhost:4200/${language}/manufacturers?page=2`;
    expect(readCanonicalHref()).toBe(canonical);
    expect(readMetaContent('meta[property="og:url"]')).toBe(canonical);
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(readJsonLdScripts()[0]).toMatchObject({
      '@type': 'BreadcrumbList',
      itemListElement: [expect.objectContaining({ item: `http://localhost:4200/${language}/home` }), expect.objectContaining({ item: `http://localhost:4200/${language}/manufacturers` }), expect.objectContaining({ item: canonical })]
    });
  });

  it('normalizes page one and removes metadata while a page awaits validation', () => {
    service.applyManufacturersListSeo('fr', '/fr/manufacturers?page=1', 1);
    expect(readCanonicalHref()).toBe('http://localhost:4200/fr/manufacturers');
    service.applyRouteDefaults('/fr/manufacturers?page=2');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBeNull();
    expect(readJsonLdScripts()).toEqual([]);
    service.applyManufacturersListSeo('fr', '/fr/manufacturers?page=2', 1);
    expect(readCanonicalHref()).toBeNull();
  });

  it('treats a tracking variant of a validated manufacturers page as the page itself', () => {
    service.applyManufacturersListSeo('fr', '/fr/manufacturers?page=2&utm_source=mail', 2);
    expect(readCanonicalHref()).toBe('http://localhost:4200/fr/manufacturers?page=2');
    expect(readMetaContent('meta[property="og:url"]')).toBe('http://localhost:4200/fr/manufacturers?page=2');
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(readJsonLdScripts()[0]).toMatchObject({
      '@type': 'BreadcrumbList',
      itemListElement: [expect.objectContaining({ item: 'http://localhost:4200/fr/home' }), expect.objectContaining({ item: 'http://localhost:4200/fr/manufacturers' }), expect.objectContaining({ item: 'http://localhost:4200/fr/manufacturers?page=2' })]
    });
  });

  it('applies noindex map metadata to public park map pages', () => {
    service.applyParkMapSeo(
      buildPark({ name: 'Parc Demo' }),
      'fr',
      '/fr/park/park-1/parc-demo/map',
    );

    expect(documentRef.title).toBe(
      'Carte interactive de Parc Demo — Amusement Parks Fun',
    );
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Carte interactive de Parc Demo.',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/park/park-1/parc-demo/map',
    );
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('keeps public park map pages noindex when no map marker is available', () => {
    service.applyParkMapSeo(
      buildPark({ name: 'Parc Demo' }),
      'fr',
      '/fr/park/park-1/parc-demo/map',
      null,
      null,
      0,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);

  });

  it('keeps a park map page noindex even when one official map is available', () => {
    service.applyParkMapSeo(
      buildPark({ name: 'Parc Demo' }),
      'fr',
      '/fr/park/park-1/parc-demo/map',
      null,
      null,
      0,
      true,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.title).toBe('Plans officiels de Parc Demo — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Consulte les plans officiels de Parc Demo, classés par année.',
    );
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('describes both interactive places and official maps when both are available', () => {
    service.applyParkMapSeo(
      buildPark({ name: 'Parc Demo' }),
      'fr',
      '/fr/park/park-1/parc-demo/map',
      null,
      null,
      2,
      true,
    );

    expect(documentRef.title).toBe('Carte de Parc Demo — Amusement Parks Fun');
    expect(readMetaContent('meta[name="description"]')).toBe(
      'Explore les points d’intérêt géolocalisés et les plans officiels disponibles de Parc Demo.',
    );
  });

  it('keeps parameterized park maps noindex even when they contain enough markers', () => {
    service.applyParkMapSeo(
      buildPark({ name: 'Demo Park' }),
      'en',
      '/en/park/park-1/demo-park/map?closed=all',
      null,
      '/en/park/park-1/demo-park/map',
      12,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/en/park/park-1/demo-park/map',
    );
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('removes alternate and structured signals from low-value weather pages', () => {
    service.applyParkWeatherSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/weather?unit=fahrenheit',
      7,
      null,
      '/en/park/park-1/demo-park/weather',
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);

    service.applyParkWeatherSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/weather',
      0,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);

  });

  it('removes alternate and structured signals from parameterized zone pages', () => {
    service.applyParkZoneSeo(
      'Demo Park',
      'Old West',
      'en',
      '/en/park/park-1/demo-park/zone/zone-1/old-west?category=ride',
      null,
      12,
      '/en/park/park-1/demo-park/zone/zone-1/old-west',
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('keeps empty and parameterized comment threads free of indexable signals', () => {
    const thread: CommentThread = {
      targetType: 'Park',
      targetId: 'park-1',
      targetName: 'Demo Park',
      parkId: 'park-1',
      parkName: 'Demo Park',
      comments: [],
    };

    service.applyCommentsSeo(
      thread,
      'en',
      '/en/park/park-1/demo-park/comments',
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);

    thread.comments = [{
      id: 'comment-1',
      targetType: 'Park',
      targetId: 'park-1',
      authorDisplayName: 'Visitor',
      authorAvatarUrl: null,
      authorRole: 'User',
      bodies: [{ languageCode: 'en', value: '<p>Useful comment</p>' }],
      isOfficial: false,
      canUpdate: false,
      canDelete: false,
      revision: 1,
      createdAtUtc: '2026-08-20T12:00:00Z',
      updatedAtUtc: '2026-08-20T12:00:00Z',
    }];

    service.applyCommentsSeo(
      thread,
      'en',
      '/en/park/park-1/demo-park/comments?page=2',
      '/en/park/park-1/demo-park/comments',
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('gates zone, reference, comment and opening hours pages on the shared value thresholds', () => {
    // Zone detail: 12 items but description too short -> noindex.
    service.applyParkZoneSeo(
      'Demo Park',
      'Old West',
      'en',
      '/en/park/park-1/demo-park/zone/zone-1/old-west',
      null,
      12,
      '/en/park/park-1/demo-park/zone/zone-1/old-west',
      120,
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);

    // Zone detail: 5 items and a real description -> index.
    service.applyParkZoneSeo(
      'Demo Park',
      'Old West',
      'en',
      '/en/park/park-1/demo-park/zone/zone-1/old-west',
      null,
      5,
      '/en/park/park-1/demo-park/zone/zone-1/old-west',
      320,
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');

    // Zone list: a single indexable zone is not enough.
    service.applyParkZonesSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/zones',
      null,
      6,
      42,
      '/en/park/park-1/demo-park/zones',
      1,
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');

    service.applyParkZonesSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/zones',
      null,
      6,
      42,
      '/en/park/park-1/demo-park/zones',
      2,
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');

    // Reference: enough links but no real description in this language -> noindex.
    service.applyParkReferenceSeo(
      buildParkReference({ linkCount: 5, descriptionLengthByLanguage: { en: 120 } }),
      'en',
      '/en/park-operator/operator-1/demo-reference',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);

    // Reference: 3 links and a real description -> index.
    service.applyParkReferenceSeo(
      buildParkReference({ linkCount: 3, descriptionLengthByLanguage: { en: 320 } }),
      'en',
      '/en/park-operator/operator-1/demo-reference',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');

    // Comments: two comments are not enough, three are.
    const comment: CommentThread['comments'][number] = {
      id: 'comment-1',
      targetType: 'Park',
      targetId: 'park-1',
      authorDisplayName: 'Visitor',
      authorAvatarUrl: null,
      authorRole: 'User',
      bodies: [{ languageCode: 'en', value: '<p>Useful comment</p>' }],
      isOfficial: false,
      canUpdate: false,
      canDelete: false,
      revision: 1,
      createdAtUtc: '2026-08-20T12:00:00Z',
      updatedAtUtc: '2026-08-20T12:00:00Z',
    };
    const thread: CommentThread = {
      targetType: 'Park',
      targetId: 'park-1',
      targetName: 'Demo Park',
      parkId: 'park-1',
      parkName: 'Demo Park',
      comments: [comment, { ...comment, id: 'comment-2' }],
    };
    service.applyCommentsSeo(thread, 'en', '/en/park/park-1/demo-park/comments');
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');

    thread.comments = [comment, { ...comment, id: 'comment-2' }, { ...comment, id: 'comment-3' }];
    service.applyCommentsSeo(thread, 'en', '/en/park/park-1/demo-park/comments');
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');

    // Opening hours: days in the displayed window but no schedule data at all -> noindex.
    service.applyParkOpeningHoursSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/opening-hours',
      12,
      null,
      '/en/park/park-1/demo-park/opening-hours',
      false,
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');

    // Opening hours: schedule data exists even outside the displayed window -> index.
    service.applyParkOpeningHoursSeo(
      'Demo Park',
      'en',
      '/en/park/park-1/demo-park/opening-hours',
      0,
      null,
      '/en/park/park-1/demo-park/opening-hours',
      true,
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
  });

  it('gates history timelines on cumulative summary substance when lengths are provided', () => {
    service.applyHistoryTimelineSeo(
      buildHistoryTimeline({ summaryLengthsByLanguage: { fr: 250 } }),
      'fr',
      '/fr/park/park-1/mirapolis/history',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);

    service.applyHistoryTimelineSeo(
      buildHistoryTimeline({ summaryLengthsByLanguage: { fr: 300 } }),
      'fr',
      '/fr/park/park-1/mirapolis/history',
    );
    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
  });

  it('indexes collection pages only when their minimum value threshold is reached', () => {
    service.applyParkImagesSeo(
      buildPark({ name: 'Parc Demo' }),
      'fr',
      '/fr/park/park-1/parc-demo/images',
      2,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);

    service.applyParkImagesSeo(
      buildPark({ name: 'Parc Demo' }),
      'fr',
      '/fr/park/park-1/parc-demo/images',
      3,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);

    service.applyParkVideosSeo(
      buildPark({ name: 'Parc Demo' }),
      'fr',
      '/fr/park/park-1/parc-demo/videos',
      1,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');

    service.applyParkVideosSeo(
      buildPark({ name: 'Parc Demo' }),
      'fr',
      '/fr/park/park-1/parc-demo/videos',
      2,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('index,follow');
  });

  it('keeps park item galleries and park item lists noindex whatever their size', () => {
    service.applyParkItemImagesSeo(
      buildParkItem({ name: 'Demo Item' }),
      buildPark({ name: 'Parc Demo' }),
      'fr',
      '/fr/park/park-1/parc-demo/item/item-1/demo-item/images',
      12,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);

    service.applyParkItemsSeo(
      'Parc Demo',
      'fr',
      '/fr/park/park-1/parc-demo/items',
      null,
      null,
      42,
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,follow');
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
  });

  it('keeps shared user rankings out of search while exposing their social preview', () => {
    service.applySharedUserRankingSeo(
      'Le classement de Camille',
      'Découvre les favoris de Camille.',
      '/fr/rankings/shared/opaque-token?category=Attraction',
      'https://localhost:44391/api/ratings/shared/opaque-token/preview.png?category=Attraction',
      'Aperçu du classement de Camille',
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,nofollow,noarchive');
    expect(readMetaContent('meta[name="googlebot"]')).toBe('noindex,nofollow,noarchive');
    expect(readCanonicalHref()).toBe(
      'http://localhost:4200/fr/rankings/shared/opaque-token',
    );
    expect(documentRef.head.querySelectorAll('link[rel="alternate"]')).toHaveLength(0);
    expect(documentRef.head.querySelectorAll('script[type="application/ld+json"]')).toHaveLength(0);
    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'https://localhost:44391/api/ratings/shared/opaque-token/preview.png?category=Attraction',
    );
    expect(readMetaContent('meta[property="og:image:width"]')).toBe('1200');
    expect(readMetaContent('meta[property="og:image:height"]')).toBe('630');
    expect(readMetaContent('meta[property="og:image:type"]')).toBe('image/png');
  });

  it('exposes the versioned social image of a private-by-link passport story', () => {
    service.applySharedVisitRecapSeo(
      'Mon récap de visite',
      'Un souvenir public de Denain Évasion.',
      '/fr/passport/shared/visits/opaque-token',
      '/api/sharing/social-images/visit/opaque-token/v7/t1/fr.png',
      'Mon récap de visite à Denain Évasion',
      [],
    );

    expect(readMetaContent('meta[name="robots"]')).toBe('noindex,nofollow,noarchive');
    expect(readMetaContent('meta[property="og:image"]')).toBe(
      'http://localhost:4200/api/sharing/social-images/visit/opaque-token/v7/t1/fr.png',
    );
    expect(readMetaContent('meta[name="twitter:image"]')).toBe(
      'http://localhost:4200/api/sharing/social-images/visit/opaque-token/v7/t1/fr.png',
    );
    expect(readMetaContent('meta[property="og:image:alt"]')).toBe(
      'Mon récap de visite à Denain Évasion',
    );
    expect(readMetaContent('meta[property="og:image:width"]')).toBe('1200');
    expect(readMetaContent('meta[property="og:image:height"]')).toBe('630');
    expect(readMetaContent('meta[property="og:image:type"]')).toBe('image/png');
  });

  function readMetaContent(selector: string): string | null {
    return (
      documentRef.head.querySelector<HTMLMetaElement>(selector)?.content ?? null
    );
  }

  function readCanonicalHref(): string | null {
    return (
      documentRef.head.querySelector<HTMLLinkElement>('link[rel="canonical"]')
        ?.href ?? null
    );
  }

  function readOpenGraphLocaleAlternates(): string[] {
    return Array.from(
      documentRef.head.querySelectorAll<HTMLMetaElement>(
        'meta[property="og:locale:alternate"]',
      ),
    ).map((element: HTMLMetaElement): string => element.content);
  }

  function readBreadcrumbNames(): string[] {
    const elements: Array<Record<string, unknown>> = readBreadcrumbElements();

    return elements.map((element: Record<string, unknown>): string =>
      String(element['name'] ?? ''),
    );
  }

  function readBreadcrumbUrls(): string[] {
    const elements: Array<Record<string, unknown>> = readBreadcrumbElements();

    return elements.map((element: Record<string, unknown>): string =>
      String(element['item'] ?? ''),
    );
  }

  function readBreadcrumbElements(): Array<Record<string, unknown>> {
    const breadcrumb = readJsonLdScripts().find(
      (value: Record<string, unknown>): boolean =>
        value['@type'] === 'BreadcrumbList',
    );

    return Array.isArray(breadcrumb?.['itemListElement'])
      ? (breadcrumb['itemListElement'] as Array<Record<string, unknown>>)
      : [];
  }

  function readJsonLdScripts(): Array<Record<string, unknown>> {
    return Array.from(
      documentRef.head.querySelectorAll<HTMLScriptElement>(
        'script[data-managed-by="amusementpark-seo"]',
      ),
    ).map(
      (script: HTMLScriptElement): Record<string, unknown> =>
        JSON.parse(script.textContent ?? '{}') as Record<string, unknown>,
    );
  }

  function clearManagedSeoTags(): void {
    documentRef.head
      .querySelectorAll(
        [
          'meta[name="description"]',
          'meta[name="robots"]',
          'meta[name="googlebot"]',
          'meta[name^="twitter:"]',
          'meta[property^="og:"]',
          'link[rel="canonical"]',
          'link[rel="alternate"]',
          'script[data-managed-by="amusementpark-seo"]',
        ].join(','),
      )
      .forEach((element: Element): void => {
        element.remove();
      });
  }
});

function buildParkDetail(
  overrides: Partial<ParkDetailViewModel> = {},
): ParkDetailViewModel {
  return {
    name: 'Demo Park',
    status: 'Operating',
    description: 'Demo park description',
    countryCode: null,
    city: null,
    street: null,
    postalCode: null,
    websiteUrl: null,
    latitude: null,
    longitude: null,
    primaryPhoto: null,
    ...overrides,
  } as ParkDetailViewModel;
}

function buildParkItemSeoSignals(
  overrides: Partial<ParkItemDetailSeoSignalsViewModel> = {},
): ParkItemDetailSeoSignalsViewModel {
  return {
    type: 'FlatRide',
    isPublishable: true,
    hasPhoto: true,
    hasTechnicalCharacteristics: true,
    descriptionLengthByLanguage: {
      en: 320, fr: 320, es: 320, de: 320, it: 320, pl: 320, nl: 320, pt: 320
    },
    status: 'Operating',
    adminReviewStatus: 'Validated',
    ...overrides,
  };
}

function buildParkItemDetail(
  overrides: Partial<ParkItemDetailViewModel> = {},
): ParkItemDetailViewModel {
  return {
    name: 'Demo Item',
    category: 'Attraction',
    description: 'Demo item description',
    parkName: null,
    parkStatus: 'Operating',
    parkLink: null,
    manufacturerName: null,
    heroPhoto: null,
    seoSignals: buildParkItemSeoSignals(),
    ...overrides,
  } as ParkItemDetailViewModel;
}

function buildHistoryTimeline(
  overrides: Partial<HistoryTimelinePageViewModel> = {},
): HistoryTimelinePageViewModel {
  return {
    entityType: 'Park',
    title: 'Mirapolis history',
    subtitle: '2 milestones tracing the story of Mirapolis.',
    ownerName: 'Mirapolis',
    park: buildPark({ name: 'Mirapolis' }),
    parkItem: null,
    includedParkItems: [],
    showParkItemControls: false,
    pagination: null,
    pageRanges: [],
    yearStart: 1987,
    yearEnd: 1988,
    events: [
      {
        id: 'event-1',
        key: 'opening',
        title: 'Opening',
        summary: 'Mirapolis opens to visitors.',
        dateLabel: '1987',
        year: 1987,
        month: 5,
        day: 20,
        eventType: 'Opening',
        eventTypeLabel: 'Opening',
        entityType: 'Park',
        isMajor: false,
        ownerName: 'Mirapolis',
        contextParkName: null,
        parkItemName: null,
        mainImageId: null,
        mainImage: null,
        articleLink: null,
        sourceCount: 0,
        positionPercent: 0,
        isFirstInYear: true,
      },
      {
        id: 'event-2',
        key: 'new-area',
        title: 'A new area opens',
        summary: 'Mirapolis opens a new themed area.',
        dateLabel: '1988',
        year: 1988,
        month: 6,
        day: 15,
        eventType: 'Expansion',
        eventTypeLabel: 'Expansion',
        entityType: 'Park',
        isMajor: false,
        ownerName: 'Mirapolis',
        contextParkName: null,
        parkItemName: null,
        mainImageId: null,
        mainImage: null,
        articleLink: null,
        sourceCount: 0,
        positionPercent: 100,
        isFirstInYear: true,
      },
    ],
    ...overrides,
  };
}

function buildHistoryArticle(
  overrides: Partial<HistoryArticlePageViewModel> = {},
): HistoryArticlePageViewModel {
  return {
    title: 'Opening of Mirapolis',
    subtitle: '',
    summary: 'Article detaille sur l ouverture de Mirapolis.',
    dateLabel: '1987',
    eventTypeLabel: 'Opening',
    ownerName: 'Mirapolis',
    park: buildPark({ name: 'Mirapolis' }),
    parkItem: null,
    contextPark: null,
    mainImageId: null,
    mainImage: null,
    blocks: [],
    sources: [],
    timelineLink: ['/fr', 'park', 'park-1', 'mirapolis', 'history'],
    canonicalPath: null,
    event: {
      id: 'event-1',
      key: 'opening',
      entityType: 'Park',
      ownerId: 'park-1',
      parkId: 'park-1',
      parkItemId: null,
      contextParkId: 'park-1',
      year: 1987,
      month: 5,
      day: 20,
      datePrecision: 'Day',
      eventType: 'Opening',
      isMajor: true,
      isVisible: true,
      slug: 'opening',
      titles: [],
      summaries: [],
      mainImageId: null,
      relatedParkIds: [],
      relatedParkItemIds: [],
      sources: [],
      article: null,
      createdAtUtc: '2026-01-01T00:00:00Z',
      updatedAtUtc: '2026-01-02T00:00:00Z',
    },
    article: {
      slug: 'opening',
      titles: [],
      subtitles: [],
      summaries: [],
      mainImageId: null,
      blocks: [],
      sources: [],
      isPublished: true,
    },
    ...overrides,
  };
}

function buildPark(overrides: Partial<Park> = {}): Park {
  return {
    id: 'park-1',
    name: 'Demo Park',
    latitude: 50.8,
    longitude: 6.8,
    isVisible: true,
    descriptions: [],
    ...overrides,
  };
}

function buildParkItem(overrides: Partial<ParkItem> = {}): ParkItem {
  return {
    id: 'item-1',
    parkId: 'park-1',
    name: 'Demo Item',
    category: 'Attraction',
    type: 'RollerCoaster',
    latitude: 50.8,
    longitude: 6.8,
    isVisible: true,
    ...overrides,
  } as ParkItem;
}

function buildParkReference(
  overrides: Partial<ParkReferenceDetailViewModel> = {},
): ParkReferenceDetailViewModel {
  return {
    id: 'reference-1',
    kind: 'operator',
    name: 'Demo Reference',
    legalName: null,
    richDescription: null,
    linkCount: 3,
    descriptionLengthByLanguage: { fr: 320, en: 320, de: 320, es: 320, it: 320, nl: 320, pl: 320, pt: 320 },
    badgeKey: 'badge',
    titleKey: 'title',
    descriptionTitleKey: 'description',
    emptyDescriptionKey: 'empty',
    heroIconClass: 'pi pi-building',
    heroLogoImageId: null,
    facts: [],
    photos: [],
    photoCategories: [],
    attractions: [],
    attractionsPagination: null,
    adminParkGraphUpsertJson: null,
    adminParkGraphUpsertFileName: null,
    ...overrides,
  };
}

function buildVideo(overrides: Partial<VideoDto> = {}): VideoDto {
  return {
    id: 'video-1',
    hostingProvider: VideoHostingProvider.YOUTUBE,
    ownerType: VideoOwnerType.PARK,
    ownerId: 'park-1',
    type: VideoType.OTHER,
    originalUrl: 'https://www.youtube.com/watch?v=demo',
    canonicalUrl: 'https://www.youtube.com/watch?v=demo',
    title: 'Demo video',
    description: 'Demo video description',
    thumbnailUrl: 'https://cdn.example.com/default-thumb.jpg',
    thumbnailImageId: 'video-thumb-1',
    languageCodes: ['fr'],
    titles: [],
    descriptions: [],
    tagIds: [],
    externalMetadata: {},
    isPublished: true,
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
    ...overrides,
  };
}

function buildTechnicalPage(
  overrides: Partial<TechnicalPage> = {},
): TechnicalPage {
  return {
    id: 'technical-lap-bar',
    categoryKey: 'restraint',
    categoryNames: [{ languageCode: 'fr', value: 'Retenues' }],
    slug: 'lap-bar',
    titles: [
      { languageCode: 'fr', value: 'Lap bar' },
      { languageCode: 'en', value: 'Lap bar' },
    ],
    summaries: [
      { languageCode: 'fr', value: 'Explication technique de la lap bar.' },
      { languageCode: 'en', value: 'Technical explanation of the lap bar.' },
    ],
    aliases: [],
    contentBlocks: [
      {
        blockType: 'image',
        imageId: 'technical-photo-1',
      },
    ],
    sortOrder: 0,
    isVisible: true,
    adminReviewStatus: 'Validated',
    ...overrides,
  };
}
