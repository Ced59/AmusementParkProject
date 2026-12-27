import { inject, InjectionToken } from '@angular/core';
import { HomeApiService } from '@data-access/home/home-api.service';
import { SearchApiService } from '@data-access/search/search-api.service';

export interface HomeStateSearchApiServicePort extends Pick<SearchApiService, 'getSearch'> {
}

export const HOME_STATE_SEARCH_API_SERVICE_PORT = new InjectionToken<HomeStateSearchApiServicePort>('HOME_STATE_SEARCH_API_SERVICE_PORT', {
  providedIn: 'root',
  factory: () => inject(SearchApiService)
});

export interface HomeStateHomeApiServicePort extends Pick<HomeApiService, 'getFeaturedParks' | 'getHomeStats'> {
}

export const HOME_STATE_HOME_API_SERVICE_PORT = new InjectionToken<HomeStateHomeApiServicePort>('HOME_STATE_HOME_API_SERVICE_PORT', {
  providedIn: 'root',
  factory: () => inject(HomeApiService)
});
