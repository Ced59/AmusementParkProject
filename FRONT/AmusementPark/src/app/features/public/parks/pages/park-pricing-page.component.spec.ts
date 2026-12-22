import type { MockedObject } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { EventEmitter } from '@angular/core';
import { HttpErrorResponse } from '@angular/common/http';
import { ActivatedRoute, convertToParamMap, ParamMap } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { BehaviorSubject, Observable, of, Subject, throwError } from 'rxjs';

import { Park } from '@app/models/parks/park';
import { ParkDetailSummary } from '@app/models/parks/park-detail-summary';
import { ParkPricing } from '@app/models/parks/park-pricing';
import { TranslationService } from '@app/services/translation.service';
import { SeoService } from '@core/seo/seo.service';
import { SsrHttpStatusService } from '@core/ssr/ssr-http-status.service';
import { ParksApiService } from '@data-access/parks/parks-api.service';
import {
  COMMON_TEST_IMPORTS,
  provideCommonTestDependencies,
} from '@app/testing/common-test-providers';
import { ParkPricingPageComponent } from './park-pricing-page.component';
import { FakeTranslationService } from './test-helpers/park-pricing-page.component/fake-translation-service';

describe('ParkPricingPageComponent', () => {
  let parksApiService: MockedObject<ParksApiService>;
  let seoService: MockedObject<SeoService>;
  let ssrHttpStatusService: MockedObject<SsrHttpStatusService>;
  let routeParamMap: BehaviorSubject<ParamMap>;

  beforeEach(async () => {
    parksApiService = {
      getParkDetailSummary: vi.fn().mockName('ParksApiService.getParkDetailSummary'),
      getParkPricing: vi.fn().mockName('ParksApiService.getParkPricing'),
    } as unknown as MockedObject<ParksApiService>;
    seoService = {
      applyParkPricingSeo: vi.fn().mockName('SeoService.applyParkPricingSeo'),
      applyParkUnavailableFeatureSeo: vi.fn().mockName('SeoService.applyParkUnavailableFeatureSeo'),
      applyNotFoundSeo: vi.fn().mockName('SeoService.applyNotFoundSeo'),
    } as unknown as MockedObject<SeoService>;
    ssrHttpStatusService = {
      setNotFound: vi.fn().mockName('SsrHttpStatusService.setNotFound'),
      setStatus: vi.fn().mockName('SsrHttpStatusService.setStatus'),
    } as unknown as MockedObject<SsrHttpStatusService>;

    parksApiService.getParkDetailSummary.mockReturnValue(of(createSummary()));
    parksApiService.getParkPricing.mockReturnValue(of(createPricing()));
    routeParamMap = new BehaviorSubject(convertToParamMap({ id: 'park-1', lang: 'fr' }));

    await TestBed.configureTestingModule({
      imports: [...COMMON_TEST_IMPORTS, ParkPricingPageComponent],
      providers: [
        ...provideCommonTestDependencies(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: { paramMap: convertToParamMap({ id: 'park-1', lang: 'fr' }) },
            parent: null,
            paramMap: routeParamMap.asObservable(),
          },
        },
        { provide: ParksApiService, useValue: parksApiService },
        { provide: SeoService, useValue: seoService },
        { provide: SsrHttpStatusService, useValue: ssrHttpStatusService },
        { provide: TranslationService, useClass: FakeTranslationService },
      ],
    }).compileComponents();

    const translateService: TranslateService = TestBed.inject(TranslateService);
    translateService.setTranslation('fr', {
      parkPricing: {
        page: {
          kicker: 'Préparer ta visite', title: 'Tarifs de {{name}}', titleShort: 'Tarifs',
          lead: 'Compare les tarifs de {{name}}.', backToPark: 'Retour à {{name}}',
          breadcrumbLabel: 'Fil', loadingTitle: 'Chargement', loadingMessage: 'Chargement',
          emptyTitle: 'Aucun tarif disponible', emptyMessage: 'Aucun tarif actuel.',
          errorTitle: 'Erreur', errorMessage: 'Erreur de chargement',
          unavailableTitle: 'Tarifs indisponibles pour {{name}}',
          unavailableMessage: 'Uniquement pour les parcs ouverts.',
        },
        disclaimer: { title: 'Tarifs indicatifs', message: 'Vérifie le prix final de {{name}}.' },
        sections: {
          admission: { title: 'Billets', subtitle: 'Par catégorie' },
          passes: { title: 'Pass', subtitle: 'Toute l’année' },
          parking: { title: 'Parking', subtitle: 'Stationnement' },
        },
        currency: { original: 'Devise publiée par le parc' },
        history: {
          title: 'Évolution des tarifs', subtitle: 'Cinq ans', method: 'Montants source sans conversion.',
          kinds: { admission: 'Billet', annualPass: 'Pass', parking: 'Parking' },
          increase: 'Hausse {{amount}} {{percentage}}', increaseAmount: 'Hausse {{amount}}',
          decrease: 'Baisse {{amount}} {{percentage}}', decreaseAmount: 'Baisse {{amount}}', stable: 'Stable',
          chartLabel: 'Graphique {{product}}', tableLabel: 'Tableau {{product}}', year: 'Année', currencyChanged: 'Devise modifiée {{currencies}}',
        },
        channels: { online: 'En ligne', gate: 'Au guichet' },
        modes: { Fixed: 'Prix fixe', Range: 'Plage', Dynamic: 'Dynamique' },
        price: { from: 'à partir de', upTo: 'jusqu’à', dynamic: 'tarif dynamique' },
        audiences: { adult: 'Adulte' },
        validity: { range: 'Du {{from}} au {{to}}', from: 'Depuis {{date}}', until: 'Jusqu’au {{date}}' },
        fields: { conditions: 'Conditions', currency: 'Devise', lastVerified: 'Vérifié', source: 'Source', purchase: 'Achat', notes: 'Notes' },
        actions: { buy: 'Acheter', buyOffer: 'Voir', openSource: 'Source' },
        meta: { title: 'Informations' },
      },
    });
    translateService.use('fr');
  });

  it('loads and renders the public pricing through ParksApiService', () => {
    const fixture: ComponentFixture<ParkPricingPageComponent> = createComponent();
    const text: string = (fixture.nativeElement as HTMLElement).textContent ?? '';

    expect(
      (fixture.nativeElement as HTMLElement).querySelector(
        '.park-pricing-page.public-page',
      ),
    ).not.toBeNull();
    expect(parksApiService.getParkPricing).toHaveBeenCalledWith('park-1', expect.any(Object));
    expect(text).toContain('Adulte');
    expect(text).toContain('En ligne');
    expect(text).toContain('49');
    expect(text).toContain('Devise publiée par le parc');
    expect(text).toContain('Évolution des tarifs');
    expect((fixture.nativeElement as HTMLElement).querySelector('svg.park-pricing-history-chart')).not.toBeNull();
    expect(text).toContain('Tarifs indicatifs');
    expect(text).toContain('Billets datés uniquement.');
    expect(seoService.applyParkPricingSeo).toHaveBeenCalledWith(
      'Bellewaerde', 'fr', expect.any(String), 1, null,
      '/fr/park/park-1/bellewaerde/pricing',
      { lowestAdmissionAmount: 49, currencyCode: 'EUR', annualPassCount: 0, parkingOfferCount: 0 },
    );
  });

  it('formats a price decrease as an unsigned magnitude', () => {
    const pricing: ParkPricing = createPricing();
    pricing.admissionOffers[0].onlinePrice = { mode: 'Fixed', amount: 40 };
    pricing.historicalSnapshots![0].admissionOffers[0].onlinePrice = { mode: 'Fixed', amount: 50 };
    parksApiService.getParkPricing.mockReturnValue(of(pricing));

    const fixture: ComponentFixture<ParkPricingPageComponent> = createComponent();
    const text: string = (fixture.nativeElement as HTMLElement).textContent ?? '';

    expect(text).toContain('Baisse');
    expect(text).not.toContain('Baisse -');
  });

  it('does not request current pricing for a non-operating park', () => {
    parksApiService.getParkDetailSummary.mockReturnValue(of(createSummary('Planned')));

    const fixture: ComponentFixture<ParkPricingPageComponent> = createComponent();

    expect(parksApiService.getParkPricing).not.toHaveBeenCalled();
    expect(ssrHttpStatusService.setNotFound).toHaveBeenCalled();
    expect(seoService.applyParkUnavailableFeatureSeo).toHaveBeenCalledWith(
      expect.objectContaining({ status: 'Planned' }), 'pricing', 'fr',
      expect.any(String), null, '/fr/park/park-1/bellewaerde',
    );
    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'Uniquement pour les parcs ouverts.',
    );
  });

  it('returns an empty noindex state when public pricing does not exist', () => {
    parksApiService.getParkPricing.mockReturnValue(throwError(() => new HttpErrorResponse({ status: 404 })));

    const fixture: ComponentFixture<ParkPricingPageComponent> = createComponent();

    expect(ssrHttpStatusService.setNotFound).toHaveBeenCalled();
    expect(seoService.applyParkPricingSeo).toHaveBeenCalledWith(
      'Bellewaerde', 'fr', expect.any(String), 0, null,
      '/fr/park/park-1/bellewaerde/pricing',
      null,
    );
    expect((fixture.nativeElement as HTMLElement).textContent).toContain('Aucun tarif disponible');
  });

  it('cancels obsolete pricing loads when navigating to another park', () => {
    const firstParkSummary = new Subject<ParkDetailSummary>();
    const secondParkSummary = new Subject<ParkDetailSummary>();
    parksApiService.getParkDetailSummary.mockImplementation(
      (parkId: string): Observable<ParkDetailSummary> =>
        parkId === 'park-1' ? firstParkSummary.asObservable() : secondParkSummary.asObservable(),
    );

    const fixture: ComponentFixture<ParkPricingPageComponent> = createComponent();
    routeParamMap.next(convertToParamMap({ id: 'park-2', lang: 'fr' }));
    secondParkSummary.next(createSummary('Operating', 'park-2', 'Walibi Belgium'));
    fixture.detectChanges();

    firstParkSummary.next(createSummary());
    fixture.detectChanges();

    expect(parksApiService.getParkPricing).toHaveBeenCalledTimes(1);
    expect(parksApiService.getParkPricing).toHaveBeenCalledWith('park-2', expect.any(Object));
    expect(seoService.applyParkPricingSeo).toHaveBeenLastCalledWith(
      'Walibi Belgium', 'fr', expect.any(String), 1, null,
      '/fr/park/park-2/walibi-belgium/pricing',
      { lowestAdmissionAmount: 49, currencyCode: 'EUR', annualPassCount: 0, parkingOfferCount: 0 },
    );
  });

  it('clears the previous park SEO when navigation resolves to a missing park', () => {
    parksApiService.getParkDetailSummary.mockImplementation(
      (parkId: string): Observable<ParkDetailSummary> => parkId === 'park-1'
        ? of(createSummary())
        : throwError(() => new HttpErrorResponse({ status: 404 })),
    );
    const fixture: ComponentFixture<ParkPricingPageComponent> = createComponent();

    expect(seoService.applyParkPricingSeo).toHaveBeenCalledTimes(1);

    routeParamMap.next(convertToParamMap({ id: 'missing-park', lang: 'fr' }));
    fixture.detectChanges();

    expect(ssrHttpStatusService.setNotFound).toHaveBeenCalled();
    expect(seoService.applyNotFoundSeo).toHaveBeenCalledWith('fr', expect.any(String));
    expect(seoService.applyParkPricingSeo).toHaveBeenCalledTimes(1);
  });

  it('replaces previous park SEO with noindex pricing metadata after a transient navigation failure', () => {
    parksApiService.getParkDetailSummary.mockImplementation(
      (parkId: string): Observable<ParkDetailSummary> => parkId === 'park-1'
        ? of(createSummary())
        : throwError(() => new HttpErrorResponse({ status: 503 })),
    );
    const fixture: ComponentFixture<ParkPricingPageComponent> = createComponent();

    routeParamMap.next(convertToParamMap({ id: 'park-2', lang: 'fr' }));
    fixture.detectChanges();

    expect(ssrHttpStatusService.setStatus).toHaveBeenCalledWith(503);
    expect(seoService.applyParkPricingSeo).toHaveBeenLastCalledWith(
      '', 'fr', expect.any(String), 0,
    );
  });

  it('uses the requested park identity for noindex metadata when its pricing request fails', () => {
    parksApiService.getParkDetailSummary.mockImplementation(
      (parkId: string): Observable<ParkDetailSummary> => of(
        parkId === 'park-1'
          ? createSummary()
          : createSummary('Operating', 'park-2', 'Walibi Belgium')),
    );
    parksApiService.getParkPricing.mockImplementation(
      (parkId: string): Observable<ParkPricing> => parkId === 'park-1'
        ? of(createPricing())
        : throwError(() => new HttpErrorResponse({ status: 503 })),
    );
    const fixture: ComponentFixture<ParkPricingPageComponent> = createComponent();

    routeParamMap.next(convertToParamMap({ id: 'park-2', lang: 'fr' }));
    fixture.detectChanges();

    expect(ssrHttpStatusService.setStatus).toHaveBeenCalledWith(503);
    expect(seoService.applyParkPricingSeo).toHaveBeenLastCalledWith(
      'Walibi Belgium', 'fr', expect.any(String), 0, null,
      '/fr/park/park-2/walibi-belgium/pricing',
    );
  });

  function createComponent(): ComponentFixture<ParkPricingPageComponent> {
    const fixture: ComponentFixture<ParkPricingPageComponent> = TestBed.createComponent(ParkPricingPageComponent);
    fixture.detectChanges();
    return fixture;
  }
});

function createSummary(
  status: Park['status'] = 'Operating',
  parkId: string = 'park-1',
  parkName: string = 'Bellewaerde',
): ParkDetailSummary {
  return {
    park: {
      id: parkId, name: parkName, countryCode: 'BE', latitude: 50.845,
      longitude: 2.945, isVisible: true, status,
    },
    mainImage: null,
    references: {},
    stats: {
      totalItems: 0, zoneCount: 0, attractionCount: 0, restaurantCount: 0,
      showCount: 0, shopCount: 0, hotelCount: 0, countsByCategory: {},
    },
  };
}

function createPricing(): ParkPricing {
  return {
    parkId: 'park-1', currencyCode: 'EUR', sourceUrl: 'https://example.com/prices',
    purchaseUrl: 'https://example.com/tickets', lastVerifiedAtUtc: '2026-08-01T12:00:00Z',
    notes: [
      { languageCode: 'en', value: 'Dated tickets only.' },
      { languageCode: 'fr', value: 'Billets datés uniquement.' },
    ],
    admissionOffers: [{
      code: 'adult', audienceCategory: 'adult',
      labels: [{ languageCode: 'fr', value: 'Adulte' }],
      onlinePrice: { mode: 'Fixed', amount: 49 }, gatePrice: null,
      validFrom: '2026-01-01', validTo: '2026-12-31',
      purchaseUrl: null, conditions: [], sortOrder: 0,
    }],
    annualPasses: [],
    parkingOffers: [],
    historicalSnapshots: [{
      year: 2025,
      currencyCode: 'EUR',
      notes: [],
      admissionOffers: [{
        code: 'adult', audienceCategory: 'adult',
        labels: [{ languageCode: 'fr', value: 'Adulte' }],
        onlinePrice: { mode: 'Fixed', amount: 45 }, gatePrice: null,
        purchaseUrl: null, conditions: [], sortOrder: 1,
      }],
      annualPasses: [],
      parkingOffers: [],
    }],
  };
}
