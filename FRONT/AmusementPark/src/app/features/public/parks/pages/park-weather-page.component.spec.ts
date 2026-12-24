import type { MockedObject } from 'vitest';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { EventEmitter } from '@angular/core';
import { By } from '@angular/platform-browser';
import { ActivatedRoute, convertToParamMap, ParamMap } from '@angular/router';
import { TranslateService } from '@ngx-translate/core';
import { BehaviorSubject, of } from 'rxjs';

import { Park } from '@app/models/parks/park';
import { ParkDetailSummary } from '@app/models/parks/park-detail-summary';
import { ParkStatus } from '@app/models/parks/park-status';
import { ParkWeatherForecast } from '@app/models/parks/park-weather';
import { TranslationService } from '@app/services/translation.service';
import { SeoService } from '@core/seo/seo.service';
import { SsrHttpStatusService } from '@core/ssr/ssr-http-status.service';
import { ParksApiService } from '@data-access/parks/parks-api.service';
import {
  COMMON_TEST_IMPORTS,
  provideCommonTestDependencies,
} from '@app/testing/common-test-providers';
import { PublicSharePanelComponent } from '@ui/sharing/public-share-panel/public-share-panel.component';
import { ParkWeatherPageComponent } from './park-weather-page.component';
import { FakeTranslationService } from './test-helpers/park-weather-page.component/fake-translation-service';

describe('ParkWeatherPageComponent', () => {
  let fixture: ComponentFixture<ParkWeatherPageComponent>;
  let parksApiService: MockedObject<ParksApiService>;
  let seoService: MockedObject<SeoService>;
  let ssrHttpStatusService: MockedObject<SsrHttpStatusService>;
  let routeParamMap: BehaviorSubject<ParamMap>;

  beforeEach(async () => {
    routeParamMap = new BehaviorSubject<ParamMap>(
      convertToParamMap({ id: 'park-1', lang: 'fr' }),
    );
    parksApiService = {
      getParkDetailSummary: vi
        .fn()
        .mockName('ParksApiService.getParkDetailSummary'),
      getParkWeather: vi.fn().mockName('ParksApiService.getParkWeather'),
      getParkWeatherHistoricalComparisons: vi
        .fn()
        .mockName('ParksApiService.getParkWeatherHistoricalComparisons'),
    } as unknown as MockedObject<ParksApiService>;
    seoService = {
      applyParkWeatherSeo: vi.fn().mockName('SeoService.applyParkWeatherSeo'),
      applyParkUnavailableFeatureSeo: vi
        .fn()
        .mockName('SeoService.applyParkUnavailableFeatureSeo'),
    } as unknown as MockedObject<SeoService>;
    ssrHttpStatusService = {
      setNotFound: vi.fn().mockName('SsrHttpStatusService.setNotFound'),
      setStatus: vi.fn().mockName('SsrHttpStatusService.setStatus'),
    } as unknown as MockedObject<SsrHttpStatusService>;

    parksApiService.getParkDetailSummary.mockReturnValue(of(createSummary()));
    parksApiService.getParkWeather.mockReturnValue(of(createForecast()));
    parksApiService.getParkWeatherHistoricalComparisons.mockReturnValue(
      of({
        parkId: 'park-1',
        years: [],
        attribution: createAttribution(),
      }),
    );

    await TestBed.configureTestingModule({
      imports: [...COMMON_TEST_IMPORTS, ParkWeatherPageComponent],
      providers: [
        ...provideCommonTestDependencies(),
        {
          provide: ActivatedRoute,
          useValue: {
            snapshot: {
              paramMap: convertToParamMap({ id: 'park-1', lang: 'fr' }),
            },
            parent: null,
            paramMap: routeParamMap.asObservable(),
          },
        },
        { provide: ParksApiService, useValue: parksApiService },
        { provide: SeoService, useValue: seoService },
        {
          provide: SsrHttpStatusService,
          useValue: ssrHttpStatusService,
        },
        { provide: TranslationService, useClass: FakeTranslationService },
      ],
    }).compileComponents();

    const translateService: TranslateService = TestBed.inject(TranslateService);
    translateService.setTranslation('fr', {
      parkWeather: {
        page: {
          kicker: 'Météo',
          title: 'Météo à 7 jours de {{name}}',
          lead: 'Vérifie la météo de {{name}} pour ta visite.',
          backToPark: 'Retour à {{name}}',
          forecastLabel: 'Prévisions météo à 7 jours',
          loadingTitle: 'Chargement de la météo',
          loadingMessage: 'Les prévisions sont en cours de chargement.',
          emptyTitle: 'Aucune prévision disponible',
          emptyMessage:
            'Aucune donnée météo n’est encore disponible pour ce parc.',
          errorTitle: 'Météo indisponible',
          unavailableTitle: 'Météo indisponible pour {{name}}',
          unavailableMessage:
            'La météo de visite est uniquement proposée pour les parcs ouverts.',
        },
        today: { title: 'Météo du jour' },
        board: {
          today: "Aujourd'hui",
          rain: 'Pluie',
          minMaxCaption: 'min / max du jour',
          dayLabel: '{{date}} : {{condition}}, {{range}}',
        },
        conditions: { cloudy: 'Nuageux', unknown: 'Météo indisponible' },
        chart: {
          maximum: 'Max',
          minimum: 'Min',
          condition: 'Météo',
          temperature: 'Temp.',
          precipitationSum: 'Cumul',
        },
        fields: {
          precipitationProbability: 'Risque de pluie',
          wind: 'Vent',
        },
        history: {
          title: 'Comparer avec les années précédentes',
          subtitle:
            'Compare avec les années précédentes pour mieux anticiper ta visite.',
          loading: 'Chargement des comparaisons météo.',
          empty:
            'Aucune observation historique n’est disponible pour ces dates.',
          errorMessage: 'Les comparaisons météo n’ont pas pu être chargées.',
          yearSingular: 'Il y a {{count}} an',
          yearPlural: 'Il y a {{count}} ans',
          rain: 'Pluie {{value}}',
          wind: 'Vent {{value}}',
        },
        attribution: {
          full: 'Données météo fournies par {{provider}} sous licence :',
        },
        errorMessage: 'Les données météo n’ont pas pu être chargées.',
      },
      shareSocial: {
        weather: {
          title: 'Partager cette météo',
          description:
            'Envoie les prévisions de {{title}} à quelqu’un qui prépare sa visite.',
          text: 'Vérifie la météo de {{title}} sur AmusementPark.',
        },
        defaultTitle: 'Partager cette page',
        defaultDescription:
          'Tu connais quelqu’un qui pourrait utiliser cette page ?',
        defaultText: 'Regarde {{title}} sur AmusementPark.',
        actions: {
          share: 'Partager',
          copy: 'Copier',
          copied: 'Copié',
          linkedin: 'LinkedIn',
          facebook: 'Facebook',
          x: 'X',
          reddit: 'Reddit',
          more: 'Plus',
          less: 'Moins',
          email: 'Email',
          whatsapp: 'WhatsApp',
          telegram: 'Telegram',
          qrCode: 'QR code',
        },
        qr: {
          title: 'Partager via QR code',
          loading: 'Génération du QR code',
          alt: 'QR code pour {{title}}',
        },
      },
    });
    translateService.use('fr');

    fixture = TestBed.createComponent(ParkWeatherPageComponent);
    fixture.detectChanges();
  });

  it('renders the weather page lead with the park name', () => {
    const textContent: string =
      (fixture.nativeElement as HTMLElement).textContent ?? '';

    expect(
      (fixture.nativeElement as HTMLElement).querySelector(
        '.park-weather-page.public-page',
      ),
    ).not.toBeNull();
    expect(textContent).toContain(
      'Vérifie la météo de Bellewaerde pour ta visite.',
    );
    expect(textContent).not.toContain('{{name}}');
  });

  it('renders the weather sharing panel for the park', () => {
    const sharePanel: PublicSharePanelComponent = fixture.debugElement.query(
      By.directive(PublicSharePanelComponent),
    ).componentInstance as PublicSharePanelComponent;

    expect(sharePanel.targetType).toBe('Park');
    expect(sharePanel.targetId).toBe('park-1');
    expect(sharePanel.targetTitle).toBe('Bellewaerde');
    expect(sharePanel.titleKey).toBe('shareSocial.weather.title');
    expect(sharePanel.descriptionKey).toBe('shareSocial.weather.description');
    expect(sharePanel.textKey).toBe('shareSocial.weather.text');
  });

  it('requests historical comparisons for the displayed forecast dates', () => {
    const details: HTMLDetailsElement | null = (
      fixture.nativeElement as HTMLElement
    ).querySelector('details.park-weather-history');

    expect(details).not.toBeNull();
    details!.open = true;
    details!.dispatchEvent(new Event('toggle'));
    fixture.detectChanges();

    const args: Parameters<
      ParksApiService['getParkWeatherHistoricalComparisons']
    > = vi.mocked(parksApiService.getParkWeatherHistoricalComparisons).mock
      .lastCall!;
    expect(args[0]).toBe('park-1');
    expect(args[1]).toBe(2);
    expect(args[2]).toBe(10);
    expect(args[3]).toEqual(['2026-06-20', '2026-06-21']);
  });

  it.each<ParkStatus>([
    'ClosedDefinitively',
    'Planned',
    'UnderConstruction',
    'TemporarilyClosed',
    'Cancelled',
  ])('does not load or index weather when the park status is %s', (status: ParkStatus) => {
    parksApiService.getParkDetailSummary.mockReturnValue(of(createSummary(status)));
    parksApiService.getParkWeather.mockClear();
    seoService.applyParkWeatherSeo.mockClear();
    seoService.applyParkUnavailableFeatureSeo.mockClear();
    ssrHttpStatusService.setNotFound.mockClear();

    routeParamMap.next(convertToParamMap({ id: `park-${status}`, lang: 'fr' }));
    fixture.detectChanges();

    expect(parksApiService.getParkWeather).not.toHaveBeenCalled();
    expect(ssrHttpStatusService.setNotFound).toHaveBeenCalledTimes(1);
    expect(seoService.applyParkUnavailableFeatureSeo).toHaveBeenCalledWith(
      expect.objectContaining({ status }),
      'weather',
      'fr',
      expect.any(String),
      null,
      '/fr/park/park-1/bellewaerde',
    );
    expect(seoService.applyParkWeatherSeo).not.toHaveBeenCalled();
    expect((fixture.nativeElement as HTMLElement).textContent).toContain(
      'La météo de visite est uniquement proposée pour les parcs ouverts.',
    );
  });

  it('refreshes unavailable weather SEO when the language changes', () => {
    const translationService: FakeTranslationService = TestBed.inject(
      TranslationService,
    ) as unknown as FakeTranslationService;
    parksApiService.getParkDetailSummary.mockReturnValue(
      of(createSummary('Planned')),
    );

    routeParamMap.next(convertToParamMap({ id: 'park-planned', lang: 'fr' }));
    fixture.detectChanges();
    seoService.applyParkUnavailableFeatureSeo.mockClear();

    translationService.languageChanged.emit('en');
    fixture.detectChanges();

    expect(seoService.applyParkUnavailableFeatureSeo).toHaveBeenLastCalledWith(
      expect.objectContaining({ status: 'Planned' }),
      'weather',
      'en',
      expect.any(String),
      null,
      '/en/park/park-1/bellewaerde',
    );
  });

  describe('design v2 interactive reading (lot 6.1.30)', () => {
    it('selects the first forecast day by default and follows selectDay', () => {
      const component = fixture.componentInstance;
      const days = createForecast().days;

      expect(component.selectedDay(days)?.localDate).toBe('2026-06-20');
      expect(component.isSelectedDay(days, 0)).toBe(true);
      expect(component.isSelectedDay(days, 1)).toBe(false);

      component.selectDay(1);

      expect(component.selectedDay(days)?.localDate).toBe('2026-06-21');
      expect(component.isSelectedDay(days, 1)).toBe(true);
    });

    it('clamps the selection when the index leaves the forecast range', () => {
      const component = fixture.componentInstance;
      const days = createForecast().days;

      component.selectDay(99);

      expect(component.selectedDay(days)?.localDate).toBe('2026-06-21');
      expect(component.selectedDay([])).toBeNull();
    });

    it('draws a straight line for two points and a smooth curve beyond', () => {
      const component = fixture.componentInstance;
      const days = createForecast().days;

      const line: string = component.temperaturePath(days, 'max');
      expect(line.startsWith('M ')).toBe(true);
      expect(line).toContain(' L ');
      expect(line).not.toContain(' C ');

      const threeDays = [
        ...days,
        {
          localDate: '2026-06-22',
          dataKind: 'Forecast',
          weatherCode: 3,
          temperatureMinCelsius: 15,
          temperatureMaxCelsius: 21,
          precipitationProbabilityMaxPercent: 8,
          precipitationSumMillimeters: 0,
          windSpeedMaxKilometersPerHour: 9.4,
          fetchedAtUtc: '2026-06-20T08:00:00Z',
        },
      ];
      const curve: string = component.temperaturePath(threeDays, 'max');

      expect(curve).toContain(' C ');
      // The smoothed path still passes through the middle data point.
      expect(curve).toContain(
        `${component.chartDayX(1, threeDays)} ${component.temperatureY(24, threeDays)}`,
      );
    });

    it('closes the area path on the chart baseline and stays empty without data', () => {
      const component = fixture.componentInstance;
      const days = createForecast().days;

      const area: string = component.temperatureAreaPath(days, 'max');

      expect(area.endsWith('Z')).toBe(true);
      expect(area).toContain(
        `L ${component.chartDayX(1, days)} 216 L ${component.chartDayX(0, days)} 216 Z`,
      );

      const emptyDays = days.map((day) => ({
        ...day,
        temperatureMinCelsius: null,
        temperatureMaxCelsius: null,
      }));
      expect(component.temperaturePath(emptyDays, 'max')).toBe('');
      expect(component.temperatureAreaPath(emptyDays, 'max')).toBe('');
      expect(component.selectionLineX(emptyDays)).toBeNull();
      expect(component.selectionBubble(emptyDays)).toBeNull();
    });

    it('anchors the reading bubble on the selected day inside the chart', () => {
      const component = fixture.componentInstance;
      const days = createForecast().days;

      const bubble = component.selectionBubble(days);

      expect(bubble).not.toBeNull();
      expect(bubble!.title).toContain('Nuageux');
      expect(bubble!.minLabel).toContain('18');
      expect(bubble!.maxLabel).toContain('28');
      expect(bubble!.x).toBeGreaterThanOrEqual(2);
      expect(bubble!.x + bubble!.width).toBeLessThanOrEqual(758);
      expect(component.selectionLineX(days)).toBe(
        component.chartDayX(0, days),
      );

      component.selectDay(1);

      expect(component.selectionLineX(days)).toBe(
        component.chartDayX(1, days),
      );
      expect(component.selectionBubble(days)!.title).toContain('21');
    });

    it('builds the day card aria label from date, condition and range', () => {
      const component = fixture.componentInstance;
      const label: string = component.dayCardAriaLabel(createForecast().days[0]);

      expect(label).toContain('Nuageux');
      expect(label).toContain('18');
      expect(label).toContain('28');
    });

    it('shows the featured panel chips only for present values', () => {
      const component = fixture.componentInstance;
      const day = createForecast().days[0];

      expect(component.rainChipLabel(day)).toBe('Pluie 22% · 0 mm');
      expect(component.windChipLabel(day)).toContain('Vent ');
      expect(component.windChipLabel(day)).toContain('km/h');

      const bareDay = {
        ...day,
        precipitationProbabilityMaxPercent: null,
        precipitationSumMillimeters: null,
        windSpeedMaxKilometersPerHour: null,
      };
      expect(component.rainChipLabel(bareDay)).toBeNull();
      expect(component.windChipLabel(bareDay)).toBeNull();
    });

    it('signs the historical delta on the max temperature with a min fallback', () => {
      const component = fixture.componentInstance;
      const forecastDay = createForecast().days[0];
      const historicalDay = {
        forecastLocalDate: '2026-06-20',
        localDate: '2025-06-20',
        weatherCode: 3,
        temperatureMinCelsius: 15,
        temperatureMaxCelsius: 25,
        precipitationSumMillimeters: 0,
        windSpeedMaxKilometersPerHour: 10,
      };

      expect(component.historyDelta(forecastDay, historicalDay)).toEqual({
        label: '+3°',
        tone: 'up',
      });
      expect(
        component.historyDelta(forecastDay, {
          ...historicalDay,
          temperatureMaxCelsius: 31,
        }),
      ).toEqual({ label: '−3°', tone: 'down' });
      expect(component.historyDelta(forecastDay, null)).toBeNull();
      expect(
        component.historyDelta(forecastDay, {
          ...historicalDay,
          temperatureMaxCelsius: 28,
        }),
      ).toBeNull();
      expect(
        component.historyDelta(
          { ...forecastDay, temperatureMaxCelsius: null },
          { ...historicalDay, temperatureMaxCelsius: null },
        ),
      ).toEqual({ label: '+3°', tone: 'up' });
    });
  });
});

function createSummary(status: ParkStatus = 'Operating'): ParkDetailSummary {
  return {
    park: createPark(status),
    mainImage: null,
    references: {},
    stats: {
      totalItems: 0,
      zoneCount: 0,
      attractionCount: 0,
      restaurantCount: 0,
      showCount: 0,
      shopCount: 0,
      hotelCount: 0,
      countsByCategory: {},
    },
  };
}

function createPark(status: ParkStatus = 'Operating'): Park {
  return {
    id: 'park-1',
    name: 'Bellewaerde',
    countryCode: 'BE',
    latitude: 50.845,
    longitude: 2.945,
    isVisible: true,
    status,
  };
}

function createForecast(): ParkWeatherForecast {
  return {
    parkId: 'park-1',
    days: [
      {
        localDate: '2026-06-20',
        dataKind: 'Forecast',
        weatherCode: 3,
        temperatureMinCelsius: 18,
        temperatureMaxCelsius: 28,
        precipitationProbabilityMaxPercent: 22,
        precipitationSumMillimeters: 0,
        windSpeedMaxKilometersPerHour: 12.6,
        fetchedAtUtc: '2026-06-20T08:00:00Z',
      },
      {
        localDate: '2026-06-21',
        dataKind: 'Forecast',
        weatherCode: 2,
        temperatureMinCelsius: 16,
        temperatureMaxCelsius: 24,
        precipitationProbabilityMaxPercent: 12,
        precipitationSumMillimeters: 0,
        windSpeedMaxKilometersPerHour: 10.1,
        fetchedAtUtc: '2026-06-20T08:00:00Z',
      },
    ],
    attribution: createAttribution(),
  };
}

function createAttribution(): ParkWeatherForecast['attribution'] {
  return {
    providerName: 'Open-Meteo',
    providerUrl: 'https://open-meteo.com',
    licenseName: 'CC BY 4.0',
    licenseUrl: 'https://creativecommons.org/licenses/by/4.0/',
  };
}
