import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, ResolveFn } from '@angular/router';
import { Observable, catchError, of } from 'rxjs';

import { NewsArticle } from '@app/models/news/news.models';
import { anonymousHttpOptions } from '@core/http/auth/anonymous-http-options';
import { SsrHttpStatusService } from '@core/ssr/ssr-http-status.service';
import { applySsrPublicDataErrorStatus } from '@core/ssr/ssr-public-error-status';
import { NEWS_DATA_PORT, NewsDataPort } from './news-data.ports';

export const NEWS_ARTICLE_ROUTE_DATA_KEY = 'newsArticle';

export const newsArticleResolver: ResolveFn<NewsArticle | null> = (route: ActivatedRouteSnapshot): Observable<NewsArticle | null> => {
  const slug: string = route.paramMap.get('slug')?.trim() ?? '';
  const ssrHttpStatusService: SsrHttpStatusService = inject(SsrHttpStatusService);

  if (slug.length === 0) {
    ssrHttpStatusService.setNotFound();
    return of(null);
  }

  const newsDataPort: NewsDataPort = inject(NEWS_DATA_PORT);

  return newsDataPort.getBySlug(slug, anonymousHttpOptions()).pipe(
    catchError((error: unknown): Observable<null> => {
      applySsrPublicDataErrorStatus(error, ssrHttpStatusService);
      return of(null);
    })
  );
};
