import { AdminNewsArticleListQuery, NewsArticleListQuery } from '@app/models/news/news.models';

function buildQuery(params: Record<string, string | number | boolean | null | undefined>): string {
  const query: string[] = [];

  for (const [key, value] of Object.entries(params)) {
    if (value === null || value === undefined || value === '') {
      continue;
    }

    query.push(`${encodeURIComponent(key)}=${encodeURIComponent(String(value))}`);
  }

  return query.length > 0 ? `?${query.join('&')}` : '';
}

export const NEWS_API_ENDPOINTS = {
  getPage: (query: NewsArticleListQuery) => `news${buildQuery({
    page: query.page ?? 1,
    pageSize: query.pageSize ?? 12,
    category: query.category ?? null,
    parkId: query.parkId ?? null
  })}`,
  getLatest: (limit: number) => `news/latest${buildQuery({ limit })}`,
  getBySlug: (slug: string) => `news/${encodeURIComponent(slug)}`,
  getFeed: (language: string) => `news/feed/${encodeURIComponent(language)}.xml`,
  getAdminPage: (query: AdminNewsArticleListQuery) => `admin/news${buildQuery({
    page: query.page ?? 1,
    pageSize: query.pageSize ?? 20,
    status: query.status ?? null,
    search: query.search ?? null
  })}`,
  createAdmin: 'admin/news',
  updateAdmin: (articleId: string) => `admin/news/${encodeURIComponent(articleId)}`,
  publishAdmin: (articleId: string) => `admin/news/${encodeURIComponent(articleId)}/publish`,
  retractAdmin: (articleId: string) => `admin/news/${encodeURIComponent(articleId)}/retract`,
  deleteAdmin: (articleId: string) => `admin/news/${encodeURIComponent(articleId)}`
};
