import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { ParkOpeningHoursCalendar, ParkOpeningHoursDay } from '@app/models/parks/park-opening-hours';
import { ParkWeatherDay, ParkWeatherForecast } from '@app/models/parks/park-weather';
import { MeasurementPreferenceService } from '@app/services/measurements/measurement-preference.service';
import { ScreenState } from '@shared/models/contracts/screen-state.model';
import { MeasurementConversionService } from '@shared/services/measurements/measurement-conversion.service';
import { ParkDetailViewModel } from '../models/park-detail-view.model';
import { resolveWeatherConditionKey, resolveWeatherIconClass } from './park-weather-card.component';

@Component({
  selector: 'app-park-detail-glance',
  templateUrl: './park-detail-glance.component.html',
  styleUrls: ['./park-detail-glance.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, TranslateModule]
})
export class ParkDetailGlanceComponent {
  @Input() park: ParkDetailViewModel | null = null;
  @Input() openingHours: ParkOpeningHoursCalendar | null = null;
  @Input() openingHoursState: ScreenState<unknown, string> | null = null;
  @Input() weather: ParkWeatherForecast | null = null;
  @Input() weatherState: ScreenState<unknown, string> | null = null;
  @Input() currentLang: string = 'en';

  constructor(
    private readonly measurementPreferenceService: MeasurementPreferenceService,
    private readonly measurementConversionService: MeasurementConversionService
  ) {
  }

  protected get todayWeather(): ParkWeatherDay | null {
    return this.weather?.days?.[0] ?? null;
  }

  protected get isWeatherLoading(): boolean {
    return this.weatherState?.kind === 'loading' && !this.todayWeather;
  }

  protected get isOpeningHoursLoading(): boolean {
    return this.openingHoursState?.kind === 'loading' && !this.openingHours?.days?.length;
  }

  protected get todayOpeningHours(): ParkOpeningHoursDay | null {
    const calendar: ParkOpeningHoursCalendar | null = this.openingHours;
    if (!calendar?.days?.length) {
      return null;
    }

    const parkLocalDate: string = this.resolveParkLocalDate(calendar.timeZoneId);
    return calendar.days.find((day: ParkOpeningHoursDay) => day.localDate === parkLocalDate) ?? null;
  }

  protected get todayOpeningHoursLabel(): string | null {
    const today: ParkOpeningHoursDay | null = this.todayOpeningHours;
    if (!today || today.isClosed || !today.isDefined || today.timeRanges.length === 0) {
      return null;
    }

    return this.formatDayRanges(today);
  }

  // Prochain jour d'ouverture daté, strictement après aujourd'hui dans
  // le fuseau du parc. La façade charge déjà, en plus de la fenêtre
  // d'aperçu, une fenêtre « prochaine ouverture » (jusqu'à +370 jours)
  // quand le parc n'a ni règle hebdomadaire ni ouverture proche : les
  // jours datés futurs sont donc présents dans le calendrier reçu.
  // Les parcs en règle hebdomadaire seule ne sont pas projetés : sans
  // bornes de dates, une « prochaine ouverture » calculée affirmerait
  // une date que les données ne garantissent pas (fermeture
  // saisonnière possible) ; ils gardent le libellé « Horaires
  // habituels » via hasWeeklyHours.
  protected get nextOpeningDay(): ParkOpeningHoursDay | null {
    const calendar: ParkOpeningHoursCalendar | null = this.openingHours;
    if (!calendar?.days?.length) {
      return null;
    }

    const parkLocalDate: string = this.resolveParkLocalDate(calendar.timeZoneId);
    return calendar.days
      .filter((day: ParkOpeningHoursDay): boolean =>
        day.localDate > parkLocalDate && day.isDefined && !day.isClosed && day.timeRanges.length > 0)
      .sort((left: ParkOpeningHoursDay, right: ParkOpeningHoursDay): number =>
        left.localDate.localeCompare(right.localDate))[0] ?? null;
  }

  protected get nextOpeningDateLabel(): string | null {
    const day: ParkOpeningHoursDay | null = this.nextOpeningDay;
    return day ? this.formatLocalizedDate(day.localDate) : null;
  }

  protected get nextOpeningHoursLabel(): string | null {
    const day: ParkOpeningHoursDay | null = this.nextOpeningDay;
    return day ? this.formatDayRanges(day) : null;
  }

  protected get hasWeeklyHours(): boolean {
    return !!this.openingHours?.weeklyRules?.length;
  }

  protected get isClosedToday(): boolean {
    const today: ParkOpeningHoursDay | null = this.todayOpeningHours;
    return !!today && today.isDefined && (today.isClosed || today.timeRanges.length === 0);
  }

  protected weatherConditionKey(day: ParkWeatherDay): string {
    return `parkWeather.conditions.${resolveWeatherConditionKey(day.weatherCode ?? null)}`;
  }

  protected weatherIconClass(day: ParkWeatherDay): string {
    return resolveWeatherIconClass(day.weatherCode ?? null);
  }

  protected temperatureRange(day: ParkWeatherDay): string {
    const min: string | null = this.formatTemperature(day.temperatureMinCelsius);
    const max: string | null = this.formatTemperature(day.temperatureMaxCelsius);
    if (min && max) {
      return `${min} / ${max}`;
    }

    return min ?? max ?? '';
  }

  private formatDayRanges(day: ParkOpeningHoursDay): string {
    return day.timeRanges
      .map((range) => `${range.opensAt} - ${range.closesAt}${range.closesNextDay ? ' (+1)' : ''}`)
      .join(' / ');
  }

  // Date calendaire du parc (localDate « AAAA-MM-JJ ») formatée dans la
  // langue courante. Le jour est construit en UTC et formaté en UTC
  // pour ne jamais décaler la date selon le fuseau du visiteur.
  private formatLocalizedDate(localDate: string): string {
    const parts: string[] = localDate.split('-');
    const year: number = Number(parts[0]);
    const month: number = Number(parts[1]);
    const dayOfMonth: number = Number(parts[2]);
    if (!year || !month || !dayOfMonth) {
      return localDate;
    }

    try {
      return new Intl.DateTimeFormat(this.currentLang || 'en', {
        day: 'numeric',
        month: 'long',
        year: 'numeric',
        timeZone: 'UTC'
      }).format(new Date(Date.UTC(year, month - 1, dayOfMonth)));
    } catch {
      return localDate;
    }
  }

  private formatTemperature(value: number | null | undefined): string | null {
    if (!Number.isFinite(value)) {
      return null;
    }

    return this.measurementConversionService.formatTemperatureFromCelsius(
      value,
      this.measurementPreferenceService.preferredSystem(),
      this.currentLang);
  }

  private resolveParkLocalDate(timeZoneId: string): string {
    try {
      const parts: Intl.DateTimeFormatPart[] = new Intl.DateTimeFormat('en-CA', {
        timeZone: timeZoneId || undefined,
        year: 'numeric',
        month: '2-digit',
        day: '2-digit'
      }).formatToParts(new Date());
      const valueByType: Record<string, string> = Object.fromEntries(
        parts.map((part: Intl.DateTimeFormatPart) => [part.type, part.value]));
      return `${valueByType['year']}-${valueByType['month']}-${valueByType['day']}`;
    } catch {
      return new Date().toISOString().slice(0, 10);
    }
  }
}
