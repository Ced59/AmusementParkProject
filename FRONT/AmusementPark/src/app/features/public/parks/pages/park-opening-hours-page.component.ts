import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, effect, inject, signal } from '@angular/core';
import { ActivatedRoute, ParamMap, Router, RouterLink } from '@angular/router';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { EMPTY, map, switchMap } from 'rxjs';
import { TranslateModule, TranslateService as NgxTranslateService } from '@ngx-translate/core';

import { Park } from '@app/models/parks/park';
import { ParkDetailSummary } from '@app/models/parks/park-detail-summary';
import { ParkOpeningHoursCalendar, ParkOpeningHoursDay, ParkOpeningHoursTimeRange } from '@app/models/parks/park-opening-hours';
import { LocalizedItemDto } from '@app/models/shared/localized-item-dto';
import { ParksApiService } from '@data-access/parks/parks-api.service';
import { SeoService } from '@core/seo/seo.service';
import { SsrHttpStatusService } from '@core/ssr/ssr-http-status.service';
import { applySsrPublicDataErrorStatus } from '@core/ssr/ssr-public-error-status';
import { anonymousHttpOptions } from '@core/http/auth/anonymous-http-options';
import { TranslationService } from '@app/services/translation.service';
import { DesignService } from '@app/services/design/design.service';
import { PageStateComponent } from '@shared/components/page-state/page-state.component';
import { SignalScreenStateStore } from '@shared/state/signal-screen-state.store';
import { resolveParkSummarySocialImageId } from '@shared/utils/images/park-social-image.helpers';
import { isParkOpenToVisitors } from '@shared/utils/parks/park-status.presentation';
import { resolveLanguageFromActivatedRoute } from '@shared/utils/routing/route-language.utils';
import {
  buildPublicParkOpeningHoursRouteCommands,
  buildPublicParkRouteCommands,
  buildPublicRoutePath
} from '@shared/utils/routing/public-detail-route.helpers';
import { LocalizedPluralPipe, SafeExternalUrlPipe } from '@shared/pipes';
import { UiButtonDirective } from '@ui/primitives';
import { PublicSharePanelComponent } from '@ui/sharing/public-share-panel/public-share-panel.component';
import { ParkOpeningHoursCardComponent } from '../ui/park-opening-hours-card.component';
import { ParkLifecycleNoticeComponent } from '../ui/park-lifecycle-notice.component';
import { ParkSubpageHeroComponent } from '../ui/park-subpage-hero.component';

interface ParkOpeningHoursPageData {
  park: Park;
  parkImageId: string | null;
  calendar: ParkOpeningHoursCalendar;
}

interface ParkOpeningHoursMonthGroup {
  key: string;
  label: string;
  openDays: number;
  closedDays: number;
  weeks: ParkOpeningHoursCalendarWeek[];
}

interface ParkOpeningHoursCalendarWeek {
  key: string;
  cells: ParkOpeningHoursCalendarCell[];
}

interface ParkOpeningHoursCalendarCell {
  key: string;
  localDate: string | null;
  dayNumber: number | null;
  day: ParkOpeningHoursDay | null;
  tone: ParkOpeningHoursDayTone;
  isToday: boolean;
}

interface ParkOpeningHoursSelectedDayDetails {
  localDate: string;
  day: ParkOpeningHoursDay | null;
  isToday: boolean;
  status: 'open' | 'closed' | 'notDefined';
  tone: ParkOpeningHoursDayTone;
  note: string | null;
}

// Un jour de la carte vedette « Aujourd'hui + Demain » (v2, lot
// 6.1.32) : le jour est toujours renseigné (isDefined), la carte ne
// montre jamais un jour absent des données du parc.
interface ParkOpeningHoursSpotlightDay {
  localDate: string;
  day: ParkOpeningHoursDay;
  isToday: boolean;
  status: 'open' | 'closed';
  tone: ParkOpeningHoursDayTone;
}

type ParkOpeningHoursDayTone = 'empty' | 'closed' | 'short' | 'standard' | 'long';

@Component({
  selector: 'app-park-opening-hours-page',
  templateUrl: './park-opening-hours-page.component.html',
  styleUrls: ['./park-opening-hours-page.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ParkOpeningHoursCardComponent, PageStateComponent, ParkLifecycleNoticeComponent, ParkSubpageHeroComponent, PublicSharePanelComponent, RouterLink, TranslateModule, SafeExternalUrlPipe, UiButtonDirective, LocalizedPluralPipe]
})
export class ParkOpeningHoursPageComponent implements OnInit {
  private readonly stateStore = new SignalScreenStateStore<ParkOpeningHoursPageData>();

  protected readonly state = this.stateStore.state;
  protected readonly currentLanguage = signal<string>('en');
  protected readonly detailLink = signal<string[] | null>(null);
  protected readonly unavailablePark = signal<Park | null>(null);
  protected readonly unavailableParkImageId = signal<string | null>(null);
  protected readonly weekDayLabels = signal<string[]>([]);
  protected readonly selectedMonthKey = signal<string>(this.resolveCurrentMonthKey(null));
  protected readonly selectedDayLocalDate = signal<string | null>(null);
  protected readonly monthLoading = signal<boolean>(false);
  protected readonly monthLoadFailed = signal<boolean>(false);
  // Variante design v2 (lot 6.1.30) : jauges de durée et détail déployé.
  // Le cliché de la variante est pris à la construction, comme sur la
  // page d'accueil ; en v1, rien de tout cela n'est lu ni rendu.
  protected readonly isDesignV2: boolean = this.designService.isDesignV2Active();
  // Carte vedette « Aujourd'hui + Demain » (v2, lot 6.1.32) : résolue
  // une seule fois au chargement initial pour rester stable pendant la
  // navigation de mois ; null quand aucun des deux jours n'est
  // renseigné par le parc (donnée absente = non affichée).
  protected readonly spotlightDays = signal<ParkOpeningHoursSpotlightDay[] | null>(null);

  private readonly destroyRef: DestroyRef = inject(DestroyRef);
  private readonly monthCalendarCache = new Map<string, ParkOpeningHoursCalendar>();
  private currentParkId: string | null = null;
  private monthLoadSequence = 0;
  private monthGroupCache: {
    days: ParkOpeningHoursDay[];
    language: string;
    monthKey: string;
    todayLocalDate: string;
    group: ParkOpeningHoursMonthGroup;
  } | null = null;
  private spotlightAnchorCalendar: ParkOpeningHoursCalendar | null = null;

  constructor(
    private readonly route: ActivatedRoute,
    private readonly router: Router,
    private readonly translationService: TranslationService,
    private readonly ngxTranslateService: NgxTranslateService,
    private readonly parksApiService: ParksApiService,
    private readonly seoService: SeoService,
    private readonly ssrHttpStatusService: SsrHttpStatusService,
    private readonly designService: DesignService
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
          'openingHours',
          language,
          this.router.url,
          this.unavailableParkImageId(),
          buildPublicRoutePath(buildPublicParkRouteCommands(routeTarget)));
        return;
      }

      const currentData: ParkOpeningHoursPageData | undefined = this.stateStore.data();
      if (!currentData) {
        return;
      }

      const routeTarget = {
        language,
        parkId: currentData.park.id,
        parkName: currentData.park.name
      };

      this.detailLink.set(buildPublicParkRouteCommands(routeTarget));
      const todayLocalDate: string = this.resolveTodayLocalDate(currentData.calendar.timeZoneId);
      const nextOpenDay: ParkOpeningHoursDay | undefined = currentData.calendar.days.find(
        (day: ParkOpeningHoursDay): boolean => day.localDate >= todayLocalDate && day.isDefined && !day.isClosed);
      const nextOpenRange: ParkOpeningHoursTimeRange | undefined = nextOpenDay?.timeRanges[0];
      this.seoService.applyParkOpeningHoursSeo(
        currentData.park.name ?? 'Park',
        language,
        this.router.url,
        currentData.calendar.days.length,
        currentData.parkImageId,
        buildPublicRoutePath(buildPublicParkOpeningHoursRouteCommands(routeTarget)),
        currentData.calendar.firstDate != null || (currentData.calendar.weeklyRules?.length ?? 0) > 0,
        {
          nextOpenLocalDate: nextOpenDay?.localDate ?? null,
          nextOpenOpensAt: nextOpenRange?.opensAt ?? null,
          nextOpenClosesAt: nextOpenRange?.closesAt ?? null
        });
    });
  }

  ngOnInit(): void {
    const initialLanguage: string = resolveLanguageFromActivatedRoute(this.route, this.translationService.getCurrentLang() || 'en');
    this.currentLanguage.set(initialLanguage);
    this.weekDayLabels.set(this.buildWeekDayLabels(initialLanguage));

    this.translationService.languageChanged.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((language: string) => {
      this.currentLanguage.set(language);
      this.weekDayLabels.set(this.buildWeekDayLabels(language));
    });

    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params: ParamMap) => {
      const parkId: string | null = params.get('id');
      if (!parkId || parkId === this.currentParkId) {
        return;
      }

      this.currentParkId = parkId;
      this.loadOpeningHoursPage(parkId);
    });
  }

  monthGroup(calendar: ParkOpeningHoursCalendar): ParkOpeningHoursMonthGroup {
    const monthKey: string = this.resolveCalendarMonthKey(calendar);
    const language: string = this.currentLanguage();
    const todayLocalDate: string = this.resolveTodayLocalDate(calendar.timeZoneId);
    const monthDays: ParkOpeningHoursDay[] = calendar.days.filter((day: ParkOpeningHoursDay): boolean => day.localDate.startsWith(monthKey));

    if (
      this.monthGroupCache?.days === calendar.days
      && this.monthGroupCache.language === language
      && this.monthGroupCache.monthKey === monthKey
      && this.monthGroupCache.todayLocalDate === todayLocalDate
    ) {
      return this.monthGroupCache.group;
    }

    const group: ParkOpeningHoursMonthGroup = this.buildMonthGroup(monthKey, monthDays, todayLocalDate);
    this.monthGroupCache = {
      days: calendar.days,
      language,
      monthKey,
      todayLocalDate,
      group
    };

    return group;
  }

  previousMonthKey(calendar: ParkOpeningHoursCalendar): string | null {
    const previousMonthKey: string = this.addMonths(this.resolveCalendarMonthKey(calendar), -1);
    return this.isMonthWithinCoverage(previousMonthKey, calendar.firstDate, calendar.lastDate) ? previousMonthKey : null;
  }

  nextMonthKey(calendar: ParkOpeningHoursCalendar): string | null {
    const nextMonthKey: string = this.addMonths(this.resolveCalendarMonthKey(calendar), 1);
    return this.isMonthWithinCoverage(nextMonthKey, calendar.firstDate, calendar.lastDate) ? nextMonthKey : null;
  }

  currentMonthKey(calendar: ParkOpeningHoursCalendar): string | null {
    return this.clampMonthKey(this.resolveCurrentMonthKey(calendar.timeZoneId), calendar.firstDate, calendar.lastDate);
  }

  canGoToCurrentMonth(calendar: ParkOpeningHoursCalendar): boolean {
    const currentMonthKey: string | null = this.currentMonthKey(calendar);
    return currentMonthKey !== null && currentMonthKey !== this.resolveCalendarMonthKey(calendar);
  }

  showPreviousMonth(data: ParkOpeningHoursPageData): void {
    const monthKey: string | null = this.previousMonthKey(data.calendar);
    if (monthKey) {
      this.activateMonth(data, monthKey);
    }
  }

  showNextMonth(data: ParkOpeningHoursPageData): void {
    const monthKey: string | null = this.nextMonthKey(data.calendar);
    if (monthKey) {
      this.activateMonth(data, monthKey);
    }
  }

  showCurrentMonth(data: ParkOpeningHoursPageData): void {
    const monthKey: string | null = this.currentMonthKey(data.calendar);
    if (monthKey) {
      this.activateMonth(data, monthKey);
    }
  }

  monthSummaryKey(group: ParkOpeningHoursMonthGroup): string {
    if (group.openDays === 0) {
      return group.closedDays <= 1 ? 'parkOpeningHours.page.monthClosedOne' : 'parkOpeningHours.page.monthClosedMany';
    }

    if (group.closedDays === 0) {
      return group.openDays <= 1 ? 'parkOpeningHours.page.monthOpenOne' : 'parkOpeningHours.page.monthOpenMany';
    }

    return 'parkOpeningHours.page.monthMixed';
  }

  formatDate(value: string): string {
    return new Intl.DateTimeFormat(this.currentLanguage(), {
      weekday: 'long',
      year: 'numeric',
      month: 'long',
      day: 'numeric'
    }).format(new Date(`${value}T12:00:00`));
  }

  formatRange(range: ParkOpeningHoursTimeRange): string {
    return `${range.opensAt} - ${range.closesAt}${range.closesNextDay ? ` (${this.nextDaySuffix()})` : ''}`;
  }

  formatLastAdmission(range: ParkOpeningHoursTimeRange): string {
    if (!range.lastAdmissionAt) {
      return '';
    }

    return `${range.lastAdmissionAt}${range.lastAdmissionNextDay ? ` (${this.nextDaySuffix()})` : ''}`;
  }

  formatRanges(day: ParkOpeningHoursDay | null): string {
    if (!day || this.isClosed(day)) {
      return '';
    }

    return day.timeRanges
      .map((range: ParkOpeningHoursTimeRange): string => this.formatRange(range))
      .join(' / ');
  }

  formatCompactRanges(day: ParkOpeningHoursDay | null): string {
    if (!day || this.isClosed(day)) {
      return '';
    }

    return day.timeRanges
      .map((range: ParkOpeningHoursTimeRange): string => this.formatCompactRange(range))
      .join(' / ');
  }

  publicDayNote(day: ParkOpeningHoursDay | null): string | null {
    if (!day || this.isClosed(day)) {
      return null;
    }

    const language: string = this.currentLanguage();
    const localizedNote: string | null = this.normalizePublicDayNote(
      this.resolveStrictLocalizedNote(day.labels, language) ?? this.resolveStrictLocalizedNote(day.reasons, language)
    );
    if (localizedNote) {
      return localizedNote;
    }

    return null;
  }

  hasPublicDayNote(day: ParkOpeningHoursDay | null): boolean {
    return this.publicDayNote(day) !== null;
  }

  selectDay(cell: ParkOpeningHoursCalendarCell): void {
    if (!cell.localDate) {
      return;
    }

    this.selectedDayLocalDate.set(cell.localDate);
  }

  isSelectedCell(cell: ParkOpeningHoursCalendarCell): boolean {
    return !!cell.localDate && cell.localDate === this.selectedDayLocalDate();
  }

  selectedDayDetails(calendar: ParkOpeningHoursCalendar): ParkOpeningHoursSelectedDayDetails {
    const localDate: string = this.resolveSelectedDayLocalDate(calendar);
    const day: ParkOpeningHoursDay | null = calendar.days.find((candidate: ParkOpeningHoursDay): boolean => candidate.localDate === localDate) ?? null;
    const status: 'open' | 'closed' | 'notDefined' = day === null
      ? 'notDefined'
      : this.isClosed(day)
        ? 'closed'
        : 'open';

    return {
      localDate,
      day,
      isToday: localDate === this.resolveTodayLocalDate(calendar.timeZoneId),
      status,
      tone: this.dayTone(day),
      note: this.publicDayNote(day)
    };
  }

  // Largeur de la jauge d'une tuile-jour (v2) : part de la journée
  // d'ouverture totale sur l'échelle de 12 h de la maquette validée
  // (6 h → 50 %, 8 h → 67 %, 10 h → 83 %), bornée à 100 %.
  cellGaugePercent(cell: ParkOpeningHoursCalendarCell): number {
    if (!cell.day || cell.tone === 'closed' || cell.tone === 'empty') {
      return 0;
    }

    return this.gaugePercent(this.resolveOpeningDurationMinutes(cell.day));
  }

  // Largeur de la jauge détaillée du panneau du jour sélectionné (v2),
  // sur la même échelle que les tuiles.
  selectedDayGaugePercent(details: ParkOpeningHoursSelectedDayDetails): number {
    if (!details.day || details.status !== 'open') {
      return 0;
    }

    return this.gaugePercent(this.resolveOpeningDurationMinutes(details.day));
  }

  // Libellé de durée totale du panneau de détail (v2), du type
  // « 8 h d'ouverture » ; null hors jour ouvert.
  selectedDayDurationLabel(details: ParkOpeningHoursSelectedDayDetails): string | null {
    if (!details.day || details.status !== 'open') {
      return null;
    }

    return this.ngxTranslateService.instant('parkOpeningHours.page.dayDuration', {
      duration: this.formatOpeningDuration(this.resolveOpeningDurationMinutes(details.day))
    });
  }

  // Date courte d'un jour de la carte vedette (v2, lot 6.1.32) :
  // jour de semaine, jour et mois, sans l'année (« jeudi 25
  // décembre »), dans la langue de la page.
  formatSpotlightDate(localDate: string): string {
    return new Intl.DateTimeFormat(this.currentLanguage(), {
      weekday: 'long',
      month: 'long',
      day: 'numeric'
    }).format(new Date(`${localDate}T12:00:00`));
  }

  // Largeur de la jauge d'un jour de la carte vedette (v2, lot
  // 6.1.32), sur la même échelle de 12 h que les tuiles et le panneau
  // de détail ; 0 pour un jour fermé.
  spotlightGaugePercent(entry: ParkOpeningHoursSpotlightDay): number {
    if (entry.status !== 'open') {
      return 0;
    }

    return this.gaugePercent(this.resolveOpeningDurationMinutes(entry.day));
  }

  // Libellé de durée totale d'un jour de la carte vedette (v2, lot
  // 6.1.32), du type « 8 h d'ouverture » ; null hors jour ouvert.
  spotlightDurationLabel(entry: ParkOpeningHoursSpotlightDay): string | null {
    if (entry.status !== 'open') {
      return null;
    }

    return this.ngxTranslateService.instant('parkOpeningHours.page.dayDuration', {
      duration: this.formatOpeningDuration(this.resolveOpeningDurationMinutes(entry.day))
    });
  }

  // Plage unique du jour sélectionné : les étiquettes Ouverture /
  // Fermeture de la jauge détaillée n'ont de sens que pour une seule
  // plage ; à plusieurs plages, seule la durée totale est étiquetée.
  selectedDaySingleRange(details: ParkOpeningHoursSelectedDayDetails): ParkOpeningHoursTimeRange | null {
    if (!details.day || details.day.timeRanges.length !== 1) {
      return null;
    }

    return details.day.timeRanges[0];
  }

  private gaugePercent(durationMinutes: number): number {
    if (durationMinutes <= 0) {
      return 0;
    }

    return Math.min(100, Math.round((durationMinutes * 100) / (12 * 60)));
  }

  private formatOpeningDuration(totalMinutes: number): string {
    const hours: number = Math.floor(totalMinutes / 60);
    const minutes: number = totalMinutes % 60;
    const parts: string[] = [];

    if (hours > 0) {
      parts.push(this.ngxTranslateService.instant('parkOpeningHours.page.durationHourPart', { value: hours }));
    }

    if (minutes > 0) {
      parts.push(this.ngxTranslateService.instant('parkOpeningHours.page.durationMinutePart', { value: minutes }));
    }

    return parts.join(' ');
  }

  selectedDayStatusLabelKey(details: ParkOpeningHoursSelectedDayDetails): string {
    if (details.status === 'open') {
      return 'parkOpeningHours.page.open';
    }

    if (details.status === 'closed') {
      return 'parkOpeningHours.page.closed';
    }

    return 'parkOpeningHours.page.notDefined';
  }

  dayTone(day: ParkOpeningHoursDay | null): ParkOpeningHoursDayTone {
    if (!day) {
      return 'empty';
    }

    if (this.isClosed(day)) {
      return 'closed';
    }

    const durationMinutes: number = this.resolveOpeningDurationMinutes(day);
    if (durationMinutes < 6 * 60) {
      return 'short';
    }

    if (durationMinutes > 9 * 60) {
      return 'long';
    }

    return 'standard';
  }

  cellAriaLabel(cell: ParkOpeningHoursCalendarCell): string | null {
    if (!cell.localDate) {
      return null;
    }

    if (!cell.day) {
      return this.formatDate(cell.localDate);
    }

    const status: string = this.ngxTranslateService.instant(this.isClosed(cell.day)
      ? 'parkOpeningHours.page.closed'
      : 'parkOpeningHours.page.open');
    const ranges: string = this.formatRanges(cell.day);
    const information: string = this.hasPublicDayNote(cell.day)
      ? this.ngxTranslateService.instant('parkOpeningHours.page.dayHasInformation')
      : '';

    return [this.formatDate(cell.localDate), status, ranges, information]
      .filter((part: string): boolean => part.length > 0)
      .join(', ');
  }

  private buildMonthGroup(monthKey: string, days: ParkOpeningHoursDay[], todayLocalDate: string): ParkOpeningHoursMonthGroup {
    const [yearText, monthText] = monthKey.split('-');
    const year: number = Number.parseInt(yearText, 10);
    const monthIndex: number = Number.parseInt(monthText, 10) - 1;
    const daysByDate: Map<string, ParkOpeningHoursDay> = new Map<string, ParkOpeningHoursDay>(
      days.map((day: ParkOpeningHoursDay): [string, ParkOpeningHoursDay] => [day.localDate, day])
    );
    const daysInMonth: number = new Date(Date.UTC(year, monthIndex + 1, 0)).getUTCDate();
    const firstDayOffset: number = this.resolveMondayFirstOffset(new Date(Date.UTC(year, monthIndex, 1, 12, 0, 0)).getUTCDay());
    const cells: ParkOpeningHoursCalendarCell[] = [];

    for (let index: number = 0; index < firstDayOffset; index += 1) {
      cells.push(this.createEmptyCell(`${monthKey}-empty-start-${index}`));
    }

    for (let dayNumber: number = 1; dayNumber <= daysInMonth; dayNumber += 1) {
      const localDate: string = `${monthKey}-${dayNumber.toString().padStart(2, '0')}`;
      cells.push(this.createDayCell(localDate, dayNumber, daysByDate.get(localDate) ?? null, todayLocalDate));
    }

    while (cells.length % 7 !== 0) {
      cells.push(this.createEmptyCell(`${monthKey}-empty-end-${cells.length}`));
    }

    const weeks: ParkOpeningHoursCalendarWeek[] = [];
    for (let index: number = 0; index < cells.length; index += 7) {
      weeks.push({
        key: `${monthKey}-week-${index / 7}`,
        cells: cells.slice(index, index + 7)
      });
    }

    return {
      key: monthKey,
      label: this.formatMonth(`${monthKey}-01`),
      openDays: days.filter((day: ParkOpeningHoursDay): boolean => !this.isClosed(day)).length,
      closedDays: days.filter((day: ParkOpeningHoursDay): boolean => this.isClosed(day)).length,
      weeks
    };
  }

  private createEmptyCell(key: string): ParkOpeningHoursCalendarCell {
    return {
      key,
      localDate: null,
      dayNumber: null,
      day: null,
      tone: 'empty',
      isToday: false
    };
  }

  private createDayCell(localDate: string, dayNumber: number, day: ParkOpeningHoursDay | null, todayLocalDate: string): ParkOpeningHoursCalendarCell {
    return {
      key: localDate,
      localDate,
      dayNumber,
      day,
      tone: this.dayTone(day),
      isToday: localDate === todayLocalDate
    };
  }

  private buildWeekDayLabels(language: string): string[] {
    const monday: Date = new Date('2026-01-05T12:00:00');
    return Array.from({ length: 7 }, (_: unknown, index: number): string => {
      const date: Date = new Date(monday);
      date.setDate(monday.getDate() + index);
      return new Intl.DateTimeFormat(language, { weekday: 'short' }).format(date);
    });
  }

  private formatCompactRange(range: ParkOpeningHoursTimeRange): string {
    return `${range.opensAt}-${range.closesAt}${range.closesNextDay ? '+1' : ''}`;
  }

  private nextDaySuffix(): string {
    return this.ngxTranslateService.instant('parkOpeningHours.page.nextDaySuffix');
  }

  private isClosed(day: ParkOpeningHoursDay): boolean {
    return day.isClosed || day.timeRanges.length === 0;
  }

  private resolveOpeningDurationMinutes(day: ParkOpeningHoursDay): number {
    return day.timeRanges.reduce((total: number, range: ParkOpeningHoursTimeRange): number => {
      const opensAt: number = this.toAbsoluteMinutes(range.opensAt, false);
      const closesAt: number = this.toAbsoluteMinutes(range.closesAt, range.closesNextDay);
      return total + Math.max(0, closesAt - opensAt);
    }, 0);
  }

  private toAbsoluteMinutes(value: string, nextDay: boolean): number {
    const [hoursText, minutesText] = value.split(':');
    const minutes: number = (Number.parseInt(hoursText, 10) * 60) + Number.parseInt(minutesText, 10);
    return nextDay ? minutes + (24 * 60) : minutes;
  }

  private resolveMondayFirstOffset(day: number): number {
    return (day + 6) % 7;
  }

  private resolveTodayLocalDate(timeZoneId: string | null | undefined): string {
    const valueByType: Record<string, string> = this.resolveDateParts(timeZoneId, new Date());
    return `${valueByType['year']}-${valueByType['month']}-${valueByType['day']}`;
  }

  private resolveCurrentMonthKey(timeZoneId: string | null | undefined): string {
    return this.resolveTodayLocalDate(timeZoneId).slice(0, 7);
  }

  private resolveDateParts(timeZoneId: string | null | undefined, date: Date): Record<string, string> {
    let parts: Intl.DateTimeFormatPart[];
    try {
      parts = new Intl.DateTimeFormat('en-CA', {
        timeZone: timeZoneId || undefined,
        year: 'numeric',
        month: '2-digit',
        day: '2-digit'
      }).formatToParts(date);
    } catch {
      parts = new Intl.DateTimeFormat('en-CA', {
        year: 'numeric',
        month: '2-digit',
        day: '2-digit'
      }).formatToParts(date);
    }

    return Object.fromEntries(parts.map((part: Intl.DateTimeFormatPart) => [part.type, part.value]));
  }

  private isTechnicalPublicNote(note: string): boolean {
    const normalizedNote: string = note
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase();
    const technicalFragments: string[] = [
      'regle de couverture',
      'couverture',
      'dates non definies',
      'priorite',
      'rule',
      'coverage',
      'undefined date',
      'priority'
    ];

    return technicalFragments.some((fragment: string): boolean => normalizedNote.includes(fragment));
  }

  private normalizePublicDayNote(note: string | null | undefined): string | null {
    const normalizedNote: string = note?.trim() ?? '';
    if (!normalizedNote || this.isTechnicalPublicNote(normalizedNote)) {
      return null;
    }

    return normalizedNote;
  }

  private resolveStrictLocalizedNote(values: ReadonlyArray<LocalizedItemDto<string>> | null | undefined, language: string): string | null {
    const normalizedLanguage: string = this.normalizeNoteLanguageCode(language);
    if (!values || normalizedLanguage.length === 0) {
      return null;
    }

    const match: LocalizedItemDto<string> | undefined = values.find((value: LocalizedItemDto<string>): boolean =>
      this.normalizeNoteLanguageCode(value.languageCode) === normalizedLanguage);
    const normalizedValue: string = match?.value?.trim() ?? '';

    return normalizedValue.length > 0 ? normalizedValue : null;
  }

  private normalizeNoteLanguageCode(value: string | null | undefined): string {
    return (value ?? '').trim().toLowerCase().slice(0, 2);
  }

  private loadOpeningHoursPage(parkId: string): void {
    const previousData: ParkOpeningHoursPageData | undefined = this.stateStore.data();
    const requestedMonthKey: string = this.resolveCurrentMonthKey(null);
    const requestedRange: { from: string; to: string } = this.resolveMonthRange(requestedMonthKey);

    this.monthCalendarCache.clear();
    this.monthGroupCache = null;
    this.monthLoadSequence += 1;
    this.monthLoading.set(false);
    this.monthLoadFailed.set(false);
    this.selectedMonthKey.set(requestedMonthKey);
    this.selectedDayLocalDate.set(null);
    this.spotlightDays.set(null);
    this.spotlightAnchorCalendar = null;
    this.stateStore.setLoading(previousData);
    this.unavailablePark.set(null);
    this.unavailableParkImageId.set(null);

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

        return this.parksApiService.getParkOpeningHours(
          parkId,
          requestedRange.from,
          requestedRange.to,
          anonymousHttpOptions()).pipe(
          map((calendar: ParkOpeningHoursCalendar) => ({ summary, calendar }))
        );
      }),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe({
      next: (data: { summary: ParkDetailSummary; calendar: ParkOpeningHoursCalendar }) => {
        const pageData: ParkOpeningHoursPageData = {
          park: data.summary.park,
          parkImageId: resolveParkSummarySocialImageId(data.summary),
          calendar: data.calendar
        };

        if (!this.hasOpeningHoursCoverage(pageData.calendar)) {
          this.ssrHttpStatusService.setNotFound();
          this.stateStore.setEmpty(pageData);
          return;
        }

        this.cacheCalendar(requestedMonthKey, pageData.calendar);

        const preferredMonthKey: string | null = this.resolvePreferredInitialMonthKey(pageData.calendar, requestedMonthKey);
        if (preferredMonthKey && preferredMonthKey !== requestedMonthKey) {
          this.selectedMonthKey.set(preferredMonthKey);
          this.loadInitialMonth(pageData, preferredMonthKey);
          return;
        }

        this.selectedMonthKey.set(requestedMonthKey);
        this.selectDefaultDay(pageData.calendar);
        this.stateStore.setReady(pageData);
        this.captureSpotlight(pageData.calendar);
      },
      error: (error: unknown) => {
        console.error('Error loading park opening hours page', error);
        applySsrPublicDataErrorStatus(error, this.ssrHttpStatusService);

        this.stateStore.setError('parkOpeningHours.page.errorMessage', previousData);
      }
    });
  }

  private loadInitialMonth(pageData: ParkOpeningHoursPageData, monthKey: string): void {
    const cachedCalendar: ParkOpeningHoursCalendar | undefined = this.monthCalendarCache.get(monthKey);
    if (cachedCalendar) {
      this.selectDefaultDay(cachedCalendar);
      this.stateStore.setReady({ ...pageData, calendar: cachedCalendar });
      this.captureSpotlight(cachedCalendar);
      return;
    }

    const parkId: string | null = pageData.park.id?.trim() ?? null;
    if (!parkId) {
      this.stateStore.setReady(pageData);
      this.captureSpotlight(pageData.calendar);
      return;
    }

    this.monthLoading.set(true);
    this.loadMonthCalendar(parkId, monthKey, pageData, true);
  }

  private activateMonth(data: ParkOpeningHoursPageData, monthKey: string): void {
    const normalizedMonthKey: string | null = this.clampMonthKey(monthKey, data.calendar.firstDate, data.calendar.lastDate);
    const parkId: string | null = data.park.id?.trim() ?? null;
    if (!normalizedMonthKey || !parkId || normalizedMonthKey === this.resolveCalendarMonthKey(data.calendar)) {
      return;
    }

    this.selectedMonthKey.set(normalizedMonthKey);
    this.monthLoadFailed.set(false);

    const cachedCalendar: ParkOpeningHoursCalendar | undefined = this.monthCalendarCache.get(normalizedMonthKey);
    if (cachedCalendar) {
      this.selectDefaultDay(cachedCalendar);
      this.stateStore.setReady({ ...data, calendar: cachedCalendar });
      return;
    }

    this.monthLoading.set(true);
    this.loadMonthCalendar(parkId, normalizedMonthKey, data, false);
  }

  private loadMonthCalendar(parkId: string, monthKey: string, pageData: ParkOpeningHoursPageData, initialLoad: boolean): void {
    const requestId: number = ++this.monthLoadSequence;
    const range: { from: string; to: string } = this.resolveMonthRange(monthKey);

    this.parksApiService.getParkOpeningHours(parkId, range.from, range.to, anonymousHttpOptions())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (calendar: ParkOpeningHoursCalendar) => {
          if (requestId !== this.monthLoadSequence) {
            return;
          }

          this.cacheCalendar(monthKey, calendar);
          this.monthLoading.set(false);
          this.monthLoadFailed.set(false);
          this.selectDefaultDay(calendar);
          this.stateStore.setReady({ ...pageData, calendar });

          if (initialLoad) {
            this.captureSpotlight(calendar);
          }
        },
        error: (error: unknown) => {
          if (requestId !== this.monthLoadSequence) {
            return;
          }

          console.error('Error loading park opening hours month', error);
          this.monthLoading.set(false);
          this.monthLoadFailed.set(true);

          if (initialLoad) {
            this.stateStore.setError('parkOpeningHours.page.errorMessage', pageData);
          }
        }
      });
  }

  // Résolution de la carte vedette (v2, lot 6.1.32) : aujourd'hui et
  // demain dans le fuseau du parc, cherchés dans le calendrier initial
  // et les mois déjà en cache. Un jour n'entre dans la carte que s'il
  // est renseigné (isDefined) ; si aucun des deux ne l'est, la carte
  // n'existe pas.
  private captureSpotlight(anchorCalendar: ParkOpeningHoursCalendar): void {
    // Carte vedette v2 uniquement : en v1, rien n'est résolu, et
    // surtout aucun chargement de mois supplémentaire n'est déclenché.
    if (!this.isDesignV2) {
      return;
    }

    this.spotlightAnchorCalendar = anchorCalendar;
    const entries: ParkOpeningHoursSpotlightDay[] = this.resolveSpotlightDays(anchorCalendar);
    this.spotlightDays.set(entries.length > 0 ? entries : null);
    this.loadMissingSpotlightMonth(anchorCalendar, entries);
  }

  private resolveSpotlightDays(anchorCalendar: ParkOpeningHoursCalendar): ParkOpeningHoursSpotlightDay[] {
    const todayLocalDate: string = this.resolveTodayLocalDate(anchorCalendar.timeZoneId);
    const tomorrowLocalDate: string = this.addDaysToLocalDate(todayLocalDate, 1);
    const calendars: ParkOpeningHoursCalendar[] = [anchorCalendar, ...this.monthCalendarCache.values()];
    const entries: ParkOpeningHoursSpotlightDay[] = [];

    const todayDay: ParkOpeningHoursDay | undefined = this.findDefinedDay(calendars, todayLocalDate);
    if (todayDay) {
      entries.push(this.createSpotlightDay(todayDay, true));
    }

    const tomorrowDay: ParkOpeningHoursDay | undefined = this.findDefinedDay(calendars, tomorrowLocalDate);
    if (tomorrowDay) {
      entries.push(this.createSpotlightDay(tomorrowDay, false));
    }

    return entries;
  }

  private findDefinedDay(calendars: readonly ParkOpeningHoursCalendar[], localDate: string): ParkOpeningHoursDay | undefined {
    for (const calendar of calendars) {
      const day: ParkOpeningHoursDay | undefined = calendar.days.find(
        (candidate: ParkOpeningHoursDay): boolean => candidate.localDate === localDate
      );
      if (day?.isDefined) {
        return day;
      }
    }

    return undefined;
  }

  private createSpotlightDay(day: ParkOpeningHoursDay, isToday: boolean): ParkOpeningHoursSpotlightDay {
    return {
      localDate: day.localDate,
      day,
      isToday,
      status: day.isClosed ? 'closed' : 'open',
      tone: this.dayTone(day)
    };
  }

  // Quand le jour manquant (en pratique demain, le 1er du mois
  // suivant) est dans la couverture du parc mais que son mois n'a pas
  // été chargé, ce mois est chargé une fois pour que la carte dise la
  // vérité au lieu de taire le jour. Un échec laisse la carte en
  // l'état : ce chargement supplémentaire ne doit jamais casser la
  // page.
  private loadMissingSpotlightMonth(anchorCalendar: ParkOpeningHoursCalendar, entries: readonly ParkOpeningHoursSpotlightDay[]): void {
    const todayLocalDate: string = this.resolveTodayLocalDate(anchorCalendar.timeZoneId);
    const candidateDates: string[] = [todayLocalDate, this.addDaysToLocalDate(todayLocalDate, 1)];
    const searchedCalendars: ParkOpeningHoursCalendar[] = [anchorCalendar, ...this.monthCalendarCache.values()];
    const missingLocalDate: string | undefined = candidateDates.find((localDate: string): boolean =>
      !entries.some((entry: ParkOpeningHoursSpotlightDay): boolean => entry.localDate === localDate)
      && !!anchorCalendar.firstDate
      && !!anchorCalendar.lastDate
      && localDate >= anchorCalendar.firstDate
      && localDate <= anchorCalendar.lastDate
      && !searchedCalendars.some((calendar: ParkOpeningHoursCalendar): boolean => calendar.fromDate <= localDate && localDate <= calendar.toDate)
    );

    if (!missingLocalDate) {
      return;
    }

    const monthKey: string = missingLocalDate.slice(0, 7);
    if (this.monthCalendarCache.has(monthKey)) {
      return;
    }

    const parkId: string = anchorCalendar.parkId;
    const range: { from: string; to: string } = this.resolveMonthRange(monthKey);

    this.parksApiService.getParkOpeningHours(parkId, range.from, range.to, anonymousHttpOptions())
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe({
        next: (calendar: ParkOpeningHoursCalendar): void => {
          if (this.currentParkId !== parkId || this.spotlightAnchorCalendar !== anchorCalendar) {
            return;
          }

          this.cacheCalendar(monthKey, calendar);
          const refreshedEntries: ParkOpeningHoursSpotlightDay[] = this.resolveSpotlightDays(anchorCalendar);
          this.spotlightDays.set(refreshedEntries.length > 0 ? refreshedEntries : null);
        },
        error: (): void => undefined
      });
  }

  private addDaysToLocalDate(localDate: string, offset: number): string {
    const [yearText, monthText, dayText] = localDate.split('-');
    const date: Date = new Date(Date.UTC(
      Number.parseInt(yearText, 10),
      Number.parseInt(monthText, 10) - 1,
      Number.parseInt(dayText, 10) + offset,
      12, 0, 0
    ));
    const year: string = date.getUTCFullYear().toString().padStart(4, '0');
    const month: string = (date.getUTCMonth() + 1).toString().padStart(2, '0');
    const day: string = date.getUTCDate().toString().padStart(2, '0');
    return `${year}-${month}-${day}`;
  }

  private hasOpeningHoursCoverage(calendar: ParkOpeningHoursCalendar): boolean {
    return !!calendar.firstDate || !!calendar.lastDate || calendar.days.length > 0;
  }

  private resolvePreferredInitialMonthKey(calendar: ParkOpeningHoursCalendar, fallbackMonthKey: string): string | null {
    const parkCurrentMonthKey: string = this.resolveCurrentMonthKey(calendar.timeZoneId);
    return this.clampMonthKey(parkCurrentMonthKey, calendar.firstDate, calendar.lastDate)
      ?? this.clampMonthKey(fallbackMonthKey, calendar.firstDate, calendar.lastDate)
      ?? fallbackMonthKey;
  }

  private resolveCalendarMonthKey(calendar: ParkOpeningHoursCalendar): string {
    const selectedMonthKey: string = this.selectedMonthKey();
    const fromMonthKey: string = calendar.fromDate.slice(0, 7);
    const toMonthKey: string = calendar.toDate.slice(0, 7);
    if (selectedMonthKey >= fromMonthKey && selectedMonthKey <= toMonthKey) {
      return selectedMonthKey;
    }

    return fromMonthKey;
  }

  private resolveSelectedDayLocalDate(calendar: ParkOpeningHoursCalendar): string {
    const selectedDayLocalDate: string | null = this.selectedDayLocalDate();
    const monthKey: string = this.resolveCalendarMonthKey(calendar);
    if (selectedDayLocalDate && selectedDayLocalDate.startsWith(monthKey)) {
      return selectedDayLocalDate;
    }

    return this.resolveDefaultDayLocalDate(calendar);
  }

  private selectDefaultDay(calendar: ParkOpeningHoursCalendar): void {
    const monthKey: string = this.resolveCalendarMonthKey(calendar);
    const selectedDayLocalDate: string | null = this.selectedDayLocalDate();
    if (selectedDayLocalDate && selectedDayLocalDate.startsWith(monthKey)) {
      return;
    }

    this.selectedDayLocalDate.set(this.resolveDefaultDayLocalDate(calendar));
  }

  private resolveDefaultDayLocalDate(calendar: ParkOpeningHoursCalendar): string {
    const monthKey: string = this.resolveCalendarMonthKey(calendar);
    const todayLocalDate: string = this.resolveTodayLocalDate(calendar.timeZoneId);
    if (todayLocalDate.startsWith(monthKey)) {
      return todayLocalDate;
    }

    return calendar.days.find((day: ParkOpeningHoursDay): boolean => day.localDate.startsWith(monthKey))?.localDate
      ?? `${monthKey}-01`;
  }

  private cacheCalendar(monthKey: string, calendar: ParkOpeningHoursCalendar): void {
    this.monthCalendarCache.set(monthKey, calendar);
  }

  private resolveMonthRange(monthKey: string): { from: string; to: string } {
    const [year, month] = this.parseMonthKey(monthKey);
    const lastDay: number = new Date(Date.UTC(year, month, 0)).getUTCDate();

    return {
      from: `${monthKey}-01`,
      to: `${monthKey}-${lastDay.toString().padStart(2, '0')}`
    };
  }

  private addMonths(monthKey: string, offset: number): string {
    const [year, month] = this.parseMonthKey(monthKey);
    const date: Date = new Date(Date.UTC(year, month - 1 + offset, 1, 12, 0, 0));
    return `${date.getUTCFullYear()}-${(date.getUTCMonth() + 1).toString().padStart(2, '0')}`;
  }

  private clampMonthKey(monthKey: string, firstDate: string | null | undefined, lastDate: string | null | undefined): string | null {
    const firstMonthKey: string | null = firstDate ? firstDate.slice(0, 7) : null;
    const lastMonthKey: string | null = lastDate ? lastDate.slice(0, 7) : null;

    if (firstMonthKey && monthKey < firstMonthKey) {
      return firstMonthKey;
    }

    if (lastMonthKey && monthKey > lastMonthKey) {
      return lastMonthKey;
    }

    return monthKey;
  }

  private isMonthWithinCoverage(monthKey: string, firstDate: string | null | undefined, lastDate: string | null | undefined): boolean {
    const firstMonthKey: string | null = firstDate ? firstDate.slice(0, 7) : null;
    const lastMonthKey: string | null = lastDate ? lastDate.slice(0, 7) : null;

    if (firstMonthKey && monthKey < firstMonthKey) {
      return false;
    }

    if (lastMonthKey && monthKey > lastMonthKey) {
      return false;
    }

    return firstMonthKey !== null || lastMonthKey !== null;
  }

  private parseMonthKey(monthKey: string): [number, number] {
    const [yearText, monthText] = monthKey.split('-');
    return [Number.parseInt(yearText, 10), Number.parseInt(monthText, 10)];
  }

  private formatMonth(value: string): string {
    return new Intl.DateTimeFormat(this.currentLanguage(), {
      month: 'long',
      year: 'numeric'
    }).format(new Date(`${value}T12:00:00`));
  }
}
