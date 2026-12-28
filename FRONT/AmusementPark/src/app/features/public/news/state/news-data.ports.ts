import { inject, InjectionToken } from '@angular/core';
import { Observable } from 'rxjs';

import { HomeLatestArticleModel } from '@app/models/home/home-latest-article.model';
import { NewsArticle, NewsArticleListQuery, NewsArticleSummary } from '@app/models/news/news.models';
import { AnonymousHttpOptions } from '@core/http/auth/anonymous-http-options';
import { HomeApiService } from '@data-access/home/home-api.service';
import { NewsApiService } from '@data-access/news/news-api.service';
import { PagedResult } from '@shared/models/contracts';

export interface NewsDataPort {
  getPage(query: NewsArticleListQuery, options?: AnonymousHttpOptions): Observable<PagedResult<NewsArticleSummary>>;
  getLatest(limit: number, options?: AnonymousHttpOptions): Observable<NewsArticleSummary[]>;
  getBySlug(slug: string, options?: AnonymousHttpOptions): Observable<NewsArticle>;
  /**
   * Derniers articles d'histoire publiés, pour l'agrégation en cartes du
   * fil d'actualité. Ces articles gardent leur URL canonique d'histoire :
   * le fil les met en avant, il ne les duplique jamais sous /actualites.
   */
  getLatestHistoryArticles(limit: number, options?: AnonymousHttpOptions): Observable<HomeLatestArticleModel[]>;
}

export const NEWS_DATA_PORT = new InjectionToken<NewsDataPort>('NEWS_DATA_PORT', {
  providedIn: 'root',
  factory: (): NewsDataPort => {
    const newsApiService: NewsApiService = inject(NewsApiService);
    const homeApiService: HomeApiService = inject(HomeApiService);

    return {
      getPage: (query: NewsArticleListQuery, options?: AnonymousHttpOptions) => newsApiService.getPage(query, options),
      getLatest: (limit: number, options?: AnonymousHttpOptions) => newsApiService.getLatest(limit, options),
      getBySlug: (slug: string, options?: AnonymousHttpOptions) => newsApiService.getBySlug(slug, options),
      getLatestHistoryArticles: (limit: number, options?: AnonymousHttpOptions) => homeApiService.getLatestArticles(limit, options)
    };
  }
});
