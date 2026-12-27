import { Signal, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { By } from '@angular/platform-browser';

import { SearchResultItem } from '@app/models/search/search-result-item';
import { ScreenState } from '@shared/models/contracts/screen-state.model';
import { ParkCardModel } from '@shared/models/parks/park-card.model';
import { HomeFeaturedParkCardModel } from '@app/models/home/home-featured-park-card.model';
import {
  COMMON_TEST_IMPORTS,
  provideCommonTestDependencies,
} from '@app/testing/common-test-providers';
import { HomeViewComponent } from './home-view.component';

describe('HomeViewComponent', () => {
  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [...COMMON_TEST_IMPORTS, HomeViewComponent],
      providers: provideCommonTestDependencies(),
    }).compileComponents();
  });

  it('limits mobile search suggestions to five current results', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent(
      createSearchResults(6),
    );

    fixture.detectChanges();

    const suggestionElements: NodeListOf<Element> =
      fixture.nativeElement.querySelectorAll('.home-search-suggestion');

    expect(suggestionElements.length).toBe(5);
    expect(suggestionElements.item(0).textContent).toContain('Result 1');
    expect(suggestionElements.item(4).textContent).toContain('Result 5');
  });

  it('emits a suggestion title when a result has no direct public link', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent([
      createSearchResult('manufacturer_1', 'Manufacturer', 'Mack Rides'),
    ]);
    let selectedTitle: string = '';

    fixture.componentInstance.suggestionSelected.subscribe((title: string) => {
      selectedTitle = title;
    });
    fixture.detectChanges();

    const suggestionButton: HTMLButtonElement = fixture.debugElement.query(
      By.css('button.home-search-suggestion'),
    ).nativeElement;
    suggestionButton.click();

    expect(selectedTitle).toBe('Mack Rides');
  });

  it('links standalone attraction suggestions to their public detail page', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent([
      createSearchResult(
        'standaloneAttraction_standalone-1',
        'Standalone Attraction',
        'Bardonecchia Alpine Coaster',
      ),
    ]);

    fixture.detectChanges();

    const suggestionLink: HTMLAnchorElement = fixture.debugElement.query(
      By.css('a.home-search-suggestion'),
    ).nativeElement;

    expect(suggestionLink.getAttribute('href')).toContain(
      '/en/attraction/standalone-1/bardonecchia-alpine-coaster',
    );
  });

  it('emits the park autocomplete title when the autocomplete is clicked', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent(
      [createSearchResult('park_1', 'Park', 'Boudewijn Seapark')],
      'Boud',
    );
    let selectedTitle: string = '';

    fixture.componentInstance.autocompleteSelected.subscribe(
      (title: string) => {
        selectedTitle = title;
      },
    );
    fixture.detectChanges();

    const autocompleteButton: HTMLButtonElement = fixture.debugElement.query(
      By.css('button.home-search-autocomplete'),
    ).nativeElement;
    autocompleteButton.click();

    expect(selectedTitle).toBe('Boudewijn Seapark');
  });

  it('shows up to three park autocomplete names from current results', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent(
      [
        createSearchResult('park_1', 'Park', 'Boudewijn Seapark'),
        createSearchResult('parkItem_1', 'Attraction', 'Boud Hotel', {
          parentParkName: 'Boud Parent Park',
        }),
        createSearchResult('park_2', 'Park', 'Boud Adventure World'),
        createSearchResult('park_3', 'Park', 'Boud Family Park'),
        createSearchResult('park_4', 'Park', 'Boud Park Four'),
      ],
      'Boud',
    );

    fixture.detectChanges();

    const autocompleteButtons: NodeListOf<HTMLButtonElement> =
      fixture.nativeElement.querySelectorAll('button.home-search-autocomplete');
    const autocompleteTexts: string[] = Array.from(autocompleteButtons).map(
      (button: HTMLButtonElement) => button.textContent ?? '',
    );

    expect(autocompleteButtons.length).toBe(3);
    expect(
      autocompleteTexts.some((text: string) =>
        text.includes('Boudewijn Seapark'),
      ),
    ).toBe(true);
    expect(
      autocompleteTexts.some((text: string) =>
        text.includes('Boud Parent Park'),
      ),
    ).toBe(true);
    expect(
      autocompleteTexts.some((text: string) =>
        text.includes('Boud Adventure World'),
      ),
    ).toBe(true);
    expect(
      autocompleteTexts.some((text: string) => text.includes('Boud Hotel')),
    ).toBe(false);
    expect(
      autocompleteTexts.some((text: string) => text.includes('Boud Park Four')),
    ).toBe(false);
  });

  it('accepts the park autocomplete from the search input with tab', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent(
      [createSearchResult('park_1', 'Park', 'Boudewijn Seapark')],
      'Boud',
    );
    let selectedTitle: string = '';

    fixture.componentInstance.autocompleteSelected.subscribe(
      (title: string) => {
        selectedTitle = title;
      },
    );
    fixture.detectChanges();

    const searchInput: HTMLInputElement = fixture.nativeElement.querySelector(
      '#home-search-input',
    ) as HTMLInputElement;
    const tabEvent: KeyboardEvent = new KeyboardEvent('keydown', {
      key: 'Tab',
      bubbles: true,
      cancelable: true,
    });
    searchInput.dispatchEvent(tabEvent);

    expect(selectedTitle).toBe('Boudewijn Seapark');
    expect(tabEvent.defaultPrevented).toBe(true);
  });

  it('uses parent park names as autocomplete candidates for broad search results', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent(
      [
        createSearchResult('parkItem_1', 'Attraction', 'Taron', {
          parentParkName: 'Phantasialand',
        }),
      ],
      'Phan',
    );

    fixture.detectChanges();

    const autocompleteButton: HTMLButtonElement = fixture.debugElement.query(
      By.css('button.home-search-autocomplete'),
    ).nativeElement;

    expect(autocompleteButton.textContent).toContain('Phantasialand');
  });

  it('shows the lifecycle badge on park search results', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent([
      createSearchResult('park_1', 'Park', 'Future Park', {
        parkStatus: 'Planned',
      }),
    ]);

    fixture.detectChanges();

    const lifecycleChip = fixture.debugElement.query(By.css('app-ui-chip'));
    expect(lifecycleChip).not.toBeNull();
    expect(lifecycleChip.componentInstance.tone).toBe('purple');
    expect(lifecycleChip.componentInstance.iconClass).toBe('pi pi-calendar');
  });

  it('emits an explicit search when the search action is clicked', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent([]);
    let searchCount: number = 0;

    fixture.componentInstance.searchSubmitted.subscribe(() => {
      searchCount += 1;
    });
    fixture.detectChanges();

    const searchButton: HTMLButtonElement = fixture.nativeElement.querySelector(
      '.app-search-panel__submit button',
    );
    searchButton.click();

    expect(searchCount).toBe(1);
  });

  it('keeps the complete visible hero card text in its native accessible link name', () => {
    // This is the legacy (v1) hero card: since the lot 9 switch the
    // legacy variant is pinned through the explicit v1 fallback
    // cookie, like the v2 tests below pin theirs through the v2 one.
    document.cookie = 'amusementpark_design=v1; path=/';
    try {
      const fixture: ComponentFixture<HomeViewComponent> = createComponent([]);
      const park: ParkCardModel = {
        id: 'park-1', name: 'Example Park', countryCode: 'FR', city: 'Paris',
        status: 'Operating', statusLabelKey: null, statusIconClass: null,
        statusTone: 'lime', latitude: null, longitude: null, logoImageId: null,
        websiteUrl: null, locationLine: 'Paris · France', addressLine: null,
        coordinatesLine: null, shortDescription: null, metrics: [],
        isClosedDefinitively: false, isOpenToVisitors: true,
      };
      fixture.componentInstance.heroFeaturedParks = signal<ParkCardModel[]>([park]).asReadonly();

      fixture.detectChanges();

      const card: HTMLAnchorElement = fixture.nativeElement.querySelector('a.home-hero-card');
      expect(card.getAttribute('href')).toBe('/en/park/park-1/example-park');
      expect(card.hasAttribute('aria-label')).toBe(false);
      expect(card.hasAttribute('aria-labelledby')).toBe(false);
      expect(card.textContent).toContain('Example Park');
      expect(card.textContent).toContain('Paris · France');
      expect(card.querySelector('.home-hero-card__tag')?.textContent?.trim()).toBeTruthy();
      expect(card.querySelector('.home-hero-card__media')?.getAttribute('aria-hidden')).toBe('true');
    } finally {
      document.cookie = 'amusementpark_design=; Max-Age=0; path=/';
      document.documentElement.classList.remove('design-v2');
      document.body.classList.remove('design-v2');
    }
  });
  it('shows the featured park photo in the hero with the search integrated and no empty hint', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent([]);
    // Le spotlight n'a aucune photo : la photo du hero vient du parc mis en avant.
    const spotlightPark: ParkCardModel = {
      id: 'park-spotlight', name: 'Spotlight Park', countryCode: 'FR', city: 'Paris',
      status: 'Operating', statusLabelKey: null, statusIconClass: null,
      statusTone: 'lime', latitude: null, longitude: null, logoImageId: 'logo-spotlight',
      photoImageId: null,
      websiteUrl: null, locationLine: 'Paris · France', addressLine: null,
      coordinatesLine: null, shortDescription: null, metrics: [],
      isClosedDefinitively: false, isOpenToVisitors: true,
    };
    fixture.componentInstance.heroFeaturedParks = signal<ParkCardModel[]>([spotlightPark]).asReadonly();
    fixture.componentInstance.heroPhotoPark = signal<HomeFeaturedParkCardModel | null>(
      createFeaturedParkCard('park-featured', 'Featured Park', 'photo-featured'),
    ).asReadonly();
    fixture.componentInstance.hasPerformedSearch = signal(false).asReadonly();

    fixture.detectChanges();

    const hero: HTMLElement = fixture.nativeElement.querySelector('.home-hero');
    expect(hero.classList.contains('home-hero--has-photo')).toBe(true);
    expect(hero.querySelector('.home-hero__photo')).not.toBeNull();
    expect(hero.querySelector('.home-hero__search #home-search-input')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('.home-hint-state')).toBeNull();
    const searchPanel: HTMLElement = fixture.nativeElement.querySelector('.app-search-panel');
    expect(searchPanel.classList.contains('app-search-panel--compact-mobile')).toBe(true);
  });

  it('renders the validated v2 order when the design preview cookie is set', () => {
    document.cookie = 'amusementpark_design=v2; path=/';
    try {
      const fixture: ComponentFixture<HomeViewComponent> = createComponent(
        createSearchResults(2),
      );
      fixture.componentInstance.featuredParks = signal<HomeFeaturedParkCardModel[]>([
        createFeaturedParkCard('park-featured-1', 'Featured Park 1', 'photo-featured-1'),
        createFeaturedParkCard('park-featured-2', 'Featured Park 2', 'photo-featured-2'),
      ]).asReadonly();

      fixture.detectChanges();

      // Hero content: actions and stats move above the search panel.
      const content: HTMLElement = fixture.nativeElement.querySelector('.home-hero__content');
      const contentClasses: string[] = Array.from(content.children).map(
        (child: Element) => child.className,
      );
      const actionsIndex: number = contentClasses.findIndex((className: string) =>
        className.includes('home-hero__actions'),
      );
      const statsIndex: number = contentClasses.findIndex((className: string) =>
        className.includes('home-hero__stats'),
      );
      const searchIndex: number = contentClasses.findIndex((className: string) =>
        className.includes('home-hero__search'),
      );
      expect(actionsIndex).toBeGreaterThanOrEqual(0);
      expect(statsIndex).toBeGreaterThan(actionsIndex);
      expect(searchIndex).toBeGreaterThan(statsIndex);

      // The spotlight stack is not rendered anywhere in v2.
      expect(fixture.nativeElement.querySelector('.home-hero__spotlight')).toBeNull();
      const results: HTMLElement = fixture.nativeElement.querySelector('.home-results');
      expect(results).not.toBeNull();

      // The featured rail exposes one progress dot per card, with the
      // first position active before any scrolling.
      const dots: NodeListOf<HTMLElement> = fixture.nativeElement.querySelectorAll(
        '.home-featured .home-carousel-dots__dot',
      );
      expect(dots.length).toBe(2);
      expect(dots[0].classList.contains('home-carousel-dots__dot--active')).toBe(true);
      expect(dots[1].classList.contains('home-carousel-dots__dot--active')).toBe(false);

      // Scrolling the native rail moves the active dot to the end.
      const featuredGrid: HTMLElement = fixture.nativeElement.querySelector('.home-featured__grid');
      Object.defineProperties(featuredGrid, {
        scrollWidth: { configurable: true, value: 600 },
        clientWidth: { configurable: true, value: 300 },
        scrollLeft: { configurable: true, value: 300 },
      });
      featuredGrid.dispatchEvent(new Event('scroll'));
      fixture.detectChanges();
      expect(dots[0].classList.contains('home-carousel-dots__dot--active')).toBe(false);
      expect(dots[1].classList.contains('home-carousel-dots__dot--active')).toBe(true);
    } finally {
      document.cookie = 'amusementpark_design=; Max-Age=0; path=/';
      document.documentElement.classList.remove('design-v2');
      document.body.classList.remove('design-v2');
    }
  });

  it('falls back to the plain hero background when no featured park has a photo', () => {
    const fixture: ComponentFixture<HomeViewComponent> = createComponent([]);
    const spotlightPark: ParkCardModel = {
      id: 'park-spotlight', name: 'Spotlight Park', countryCode: 'FR', city: 'Paris',
      status: 'Operating', statusLabelKey: null, statusIconClass: null,
      statusTone: 'lime', latitude: null, longitude: null, logoImageId: 'logo-spotlight',
      photoImageId: 'photo-spotlight',
      websiteUrl: null, locationLine: 'Paris · France', addressLine: null,
      coordinatesLine: null, shortDescription: null, metrics: [],
      isClosedDefinitively: false, isOpenToVisitors: true,
    };
    fixture.componentInstance.heroFeaturedParks = signal<ParkCardModel[]>([spotlightPark]).asReadonly();
    fixture.componentInstance.heroPhotoPark = signal<HomeFeaturedParkCardModel | null>(null).asReadonly();
    fixture.componentInstance.hasPerformedSearch = signal(false).asReadonly();

    fixture.detectChanges();

    const hero: HTMLElement = fixture.nativeElement.querySelector('.home-hero');
    expect(hero.classList.contains('home-hero--has-photo')).toBe(false);
    expect(hero.querySelector('.home-hero__photo')).toBeNull();
  });

  it('dismisses the v2 autocomplete dropdown with its close cross until the next keystroke', () => {
    document.cookie = 'amusementpark_design=v2; path=/';
    try {
      const fixture: ComponentFixture<HomeViewComponent> = createComponent(
        [createSearchResult('park_1', 'Park', 'Boudewijn Seapark')],
        'Boud',
      );
      fixture.detectChanges();

      const list: HTMLElement = fixture.nativeElement.querySelector(
        '.home-search-autocomplete-list',
      );
      expect(list).not.toBeNull();
      expect(list.hidden).toBe(false);

      const closeButton: HTMLButtonElement = fixture.nativeElement.querySelector(
        'button.home-search-autocomplete-list__close',
      );
      expect(closeButton).not.toBeNull();
      closeButton.click();
      fixture.detectChanges();
      expect(list.hidden).toBe(true);

      // The next keystroke reopens the dropdown with the suggestions.
      fixture.componentInstance.onSearchInput('Boud');
      fixture.detectChanges();
      expect(list.hidden).toBe(false);
    } finally {
      document.cookie = 'amusementpark_design=; Max-Age=0; path=/';
      document.documentElement.classList.remove('design-v2');
      document.body.classList.remove('design-v2');
    }
  });

  it('renders no autocomplete close cross in v1', () => {
    document.cookie = 'amusementpark_design=v1; path=/';
    try {
      const fixture: ComponentFixture<HomeViewComponent> = createComponent(
        [createSearchResult('park_1', 'Park', 'Boudewijn Seapark')],
        'Boud',
      );
      fixture.detectChanges();

      expect(
        fixture.nativeElement.querySelector(
          'button.home-search-autocomplete-list__close',
        ),
      ).toBeNull();
      const list: HTMLElement = fixture.nativeElement.querySelector(
        '.home-search-autocomplete-list',
      );
      expect(list.hidden).toBe(false);
    } finally {
      document.cookie = 'amusementpark_design=; Max-Age=0; path=/';
      document.documentElement.classList.remove('design-v2');
      document.body.classList.remove('design-v2');
    }
  });
});

function createComponent(
  results: SearchResultItem[],
  searchTerm: string = 'parc',
): ComponentFixture<HomeViewComponent> {
  const fixture: ComponentFixture<HomeViewComponent> =
    TestBed.createComponent(HomeViewComponent);
  const component: HomeViewComponent = fixture.componentInstance;
  const readyState: Signal<ScreenState<unknown, string>> = signal<
    ScreenState<unknown, string>
  >({ kind: 'ready' }).asReadonly();

  component.currentLang = signal('en').asReadonly();
  component.searchTerm = signal(searchTerm).asReadonly();
  component.searchFilters = signal([]).asReadonly();
  component.statsState = readyState;
  component.homeStats = signal(null).asReadonly();
  component.featuredState = readyState;
  component.featuredParks = signal([]).asReadonly();
  component.heroFeaturedParks = signal([]).asReadonly();
  component.heroPhotoPark = signal<HomeFeaturedParkCardModel | null>(null).asReadonly();
  component.searchState = readyState;
  component.results = signal(results).asReadonly();
  component.pagination = signal(null).asReadonly();
  component.hasPerformedSearch = signal(true).asReadonly();
  component.searchResultsTotal = results.length;
  component.searchResultsHintKey = 'home.search.resultsSubtitle';

  return fixture;
}

function createSearchResults(count: number): SearchResultItem[] {
  return Array.from({ length: count }, (_: unknown, index: number) =>
    createSearchResult(`park_${index + 1}`, 'Park', `Result ${index + 1}`),
  );
}

function createSearchResult(
  originalId: string,
  category: string,
  title: string,
  overrides: Partial<SearchResultItem> = {},
): SearchResultItem {
  return {
    originalId,
    category,
    title,
    description: 'Description',
    city: 'Paris',
    countryCode: 'FR',
    ...overrides,
  };
}

function createFeaturedParkCard(
  id: string,
  name: string,
  photoImageId: string | null,
): HomeFeaturedParkCardModel {
  return {
    id, name, type: null, typeLabelKey: '', city: 'Paris', countryCode: 'FR',
    countryName: 'France', locationLine: 'Paris · France',
    logoImageId: 'logo-featured', photoImageId, description: null,
    metrics: [], isManualFeatured: true, isSponsoredFeatured: false,
    detailLink: ['/', 'en', 'park', id, 'featured-park'], tone: 'primary',
  };
}
