import { ImageDto } from '@app/models/images/image-dto';
import { NewsArticleSource } from '@app/models/news/news.models';

export interface NewsCardViewModel {
  id: string;
  title: string;
  standfirst: string | null;
  category: string;
  publishedAtUtc: string | null;
  publishedLabel: string | null;
  eventDateUtc: string;
  placeLabel: string | null;
  heroImageId: string | null;
  slug: string | null;
  detailLink: string[] | null;
}

export interface NewsArticleBlockViewModel {
  id: string;
  type: string;
  headingLevel: number;
  text: string;
  imageId: string | null;
}

export interface NewsLinkedParkViewModel {
  id: string;
  name: string;
  detailLink: string[] | null;
}

export interface NewsArticleLanguageSlug {
  language: string;
  slug: string;
}

export interface NewsArticlePageViewModel {
  id: string;
  slug: string;
  title: string;
  standfirst: string | null;
  metaDescription: string | null;
  category: string;
  authorName: string;
  eventDateUtc: string;
  eventLabel: string;
  publishedAtUtc: string | null;
  publishedLabel: string | null;
  updatedAtUtc: string;
  placeLabel: string | null;
  heroImage: ImageDto | null;
  heroImageId: string | null;
  heroImageCredit: string | null;
  heroImageIsIllustration: boolean;
  blocks: NewsArticleBlockViewModel[];
  sources: NewsArticleSource[];
  linkedParks: NewsLinkedParkViewModel[];
  linkedParkItems: NewsLinkedParkViewModel[];
  languageSlugs: NewsArticleLanguageSlug[];
}
