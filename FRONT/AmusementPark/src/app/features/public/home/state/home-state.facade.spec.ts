import { TestBed } from '@angular/core/testing';
import { Observable, Subject, of, throwError } from 'rxjs';

import { HomeFeaturedParkModel } from '@app/models/home/home-featured-park.model';
import { HomeStatsModel } from '@app/models/home/home-stats.model';
import { Park } from '@app/models/parks/park';
import { SearchApiResponse } from '@app/models/search/search-api-response';
import { SearchResultItem } from '@app/models/search/search-result-item';
import { Pagination } from '@app/models/shared/pagination';
import { CountryDisplayService } from '@shared/services/countries/country-display.service';
import { NaturalTextTruncatorService } from '@shared/services/text/natural-text-truncator.service';
import {
  HOME_STATE_HOME_API_SERVICE_PORT,
  HOME_STATE_PARKS_API_SERVICE_PORT,
  HOME_STATE_SEARCH_API_SERVICE_PORT,
  HomeStateHomeApiServicePort,
  HomeStateParksApiServicePort,
  HomeStateSearchApiServicePort,
} from './home-state-data.ports';
import { HomeStateFacade } from './home-state.facade';
import { FakeSearchPort } from './test-helpers/home-state.facade/fake-search-port';
import { FakeParksPort } from './test-helpers/home-state.facade/fake-parks-port';
import { FakeHomePort } from './test-helpers/home-state.facade/fake-home-port';

function createPark(id: string): Park {
  return {
    id,
    name: id,
    countryCode: 'FR',
    latitude: 48.8,
    longitude: 2.3,
    isVisible: true,
    descriptions: [{ languageCode: 'en', value: '<p>Park description.</p>' }],
  };
}

function createFeaturedPark(id: string, photoImageId: string | null = null): HomeFeaturedParkModel {
  return {
    id,
    name: id,
    countryCode: 'FR',
    type: 'ThemePark',
    latitude: 48.8,
    longitude: 2.3,
    descriptions: [{ languageCode: 'en', value: '<p>Featured park.</p>' }],
    city: 'Paris',
    currentLogoImageId: null,
    photoImageId,
    isManualFeatured: true,
    isSponsoredFeatured: false,
    countsByCategory: [],
  };
}

function createSearchResult(): SearchResultItem {
  return {
    originalId: 'park-1',
    category: 'Park',
    title: 'Parc de test',
    description: 'Description de test',
  };
}

function createPagination(
  currentPage: number,
  itemsPerPage: number,
  totalItems: number,
): Pagination {
  return {
    currentPage,
    itemsPerPage,
    totalItems,
    totalPages: Math.ceil(totalItems / itemsPerPage),
  };
}

function createSearchResponse(
  data: SearchResultItem[],
  pagination: Pagination,
): SearchApiResponse {
  return { data, pagination };
}

describe('HomeStateFacade', () => {
  let facade: HomeStateFacade;
  let searchPort: FakeSearchPort;
  let parksPort: FakeParksPort;
  let homePort: FakeHomePort;

  beforeEach(() => {
    searchPort = new FakeSearchPort();
    parksPort = new FakeParksPort();
    homePort = new FakeHomePort();

    TestBed.configureTestingModule({
      providers: [
        HomeStateFacade,
        NaturalTextTruncatorService,
        CountryDisplayService,
        { provide: HOME_STATE_SEARCH_API_SERVICE_PORT, useValue: searchPort },
        { provide: HOME_STATE_PARKS_API_SERVICE_PORT, useValue: parksPort },
        { provide: HOME_STATE_HOME_API_SERVICE_PORT, useValue: homePort },
      ],
    });

    facade = TestBed.inject(HomeStateFacade);
  });

  it('loads home stats from the home port', () => {
    facade.loadHomeStats();

    expect(homePort.statsCalls).toEqual([1]);
    expect(facade.homeStats()).toEqual({
      parksCount: 10,
      attractionsCount: 40,
      countriesCount: 3,
    });
    expect(facade.statsState().kind).toBe('ready');
  });

  it('loads hero parks and featured parks in parallel', () => {
    const heroResponse = new Subject<Park[]>();
    const featuredResponse = new Subject<HomeFeaturedParkModel[]>();
    parksPort.response$ = heroResponse.asObservable();
    homePort.featuredResponse$ = featuredResponse.asObservable();

    facade.loadFeaturedParks('en');

    // Les deux demandes partent avant toute réponse : aucun enchaînement.
    expect(parksPort.calls).toEqual([4]);
    expect(homePort.featuredCalls).toEqual([{ excludedParkIds: [], limit: 3 }]);

    featuredResponse.next([createFeaturedPark('park-2')]);
    featuredResponse.complete();
    expect(facade.featuredParks().map((park) => park.id)).toEqual(['park-2']);

    heroResponse.next([createPark('park-1')]);
    heroResponse.complete();
    expect(facade.heroParks().map((park) => park.id)).toEqual(['park-1']);
  });

  it('does not request the random spotlight parks when the spotlight is disabled', () => {
    facade.loadFeaturedParks('en', false);

    expect(parksPort.calls).toEqual([]);
    expect(homePort.featuredCalls).toEqual([{ excludedParkIds: [], limit: 3 }]);
    expect(facade.heroParks()).toEqual([]);
    expect(facade.featuredParks().map((park) => park.id)).toEqual(['park-2']);
  });

  it('excludes spotlight parks from the featured list once both are loaded', () => {
    homePort.featuredResponse$ = of([
      createFeaturedPark('park-1', 'photo-1'),
      createFeaturedPark('park-2'),
    ]);

    facade.loadFeaturedParks('en');

    expect(facade.heroParks().map((park) => park.id)).toEqual(['park-1']);
    expect(facade.featuredParks().map((park) => park.id)).toEqual(['park-2']);
    // La photo du hero reste celle du parc mis en avant, même dédupliqué.
    expect(facade.heroPhotoPark()?.id).toBe('park-1');
    expect(facade.heroPhotoPark()?.photoImageId).toBe('photo-1');
  });

  it('still loads featured parks when hero loading fails', () => {
    parksPort.response$ = throwError(() => new Error('network'));

    facade.loadFeaturedParks('en');

    expect(facade.heroParksState().kind).toBe('error');
    expect(homePort.featuredCalls).toEqual([{ excludedParkIds: [], limit: 3 }]);
  });

  it('searches with a trimmed term and selected category', () => {
    facade.search(' taron ', 'Attraction', 2, 20);

    expect(searchPort.calls).toEqual([
      { term: 'taron', categories: ['Attraction'], page: 2, size: 20 },
    ]);
    expect(facade.hasPerformedSearch()).toBe(true);
    expect(
      facade
        .searchResults()
        .map((result: SearchResultItem) => result.originalId),
    ).toEqual(['park-1']);
  });

  it('passes the attractions with standalone category to the search port', () => {
    facade.search('', 'attractionsWithStandalone', 1, 10);

    expect(searchPort.calls).toEqual([
      {
        term: '',
        categories: ['attractionsWithStandalone'],
        page: 1,
        size: 10,
      },
    ]);
    expect(facade.hasPerformedSearch()).toBe(true);
  });

  it('clears search without calling the search port when no criteria are provided', () => {
    facade.search('   ', '', 3, 10);

    expect(searchPort.calls).toEqual([]);
    expect(facade.hasPerformedSearch()).toBe(false);
    expect(facade.currentPage()).toBe(1);
  });
});
