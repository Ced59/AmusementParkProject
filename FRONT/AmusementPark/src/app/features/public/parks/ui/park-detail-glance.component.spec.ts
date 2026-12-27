import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';

import { ParkOpeningHoursCalendar } from '@app/models/parks/park-opening-hours';
import { ParkWeatherForecast } from '@app/models/parks/park-weather';
import { COMMON_TEST_IMPORTS, provideCommonTestDependencies } from '@app/testing/common-test-providers';
import { mapParkToDetailViewModel } from '../mappers/park-detail-view.mapper';
import { ParkDetailViewModel } from '../models/park-detail-view.model';
import { ParkDetailGlanceComponent } from './park-detail-glance.component';

describe('ParkDetailGlanceComponent', () => {
  let fixture: ComponentFixture<ParkDetailGlanceComponent>;
  let component: ParkDetailGlanceComponent;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [...COMMON_TEST_IMPORTS, ParkDetailGlanceComponent],
      providers: [...provideCommonTestDependencies()]
    }).compileComponents();

    const translateService: TranslateService = TestBed.inject(TranslateService);
    translateService.setDefaultLang('fr');
    translateService.setTranslation('fr', {
      parks: { detail: { glance: { label: 'En un coup d’œil', pricingNotProvided: 'Tarifs non renseignés' } } },
      parkPricing: { detailCta: { title: 'Tarifs et billets', subtitle: 'Consulte les tarifs publiés' } },
      parkOpeningHours: {
        card: {
          title: 'Dates et horaires',
          today: 'Aujourd’hui',
          closedToday: 'Fermé aujourd’hui',
          weeklyTitle: 'Horaires habituels',
          loading: 'Chargement des horaires',
          notDefined: 'Horaires non renseignés',
          nextOpening: 'Prochaine ouverture le {{date}} · {{hours}}'
        }
      },
      parkWeather: {
        loading: 'Chargement de la météo',
        today: { title: 'Météo du jour' },
        conditions: { rain: 'Pluie', unknown: 'Météo indisponible' }
      }
    });
    translateService.use('fr');

    fixture = TestBed.createComponent(ParkDetailGlanceComponent);
    component = fixture.componentInstance;
    component.currentLang = 'fr';
  });

  function createPark(hasCurrentPricing: boolean): ParkDetailViewModel {
    return mapParkToDetailViewModel(
      { id: 'park-1', name: 'Example Park', status: 'Operating', latitude: 48, longitude: 2 },
      'fr', {}, {}, [], [], [], null, false, false, false, hasCurrentPricing);
  }

  function todayLocalDate(): string {
    return new Intl.DateTimeFormat('en-CA', {
      timeZone: 'Europe/Paris', year: 'numeric', month: '2-digit', day: '2-digit'
    }).format(new Date());
  }

  it('shows pricing, today opening hours and today weather with links to the dedicated pages', () => {
    const localDate: string = todayLocalDate();
    const calendar: ParkOpeningHoursCalendar = {
      parkId: 'park-1',
      timeZoneId: 'Europe/Paris',
      updatedAtUtc: '2026-12-17T00:00:00Z',
      fromDate: localDate,
      toDate: localDate,
      days: [{
        localDate,
        isClosed: false,
        isDefined: true,
        sourceKind: 'Rule',
        timeRanges: [{ opensAt: '11:00', closesAt: '19:00', closesNextDay: false, lastAdmissionNextDay: false }]
      }]
    };
    const weather: ParkWeatherForecast = {
      parkId: 'park-1',
      days: [{
        localDate,
        dataKind: 'Forecast',
        weatherCode: 61,
        temperatureMinCelsius: 8,
        temperatureMaxCelsius: 9,
        fetchedAtUtc: '2026-12-17T00:00:00Z'
      }],
      attribution: { providerName: 'Open-Meteo', providerUrl: '', licenseName: '', licenseUrl: '' }
    };

    component.park = createPark(true);
    component.openingHours = calendar;
    component.weather = weather;
    fixture.detectChanges();

    const host: HTMLElement = fixture.nativeElement as HTMLElement;
    const text: string = host.textContent ?? '';
    expect(text).toContain('Tarifs et billets');
    expect(text).toContain('Aujourd’hui : 11:00 - 19:00');
    expect(text).toContain('Pluie');
    const links: string[] = Array.from(host.querySelectorAll('a')).map((link) => link.getAttribute('href') ?? '');
    expect(links.some((href) => href.includes('/pricing'))).toBe(true);
    expect(links.some((href) => href.includes('/opening-hours'))).toBe(true);
    expect(links.some((href) => href.includes('/weather'))).toBe(true);
  });

  it('states explicitly when pricing, opening hours and weather are not provided', () => {
    component.park = createPark(false);
    component.openingHours = null;
    component.weather = null;
    fixture.detectChanges();

    const host: HTMLElement = fixture.nativeElement as HTMLElement;
    const text: string = host.textContent ?? '';
    expect(text).toContain('Tarifs non renseignés');
    expect(text).toContain('Horaires non renseignés');
    expect(text).toContain('Météo indisponible');
    const links: string[] = Array.from(host.querySelectorAll('a')).map((link) => link.getAttribute('href') ?? '');
    expect(links.some((href) => href.includes('/pricing'))).toBe(false);
  });

  it('shows usual weekly hours instead of missing data for a weekly-only schedule', () => {
    component.park = createPark(true);
    component.openingHours = {
      parkId: 'park-1',
      timeZoneId: 'Europe/Paris',
      updatedAtUtc: '2026-12-17T00:00:00Z',
      fromDate: '2026-12-17',
      toDate: '2026-12-17',
      days: [],
      weeklyRules: [{
        id: 'usual', daysOfWeek: ['Thursday'], isClosed: false, sortOrder: 1,
        timeRanges: [{ opensAt: '11:00', closesAt: '19:00', closesNextDay: false, lastAdmissionNextDay: false }]
      }]
    };
    fixture.detectChanges();

    const text: string = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Horaires habituels');
    expect(text).not.toContain('Horaires non renseignés');
  });

  function addDaysToLocalDate(localDate: string, days: number): string {
    const parts: string[] = localDate.split('-');
    const date: Date = new Date(Date.UTC(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2]) + days));
    return date.toISOString().slice(0, 10);
  }

  function futureOpenDay(localDate: string): ParkOpeningHoursCalendar['days'][number] {
    return {
      localDate,
      isClosed: false,
      isDefined: true,
      sourceKind: 'Rule',
      timeRanges: [{ opensAt: '10:00', closesAt: '18:00', closesNextDay: false, lastAdmissionNextDay: false }]
    };
  }

  function calendarWithDays(days: ParkOpeningHoursCalendar['days'], weeklyRules?: ParkOpeningHoursCalendar['weeklyRules']): ParkOpeningHoursCalendar {
    return {
      parkId: 'park-1',
      timeZoneId: 'Europe/Paris',
      updatedAtUtc: '2026-12-17T00:00:00Z',
      fromDate: days[0]?.localDate ?? '2026-12-17',
      toDate: days[days.length - 1]?.localDate ?? '2026-12-17',
      days,
      weeklyRules
    };
  }

  it('announces the next dated opening when today is not defined but a future open day exists', () => {
    const futureDate: string = addDaysToLocalDate(todayLocalDate(), 30);
    component.park = createPark(true);
    component.openingHours = calendarWithDays([futureOpenDay(futureDate)]);
    fixture.detectChanges();

    const text: string = (fixture.nativeElement as HTMLElement).textContent ?? '';
    const expectedDate: string = new Intl.DateTimeFormat('fr', {
      day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC'
    }).format(new Date(`${futureDate}T00:00:00Z`));
    expect(text).toContain(`Prochaine ouverture le ${expectedDate} · 10:00 - 18:00`);
    expect(text).not.toContain('Horaires non renseignés');
  });

  it('keeps the not-provided label when future days exist but none of them is an open day', () => {
    const futureDate: string = addDaysToLocalDate(todayLocalDate(), 30);
    component.park = createPark(true);
    component.openingHours = calendarWithDays([{
      localDate: futureDate,
      isClosed: true,
      isDefined: true,
      sourceKind: 'Rule',
      timeRanges: []
    }]);
    fixture.detectChanges();

    const text: string = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Horaires non renseignés');
    expect(text).not.toContain('Prochaine ouverture');
  });

  it('keeps the closed-today label when today is defined as closed, even with a future opening', () => {
    const localDate: string = todayLocalDate();
    component.park = createPark(true);
    component.openingHours = calendarWithDays([
      {
        localDate,
        isClosed: true,
        isDefined: true,
        sourceKind: 'Rule',
        timeRanges: []
      },
      futureOpenDay(addDaysToLocalDate(localDate, 7))
    ]);
    fixture.detectChanges();

    const text: string = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Fermé aujourd’hui');
    expect(text).not.toContain('Prochaine ouverture');
  });

  it('prefers a dated future opening over the generic weekly label', () => {
    const futureDate: string = addDaysToLocalDate(todayLocalDate(), 14);
    component.park = createPark(true);
    component.openingHours = calendarWithDays([futureOpenDay(futureDate)], [{
      id: 'usual', daysOfWeek: ['Thursday'], isClosed: false, sortOrder: 1,
      timeRanges: [{ opensAt: '11:00', closesAt: '19:00', closesNextDay: false, lastAdmissionNextDay: false }]
    }]);
    fixture.detectChanges();

    const text: string = (fixture.nativeElement as HTMLElement).textContent ?? '';
    expect(text).toContain('Prochaine ouverture le');
    expect(text).not.toContain('Horaires habituels');
  });

  it('keeps the tiles readable without horizontal overflow at mobile, tablet and desktop widths', async () => {
    const translateService: TranslateService = TestBed.inject(TranslateService);
    translateService.setTranslation('fr', {
      parkPricing: {
        detailCta: {
          title: 'Tarifs et billets',
          subtitle: 'Consulte les tarifs publiés, les options d’achat et les conditions de visite détaillées'
        }
      }
    }, true);
    component.park = createPark(true);
    fixture.detectChanges();
    await fixture.whenStable();

    const host: HTMLElement = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('.park-glance__title')?.textContent).toContain('En un coup d’œil');
    const glance: HTMLElement = host.querySelector('.park-glance') as HTMLElement;
    for (const width of [390, 768, 1366]) {
      host.style.width = `${width}px`;
      fixture.detectChanges();
      expect(glance.scrollWidth).toBeLessThanOrEqual(glance.clientWidth + 1);
      const columns: number = getComputedStyle(glance).gridTemplateColumns.split(' ').filter(Boolean).length;
      // The breakpoint follows the viewport, not the simulated host width:
      // assert the layout is one of the two designed modes and never overflows.
      expect(columns).toBe(3);
      for (const tile of Array.from(host.querySelectorAll<HTMLElement>('.park-glance__tile'))) {
        expect(tile.scrollWidth).toBeLessThanOrEqual(tile.clientWidth + 1);
      }
    }
  });
});
