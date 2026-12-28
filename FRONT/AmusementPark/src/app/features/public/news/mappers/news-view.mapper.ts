import { HomeLatestArticleCardModel } from '@app/models/home/home-latest-article-card.model';
import { NewsArticle, NewsArticleBlock, NewsArticlePlace, NewsArticleSummary } from '@app/models/news/news.models';
import { Park } from '@app/models/parks/park';
import { ParkItem } from '@app/models/parks/park-item';
import { resolveLocalizedValue, stripHtml } from '@shared/utils/localization';
import { buildPublicParkItemRouteCommands, buildPublicParkRouteCommands } from '@shared/utils/routing/public-detail-route.helpers';
import {
  NewsArticleLanguageSlug,
  NewsArticlePageViewModel,
  NewsCardViewModel,
  NewsLinkedParkViewModel
} from '../models/news-view.model';

export function mapNewsSummaryToCard(summary: NewsArticleSummary, language: string): NewsCardViewModel {
  const slug: string | null = normalizeOptional(resolveLocalizedValue(summary.slugs, language) ?? null);

  return {
    id: summary.id,
    title: stripHtml(resolveLocalizedValue(summary.titles, language) ?? null) ?? '',
    standfirst: stripHtml(resolveLocalizedValue(summary.standfirsts, language) ?? null),
    category: summary.category,
    publishedAtUtc: summary.publishedAtUtc,
    publishedLabel: formatDateLabel(summary.publishedAtUtc, language),
    eventDateUtc: summary.eventDateUtc,
    placeLabel: buildPlaceLabel(summary.place),
    heroImageId: summary.heroImage?.id ?? null,
    slug,
    detailLink: slug ? ['/', language, 'actualites', slug] : null
  };
}

const CARD_TONES: readonly HomeLatestArticleCardModel['tone'][] = ['sky', 'purple', 'primary'];

/**
 * Carte partagée (accueil et fil d'actualité) pour un article
 * d'actualité autonome : le lien pointe vers /{langue}/actualites/{slug}.
 */
export function mapNewsSummaryToHomeCard(
  summary: NewsArticleSummary,
  language: string,
  index: number
): HomeLatestArticleCardModel {
  const card: NewsCardViewModel = mapNewsSummaryToCard(summary, language);

  return {
    id: card.id,
    title: card.title,
    description: card.standfirst,
    contextLabel: card.placeLabel,
    mainImageId: card.heroImageId,
    detailLink: card.detailLink,
    tone: CARD_TONES[index % CARD_TONES.length]
  };
}

export function mapNewsArticleToPage(article: NewsArticle, language: string): NewsArticlePageViewModel {
  const slug: string = normalizeOptional(resolveLocalizedValue(article.slugs, language) ?? null) ?? '';
  const languageSlugs: NewsArticleLanguageSlug[] = article.slugs
    .filter((entry) => (resolveLocalizedValue(article.titles, entry.languageCode) ?? '').trim().length > 0)
    .map((entry) => ({ language: entry.languageCode, slug: entry.value }));

  return {
    id: article.id,
    slug,
    title: stripHtml(resolveLocalizedValue(article.titles, language) ?? null) ?? '',
    standfirst: stripHtml(resolveLocalizedValue(article.standfirsts, language) ?? null),
    metaDescription: stripHtml(resolveLocalizedValue(article.metaDescriptions, language) ?? null),
    category: article.category,
    authorName: article.authorName,
    eventDateUtc: article.eventDateUtc,
    eventLabel: formatDateLabel(article.eventDateUtc, language) ?? '',
    publishedAtUtc: article.publishedAtUtc,
    publishedLabel: formatDateLabel(article.publishedAtUtc, language),
    updatedAtUtc: article.updatedAtUtc,
    placeLabel: buildPlaceLabel(article.place),
    heroImage: article.heroImage,
    heroImageId: article.heroImage?.id ?? null,
    heroImageCredit: article.heroImageCredit,
    heroImageIsIllustration: article.heroImageIsIllustration,
    blocks: [...article.blocks]
      .sort((left: NewsArticleBlock, right: NewsArticleBlock) => left.sortOrder - right.sortOrder)
      .map((block: NewsArticleBlock) => ({
        id: block.id,
        type: block.type,
        headingLevel: block.headingLevel ?? 2,
        text: resolveLocalizedValue(block.texts, language) ?? '',
        imageId: block.imageId
      })),
    sources: article.sources,
    linkedParks: article.linkedParks.map((park: Park) => ({
      id: park.id ?? '',
      name: park.name ?? '',
      detailLink: buildPublicParkRouteCommands({ language, parkId: park.id, parkName: park.name })
    })),
    linkedParkItems: article.linkedParkItems.map((item: ParkItem) => ({
      id: item.id ?? '',
      name: item.name ?? '',
      detailLink: buildPublicParkItemRouteCommands({
        language,
        parkId: item.parkId,
        parkName: article.linkedParks.find((park: Park) => park.id === item.parkId)?.name ?? null,
        itemId: item.id,
        itemName: item.name
      })
    })),
    languageSlugs
  };
}

export function buildPlaceLabel(place: NewsArticlePlace | null): string | null {
  if (!place) {
    return null;
  }

  const parts: string[] = [place.name, place.city, place.country]
    .map((value: string) => value?.trim() ?? '')
    .filter((value: string) => value.length > 0);

  return parts.length > 0 ? parts.join(', ') : null;
}

export function formatDateLabel(value: string | null | undefined, language: string): string | null {
  if (!value) {
    return null;
  }

  const date: Date = new Date(value);
  if (Number.isNaN(date.getTime())) {
    return null;
  }

  try {
    return new Intl.DateTimeFormat(language, { dateStyle: 'long' }).format(date);
  } catch {
    return new Intl.DateTimeFormat('en', { dateStyle: 'long' }).format(date);
  }
}

function normalizeOptional(value: string | null | undefined): string | null {
  const normalized: string = value?.trim() ?? '';
  return normalized.length > 0 ? normalized : null;
}
