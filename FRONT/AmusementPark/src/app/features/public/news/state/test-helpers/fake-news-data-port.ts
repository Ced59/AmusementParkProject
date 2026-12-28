import { Observable, of, throwError } from 'rxjs';

import { HomeLatestArticleModel } from '@app/models/home/home-latest-article.model';
import { NewsArticle, NewsArticleListQuery, NewsArticleSummary } from '@app/models/news/news.models';
import { PagedResult } from '@shared/models/contracts';
import { NewsDataPort } from '../news-data.ports';

export function buildFakeNewsSummary(id: string): NewsArticleSummary {
  return {
    id,
    category: 'News',
    slugs: [{ languageCode: 'fr', value: `article-${id}` }],
    titles: [{ languageCode: 'fr', value: `Article ${id}` }],
    standfirsts: [{ languageCode: 'fr', value: 'Chapô' }],
    authorName: 'Rédaction',
    eventDateUtc: '2026-12-27T11:30:00Z',
    publishedAtUtc: '2026-12-28T07:00:00Z',
    updatedAtUtc: '2026-12-28T07:00:00Z',
    place: null,
    heroImage: null,
    heroImageCredit: null,
    heroImageIsIllustration: false,
    linkedParkIds: [],
    linkedParkItemIds: []
  };
}

export class FakeNewsDataPort implements NewsDataPort {
  public pageResult: PagedResult<NewsArticleSummary> = {
    items: [buildFakeNewsSummary('1')],
    pagination: { totalItems: 1, totalPages: 1, currentPage: 1, itemsPerPage: 12 }
  };
  public pageError: unknown = null;
  public lastQuery: NewsArticleListQuery | null = null;
  public historyArticles: HomeLatestArticleModel[] = [];

  getPage(query: NewsArticleListQuery): Observable<PagedResult<NewsArticleSummary>> {
    this.lastQuery = query;
    return this.pageError ? throwError(() => this.pageError) : of(this.pageResult);
  }

  getLatest(): Observable<NewsArticleSummary[]> {
    return of([]);
  }

  getBySlug(): Observable<NewsArticle> {
    return throwError(() => new Error('not used'));
  }

  getLatestHistoryArticles(): Observable<HomeLatestArticleModel[]> {
    return of(this.historyArticles);
  }
}
