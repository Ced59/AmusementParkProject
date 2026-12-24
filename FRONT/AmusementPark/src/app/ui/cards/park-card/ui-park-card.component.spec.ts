import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';
import { By } from '@angular/platform-browser';
import { provideCommonTestDependencies } from '@app/testing/common-test-providers';
import { ParkCardModel } from '@shared/models/parks/park-card.model';
import { ImageDisplayComponent } from '@shared/components/image-display/image-display.component';
import { UiParkCardComponent } from './ui-park-card.component';

describe('UiParkCardComponent accessible website actions', () => {
  let fixture: ComponentFixture<UiParkCardComponent>;
  const park: ParkCardModel = {
    id: 'park-1', name: 'Example Park', countryCode: null, city: null,
    status: 'Operating', statusLabelKey: null, statusIconClass: null, statusTone: 'soft',
    latitude: null, longitude: null, logoImageId: null, websiteUrl: 'https://example.com',
    locationLine: null, addressLine: null, coordinatesLine: null, shortDescription: null,
    metrics: [], isClosedDefinitively: false, isOpenToVisitors: true
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [UiParkCardComponent], providers: provideCommonTestDependencies()
    }).compileComponents();
    const translate: TranslateService = TestBed.inject(TranslateService);
    translate.setTranslation('fr', { parks: { actions: { website: 'Site web' } } });
    translate.use('fr');
    fixture = TestBed.createComponent(UiParkCardComponent);
  });

  it('keeps the visible translated label and distinguishes the destination park', () => {
    fixture.componentRef.setInput('park', park);
    fixture.detectChanges();
    const link: HTMLAnchorElement = fixture.nativeElement.querySelector('.ui-park-card__secondary-cta');
    expect(link.textContent?.trim()).toBe('Site web');
    expect(link.getAttribute('aria-label')).toBe('Site web — Example Park');
    expect(link.getAttribute('href')).toBe('https://example.com');
    fixture.componentRef.setInput('park', { ...park, name: 'Another Park' });
    fixture.detectChanges();
    expect(link.getAttribute('aria-label')).toBe('Site web — Another Park');
  });

  it('requests logo variants matching the reserved card slot', () => {
    fixture.componentRef.setInput('park', { ...park, logoImageId: 'logo-1' });
    fixture.detectChanges();
    const image: ImageDisplayComponent = fixture.debugElement.query(By.directive(ImageDisplayComponent)).componentInstance;
    expect(image.srcWidth).toBe(128);
    expect(image.sizes).toBe('128px');
    expect(image.responsiveWidths).toEqual([128, 192, 320]);
  });

  it('renders a standalone photo with responsive variants and a reserved full-card visual', () => {
    fixture.componentRef.setInput('park', { ...park, photoImageId: 'photo-1' });
    fixture.detectChanges();
    const image: ImageDisplayComponent = fixture.debugElement.query(By.directive(ImageDisplayComponent)).componentInstance;
    expect(image.imageId).toBe('photo-1');
    expect(image.alt).toBe(park.name);
    expect(image.imgClass).toBe('ui-park-card__photo');
    expect(image.placeholderClass).toBe('ui-park-card__photo');
    expect(image.responsiveWidths).toEqual([320, 480, 640, 800]);
    expect(fixture.nativeElement.querySelector('.ui-park-card__visual--placeholder')).toBeNull();

    fixture.componentRef.setInput('park', park);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ui-park-card__visual--placeholder')).not.toBeNull();
  });

  it('keeps the localized location without exposing a country code in either card size', () => {
    fixture.componentRef.setInput('park', {
      ...park, countryCode: 'PT', city: 'Quarteira', locationLine: 'Quarteira · Portugalia'
    });
    for (const compact of [false, true]) {
      fixture.componentRef.setInput('compact', compact);
      fixture.detectChanges();
      const card: HTMLElement = fixture.nativeElement.querySelector('.ui-park-card');
      expect(card.querySelector('.ui-park-card__eyebrow')?.textContent).toBe('Quarteira · Portugalia');
      expect(card.textContent).not.toMatch(/\bPT\b/);
    }
  });
});

describe('UiParkCardComponent category counters', () => {
  let fixture: ComponentFixture<UiParkCardComponent>;
  const attractionCountKey = 'home.counts.attraction';
  const restaurantCountKey = 'home.counts.restaurant';
  const parkWithMetrics: ParkCardModel = {
    id: 'park-1', name: 'Example Park', countryCode: null, city: null,
    status: 'Operating', statusLabelKey: null, statusIconClass: null, statusTone: 'soft',
    latitude: null, longitude: null, logoImageId: null, websiteUrl: null,
    locationLine: null, addressLine: null, coordinatesLine: null, shortDescription: null,
    metrics: [
      { category: 'Attraction', count: 26, labelKey: attractionCountKey },
      { category: 'Restaurant', count: 5, labelKey: restaurantCountKey }
    ],
    isClosedDefinitively: false, isOpenToVisitors: true
  };

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [UiParkCardComponent], providers: provideCommonTestDependencies()
    }).compileComponents();
    const translate: TranslateService = TestBed.inject(TranslateService);
    translate.setTranslation('fr', {
      home: {
        counts: {
          attraction: { one: 'attraction', other: 'attractions' },
          restaurant: { one: 'restaurant', other: 'restaurants' }
        }
      }
    });
    translate.use('fr');
    fixture = TestBed.createComponent(UiParkCardComponent);
  });

  it('renders one chip per counter on the full card', () => {
    fixture.componentRef.setInput('park', parkWithMetrics);
    fixture.detectChanges();
    const chips: NodeListOf<HTMLElement> = fixture.nativeElement.querySelectorAll('.ui-park-card__metrics .app-chip');
    expect(chips.length).toBe(2);
    expect(chips[0].textContent).toContain('26');
    expect(chips[0].textContent).toContain('attractions');
    expect(chips[1].textContent).toContain('5');
    expect(chips[1].textContent).toContain('restaurants');
  });

  it('renders no counter row in compact mode or without counters', () => {
    fixture.componentRef.setInput('park', parkWithMetrics);
    fixture.componentRef.setInput('compact', true);
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ui-park-card__metrics')).toBeNull();

    fixture.componentRef.setInput('compact', false);
    fixture.componentRef.setInput('park', { ...parkWithMetrics, metrics: [] });
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.ui-park-card__metrics')).toBeNull();
  });
});
