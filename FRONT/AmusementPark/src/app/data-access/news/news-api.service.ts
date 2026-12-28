import { HttpClient, HttpContext, HttpHeaders } from '@angular/common/http';
import { Injectable } from '@angular/core';
import { Observable, map } from 'rxjs';

import {
  AdminNewsArticleListQuery,
  NewsArticle,
  NewsArticleListQuery,
  NewsArticleSummary,
  NewsArticleUpsertRequest
} from '@app/models/news/news.models';
import { PagedCollectionResponse, unwrapPagedCollection } from '@data-access/shared/api-helpers';
import { PagedResult } from '@shared/models/contracts';
import { environment } from '../../../environments/environment';
import { NEWS_API_ENDPOINTS } from './news-api-endpoints';

interface NewsHttpOptions {
  context?: HttpContext;
}

@Injectable({
  providedIn: 'root'
})
export class NewsApiService {
  private readonly jsonHttpOptions = {
    headers: new HttpHeaders({
      'Content-Type': 'application/json'
    })
  };

  constructor(private readonly http: HttpClient) {
  }

  getPage(query: NewsArticleListQuery, options: NewsHttpOptions = {}): Observable<PagedResult<NewsArticleSummary>> {
    const url: string = `${environment.apiBaseUrl}${NEWS_API_ENDPOINTS.getPage(query)}`;
    return this.http.get<PagedCollectionResponse<NewsArticleSummary> | NewsArticleSummary[]>(url, options).pipe(
      map((response: PagedCollectionResponse<NewsArticleSummary> | NewsArticleSummary[]) => unwrapPagedCollection(response))
    );
  }

  getLatest(limit: number = 3, options: NewsHttpOptions = {}): Observable<NewsArticleSummary[]> {
    const url: string = `${environment.apiBaseUrl}${NEWS_API_ENDPOINTS.getLatest(limit)}`;
    return this.http.get<NewsArticleSummary[]>(url, options);
  }

  getBySlug(slug: string, options: NewsHttpOptions = {}): Observable<NewsArticle> {
    const url: string = `${environment.apiBaseUrl}${NEWS_API_ENDPOINTS.getBySlug(slug)}`;
    return this.http.get<NewsArticle>(url, options);
  }

  getAdminPage(query: AdminNewsArticleListQuery, options: NewsHttpOptions = {}): Observable<PagedResult<NewsArticle>> {
    const url: string = `${environment.apiBaseUrl}${NEWS_API_ENDPOINTS.getAdminPage(query)}`;
    return this.http.get<PagedCollectionResponse<NewsArticle> | NewsArticle[]>(url, options).pipe(
      map((response: PagedCollectionResponse<NewsArticle> | NewsArticle[]) => unwrapPagedCollection(response))
    );
  }

  getAdminById(articleId: string, options: NewsHttpOptions = {}): Observable<NewsArticle> {
    const url: string = `${environment.apiBaseUrl}${NEWS_API_ENDPOINTS.updateAdmin(articleId)}`;
    return this.http.get<NewsArticle>(url, options);
  }

  create(request: NewsArticleUpsertRequest, options: NewsHttpOptions = {}): Observable<NewsArticle> {
    const url: string = `${environment.apiBaseUrl}${NEWS_API_ENDPOINTS.createAdmin}`;
    return this.http.post<NewsArticle>(url, request, { ...options, ...this.jsonHttpOptions });
  }

  update(articleId: string, request: NewsArticleUpsertRequest, options: NewsHttpOptions = {}): Observable<NewsArticle> {
    const url: string = `${environment.apiBaseUrl}${NEWS_API_ENDPOINTS.updateAdmin(articleId)}`;
    return this.http.put<NewsArticle>(url, request, { ...options, ...this.jsonHttpOptions });
  }

  publish(articleId: string, options: NewsHttpOptions = {}): Observable<NewsArticle> {
    const url: string = `${environment.apiBaseUrl}${NEWS_API_ENDPOINTS.publishAdmin(articleId)}`;
    return this.http.post<NewsArticle>(url, {}, { ...options, ...this.jsonHttpOptions });
  }

  retract(articleId: string, options: NewsHttpOptions = {}): Observable<NewsArticle> {
    const url: string = `${environment.apiBaseUrl}${NEWS_API_ENDPOINTS.retractAdmin(articleId)}`;
    return this.http.post<NewsArticle>(url, {}, { ...options, ...this.jsonHttpOptions });
  }

  delete(articleId: string, options: NewsHttpOptions = {}): Observable<void> {
    const url: string = `${environment.apiBaseUrl}${NEWS_API_ENDPOINTS.deleteAdmin(articleId)}`;
    return this.http.delete<void>(url, options);
  }
}
