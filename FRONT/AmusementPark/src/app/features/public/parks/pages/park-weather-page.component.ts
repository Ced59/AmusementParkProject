import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, effect, inject, signal } from '@angular/core';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, map, switchMap } from 'rxjs';
import { TranslateModule } from '@ngx-translate/core';

import { Park } from '@app/models/parks/park';
import { ParkDetailSummary } from '@app/models/parks/park-detail-summary';
import {
  ParkWeatherDay,
  ParkWeatherForecast,
  ParkWeatherHistoricalComparison,
  ParkWeatherHistoricalComparisonDay,
  ParkWeatherHistoricalComparisons
} from '@app/models/parks/park-weather';
import { MeasurementPreferenceService } from '@app/services/measurements/measurement-preference.service';
import { TranslationService } from '@app/services/translation.service';
import { ParksApiService } from '@data-access/parks/parks-api.service';
import { SeoService } from '@core/seo/seo.service';
import { SsrHttpStatusService } from '@core/ssr/ssr-http-status.service';
import { applySsrPublicDataErrorStatus } from '@core/ssr/ssr-public-error-status';
import { anonymousHttpOptions } from '@core/http/auth/anonymous-http-options';
import { PageStateComponent } from '@shared/components/page-state/page-state.component';
import { ScreenState } from '@shared/models/contracts/screen-state.model';
import { MeasurementConversionService } from '@shared/services/measurements/measurement-conversion.service';
import { SignalScreenStateStore } from '@shared/state/signal-screen-state.store';
import { resolveParkSummarySocialImageId } from '@shared/utils/images/park-social-image.helpers';
import { isParkOpenToVisitors } from '@shared/utils/parks/park-status.presentation';
import { resolveLanguageFromActivatedRoute } from '@shared/utils/routing/route-language.utils';
import {
  buildPublicParkRouteCommands,
  buildPublicParkWeatherRouteCommands,
  buildPublicRoutePath
} from '@shared/utils/routing/public-detail-route.helpers';
import { UiButtonDirective } from '@ui/primitives';
import { PublicSharePanelComponent } from '@ui/sharing/public-share-panel/public-share-panel.component';
import { ParkLifecycleNoticeComponent } from '../ui/park-lifecycle-notice.component';
import { ParkSubpageHeroComponent } from '../ui/park-subpage-hero.component';
import { resolveWeatherConditionKey, resolveWeatherIconClass } from '../ui/park-weather-card.component';

interface ParkWeatherPageData {
  park: Park;
  parkImageId: string | null;
  weather: ParkWeatherForecast;
}

type WeatherDisplayDay = Pick<ParkWeatherDay, 'weatherCode' | 'temperatureMinCelsius' | 'temperatureMaxCelsius' | 'precipitationSumMillimeters' | 'windSpeedMaxKilometersPerHour'>;
type TemperatureSeriesKind = 'min' | 'max';

const CHART_LEFT: number = 64;
const CHART_RIGHT: number = 724;
const CHART_TOP: number = 28;
const CHART_BOTTOM: number = 216;

@Component({
  selector: 'app-park-weather-page',
  templateUrl: './park-weather-page.component.html',
  styleUrls: ['./park-weather-page.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [PageStateComponent, ParkLifecycleNoticeComponent, ParkSubpageHeroComponent, PublicSharePanelComponent, RouterLink, TranslateModule, UiButtonDirective]
})
export class ParkWeatherPageComponent implements OnInit {
  private readonly stateStore = new SignalScreenStateStore<ParkWeatherPageData>();
  private readonly historicalComparisonStore = new SignalScreenStateStore<ParkWeatherHistoricalComparisons>();

  protected readonly state = this.stateStore.state;
  protected readonly historicalComparisonState = this.historicalComparisonStore.state;
  protected readonly historicalComparisonRequested = signal<boolean>(false);
  protected readonly currentLanguage = signal<string>('en');
  protected readonly detailLink = signal<string[] | null>(null);
  protected readonly unavailablePark = signal<Park | null>(null);
  protected readonly unavailableParkImageId = signal<string | null>(null);

  private readonly destroyRef: DestroyRef = inject(DestroyRef);
  private currentParkId: string | null = null;
  private loadedHistoricalComparisonParkId: string | null = null;
  private loadedHistoricalComparisonForecastDateKey: string | null = null;

  constructor(
    private readonly route: ActivatedRoute,
    private readonly router: Router,
    private readonly translationService: TranslationService,
    private readonly parksApiService: ParksApiService,
    private readonly seoService: SeoService,
    private readonly measurementPreferenceService: MeasurementPreferenceService,
    private readonly measurementConversionService: MeasurementConversionService,
    private readonly ssrHttpStatusService: SsrHttpStatusService
  ) {
    effect((): void => {
      const language: string = this.currentLanguage();
      const unavailablePark: Park | null = this.unavailablePark();
      if (unavailablePark) {
        const routeTarget = {
          language,
          parkId: unavailablePark.id,
          parkName: unavailablePark.name
        };

        this.detailLink.set(buildPublicParkRouteCommands(routeTarget));
        this.seoService.applyParkUnavailableFeatureSeo(
          unavailablePark,
          'weather',
          language,
          this.router.url,
          this.unavailableParkImageId(),
          buildPublicRoutePath(buildPublicParkRouteCommands(routeTarget)));
        return;
      }

      const currentData: ParkWeatherPageData | undefined = this.stateStore.data();
      if (!currentData) {
        return;
      }

      const routeTarget = {
        language,
        parkId: currentData.park.id,
        parkName: currentData.park.name
      };

      this.detailLink.set(buildPublicParkRouteCommands(routeTarget));

      const today: ParkWeatherDay | undefined = currentData.weather.days.find(
        (day: ParkWeatherDay): boolean => day.temperatureMinCelsius != null || day.temperatureMaxCelsius != null);

      this.seoService.applyParkWeatherSeo(
        currentData.park.name ?? 'Park',
        language,
        this.router.url,
        currentData.weather.days.length,
        currentData.parkImageId,
        buildPublicRoutePath(buildPublicParkWeatherRouteCommands(routeTarget)),
        {
          todayMinCelsius: today?.temperatureMinCelsius ?? null,
          todayMaxCelsius: today?.temperatureMaxCelsius ?? null
        });
    });
  }

  ngOnInit(): void {
    const initialLanguage: string = resolveLanguageFromActivatedRoute(this.route, this.translationService.getCurrentLang() || 'en');
    this.currentLanguage.set(initialLanguage);

    this.translationService.languageChanged.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((language: string) => {
      this.currentLanguage.set(language);
    });

    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params: ParamMap) => {
      const parkId: string | null = params.get('id');
      if (!parkId || parkId === this.currentParkId) {
        return;
      }

      this.currentParkId = parkId;
      this.loadWeatherPage(parkId);
    });
  }

  conditionKey(day: WeatherDisplayDay): string {
    return `parkWeather.conditions.${resolveWeatherConditionKey(day.weatherCode ?? null)}`;
  }

  iconClass(day: WeatherDisplayDay): string {
    return resolveWeatherIconClass(day.weatherCode ?? null);
  }

  temperatureRange(day: WeatherDisplayDay): string {
    const min: string | null = this.formatTemperature(day.temperatureMinCelsius);
    const max: string | null = this.formatTemperature(day.temperatureMaxCelsius);

    if (min && max) {
      return `${min} / ${max}`;
    }

    return min ?? max ?? '';
  }

  temperatureLinePoints(days: ParkWeatherDay[], kind: TemperatureSeriesKind): string {
    return days
      .map((day: ParkWeatherDay, index: number) => {
        const value: number | null | undefined = kind === 'max'
          ? day.temperatureMaxCelsius
          : day.temperatureMinCelsius;

        if (!this.isTemperatureAvailable(value)) {
          return null;
        }

        return `${this.chartDayX(index, days)},${this.temperatureY(value, days)}`;
      })
      .filter((point: string | null): point is string => point !== null)
      .join(' ');
  }

  chartAxisValues(days: ParkWeatherDay[]): number[] {
    const scale: { min: number; max: number } = this.temperatureScale(days);
    const middle: number = scale.min + ((scale.max - scale.min) / 2);
    return [scale.max, middle, scale.min];
  }

  chartDayX(index: number, days: ParkWeatherDay[]): number {
    const dayCount: number = Math.max(1, days.length);
    const step: number = (CHART_RIGHT - CHART_LEFT) / dayCount;
    return Math.round(CHART_LEFT + (step * index) + (step / 2));
  }

  temperatureY(value: number | null | undefined, days: ParkWeatherDay[]): number {
    if (!this.isTemperatureAvailable(value)) {
      return CHART_BOTTOM;
    }

    const scale: { min: number; max: number } = this.temperatureScale(days);
    const ratio: number = (value - scale.min) / Math.max(1, scale.max - scale.min);
    return Math.round(CHART_BOTTOM - (ratio * (CHART_BOTTOM - CHART_TOP)));
  }

  isTemperatureAvailable(value: number | null | undefined): value is number {
    return value !== null && value !== undefined && Number.isFinite(value);
  }

  precipitationProbabilityLabel(day: ParkWeatherDay): string {
    if (day.precipitationProbabilityMaxPercent === null || day.precipitationProbabilityMaxPercent === undefined) {
      return '-';
    }

    return `${this.formatNumber(day.precipitationProbabilityMaxPercent, 0)}%`;
  }

  precipitationSumLabel(day: WeatherDisplayDay): string {
    if (day.precipitationSumMillimeters === null || day.precipitationSumMillimeters === undefined) {
      return '-';
    }

    return `${this.formatNumber(day.precipitationSumMillimeters, 1)} mm`;
  }

  windSpeedLabel(day: WeatherDisplayDay): string {
    return this.measurementConversionService.formatSpeedFromKilometersPerHour(
      day.windSpeedMaxKilometersPerHour,
      this.measurementPreferenceService.preferredSystem(),
      this.currentLanguage()) ?? '-';
  }

  chartTemperatureLabel(value: number | null | undefined): string {
    return this.formatTemperature(value) ?? '-';
  }

  formatDate(value: string): string {
    return new Intl.DateTimeFormat(this.currentLanguage(), {
      weekday: 'short',
      month: 'short',
      day: 'numeric'
    }).format(new Date(`${value}T12:00:00`));
  }

  formatShortDate(value: string): string {
    return new Intl.DateTimeFormat(this.currentLanguage(), {
      weekday: 'short',
      day: 'numeric'
    }).format(new Date(`${value}T12:00:00`));
  }

  comparisonYearLabelKey(yearsBack: number): string {
    return yearsBack === 1
      ? 'parkWeather.history.yearSingular'
      : 'parkWeather.history.yearPlural';
  }

  historicalComparisonDay(comparison: ParkWeatherHistoricalComparison, forecastLocalDate: string): ParkWeatherHistoricalComparisonDay | null {
    return comparison.days.find((day: ParkWeatherHistoricalComparisonDay) => day.forecastLocalDate === forecastLocalDate) ?? null;
  }

  onHistoricalComparisonToggle(event: Event, parkId: string | null | undefined): void {
    const normalizedParkId: string = parkId?.trim() ?? '';
    if (!normalizedParkId) {
      return;
    }

    const details: HTMLDetailsElement | null = event.currentTarget instanceof HTMLDetailsElement
      ? event.currentTarget
      : null;

    const forecastDates: string[] = this.currentForecastDates();
    const forecastDateKey: string = this.buildForecastDateKey(forecastDates);
    if (!details?.open || forecastDates.length === 0 || (
      this.loadedHistoricalComparisonParkId === normalizedParkId &&
      this.loadedHistoricalComparisonForecastDateKey === forecastDateKey
    )) {
      return;
    }

    this.loadHistoricalComparisons(normalizedParkId, forecastDates, forecastDateKey);
  }

  private loadWeatherPage(parkId: string): void {
    const previousData: ParkWeatherPageData | undefined = this.stateStore.data();
    this.stateStore.setLoading(previousData);
    this.unavailablePark.set(null);
    this.unavailableParkImageId.set(null);
    this.historicalComparisonRequested.set(false);
    this.loadedHistoricalComparisonParkId = null;
    this.loadedHistoricalComparisonForecastDateKey = null;

    this.parksApiService.getParkDetailSummary(parkId, anonymousHttpOptions()).pipe(
      switchMap((summary: ParkDetailSummary) => {
        if (!isParkOpenToVisitors(summary.park.status)) {
          const routeTarget = {
            language: this.currentLanguage(),
            parkId: summary.park.id,
            parkName: summary.park.name
          };
          const parkImageId: string | null = resolveParkSummarySocialImageId(summary);

          this.unavailableParkImageId.set(parkImageId);
          this.unavailablePark.set(summary.park);
          this.detailLink.set(buildPublicParkRouteCommands(routeTarget));
          this.stateStore.setEmpty();
          this.ssrHttpStatusService.setNotFound();
          return EMPTY;
        }

        return this.parksApiService.getParkWeather(parkId, 7, anonymousHttpOptions()).pipe(
          map((weather: ParkWeatherForecast) => ({ summary, weather }))
        );
      }),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({
      next: (data: { summary: ParkDetailSummary; weather: ParkWeatherForecast }) => {
        const pageData: ParkWeatherPageData = {
          park: data.summary.park,
          parkImageId: resolveParkSummarySocialImageId(data.summary),
          weather: data.weather
        };

        if (!pageData.weather.days || pageData.weather.days.length === 0) {
          this.stateStore.setEmpty(pageData);
          return;
        }

        this.stateStore.setReady(pageData);
      },
      error: (error: unknown) => {
        console.error('Error loading park weather page', error);
        applySsrPublicDataErrorStatus(error, this.ssrHttpStatusService);

        this.stateStore.setError('parkWeather.errorMessage', previousData);
      }
    });
  }

  private loadHistoricalComparisons(parkId: string, forecastDates: readonly string[], forecastDateKey: string): void {
    this.historicalComparisonRequested.set(true);
    this.historicalComparisonStore.setLoading();

    this.parksApiService.getParkWeatherHistoricalComparisons(parkId, forecastDates.length, 10, forecastDates, anonymousHttpOptions())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (comparisons: ParkWeatherHistoricalComparisons) => {
          if (this.currentParkId !== parkId || this.buildForecastDateKey(this.currentForecastDates()) !== forecastDateKey) {
            return;
          }

          this.loadedHistoricalComparisonParkId = parkId;
          this.loadedHistoricalComparisonForecastDateKey = forecastDateKey;
          if (!comparisons.years || comparisons.years.length === 0) {
            this.historicalComparisonStore.setEmpty(comparisons);
            return;
          }

          this.historicalComparisonStore.setReady(comparisons);
        },
        error: (error: unknown) => {
          console.error('Error loading park weather historical comparisons', error);
          this.historicalComparisonStore.setError('parkWeather.history.errorMessage');
        }
      });
  }

  private currentForecastDates(): string[] {
    return this.stateStore.data()?.weather.days
      .map((day: ParkWeatherDay) => day.localDate)
      .filter((date: string | null | undefined): date is string => Boolean(date?.trim()))
      .slice(0, 7) ?? [];
  }

  private buildForecastDateKey(forecastDates: readonly string[]): string {
    return forecastDates.join('|');
  }

  private formatTemperature(value: number | null | undefined): string | null {
    return this.measurementConversionService.formatTemperatureFromCelsius(
      value,
      this.measurementPreferenceService.preferredSystem(),
      this.currentLanguage());
  }

  private temperatureScale(days: ParkWeatherDay[]): { min: number; max: number } {
    const values: number[] = days
      .flatMap((day: ParkWeatherDay) => [day.temperatureMinCelsius, day.temperatureMaxCelsius])
      .filter((value: number | null | undefined): value is number => this.isTemperatureAvailable(value));

    if (values.length === 0) {
      return { min: 0, max: 10 };
    }

    const rawMin: number = Math.min(...values);
    const rawMax: number = Math.max(...values);
    const padding: number = Math.max(2, (rawMax - rawMin) * 0.16);

    if (rawMax === rawMin) {
      return {
        min: rawMin - 3,
        max: rawMax + 3
      };
    }

    return {
      min: Math.floor(rawMin - padding),
      max: Math.ceil(rawMax + padding)
    };
  }

  private formatNumber(value: number, maximumFractionDigits: number): string {
    return new Intl.NumberFormat(this.currentLanguage(), {
      maximumFractionDigits,
      minimumFractionDigits: 0
    }).format(value);
  }
}
