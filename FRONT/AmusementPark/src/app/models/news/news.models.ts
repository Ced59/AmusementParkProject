import { ImageDto } from '@app/models/images/image-dto';
import { Park } from '@app/models/parks/park';
import { ParkItem } from '@app/models/parks/park-item';
import { LocalizedItem } from '@app/models/shared/localized-item';

export type NewsArticleStatus = 'Draft' | 'InReview' | 'Published' | 'Retracted';

export type NewsArticleCategory = 'News' | 'Safety' | 'Opening' | 'Project' | 'Industry' | 'Event';

export type NewsArticleBlockType = 'Heading' | 'Paragraph' | 'Quote' | 'Image' | 'FactBox' | 'SourceNote';

export const NEWS_ARTICLE_CATEGORIES: readonly NewsArticleCategory[] = [
  'News',
  'Safety',
  'Opening',
  'Project',
  'Industry',
  'Event'
];

export interface NewsArticlePlace {
  name: string;
  city: string;
  country: string;
}

export interface NewsArticleSource {
  title: string;
  publisher: string;
  publishedAtUtc: string | null;
  url: string;
}

export interface NewsArticleBlock {
  id: string;
  type: NewsArticleBlockType | string;
  sortOrder: number;
  headingLevel: number | null;
  texts: LocalizedItem<string>[];
  imageId: string | null;
}

export interface NewsArticleSummary {
  id: string;
  category: NewsArticleCategory | string;
  slugs: LocalizedItem<string>[];
  titles: LocalizedItem<string>[];
  standfirsts: LocalizedItem<string>[];
  authorName: string;
  eventDateUtc: string;
  publishedAtUtc: string | null;
  updatedAtUtc: string;
  place: NewsArticlePlace | null;
  heroImage: ImageDto | null;
  heroImageCredit: string | null;
  heroImageIsIllustration: boolean;
  linkedParkIds: string[];
  linkedParkItemIds: string[];
}

export interface NewsArticle {
  id: string;
  status: NewsArticleStatus | string;
  category: NewsArticleCategory | string;
  slugs: LocalizedItem<string>[];
  titles: LocalizedItem<string>[];
  standfirsts: LocalizedItem<string>[];
  blocks: NewsArticleBlock[];
  metaDescriptions: LocalizedItem<string>[];
  authorName: string;
  authorId: string | null;
  eventDateUtc: string;
  publishedAtUtc: string | null;
  createdAtUtc: string;
  updatedAtUtc: string;
  place: NewsArticlePlace | null;
  sources: NewsArticleSource[];
  heroImage: ImageDto | null;
  heroImageCredit: string | null;
  heroImageIsIllustration: boolean;
  linkedParks: Park[];
  linkedParkItems: ParkItem[];
}

export interface NewsArticleUpsertRequest {
  category: NewsArticleCategory | string;
  slugs: LocalizedItem<string>[];
  titles: LocalizedItem<string>[];
  standfirsts: LocalizedItem<string>[];
  blocks: NewsArticleBlock[];
  metaDescriptions: LocalizedItem<string>[];
  authorName: string;
  authorId: string | null;
  eventDateUtc: string;
  place: NewsArticlePlace | null;
  sources: NewsArticleSource[];
  heroImageId: string | null;
  heroImageCredit: string | null;
  heroImageIsIllustration: boolean;
  linkedParkIds: string[];
  linkedParkItemIds: string[];
}

export interface NewsArticleListQuery {
  page?: number;
  pageSize?: number;
  category?: string | null;
  parkId?: string | null;
}

export interface AdminNewsArticleListQuery {
  page?: number;
  pageSize?: number;
  status?: string | null;
  category?: string | null;
  search?: string | null;
}
