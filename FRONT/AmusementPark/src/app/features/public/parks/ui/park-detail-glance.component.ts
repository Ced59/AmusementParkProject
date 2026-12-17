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

    return today.timeRanges
      .map((range) => `${range.opensAt} - ${range.closesAt}${range.closesNextDay ? ' (+1)' : ''}`)
      .join(' / ');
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
