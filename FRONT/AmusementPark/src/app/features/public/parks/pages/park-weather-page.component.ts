import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, effect, inject, signal } from '@angular/core';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, map, switchMap } from 'rxjs';
import { TranslateModule, TranslateService as NgxTranslateService } from '@ngx-translate/core';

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
import { DesignService } from '@app/services/design/design.service';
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

// Bulle de lecture accrochée aux courbes (variante v2, lot 6.1.30).
interface WeatherChartBubble {
  x: number;
  width: number;
  centerX: number;
  title: string;
  minLabel: string | null;
  maxLabel: string | null;
}

// Pastille d'écart d'une carte de comparaison historique (variante v2).
interface WeatherHistoryDelta {
  label: string;
  tone: 'up' | 'down';
}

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
  // Variante design v2 (lot 6.1.30) : lecture interactive des courbes.
  // Le cliché de la variante est pris à la construction, comme sur la page
  // d'accueil ; en v1, aucun état de sélection n'est lu ni rendu.
  protected readonly isDesignV2: boolean = this.designService.isDesignV2Active();
  protected readonly selectedDayIndex = signal<number>(0);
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
    private readonly ssrHttpStatusService: SsrHttpStatusService,
    private readonly designService: DesignService,
    private readonly ngxTranslateService: NgxTranslateService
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

  // Jour affiché dans le panneau vedette et lu sur les courbes (v2).
  // L'indice est borné à la plage reçue : un rechargement plus court ne
  // peut pas laisser la sélection pointer hors des jours affichés.
  selectedDay(days: ParkWeatherDay[]): ParkWeatherDay | null {
    if (days.length === 0) {
      return null;
    }

    const index: number = Math.min(Math.max(0, this.selectedDayIndex()), days.length - 1);
    return days[index];
  }

  selectDay(index: number): void {
    this.selectedDayIndex.set(index);
  }

  isSelectedDay(days: ParkWeatherDay[], index: number): boolean {
    const selected: ParkWeatherDay | null = this.selectedDay(days);
    return selected !== null && days.indexOf(selected) === index;
  }

  // Tracé lissé (Bézier cubiques sur points de contrôle de Catmull-Rom) :
  // le composant reste responsable de son tracé, sur les mêmes données
  // que les polylignes de la v1.
  temperaturePath(days: ParkWeatherDay[], kind: TemperatureSeriesKind): string {
    return this.buildSmoothPath(this.temperaturePoints(days, kind));
  }

  // Même tracé, refermé sur la base du graphique pour le remplissage
  // en dégradé sous la courbe (v2).
  temperatureAreaPath(days: ParkWeatherDay[], kind: TemperatureSeriesKind): string {
    const points: { x: number; y: number }[] = this.temperaturePoints(days, kind);
    const line: string = this.buildSmoothPath(points);

    if (!line || points.length === 0) {
      return '';
    }

    const first: { x: number; y: number } = points[0];
    const last: { x: number; y: number } = points[points.length - 1];
    return `${line} L ${this.roundCoordinate(last.x)} ${CHART_BOTTOM} L ${this.roundCoordinate(first.x)} ${CHART_BOTTOM} Z`;
  }

  // Abscisse de la ligne de lecture du jour sélectionné, ou null quand
  // ce jour n'a aucune température à accrocher.
  selectionLineX(days: ParkWeatherDay[]): number | null {
    const selected: ParkWeatherDay | null = this.selectedDay(days);

    if (!selected || (!this.isTemperatureAvailable(selected.temperatureMinCelsius) && !this.isTemperatureAvailable(selected.temperatureMaxCelsius))) {
      return null;
    }

    return this.chartDayX(days.indexOf(selected), days);
  }

  // Bulle de valeurs du jour sélectionné, accrochée en haut du graphique.
  // Sa largeur suit la longueur du libellé traduit (date + condition)
  // pour ne jamais tronquer le texte, et elle reste dans le graphique.
  selectionBubble(days: ParkWeatherDay[]): WeatherChartBubble | null {
    const selected: ParkWeatherDay | null = this.selectedDay(days);

    if (!selected) {
      return null;
    }

    const minLabel: string | null = this.formatTemperature(selected.temperatureMinCelsius);
    const maxLabel: string | null = this.formatTemperature(selected.temperatureMaxCelsius);

    if (minLabel === null && maxLabel === null) {
      return null;
    }

    const title: string = `${this.formatShortDate(selected.localDate)} · ${this.ngxTranslateService.instant(this.conditionKey(selected))}`;
    const width: number = Math.min(320, Math.max(168, Math.ceil(title.length * 8.4) + 36));
    const centerX: number = this.chartDayX(days.indexOf(selected), days);
    const x: number = Math.min(Math.max(2, centerX - (width / 2)), 758 - width);

    return { x, width, centerX: x + (width / 2), title, minLabel, maxLabel };
  }

  // Libellé accessible complet d'une carte-jour de la rangée des 7 jours.
  dayCardAriaLabel(day: ParkWeatherDay): string {
    return this.ngxTranslateService.instant('parkWeather.board.dayLabel', {
      date: this.formatShortDate(day.localDate),
      condition: this.ngxTranslateService.instant(this.conditionKey(day)),
      range: this.temperatureRange(day)
    });
  }

  // Pastille pluie du panneau vedette : mot « Pluie » suivi des seules
  // valeurs présentes (probabilité puis cumul), ou null si aucune.
  rainChipLabel(day: ParkWeatherDay): string | null {
    const parts: string[] = [];

    if (this.precipitationProbabilityLabel(day) !== '-') {
      parts.push(this.precipitationProbabilityLabel(day));
    }

    if (this.precipitationSumLabel(day) !== '-') {
      parts.push(this.precipitationSumLabel(day));
    }

    if (parts.length === 0) {
      return null;
    }

    return `${this.ngxTranslateService.instant('parkWeather.board.rain')} ${parts.join(' · ')}`;
  }

  // Pastille vent du panneau vedette, ou null quand le vent est absent.
  windChipLabel(day: ParkWeatherDay): string | null {
    const speed: string = this.windSpeedLabel(day);

    if (speed === '-') {
      return null;
    }

    return `${this.ngxTranslateService.instant('parkWeather.fields.wind')} ${speed}`;
  }

  // Écart signé entre la prévision du jour lu et le même jour historique :
  // calculé sur la maximale, avec repli sur la minimale quand la maximale
  // manque d'un côté. Aucune pastille quand rien n'est comparable ou
  // quand l'écart arrondi vaut zéro (donnée absente = non affichée).
  historyDelta(forecastDay: ParkWeatherDay, historicalDay: ParkWeatherHistoricalComparisonDay | null): WeatherHistoryDelta | null {
    if (!historicalDay) {
      return null;
    }

    const delta: number | null = this.temperatureDelta(forecastDay.temperatureMaxCelsius, historicalDay.temperatureMaxCelsius)
      ?? this.temperatureDelta(forecastDay.temperatureMinCelsius, historicalDay.temperatureMinCelsius);

    if (delta === null) {
      return null;
    }

    // Un écart se convertit en échelle (× 9/5), jamais en température
    // absolue : le +32 du format absolu fausserait la pastille.
    const converted: number = this.measurementPreferenceService.preferredSystem() === 'Imperial' ? (delta * 9) / 5 : delta;
    const rounded: number = Math.round(converted);

    if (rounded === 0) {
      return null;
    }

    return {
      label: `${rounded > 0 ? '+' : '−'}${this.formatNumber(Math.abs(rounded), 0)}°`,
      tone: rounded > 0 ? 'up' : 'down'
    };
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
    this.selectedDayIndex.set(0);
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

  // Points disponibles d'une série, dans l'ordre des jours : les valeurs
  // manquantes sont sautées, comme pour les polylignes de la v1.
  private temperaturePoints(days: ParkWeatherDay[], kind: TemperatureSeriesKind): { x: number; y: number }[] {
    return days
      .map((day: ParkWeatherDay, index: number) => {
        const value: number | null | undefined = kind === 'max'
          ? day.temperatureMaxCelsius
          : day.temperatureMinCelsius;

        if (!this.isTemperatureAvailable(value)) {
          return null;
        }

        return { x: this.chartDayX(index, days), y: this.temperatureY(value, days) };
      })
      .filter((point: { x: number; y: number } | null): point is { x: number; y: number } => point !== null);
  }

  // Conversion Catmull-Rom → Bézier cubique : chaque segment passe par
  // ses deux points, avec des tangentes prises sur les voisins.
  private buildSmoothPath(points: { x: number; y: number }[]): string {
    if (points.length < 2) {
      return '';
    }

    const first: { x: number; y: number } = points[0];
    let path: string = `M ${this.roundCoordinate(first.x)} ${this.roundCoordinate(first.y)}`;

    if (points.length === 2) {
      const second: { x: number; y: number } = points[1];
      return `${path} L ${this.roundCoordinate(second.x)} ${this.roundCoordinate(second.y)}`;
    }

    for (let index: number = 0; index < points.length - 1; index++) {
      const previous: { x: number; y: number } = points[Math.max(0, index - 1)];
      const start: { x: number; y: number } = points[index];
      const end: { x: number; y: number } = points[index + 1];
      const next: { x: number; y: number } = points[Math.min(points.length - 1, index + 2)];
      const controlStartX: number = start.x + ((end.x - previous.x) / 6);
      const controlStartY: number = start.y + ((end.y - previous.y) / 6);
      const controlEndX: number = end.x - ((next.x - start.x) / 6);
      const controlEndY: number = end.y - ((next.y - start.y) / 6);
      path += ` C ${this.roundCoordinate(controlStartX)} ${this.roundCoordinate(controlStartY)}, ${this.roundCoordinate(controlEndX)} ${this.roundCoordinate(controlEndY)}, ${this.roundCoordinate(end.x)} ${this.roundCoordinate(end.y)}`;
    }

    return path;
  }

  private roundCoordinate(value: number): number {
    return Math.round(value * 10) / 10;
  }

  private temperatureDelta(forecast: number | null | undefined, historical: number | null | undefined): number | null {
    if (!this.isTemperatureAvailable(forecast) || !this.isTemperatureAvailable(historical)) {
      return null;
    }

    return forecast - historical;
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
