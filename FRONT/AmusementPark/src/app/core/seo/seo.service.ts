import { DOCUMENT } from '@angular/common';
import { Inject, Injectable } from '@angular/core';
import { Meta, Title } from '@angular/platform-browser';

import { Park } from '@app/models/parks/park';
import { ParkOpeningHoursTimeRange, ParkOpeningHoursWeeklyRule } from '@app/models/parks/park-opening-hours';
import { ParkStatus } from '@app/models/parks/park-status';
import { ParkItem } from '@app/models/parks/park-item';
import { StandaloneAttraction } from '@app/models/standalone-attractions/standalone-attraction';
import { TechnicalContentBlock, TechnicalPage } from '@app/models/technical-pages/technical-page';
import { VideoDto } from '@app/models/videos/video-dto';
import { ParkDetailViewModel } from '@features/public/parks/models/park-detail-view.model';
import { ParkReferenceDetailViewModel, ParkReferenceKind } from '@features/public/parks/models/park-reference-detail-view.model';
import { ParkItemDetailViewModel } from '@features/public/park-items/models/park-item-detail-view.model';
import {
  HistoryArticlePageViewModel,
  HistoryTimelineEventViewModel,
  HistoryTimelinePageViewModel
} from '@features/public/history/models/history-view.model';
import { NewsArticlePageViewModel } from '@features/public/news/models/news-view.model';
import { CommentThread } from '@app/models/comments/comment.models';
import { environment } from '../../../environments/environment';
import { SOCIAL_PREVIEW_PATH_VERSION } from '@shared/utils/images/social-preview-image.constants';
import { resolveLocalizedText, stripHtml } from '@shared/utils/localization/localized-text.helpers';
import { CanonicalUrlService } from './canonical-url.service';
import { HreflangService } from './hreflang.service';
import { JsonLdService } from './json-ld.service';
import { buildCanonicalVideoRouteRedirectPath } from './legacy-video-route.helpers';
import { SeoAlternateLink, SeoRouteData } from './models/seo-route-data.model';
import { SEO_DEFAULT_LANGUAGE, SEO_LANGUAGES, SeoLanguageDefinition } from './seo-languages';
import {
  MINIMUM_INDEXABLE_COLLECTION_ENTRIES,
  ParkItemSeoValueSignals,
  isCollectionIndexable,
  isCommentThreadIndexable,
  isParkImageGalleryPageIndexable,
  isParkItemImageGalleryPageIndexable,
  isParkItemListPageIndexable,
  isParkMapPageIndexable,
  isParkOpeningHoursIndexable,
  isParkZoneIndexable,
  isParkZoneListIndexable,
  isWeatherForecastIndexable,
  resolveIndexableHistoryTimelineLanguages,
  resolveIndexableParkItemLanguages,
  resolveIndexableParkZoneLanguages,
  resolveIndexableParkZoneListLanguages,
  resolveIndexableReferenceLanguages
} from './seo-page-value-policy';
import { SeoRoutePolicyService } from './seo-route-policy.service';
import { normalizeSeoDescription, normalizeSeoText, truncateSeoText } from './seo-text.utils';
import { buildPublicSitemapCanonicalUrl, resolvePublicSitemapSeoCopy } from './public-sitemap-seo.helpers';
import { PublicDirectoryKind, buildPublicDirectoryPagePath, resolvePublicDirectoryLocation } from '@shared/utils/routing/public-directory-location';
import { resolveSlugRedirectPath } from '@shared/utils/routing/public-slug-redirect.helpers';
import { extractSignificantQueryString } from '@shared/utils/routing/public-tracking-query-params';
import { SsrRedirectService } from '../ssr/ssr-redirect.service';
import { resolvePaginationLabels } from '@shared/utils/pagination/pagination-labels';
import { ParkItemSchemaType, resolveParkItemSchemaType } from './park-item-schema-type';

interface StaticSeoCopy {
  title: string;
  description: string;
}

interface TechnicalPageSeoCopy {
  title: (pageTitle: string) => string;
  description: (pageTitle: string) => string;
}

interface SocialImageMetadata {
  url: string;
  width: number | null;
  height: number | null;
  contentType: string | null;
}

interface ParkImagesSeoCopy {
  titlePrefix: string;
  parkFallback: string;
  description: (parkName: string, locationLabel: string, totalImages: number) => string;
}

interface ParkItemImagesSeoCopy {
  titlePrefix: string;
  itemFallback: string;
  description: (itemName: string, parkName: string, locationLabel: string, totalImages: number) => string;
}

interface ParkVideosSeoCopy {
  titlePrefix: string;
  parkFallback: string;
  description: (parkName: string, locationLabel: string, totalVideos: number) => string;
}

interface ParkItemVideosSeoCopy {
  titlePrefix: string;
  itemFallback: string;
  description: (itemName: string, parkName: string, locationLabel: string, totalVideos: number) => string;
}

interface CommentsSeoCopy {
  title: (targetName: string) => string;
  description: (targetName: string, commentCount: number) => string;
  breadcrumbLabel: string;
}

interface ParkMapSeoCopy {
  titlePrefix: string;
  interactiveTitlePrefix: string;
  officialTitlePrefix: string;
  parkFallback: string;
  description: (parkName: string, locationLabel: string) => string;
  interactiveDescription: (parkName: string, locationLabel: string) => string;
  officialDescription: (parkName: string, locationLabel: string) => string;
}

interface ParkItemsSeoCopy {
  parkFallback: string;
  breadcrumbLabel: string;
  title: (parkName: string) => string;
  shortTitle: (parkName: string) => string;
  description: (parkName: string, totalItems: number) => string;
}

interface ParkWeatherSeoCopy {
  parkFallback: string;
  breadcrumbLabel: string;
  title: (parkName: string, totalDays: number) => string;
  description: (parkName: string, totalDays: number) => string;
  todaySentence: (minLabel: string, maxLabel: string) => string;
}

interface ParkOpeningHoursSeoCopy {
  parkFallback: string;
  breadcrumbLabel: string;
  title: (parkName: string) => string;
  description: (parkName: string, totalDays: number) => string;
  nextOpeningSentence: (dateLabel: string, timeRangeLabel: string | null) => string;
}

interface ParkPricingSeoCopy {
  parkFallback: string;
  breadcrumbLabel: string;
  title: (parkName: string) => string;
  description: (parkName: string) => string;
  fromPriceSentence: (priceLabel: string) => string;
  annualPassSentence: string;
  parkingSentence: string;
}

export interface ParkWeatherSeoSummary {
  todayMinCelsius: number | null;
  todayMaxCelsius: number | null;
}

export interface ParkOpeningHoursSeoSummary {
  nextOpenLocalDate: string | null;
  nextOpenOpensAt: string | null;
  nextOpenClosesAt: string | null;
}

export interface ParkPricingSeoSummary {
  lowestAdmissionAmount: number | null;
  currencyCode: string | null;
  annualPassCount: number;
  parkingOfferCount: number;
}

export interface ParksDirectorySeoStats {
  totalParks: number;
  countryCount: number;
}

interface ParksDirectorySeoCopy {
  coverageDescription: (parkCount: number, countryCount: number) => string;
}

interface HistorySeoCopy {
  timelineTitle: (title: string) => string;
  articleTitle: (title: string) => string;
  breadcrumbLabel: (ownerName: string) => string;
  timelineDescription: (ownerName: string) => string;
  articleDescription: (ownerName: string, dateLabel: string) => string;
}

interface NewsSeoCopy {
  homeLabel: string;
  listLabel: string;
}

const NEWS_SEO_COPY: Record<string, NewsSeoCopy> = {
  fr: { homeLabel: 'Accueil', listLabel: 'Actualités' },
  en: { homeLabel: 'Home', listLabel: 'News' },
  de: { homeLabel: 'Startseite', listLabel: 'Aktuelles' },
  nl: { homeLabel: 'Home', listLabel: 'Nieuws' },
  it: { homeLabel: 'Home', listLabel: 'Notizie' },
  es: { homeLabel: 'Inicio', listLabel: 'Noticias' },
  pl: { homeLabel: 'Strona główna', listLabel: 'Aktualności' },
  pt: { homeLabel: 'Início', listLabel: 'Notícias' }
};

interface ParkZonesSeoCopy {
  parkFallback: string;
  breadcrumbLabel: string;
  title: (parkName: string) => string;
  description: (parkName: string, zoneCount: number, totalItems: number) => string;
}

interface ParkZoneSeoCopy {
  parkFallback: string;
  zoneFallback: string;
  title: (zoneName: string, parkName: string) => string;
  description: (zoneName: string, parkName: string, totalItems: number) => string;
}

interface ParkReferenceSeoCopy {
  title: (referenceName: string, kindLabel: string) => string;
  description: (referenceName: string, kindLabel: string, legalName: string | null, attractionCount: number) => string;
  breadcrumbLabel: string;
  kindLabels: Record<ParkReferenceKind, string>;
}

interface ParkDetailSeoCopy {
  title: (parkName: string, locationLabel: string) => string;
  intentionsTitle: (parkName: string, locationLabel: string, intentionsLabel: string) => string;
  description: (parkName: string, locationLabel: string, intentionsLabel: string | null) => string;
}

type ParkDetailIntentionKey = 'openingHours' | 'pricing' | 'weather';

interface ParkDetailIntentionsCopy {
  openingHours: string;
  pricing: string;
  weather: string;
  conjunction: string;
}

type ParkUnavailableFeature = 'weather' | 'openingHours' | 'pricing';

interface ParkUnavailableFeatureSeoCopy {
  weatherTitle: (parkName: string) => string;
  weatherDescription: (parkName: string, statusLabel: string) => string;
  openingHoursTitle: (parkName: string) => string;
  openingHoursDescription: (parkName: string, statusLabel: string) => string;
  pricingTitle: (parkName: string) => string;
  pricingDescription: (parkName: string, statusLabel: string) => string;
}

type NonOperatingParkStatus = Exclude<ParkStatus, 'Operating'>;

interface ParkLifecycleSeoCopy {
  statusLabels: Record<NonOperatingParkStatus, string>;
  title: (parkName: string, locationLabel: string, statusLabel: string) => string;
  description: (parkName: string, locationLabel: string, statusLabel: string) => string;
}

interface ParkItemDetailSeoCopy {
  parkContextPrefix: string;
  title: (itemName: string, parkLabel: string) => string;
  description: (itemName: string, parkLabel: string, specSummary: string) => string;
}

interface StandaloneAttractionSeoCopy {
  fallbackName: string;
  title: (attractionName: string, locationLabel: string) => string;
  description: (attractionName: string, locationLabel: string) => string;
}

interface VideoDetailSeoCopy {
  parkFallback: string;
  itemFallback: string;
  videoFallback: string;
  parkTitle: (videoTitle: string, parkName: string) => string;
  itemTitle: (videoTitle: string, itemName: string, parkName: string) => string;
  parkDescription: (videoTitle: string, parkName: string) => string;
  itemDescription: (videoTitle: string, itemName: string, parkName: string) => string;
}

interface RegionDisplayNames {
  of(code: string): string | undefined;
}

interface IntlWithDisplayNames {
  DisplayNames?: new (locales: string[], options: { type: 'region' }) => RegionDisplayNames;
}

const SITE_NAME: string = 'Amusement Parks Fun';
const DEFAULT_DESCRIPTION: string = 'Explore amusement parks worldwide with Amusement Parks Fun: opening hours, prices, weather, photos, attractions and practical guides to plan your visit.';
const LANGUAGE_ENTRY_TITLE: string = 'Choose your language · Choisis ta langue — Amusement Parks Fun';
const LANGUAGE_ENTRY_DESCRIPTION: string = 'Choose your preferred language to explore Amusement Parks Fun in English, français, español, Deutsch, italiano, polski, Nederlands or português.';
const DEFAULT_SOCIAL_IMAGE_PATH: string = '/assets/general-icon/logo-amusementpark.png';
const DEFAULT_SOCIAL_IMAGE_WIDTH: number = 1024;
const DEFAULT_SOCIAL_IMAGE_HEIGHT: number = 1024;
const COMMENTS_SEO_COPY: Record<string, CommentsSeoCopy> = {
  fr: {
    title: (targetName: string): string => `Commentaires et avis sur ${targetName}`,
    description: (targetName: string, commentCount: number): string =>
      `Découvre ${commentCount} commentaire${commentCount > 1 ? 's' : ''} éditorial${commentCount > 1 ? 'aux' : ''} sur ${targetName}, dont l’avis officiel d’Amusement Parks Fun lorsqu’il est disponible.`,
    breadcrumbLabel: 'Commentaires'
  },
  en: {
    title: (targetName: string): string => `Comments and reviews of ${targetName}`,
    description: (targetName: string, commentCount: number): string =>
      `Read ${commentCount} editorial comment${commentCount === 1 ? '' : 's'} about ${targetName}, including the official Amusement Parks Fun review when available.`,
    breadcrumbLabel: 'Comments'
  },
  de: {
    title: (targetName: string): string => `Kommentare und Meinungen zu ${targetName}`,
    description: (targetName: string, commentCount: number): string =>
      `Entdecke ${commentCount} redaktionelle Kommentare zu ${targetName}, einschließlich der offiziellen Meinung von Amusement Parks Fun, wenn sie verfügbar ist.`,
    breadcrumbLabel: 'Kommentare'
  },
  nl: {
    title: (targetName: string): string => `Reacties en beoordelingen over ${targetName}`,
    description: (targetName: string, commentCount: number): string =>
      `Lees ${commentCount} redactionele reacties over ${targetName}, inclusief het officiële oordeel van Amusement Parks Fun wanneer dit beschikbaar is.`,
    breadcrumbLabel: 'Reacties'
  },
  it: {
    title: (targetName: string): string => `Commenti e opinioni su ${targetName}`,
    description: (targetName: string, commentCount: number): string =>
      `Scopri ${commentCount} commenti editoriali su ${targetName}, compreso il parere ufficiale di Amusement Parks Fun quando disponibile.`,
    breadcrumbLabel: 'Commenti'
  },
  es: {
    title: (targetName: string): string => `Comentarios y opiniones sobre ${targetName}`,
    description: (targetName: string, commentCount: number): string =>
      `Descubre ${commentCount} comentarios editoriales sobre ${targetName}, incluida la opinión oficial de Amusement Parks Fun cuando esté disponible.`,
    breadcrumbLabel: 'Comentarios'
  },
  pl: {
    title: (targetName: string): string => `Komentarze i opinie o ${targetName}`,
    description: (targetName: string, commentCount: number): string =>
      `Poznaj ${commentCount} komentarzy redakcyjnych o ${targetName}, w tym oficjalną opinię Amusement Parks Fun, gdy jest dostępna.`,
    breadcrumbLabel: 'Komentarze'
  },
  pt: {
    title: (targetName: string): string => `Comentários e opiniões sobre ${targetName}`,
    description: (targetName: string, commentCount: number): string =>
      `Descobre ${commentCount} comentários editoriais sobre ${targetName}, incluindo a opinião oficial da Amusement Parks Fun quando disponível.`,
    breadcrumbLabel: 'Comentários'
  }
};
const RESPONSIVE_IMAGE_VERSION: string = '3';
const FRENCH_A_COUNTRY_CODES: ReadonlySet<string> = new Set<string>([
  'BH', 'CU', 'CY', 'DJ', 'KN', 'LC', 'MG', 'MC', 'MT', 'MU', 'NR', 'OM', 'SG', 'SM',
  'ST', 'TT', 'TW', 'VC'
]);
const FRENCH_A_L_COUNTRY_CODES: ReadonlySet<string> = new Set<string>([
  'VA'
]);
const FRENCH_A_LA_COUNTRY_CODES: ReadonlySet<string> = new Set<string>([
  'BB'
]);
const FRENCH_AU_COUNTRY_CODES: ReadonlySet<string> = new Set<string>([
  'BD', 'BJ', 'BT', 'BW', 'BR', 'BN', 'BF', 'BI', 'BZ', 'KH', 'CM', 'CA', 'CV', 'CL',
  'CG', 'CD', 'CR', 'DK', 'EH', 'GA', 'GH', 'GT', 'GY', 'HN', 'JP', 'KZ', 'KE', 'KG', 'KW',
  'XK', 'LA', 'LS', 'LB', 'LR', 'LI', 'LU', 'MW', 'ML', 'MA', 'MX', 'ME', 'MZ', 'MM', 'NP',
  'NI', 'NE', 'NG', 'PK', 'PA', 'PY', 'PE', 'PT', 'QA', 'GB', 'RW', 'SV', 'SN', 'SD', 'SS',
  'LK', 'SR', 'TJ', 'TD', 'TG', 'TL', 'TM', 'VU', 'VE', 'VN', 'YE', 'ZW'
]);
const FRENCH_AUX_COUNTRY_CODES: ReadonlySet<string> = new Set<string>([
  'BS', 'KM', 'US', 'FJ', 'KI', 'MV', 'MH', 'NL', 'PW', 'PH', 'SB', 'SC', 'TO', 'TV', 'AE',
  'WS'
]);

const HISTORY_SEO_COPY: Record<string, HistorySeoCopy> = {
  fr: {
    timelineTitle: (title: string): string => title,
    articleTitle: (title: string): string => `Article : ${title}`,
    breadcrumbLabel: (ownerName: string): string => `Histoire de ${ownerName}`,
    timelineDescription: (ownerName: string): string => `Explore les dates clés, changements, incidents et grands jalons de ${ownerName}.`,
    articleDescription: (ownerName: string, dateLabel: string): string => `Article sur ${ownerName}, autour de ${dateLabel}.`
  },
  en: {
    timelineTitle: (title: string): string => title,
    articleTitle: (title: string): string => `Article: ${title}`,
    breadcrumbLabel: (ownerName: string): string => `${ownerName} history`,
    timelineDescription: (ownerName: string): string => `Explore key dates, changes, incidents and major milestones for ${ownerName}.`,
    articleDescription: (ownerName: string, dateLabel: string): string => `Article about ${ownerName}, around ${dateLabel}.`
  },
  de: {
    timelineTitle: (title: string): string => title,
    articleTitle: (title: string): string => `Artikel: ${title}`,
    breadcrumbLabel: (ownerName: string): string => `Geschichte von ${ownerName}`,
    timelineDescription: (ownerName: string): string => `Entdecke die Schlüsseldaten, Änderungen, Vorfälle und großen Meilensteine von ${ownerName}.`,
    articleDescription: (ownerName: string, dateLabel: string): string => `Artikel über ${ownerName}, rund um ${dateLabel}.`
  },
  nl: {
    timelineTitle: (title: string): string => title,
    articleTitle: (title: string): string => `Artikelpagina: ${title}`,
    breadcrumbLabel: (ownerName: string): string => `Geschiedenis van ${ownerName}`,
    timelineDescription: (ownerName: string): string => `Ontdek de sleuteldatums, veranderingen, incidenten en grote mijlpalen van ${ownerName}.`,
    articleDescription: (ownerName: string, dateLabel: string): string => `Artikel over ${ownerName}, rond ${dateLabel}.`
  },
  it: {
    timelineTitle: (title: string): string => title,
    articleTitle: (title: string): string => `Articolo: ${title}`,
    breadcrumbLabel: (ownerName: string): string => `Storia di ${ownerName}`,
    timelineDescription: (ownerName: string): string => `Esplora le date chiave, i cambiamenti, gli incidenti e le grandi tappe di ${ownerName}.`,
    articleDescription: (ownerName: string, dateLabel: string): string => `Articolo su ${ownerName}, intorno al ${dateLabel}.`
  },
  es: {
    timelineTitle: (title: string): string => title,
    articleTitle: (title: string): string => `Artículo: ${title}`,
    breadcrumbLabel: (ownerName: string): string => `Historia de ${ownerName}`,
    timelineDescription: (ownerName: string): string => `Explora las fechas clave, cambios, incidentes y grandes hitos de ${ownerName}.`,
    articleDescription: (ownerName: string, dateLabel: string): string => `Artículo sobre ${ownerName}, alrededor de ${dateLabel}.`
  },
  pl: {
    timelineTitle: (title: string): string => title,
    articleTitle: (title: string): string => `Artykuł: ${title}`,
    breadcrumbLabel: (ownerName: string): string => `Historia ${ownerName}`,
    timelineDescription: (ownerName: string): string => `Poznaj kluczowe daty, zmiany, incydenty i najważniejsze punkty historii ${ownerName}.`,
    articleDescription: (ownerName: string, dateLabel: string): string => `Artykuł o ${ownerName}, w okolicach daty ${dateLabel}.`
  },
  pt: {
    timelineTitle: (title: string): string => title,
    articleTitle: (title: string): string => `Artigo: ${title}`,
    breadcrumbLabel: (ownerName: string): string => `História de ${ownerName}`,
    timelineDescription: (ownerName: string): string => `Explora as datas-chave, mudanças, incidentes e grandes marcos de ${ownerName}.`,
    articleDescription: (ownerName: string, dateLabel: string): string => `Artigo sobre ${ownerName}, por volta de ${dateLabel}.`
  }
};

const TECHNICAL_PAGE_SEO_COPY: Record<string, TechnicalPageSeoCopy> = {
  en: {
    title: (pageTitle: string): string => `Technical guide: ${pageTitle}`,
    description: (pageTitle: string): string => `Understand ${pageTitle}: role, vocabulary and technical context for amusement park attractions.`
  },
  fr: {
    title: (pageTitle: string): string => `Dossier technique : ${pageTitle}`,
    description: (pageTitle: string): string => `Comprends ${pageTitle} : rôle, vocabulaire et contexte technique dans les attractions.`
  },
  es: {
    title: (pageTitle: string): string => `Guía técnica: ${pageTitle}`,
    description: (pageTitle: string): string => `Entiende ${pageTitle}: función, vocabulario y contexto técnico en las atracciones.`
  },
  de: {
    title: (pageTitle: string): string => `Technik-Guide: ${pageTitle}`,
    description: (pageTitle: string): string => `Verstehe ${pageTitle}: Rolle, Begriffe und technischen Kontext bei Attraktionen.`
  },
  it: {
    title: (pageTitle: string): string => `Guida tecnica: ${pageTitle}`,
    description: (pageTitle: string): string => `Capisci ${pageTitle}: ruolo, vocabolario e contesto tecnico nelle attrazioni.`
  },
  pl: {
    title: (pageTitle: string): string => `Przewodnik techniczny: ${pageTitle}`,
    description: (pageTitle: string): string => `Poznaj ${pageTitle}: rolę, słownictwo i kontekst techniczny atrakcji.`
  },
  nl: {
    title: (pageTitle: string): string => `Technische gids: ${pageTitle}`,
    description: (pageTitle: string): string => `Begrijp ${pageTitle}: rol, woordenschat en technische context bij attracties.`
  },
  pt: {
    title: (pageTitle: string): string => `Guia técnico: ${pageTitle}`,
    description: (pageTitle: string): string => `Compreende ${pageTitle}: função, vocabulário e contexto técnico nas atrações.`
  }
};

const PARK_IMAGES_SEO_COPY: Record<string, ParkImagesSeoCopy> = {
  en: {
    titlePrefix: 'Images of',
    parkFallback: 'this park',
    description: (parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} published photos` : 'published photos';
      return `Browse ${countLabel} of ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}.`;
    }
  },
  fr: {
    titlePrefix: 'Images de',
    parkFallback: 'ce parc',
    description: (parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} photos publiées` : 'les photos publiées';
      return `Découvre ${countLabel} de ${parkName}${locationLabel ? ` à ${locationLabel}` : ''}.`;
    }
  },
  es: {
    titlePrefix: 'Imágenes de',
    parkFallback: 'este parque',
    description: (parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} fotos publicadas` : 'las fotos publicadas';
      return `Consulta ${countLabel} de ${parkName}${locationLabel ? ` en ${locationLabel}` : ''}.`;
    }
  },
  de: {
    titlePrefix: 'Bilder von',
    parkFallback: 'diesem Park',
    description: (parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} veröffentlichte Fotos` : 'die veröffentlichten Fotos';
      return `Entdecke ${countLabel} von ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}.`;
    }
  },
  it: {
    titlePrefix: 'Immagini di',
    parkFallback: 'questo parco',
    description: (parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} foto pubblicate` : 'le foto pubblicate';
      return `Scopri ${countLabel} di ${parkName}${locationLabel ? ` a ${locationLabel}` : ''}.`;
    }
  },
  nl: {
    titlePrefix: 'Afbeeldingen van',
    parkFallback: 'dit park',
    description: (parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} gepubliceerde foto's` : `de gepubliceerde foto's`;
      return `Bekijk ${countLabel} van ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}.`;
    }
  },
  pl: {
    titlePrefix: 'Zdjęcia',
    parkFallback: 'tego parku',
    description: (parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} opublikowanych zdjęć` : 'opublikowane zdjęcia';
      return `Zobacz ${countLabel} parku ${parkName}${locationLabel ? ` w ${locationLabel}` : ''}.`;
    }
  },
  pt: {
    titlePrefix: 'Imagens de',
    parkFallback: 'este parque',
    description: (parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} fotos publicadas` : 'as fotos publicadas';
      return `Explore ${countLabel} de ${parkName}${locationLabel ? ` em ${locationLabel}` : ''}.`;
    }
  }
};

const PARK_ITEM_IMAGES_SEO_COPY: Record<string, ParkItemImagesSeoCopy> = {
  en: {
    titlePrefix: 'Images of',
    itemFallback: 'this item',
    description: (itemName: string, parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} published photos` : 'published photos';
      return `Browse ${countLabel} of ${itemName}${parkName ? ` at ${parkName}` : ''}${locationLabel ? ` in ${locationLabel}` : ''}.`;
    }
  },
  fr: {
    titlePrefix: 'Images de',
    itemFallback: 'cet élément',
    description: (itemName: string, parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} photos publiées` : 'les photos publiées';
      return `Découvre ${countLabel} de ${itemName}${parkName ? ` à ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  es: {
    titlePrefix: 'Imágenes de',
    itemFallback: 'este elemento',
    description: (itemName: string, parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} fotos publicadas` : 'las fotos publicadas';
      return `Consulta ${countLabel} de ${itemName}${parkName ? ` en ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  de: {
    titlePrefix: 'Bilder von',
    itemFallback: 'diesem Element',
    description: (itemName: string, parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} veröffentlichte Fotos` : 'die veröffentlichten Fotos';
      return `Entdecke ${countLabel} von ${itemName}${parkName ? ` in ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  it: {
    titlePrefix: 'Immagini di',
    itemFallback: 'questo elemento',
    description: (itemName: string, parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} foto pubblicate` : 'le foto pubblicate';
      return `Scopri ${countLabel} di ${itemName}${parkName ? ` a ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  nl: {
    titlePrefix: 'Afbeeldingen van',
    itemFallback: 'dit onderdeel',
    description: (itemName: string, parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} gepubliceerde foto's` : `de gepubliceerde foto's`;
      return `Bekijk ${countLabel} van ${itemName}${parkName ? ` in ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  pl: {
    titlePrefix: 'Zdjęcia',
    itemFallback: 'tego elementu',
    description: (itemName: string, parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} opublikowanych zdjęć` : 'opublikowane zdjęcia';
      return `Zobacz ${countLabel} elementu ${itemName}${parkName ? ` w ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  pt: {
    titlePrefix: 'Imagens de',
    itemFallback: 'este elemento',
    description: (itemName: string, parkName: string, locationLabel: string, totalImages: number): string => {
      const countLabel: string = totalImages > 0 ? `${totalImages} fotos publicadas` : 'as fotos publicadas';
      return `Explore ${countLabel} de ${itemName}${parkName ? ` em ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  }
};

const PARK_VIDEOS_SEO_COPY: Record<string, ParkVideosSeoCopy> = {
  en: {
    titlePrefix: 'Videos of',
    parkFallback: 'this park',
    description: (parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} published videos` : 'published videos';
      return `Watch ${countLabel} of ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}: onrides, offrides, official videos and creator content.`;
    }
  },
  fr: {
    titlePrefix: 'Vidéos de',
    parkFallback: 'ce parc',
    description: (parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} vidéos publiées` : 'les vidéos publiées';
      return `Regarde ${countLabel} de ${parkName}${locationLabel ? ` à ${locationLabel}` : ''} : onrides, offrides, vidéos officielles et contenus créateurs.`;
    }
  },
  es: {
    titlePrefix: 'Vídeos de',
    parkFallback: 'este parque',
    description: (parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} vídeos publicados` : 'los vídeos publicados';
      return `Mira ${countLabel} de ${parkName}${locationLabel ? ` en ${locationLabel}` : ''}: onrides, offrides, vídeos oficiales y contenido de creadores.`;
    }
  },
  de: {
    titlePrefix: 'Videos von',
    parkFallback: 'diesem Park',
    description: (parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} veröffentlichte Videos` : 'die veröffentlichten Videos';
      return `Sieh dir ${countLabel} von ${parkName}${locationLabel ? ` in ${locationLabel}` : ''} an: Onrides, Offrides, offizielle Videos und Creator-Inhalte.`;
    }
  },
  it: {
    titlePrefix: 'Video di',
    parkFallback: 'questo parco',
    description: (parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} video pubblicati` : 'i video pubblicati';
      return `Guarda ${countLabel} di ${parkName}${locationLabel ? ` a ${locationLabel}` : ''}: onride, offride, video ufficiali e contenuti dei creator.`;
    }
  },
  nl: {
    titlePrefix: "Video's van",
    parkFallback: 'dit park',
    description: (parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} gepubliceerde video's` : "de gepubliceerde video's";
      return `Bekijk ${countLabel} van ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}: onrides, offrides, officiële video's en creatorcontent.`;
    }
  },
  pl: {
    titlePrefix: 'Filmy z',
    parkFallback: 'tego parku',
    description: (parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} opublikowanych filmów` : 'opublikowane filmy';
      return `Oglądaj ${countLabel} z ${parkName}${locationLabel ? ` w ${locationLabel}` : ''}: onride’y, offride’y, filmy oficjalne i treści twórców.`;
    }
  },
  pt: {
    titlePrefix: 'Vídeos sobre',
    parkFallback: 'este parque',
    description: (parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} vídeos publicados` : 'os vídeos publicados';
      return `Vê ${countLabel} de ${parkName}${locationLabel ? ` em ${locationLabel}` : ''}: onrides, offrides, vídeos oficiais e conteúdo de criadores.`;
    }
  }
};

const PARK_ITEM_VIDEOS_SEO_COPY: Record<string, ParkItemVideosSeoCopy> = {
  en: {
    titlePrefix: 'Videos of',
    itemFallback: 'this item',
    description: (itemName: string, parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} published videos` : 'published videos';
      return `Watch ${countLabel} of ${itemName}${parkName ? ` at ${parkName}` : ''}${locationLabel ? ` in ${locationLabel}` : ''}.`;
    }
  },
  fr: {
    titlePrefix: 'Vidéos de',
    itemFallback: 'cet élément',
    description: (itemName: string, parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} vidéos publiées` : 'les vidéos publiées';
      return `Regarde ${countLabel} de ${itemName}${parkName ? ` à ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  es: {
    titlePrefix: 'Vídeos de',
    itemFallback: 'este elemento',
    description: (itemName: string, parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} vídeos publicados` : 'los vídeos publicados';
      return `Mira ${countLabel} de ${itemName}${parkName ? ` en ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  de: {
    titlePrefix: 'Videos von',
    itemFallback: 'diesem Element',
    description: (itemName: string, parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} veröffentlichte Videos` : 'die veröffentlichten Videos';
      return `Sieh dir ${countLabel} von ${itemName}${parkName ? ` in ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''} an.`;
    }
  },
  it: {
    titlePrefix: 'Video di',
    itemFallback: 'questo elemento',
    description: (itemName: string, parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} video pubblicati` : 'i video pubblicati';
      return `Guarda ${countLabel} di ${itemName}${parkName ? ` a ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  nl: {
    titlePrefix: "Video's van",
    itemFallback: 'dit onderdeel',
    description: (itemName: string, parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} gepubliceerde video's` : "de gepubliceerde video's";
      return `Bekijk ${countLabel} van ${itemName}${parkName ? ` in ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  pl: {
    titlePrefix: 'Filmy z',
    itemFallback: 'tego elementu',
    description: (itemName: string, parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} opublikowanych filmów` : 'opublikowane filmy';
      return `Oglądaj ${countLabel} z ${itemName}${parkName ? ` w ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  },
  pt: {
    titlePrefix: 'Vídeos sobre',
    itemFallback: 'este elemento',
    description: (itemName: string, parkName: string, locationLabel: string, totalVideos: number): string => {
      const countLabel: string = totalVideos > 0 ? `${totalVideos} vídeos publicados` : 'os vídeos publicados';
      return `Vê ${countLabel} de ${itemName}${parkName ? ` em ${parkName}` : ''}${locationLabel ? ` (${locationLabel})` : ''}.`;
    }
  }
};


const PARK_MAP_SEO_COPY: Record<string, ParkMapSeoCopy> = {
  en: {
    titlePrefix: 'Map of',
    interactiveTitlePrefix: 'Interactive map of',
    officialTitlePrefix: 'Official maps of',
    parkFallback: 'this park',
    description: (parkName: string, locationLabel: string): string => `Explore geolocated points of interest and available official maps for ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}.`,
    interactiveDescription: (parkName: string, locationLabel: string): string => `Interactive map of ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}.`,
    officialDescription: (parkName: string, locationLabel: string): string => `Browse the official maps of ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}, organized by year.`
  },
  fr: {
    titlePrefix: 'Carte de',
    interactiveTitlePrefix: 'Carte interactive de',
    officialTitlePrefix: 'Plans officiels de',
    parkFallback: 'ce parc',
    description: (parkName: string, locationLabel: string): string => `Explore les points d’intérêt géolocalisés et les plans officiels disponibles de ${parkName}${locationLabel ? ` à ${locationLabel}` : ''}.`,
    interactiveDescription: (parkName: string, locationLabel: string): string => `Carte interactive de ${parkName}${locationLabel ? ` à ${locationLabel}` : ''}.`,
    officialDescription: (parkName: string, locationLabel: string): string => `Consulte les plans officiels de ${parkName}${locationLabel ? ` à ${locationLabel}` : ''}, classés par année.`
  },
  es: {
    titlePrefix: 'Mapa de',
    interactiveTitlePrefix: 'Mapa interactivo de',
    officialTitlePrefix: 'Mapas oficiales de',
    parkFallback: 'este parque',
    description: (parkName: string, locationLabel: string): string => `Explora los puntos de interés geolocalizados y los mapas oficiales disponibles de ${parkName}${locationLabel ? ` en ${locationLabel}` : ''}.`,
    interactiveDescription: (parkName: string, locationLabel: string): string => `Mapa interactivo de ${parkName}${locationLabel ? ` en ${locationLabel}` : ''}.`,
    officialDescription: (parkName: string, locationLabel: string): string => `Consulta los mapas oficiales de ${parkName}${locationLabel ? ` en ${locationLabel}` : ''}, organizados por año.`
  },
  de: {
    titlePrefix: 'Karte von',
    interactiveTitlePrefix: 'Interaktive Karte von',
    officialTitlePrefix: 'Offizielle Parkpläne von',
    parkFallback: 'diesem Park',
    description: (parkName: string, locationLabel: string): string => `Entdecke geolokalisierte Sehenswürdigkeiten und verfügbare offizielle Parkpläne von ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}.`,
    interactiveDescription: (parkName: string, locationLabel: string): string => `Interaktive Karte von ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}.`,
    officialDescription: (parkName: string, locationLabel: string): string => `Sieh dir die offiziellen Parkpläne von ${parkName}${locationLabel ? ` in ${locationLabel}` : ''} nach Jahr an.`
  },
  it: {
    titlePrefix: 'Mappa di',
    interactiveTitlePrefix: 'Mappa interattiva di',
    officialTitlePrefix: 'Mappe ufficiali di',
    parkFallback: 'questo parco',
    description: (parkName: string, locationLabel: string): string => `Esplora i punti di interesse geolocalizzati e le mappe ufficiali disponibili di ${parkName}${locationLabel ? ` a ${locationLabel}` : ''}.`,
    interactiveDescription: (parkName: string, locationLabel: string): string => `Mappa interattiva di ${parkName}${locationLabel ? ` a ${locationLabel}` : ''}.`,
    officialDescription: (parkName: string, locationLabel: string): string => `Consulta le mappe ufficiali di ${parkName}${locationLabel ? ` a ${locationLabel}` : ''}, organizzate per anno.`
  },
  nl: {
    titlePrefix: 'Kaart van',
    interactiveTitlePrefix: 'Interactieve kaart van',
    officialTitlePrefix: 'Officiële parkplattegronden van',
    parkFallback: 'dit park',
    description: (parkName: string, locationLabel: string): string => `Verken de bezienswaardigheden en beschikbare officiële parkplattegronden van ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}.`,
    interactiveDescription: (parkName: string, locationLabel: string): string => `Interactieve kaart van ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}.`,
    officialDescription: (parkName: string, locationLabel: string): string => `Bekijk de officiële parkplattegronden van ${parkName}${locationLabel ? ` in ${locationLabel}` : ''}, gerangschikt per jaar.`
  },
  pl: {
    titlePrefix: 'Mapa',
    interactiveTitlePrefix: 'Interaktywna mapa',
    officialTitlePrefix: 'Oficjalne mapy parku',
    parkFallback: 'tego parku',
    description: (parkName: string, locationLabel: string): string => `Przeglądaj geolokalizowane ciekawe miejsca i dostępne oficjalne mapy parku ${parkName}${locationLabel ? ` w ${locationLabel}` : ''}.`,
    interactiveDescription: (parkName: string, locationLabel: string): string => `Interaktywna mapa parku ${parkName}${locationLabel ? ` w ${locationLabel}` : ''}.`,
    officialDescription: (parkName: string, locationLabel: string): string => `Przeglądaj oficjalne mapy parku ${parkName}${locationLabel ? ` w ${locationLabel}` : ''}, uporządkowane według roku.`
  },
  pt: {
    titlePrefix: 'Mapa de',
    interactiveTitlePrefix: 'Mapa interativo de',
    officialTitlePrefix: 'Mapas oficiais de',
    parkFallback: 'este parque',
    description: (parkName: string, locationLabel: string): string => `Explora os pontos de interesse geolocalizados e os mapas oficiais disponíveis de ${parkName}${locationLabel ? ` em ${locationLabel}` : ''}.`,
    interactiveDescription: (parkName: string, locationLabel: string): string => `Mapa interativo de ${parkName}${locationLabel ? ` em ${locationLabel}` : ''}.`,
    officialDescription: (parkName: string, locationLabel: string): string => `Consulta os mapas oficiais de ${parkName}${locationLabel ? ` em ${locationLabel}` : ''}, organizados por ano.`
  }
};

const PARK_ITEMS_SEO_COPY: Record<string, ParkItemsSeoCopy> = {
  en: {
    parkFallback: 'this park',
    breadcrumbLabel: 'To discover',
    title: (parkName: string): string => `${parkName}: attractions, shows, restaurants and shops`,
    shortTitle: (parkName: string): string => `${parkName}: attractions and shows`,
    description: (parkName: string, totalItems: number): string => totalItems > 0
      ? `${parkName} has ${totalItems} listed points of interest to explore: attractions, shows, restaurants, shops and practical spots.`
      : `Browse attractions, shows, restaurants, shops and practical points of interest at ${parkName}.`
  },
  fr: {
    parkFallback: 'ce parc',
    breadcrumbLabel: 'À découvrir',
    title: (parkName: string): string => `${parkName} : attractions, spectacles, restaurants et boutiques`,
    shortTitle: (parkName: string): string => `${parkName} : attractions et spectacles`,
    description: (parkName: string, totalItems: number): string => totalItems > 0
      ? `Découvre les ${totalItems} points d’intérêt répertoriés de ${parkName} : attractions, spectacles, restaurants, boutiques et points d’intérêt pratiques.`
      : `Découvre les attractions, spectacles, restaurants, boutiques et points d’intérêt pratiques de ${parkName}.`
  },
  es: {
    parkFallback: 'este parque',
    breadcrumbLabel: 'Por descubrir',
    title: (parkName: string): string => `${parkName}: atracciones, espectáculos, restaurantes y tiendas`,
    shortTitle: (parkName: string): string => `${parkName}: atracciones y espectáculos`,
    description: (parkName: string, totalItems: number): string => totalItems > 0
      ? `Explora los ${totalItems} puntos de interés catalogados de ${parkName}: atracciones, espectáculos, restaurantes, tiendas y puntos de interés prácticos.`
      : `Explora atracciones, espectáculos, restaurantes, tiendas y puntos de interés prácticos de ${parkName}.`
  },
  de: {
    parkFallback: 'diesem Park',
    breadcrumbLabel: 'Entdecken',
    title: (parkName: string): string => `${parkName}: Attraktionen, Shows, Restaurants und Shops`,
    shortTitle: (parkName: string): string => `${parkName}: Attraktionen und Shows`,
    description: (parkName: string, totalItems: number): string => totalItems > 0
      ? `Entdecke die ${totalItems} gelisteten Sehenswürdigkeiten in ${parkName}: Attraktionen, Shows, Restaurants, Shops und praktische Sehenswürdigkeiten.`
      : `Entdecke Attraktionen, Shows, Restaurants, Shops und praktische Sehenswürdigkeiten in ${parkName}.`
  },
  it: {
    parkFallback: 'questo parco',
    breadcrumbLabel: 'Da scoprire',
    title: (parkName: string): string => `${parkName}: attrazioni, spettacoli, ristoranti e negozi`,
    shortTitle: (parkName: string): string => `${parkName}: attrazioni e spettacoli`,
    description: (parkName: string, totalItems: number): string => totalItems > 0
      ? `Esplora i ${totalItems} punti di interesse elencati di ${parkName}: attrazioni, spettacoli, ristoranti, negozi e punti di interesse utili.`
      : `Esplora attrazioni, spettacoli, ristoranti, negozi e punti di interesse utili di ${parkName}.`
  },
  nl: {
    parkFallback: 'dit park',
    breadcrumbLabel: 'Te ontdekken',
    title: (parkName: string): string => `${parkName}: attracties, shows, restaurants en winkels`,
    shortTitle: (parkName: string): string => `${parkName}: attracties en shows`,
    description: (parkName: string, totalItems: number): string => totalItems > 0
      ? `Ontdek de ${totalItems} vermelde bezienswaardigheden in ${parkName}: attracties, shows, restaurants, winkels en praktische bezienswaardigheden.`
      : `Ontdek attracties, shows, restaurants, winkels en praktische bezienswaardigheden in ${parkName}.`
  },
  pl: {
    parkFallback: 'tym parku',
    breadcrumbLabel: 'Do odkrycia',
    title: (parkName: string): string => `${parkName}: atrakcje, pokazy, restauracje i sklepy`,
    shortTitle: (parkName: string): string => `${parkName}: atrakcje i pokazy`,
    description: (parkName: string, totalItems: number): string => totalItems > 0
      ? `Odkryj ${totalItems} ciekawych miejsc w ${parkName}: atrakcje, pokazy, restauracje, sklepy i praktyczne ciekawe miejsca.`
      : `Przeglądaj atrakcje, pokazy, restauracje, sklepy i praktyczne ciekawe miejsca w ${parkName}.`
  },
  pt: {
    parkFallback: 'este parque',
    breadcrumbLabel: 'A descobrir',
    title: (parkName: string): string => `${parkName}: atrações, espetáculos, restaurantes e lojas`,
    shortTitle: (parkName: string): string => `${parkName}: atrações e espetáculos`,
    description: (parkName: string, totalItems: number): string => totalItems > 0
      ? `Explora os ${totalItems} pontos de interesse listados de ${parkName}: atrações, espetáculos, restaurantes, lojas e pontos de interesse práticos.`
      : `Explora atrações, espetáculos, restaurantes, lojas e pontos de interesse práticos de ${parkName}.`
  }
};

const PARK_WEATHER_SEO_COPY: Record<string, ParkWeatherSeoCopy> = {
  en: {
    parkFallback: 'this park',
    breadcrumbLabel: '7-day weather',
    title: (parkName: string, totalDays: number): string => totalDays > 0 ? `${parkName}: ${totalDays}-day weather` : `${parkName}: weather`,
    description: (parkName: string, totalDays: number): string => `Check the ${totalDays || 7}-day weather forecast for ${parkName}: daily conditions, temperatures, rain risk and wind.`,
    todaySentence: (minLabel: string, maxLabel: string): string => `Today: ${minLabel} to ${maxLabel}.`
  },
  fr: {
    parkFallback: 'ce parc',
    breadcrumbLabel: 'Météo 7 jours',
    title: (parkName: string, totalDays: number): string => totalDays > 0 ? `${parkName} : météo à ${totalDays} jours` : `${parkName} : météo`,
    description: (parkName: string, totalDays: number): string => `Vérifie la météo de ${parkName} pour ta visite : prévisions à ${totalDays || 7} jours, températures, pluie et vent.`,
    todaySentence: (minLabel: string, maxLabel: string): string => `Aujourd'hui : ${minLabel} à ${maxLabel}.`
  },
  es: {
    parkFallback: 'este parque',
    breadcrumbLabel: 'Tiempo 7 días',
    title: (parkName: string, totalDays: number): string => totalDays > 0 ? `${parkName}: tiempo a ${totalDays} días` : `${parkName}: tiempo`,
    description: (parkName: string, totalDays: number): string => `Consulta el pronóstico del tiempo a ${totalDays || 7} días para ${parkName}: condiciones, temperaturas, lluvia y viento.`,
    todaySentence: (minLabel: string, maxLabel: string): string => `Hoy: de ${minLabel} a ${maxLabel}.`
  },
  de: {
    parkFallback: 'diesem Park',
    breadcrumbLabel: '7-Tage-Wetter',
    title: (parkName: string, totalDays: number): string => totalDays > 0 ? `${parkName}: ${totalDays}-Tage-Wetter` : `${parkName}: Wetter`,
    description: (parkName: string, totalDays: number): string => `Prüfe die ${totalDays || 7}-Tage-Wettervorhersage für ${parkName}: Wetterlage, Temperaturen, Regenrisiko und Wind.`,
    todaySentence: (minLabel: string, maxLabel: string): string => `Heute: ${minLabel} bis ${maxLabel}.`
  },
  it: {
    parkFallback: 'questo parco',
    breadcrumbLabel: 'Meteo 7 giorni',
    title: (parkName: string, totalDays: number): string => totalDays > 0 ? `${parkName}: meteo a ${totalDays} giorni` : `${parkName}: meteo`,
    description: (parkName: string, totalDays: number): string => `Consulta le previsioni meteo a ${totalDays || 7} giorni per ${parkName}: condizioni, temperature, pioggia e vento.`,
    todaySentence: (minLabel: string, maxLabel: string): string => `Oggi: da ${minLabel} a ${maxLabel}.`
  },
  nl: {
    parkFallback: 'dit park',
    breadcrumbLabel: '7-daags weer',
    title: (parkName: string, totalDays: number): string => totalDays > 0 ? `${parkName}: ${totalDays}-daags weer` : `${parkName}: weer`,
    description: (parkName: string, totalDays: number): string => `Bekijk de ${totalDays || 7}-daagse weersverwachting voor ${parkName}: weerbeeld, temperaturen, regen en wind.`,
    todaySentence: (minLabel: string, maxLabel: string): string => `Vandaag: ${minLabel} tot ${maxLabel}.`
  },
  pl: {
    parkFallback: 'tym parku',
    breadcrumbLabel: 'Pogoda 7 dni',
    title: (parkName: string, totalDays: number): string => totalDays > 0 ? `${parkName}: pogoda na ${totalDays} dni` : `${parkName}: pogoda`,
    description: (parkName: string, totalDays: number): string => `Sprawdź prognozę pogody na ${totalDays || 7} dni dla ${parkName}: warunki, temperatury, ryzyko deszczu i wiatr.`,
    todaySentence: (minLabel: string, maxLabel: string): string => `Dziś: od ${minLabel} do ${maxLabel}.`
  },
  pt: {
    parkFallback: 'este parque',
    breadcrumbLabel: 'Meteorologia 7 dias',
    title: (parkName: string, totalDays: number): string => totalDays > 0 ? `${parkName}: meteorologia a ${totalDays} dias` : `${parkName}: meteorologia`,
    description: (parkName: string, totalDays: number): string => `Verifica a meteorologia de ${parkName} antes da tua visita: previsão a ${totalDays || 7} dias, temperaturas, chuva e vento.`,
    todaySentence: (minLabel: string, maxLabel: string): string => `Hoje: de ${minLabel} a ${maxLabel}.`
  }
};

const PARK_OPENING_HOURS_SEO_COPY: Record<string, ParkOpeningHoursSeoCopy> = {
  en: {
    parkFallback: 'this park',
    breadcrumbLabel: 'Opening hours',
    title: (parkName: string): string => `${parkName}: dates and opening hours`,
    description: (parkName: string, totalDays: number): string => `Browse the listed opening dates and hours for ${parkName}${totalDays > 0 ? ` across ${totalDays} days` : ''}, with daily schedules and closure notes.`,
    nextOpeningSentence: (dateLabel: string, timeRangeLabel: string | null): string => `Next opening: ${dateLabel}${timeRangeLabel ? ` (${timeRangeLabel})` : ''}.`
  },
  fr: {
    parkFallback: 'ce parc',
    breadcrumbLabel: 'Dates et horaires',
    title: (parkName: string): string => `${parkName} : dates et horaires`,
    description: (parkName: string, totalDays: number): string => `Parcours les dates et horaires renseignés pour ${parkName}${totalDays > 0 ? ` sur ${totalDays} jours` : ''}, avec les ouvertures, fermetures et infos utiles.`,
    nextOpeningSentence: (dateLabel: string, timeRangeLabel: string | null): string => `Prochaine ouverture : ${dateLabel}${timeRangeLabel ? ` (${timeRangeLabel})` : ''}.`
  },
  es: {
    parkFallback: 'este parque',
    breadcrumbLabel: 'Fechas y horarios',
    title: (parkName: string): string => `${parkName}: fechas y horarios`,
    description: (parkName: string, totalDays: number): string => `Consulta las fechas y horarios publicados para ${parkName}${totalDays > 0 ? ` durante ${totalDays} días` : ''}, con aperturas, cierres y notas prácticas.`,
    nextOpeningSentence: (dateLabel: string, timeRangeLabel: string | null): string => `Próxima apertura: ${dateLabel}${timeRangeLabel ? ` (${timeRangeLabel})` : ''}.`
  },
  de: {
    parkFallback: 'diesem Park',
    breadcrumbLabel: 'Öffnungszeiten',
    title: (parkName: string): string => `${parkName}: Termine und Öffnungszeiten`,
    description: (parkName: string, totalDays: number): string => `Sieh dir die erfassten Termine und Öffnungszeiten von ${parkName}${totalDays > 0 ? ` für ${totalDays} Tage` : ''} mit Tagesplänen und Schließhinweisen an.`,
    nextOpeningSentence: (dateLabel: string, timeRangeLabel: string | null): string => `Nächste Öffnung: ${dateLabel}${timeRangeLabel ? ` (${timeRangeLabel})` : ''}.`
  },
  it: {
    parkFallback: 'questo parco',
    breadcrumbLabel: 'Date e orari',
    title: (parkName: string): string => `${parkName}: date e orari di apertura`,
    description: (parkName: string, totalDays: number): string => `Consulta date e orari indicati per ${parkName}${totalDays > 0 ? ` su ${totalDays} giorni` : ''}, con aperture, chiusure e note operative.`,
    nextOpeningSentence: (dateLabel: string, timeRangeLabel: string | null): string => `Prossima apertura: ${dateLabel}${timeRangeLabel ? ` (${timeRangeLabel})` : ''}.`
  },
  nl: {
    parkFallback: 'dit park',
    breadcrumbLabel: 'Datums en uren',
    title: (parkName: string): string => `${parkName}: datums en openingstijden`,
    description: (parkName: string, totalDays: number): string => `Bekijk de ingevulde datums en openingstijden van ${parkName}${totalDays > 0 ? ` voor ${totalDays} dagen` : ''}, met daguren en sluitingsnotities.`,
    nextOpeningSentence: (dateLabel: string, timeRangeLabel: string | null): string => `Volgende opening: ${dateLabel}${timeRangeLabel ? ` (${timeRangeLabel})` : ''}.`
  },
  pl: {
    parkFallback: 'tym parku',
    breadcrumbLabel: 'Daty i godziny',
    title: (parkName: string): string => `${parkName}: daty i godziny otwarcia`,
    description: (parkName: string, totalDays: number): string => `Przeglądaj zapisane daty i godziny otwarcia ${parkName}${totalDays > 0 ? ` dla ${totalDays} dni` : ''}, wraz z dniami zamknięcia i notatkami.`,
    nextOpeningSentence: (dateLabel: string, timeRangeLabel: string | null): string => `Następne otwarcie: ${dateLabel}${timeRangeLabel ? ` (${timeRangeLabel})` : ''}.`
  },
  pt: {
    parkFallback: 'este parque',
    breadcrumbLabel: 'Datas e horários',
    title: (parkName: string): string => `${parkName}: datas e horários de abertura`,
    description: (parkName: string, totalDays: number): string => `Consulta as datas e horários registados para ${parkName}${totalDays > 0 ? ` em ${totalDays} dias` : ''}, com aberturas, fechos e notas úteis.`,
    nextOpeningSentence: (dateLabel: string, timeRangeLabel: string | null): string => `Próxima abertura: ${dateLabel}${timeRangeLabel ? ` (${timeRangeLabel})` : ''}.`
  }
};

const PARK_PRICING_SEO_COPY: Record<string, ParkPricingSeoCopy> = {
  en: {
    parkFallback: 'this park',
    breadcrumbLabel: 'Prices and tickets',
    title: (parkName: string): string => `${parkName}: prices and tickets`,
    description: (parkName: string): string =>
      `Check the published prices for ${parkName}, with online and gate rates when available.`,
    fromPriceSentence: (priceLabel: string): string => `Tickets from ${priceLabel}.`,
    annualPassSentence: 'Annual pass prices are listed as well.',
    parkingSentence: 'Parking rates are listed as well.'
  },
  fr: {
    parkFallback: 'ce parc',
    breadcrumbLabel: 'Tarifs et billets',
    title: (parkName: string): string => `${parkName} : tarifs et billets`,
    description: (parkName: string): string =>
      `Consulte les tarifs publiés de ${parkName}, en ligne et au guichet lorsqu'ils sont disponibles.`,
    fromPriceSentence: (priceLabel: string): string => `Billets dès ${priceLabel}.`,
    annualPassSentence: 'Les pass annuels sont aussi détaillés.',
    parkingSentence: 'Les tarifs de parking sont aussi indiqués.'
  },
  es: {
    parkFallback: 'este parque',
    breadcrumbLabel: 'Precios y entradas',
    title: (parkName: string): string => `${parkName}: precios y entradas`,
    description: (parkName: string): string =>
      `Consulta los precios publicados de ${parkName}, en línea y en taquilla cuando estén disponibles.`,
    fromPriceSentence: (priceLabel: string): string => `Entradas desde ${priceLabel}.`,
    annualPassSentence: 'Los pases anuales también están detallados.',
    parkingSentence: 'Las tarifas de aparcamiento también están indicadas.'
  },
  de: {
    parkFallback: 'diesen Park',
    breadcrumbLabel: 'Preise und Tickets',
    title: (parkName: string): string => `${parkName}: Preise und Tickets`,
    description: (parkName: string): string =>
      `Sieh dir die veröffentlichten Preise für ${parkName} an, online und an der Kasse, sofern verfügbar.`,
    fromPriceSentence: (priceLabel: string): string => `Tickets ab ${priceLabel}.`,
    annualPassSentence: 'Jahrespässe sind ebenfalls aufgeführt.',
    parkingSentence: 'Parkgebühren sind ebenfalls angegeben.'
  },
  it: {
    parkFallback: 'questo parco',
    breadcrumbLabel: 'Prezzi e biglietti',
    title: (parkName: string): string => `${parkName}: prezzi e biglietti`,
    description: (parkName: string): string =>
      `Consulta i prezzi pubblicati per ${parkName}, online e in cassa quando disponibili.`,
    fromPriceSentence: (priceLabel: string): string => `Biglietti da ${priceLabel}.`,
    annualPassSentence: 'Anche gli abbonamenti annuali sono dettagliati.',
    parkingSentence: 'Anche le tariffe di parcheggio sono indicate.'
  },
  nl: {
    parkFallback: 'dit park',
    breadcrumbLabel: 'Prijzen en tickets',
    title: (parkName: string): string => `${parkName}: prijzen en tickets`,
    description: (parkName: string): string =>
      `Bekijk de gepubliceerde prijzen voor ${parkName}, online en aan de kassa wanneer beschikbaar.`,
    fromPriceSentence: (priceLabel: string): string => `Tickets vanaf ${priceLabel}.`,
    annualPassSentence: 'Jaarpassen staan er ook bij.',
    parkingSentence: 'Parkeertarieven staan er ook bij.'
  },
  pl: {
    parkFallback: 'tego parku',
    breadcrumbLabel: 'Ceny i bilety',
    title: (parkName: string): string => `${parkName}: ceny i bilety`,
    description: (parkName: string): string =>
      `Sprawdź opublikowane ceny dla ${parkName}, online i w kasie, jeśli są dostępne.`,
    fromPriceSentence: (priceLabel: string): string => `Bilety od ${priceLabel}.`,
    annualPassSentence: 'Ceny karnetów rocznych też są podane.',
    parkingSentence: 'Ceny parkingu też są podane.'
  },
  pt: {
    parkFallback: 'este parque',
    breadcrumbLabel: 'Preços e bilhetes',
    title: (parkName: string): string => `${parkName}: preços e bilhetes`,
    description: (parkName: string): string =>
      `Consulta os preços publicados para ${parkName}, online e na bilheteira quando disponíveis.`,
    fromPriceSentence: (priceLabel: string): string => `Bilhetes desde ${priceLabel}.`,
    annualPassSentence: 'Os passes anuais também estão detalhados.',
    parkingSentence: 'As tarifas de estacionamento também estão indicadas.'
  }
};

const PARKS_DIRECTORY_SEO_COPY: Record<string, ParksDirectorySeoCopy> = {
  en: {
    coverageDescription: (parkCount: number, countryCount: number): string => `${parkCount} amusement parks, water parks and zoos across ${countryCount} countries: opening hours, prices, weather and photos for every park, to plan your visit.`
  },
  fr: {
    coverageDescription: (parkCount: number, countryCount: number): string => `${parkCount} parcs d'attractions, parcs aquatiques et zoos dans ${countryCount} pays : horaires, tarifs, météo et photos de chaque parc pour préparer ta visite.`
  },
  es: {
    coverageDescription: (parkCount: number, countryCount: number): string => `${parkCount} parques de atracciones, parques acuáticos y zoológicos en ${countryCount} países: horarios, precios, tiempo y fotos de cada parque para preparar tu visita.`
  },
  de: {
    coverageDescription: (parkCount: number, countryCount: number): string => `${parkCount} Freizeitparks, Wasserparks und Zoos in ${countryCount} Ländern: Öffnungszeiten, Preise, Wetter und Fotos zu jedem Park für deine Besuchsplanung.`
  },
  it: {
    coverageDescription: (parkCount: number, countryCount: number): string => `${parkCount} parchi divertimento, parchi acquatici e zoo in ${countryCount} paesi: orari, prezzi, meteo e foto di ogni parco per preparare la tua visita.`
  },
  nl: {
    coverageDescription: (parkCount: number, countryCount: number): string => `${parkCount} attractieparken, waterparken en dierentuinen in ${countryCount} landen: openingstijden, prijzen, weer en foto's van elk park om je bezoek voor te bereiden.`
  },
  pl: {
    coverageDescription: (parkCount: number, countryCount: number): string => `${parkCount} parków rozrywki, aquaparków i zoo w ${countryCount} krajach: godziny otwarcia, ceny, pogoda i zdjęcia każdego parku, aby zaplanować wizytę.`
  },
  pt: {
    coverageDescription: (parkCount: number, countryCount: number): string => `${parkCount} parques de diversões, parques aquáticos e zoológicos em ${countryCount} países: horários, preços, meteorologia e fotos de cada parque para preparares a tua visita.`
  }
};

const PARK_ZONES_SEO_COPY: Record<string, ParkZonesSeoCopy> = {
  en: {
    parkFallback: 'this park',
    breadcrumbLabel: 'Zones',
    title: (parkName: string): string => `${parkName} themed zones`,
    description: (parkName: string, zoneCount: number, totalItems: number): string => {
      const zoneLabel: string = zoneCount > 0 ? `${zoneCount} themed zones` : 'the themed zones';
      const itemLabel: string = totalItems > 0 ? ` with ${totalItems} listed points of interest` : '';
      return `Browse ${zoneLabel} of ${parkName}${itemLabel}: attractions, restaurants, shops and useful points of interest.`;
    }
  },
  fr: {
    parkFallback: 'ce parc',
    breadcrumbLabel: 'Zones',
    title: (parkName: string): string => `Zones de ${parkName}`,
    description: (parkName: string, zoneCount: number, totalItems: number): string => {
      const zoneLabel: string = zoneCount > 0 ? `${zoneCount} zones` : 'les zones';
      const itemLabel: string = totalItems > 0 ? ` avec ${totalItems} points d’intérêt répertoriés` : '';
      return `Découvre ${zoneLabel} de ${parkName}${itemLabel} : attractions, restaurants, boutiques et points utiles.`;
    }
  },
  es: {
    parkFallback: 'este parque',
    breadcrumbLabel: 'Zonas',
    title: (parkName: string): string => `Zonas de ${parkName}`,
    description: (parkName: string, zoneCount: number, totalItems: number): string => {
      const zoneLabel: string = zoneCount > 0 ? `${zoneCount} zonas` : 'las zonas';
      const itemLabel: string = totalItems > 0 ? ` con ${totalItems} puntos de interés listados` : '';
      return `Explora ${zoneLabel} de ${parkName}${itemLabel}: atracciones, restaurantes, tiendas y puntos de interés útiles.`;
    }
  },
  de: {
    parkFallback: 'diesem Park',
    breadcrumbLabel: 'Bereiche',
    title: (parkName: string): string => `Themenbereiche von ${parkName}`,
    description: (parkName: string, zoneCount: number, totalItems: number): string => {
      const zoneLabel: string = zoneCount > 0 ? `${zoneCount} Themenbereiche` : 'die Themenbereiche';
      const itemLabel: string = totalItems > 0 ? ` mit ${totalItems} gelisteten Sehenswürdigkeiten` : '';
      return `Entdecke ${zoneLabel} von ${parkName}${itemLabel}: Attraktionen, Restaurants, Shops und praktische Sehenswürdigkeiten.`;
    }
  },
  it: {
    parkFallback: 'questo parco',
    breadcrumbLabel: 'Zone',
    title: (parkName: string): string => `Zone di ${parkName}`,
    description: (parkName: string, zoneCount: number, totalItems: number): string => {
      const zoneLabel: string = zoneCount > 0 ? `${zoneCount} zone` : 'le zone';
      const itemLabel: string = totalItems > 0 ? ` con ${totalItems} punti di interesse elencati` : '';
      return `Esplora ${zoneLabel} di ${parkName}${itemLabel}: attrazioni, ristoranti, negozi e punti di interesse utili.`;
    }
  },
  nl: {
    parkFallback: 'dit park',
    breadcrumbLabel: 'Zones',
    title: (parkName: string): string => `Zones van ${parkName}`,
    description: (parkName: string, zoneCount: number, totalItems: number): string => {
      const zoneLabel: string = zoneCount > 0 ? `${zoneCount} zones` : 'de zones';
      const itemLabel: string = totalItems > 0 ? ` met ${totalItems} bezienswaardigheden` : '';
      return `Bekijk ${zoneLabel} van ${parkName}${itemLabel}: attracties, restaurants, winkels en handige bezienswaardigheden.`;
    }
  },
  pl: {
    parkFallback: 'tym parku',
    breadcrumbLabel: 'Strefy',
    title: (parkName: string): string => `Strefy parku ${parkName}`,
    description: (parkName: string, zoneCount: number, totalItems: number): string => {
      const zoneLabel: string = zoneCount > 0 ? `${zoneCount} stref` : 'strefy';
      const itemLabel: string = totalItems > 0 ? ` z ${totalItems} ciekawymi miejscami` : '';
      return `Przeglądaj ${zoneLabel} parku ${parkName}${itemLabel}: atrakcje, restauracje, sklepy i przydatne ciekawe miejsca.`;
    }
  },
  pt: {
    parkFallback: 'este parque',
    breadcrumbLabel: 'Zonas',
    title: (parkName: string): string => `Áreas de ${parkName}`,
    description: (parkName: string, zoneCount: number, totalItems: number): string => {
      const zoneLabel: string = zoneCount > 0 ? `${zoneCount} zonas` : 'as zonas';
      const itemLabel: string = totalItems > 0 ? ` com ${totalItems} pontos de interesse listados` : '';
      return `Explora ${zoneLabel} de ${parkName}${itemLabel}: atrações, restaurantes, lojas e pontos de interesse úteis.`;
    }
  }
};

const PARK_ZONE_SEO_COPY: Record<string, ParkZoneSeoCopy> = {
  en: {
    parkFallback: 'this park',
    zoneFallback: 'this zone',
    title: (zoneName: string, parkName: string): string => `${zoneName} at ${parkName}`,
    description: (zoneName: string, parkName: string, totalItems: number): string => {
      const itemLabel: string = totalItems > 0 ? `${totalItems} listed points of interest` : 'attractions, restaurants and points of interest';
      return `Explore ${zoneName} at ${parkName}: ${itemLabel} in this park zone.`;
    }
  },
  fr: {
    parkFallback: 'ce parc',
    zoneFallback: 'cette zone',
    title: (zoneName: string, parkName: string): string => `${zoneName} à ${parkName}`,
    description: (zoneName: string, parkName: string, totalItems: number): string => {
      const itemLabel: string = totalItems > 0 ? `${totalItems} points d’intérêt répertoriés` : 'attractions, restaurants et points d’intérêt';
      return `Explore ${zoneName} à ${parkName} : ${itemLabel} dans cette zone du parc.`;
    }
  },
  es: {
    parkFallback: 'este parque',
    zoneFallback: 'esta zona',
    title: (zoneName: string, parkName: string): string => `${zoneName} en ${parkName}`,
    description: (zoneName: string, parkName: string, totalItems: number): string => {
      const itemLabel: string = totalItems > 0 ? `${totalItems} puntos de interés listados` : 'atracciones, restaurantes y puntos de interés';
      return `Explora ${zoneName} en ${parkName}: ${itemLabel} dentro de esta zona del parque.`;
    }
  },
  de: {
    parkFallback: 'diesem Park',
    zoneFallback: 'diesem Bereich',
    title: (zoneName: string, parkName: string): string => `${zoneName} in ${parkName}`,
    description: (zoneName: string, parkName: string, totalItems: number): string => {
      const itemLabel: string = totalItems > 0 ? `${totalItems} gelistete Sehenswürdigkeiten` : 'Attraktionen, Restaurants und Sehenswürdigkeiten';
      return `Entdecke ${zoneName} in ${parkName}: ${itemLabel} in diesem Parkbereich.`;
    }
  },
  it: {
    parkFallback: 'questo parco',
    zoneFallback: 'questa zona',
    title: (zoneName: string, parkName: string): string => `${zoneName} a ${parkName}`,
    description: (zoneName: string, parkName: string, totalItems: number): string => {
      const itemLabel: string = totalItems > 0 ? `${totalItems} punti di interesse elencati` : 'attrazioni, ristoranti e punti di interesse';
      return `Esplora ${zoneName} a ${parkName}: ${itemLabel} in questa zona del parco.`;
    }
  },
  nl: {
    parkFallback: 'dit park',
    zoneFallback: 'deze zone',
    title: (zoneName: string, parkName: string): string => `${zoneName} bij ${parkName}`,
    description: (zoneName: string, parkName: string, totalItems: number): string => {
      const itemLabel: string = totalItems > 0 ? `${totalItems} bezienswaardigheden` : 'attracties, restaurants en bezienswaardigheden';
      return `Bekijk ${zoneName} in ${parkName}: ${itemLabel} in deze parkzone.`;
    }
  },
  pl: {
    parkFallback: 'tym parku',
    zoneFallback: 'tej strefie',
    title: (zoneName: string, parkName: string): string => `${zoneName} w ${parkName}`,
    description: (zoneName: string, parkName: string, totalItems: number): string => {
      const itemLabel: string = totalItems > 0 ? `${totalItems} ciekawych miejsc` : 'atrakcje, restauracje i ciekawe miejsca';
      return `Przeglądaj ${zoneName} w ${parkName}: ${itemLabel} w tej strefie parku.`;
    }
  },
  pt: {
    parkFallback: 'este parque',
    zoneFallback: 'esta zona',
    title: (zoneName: string, parkName: string): string => `${zoneName} em ${parkName}`,
    description: (zoneName: string, parkName: string, totalItems: number): string => {
      const itemLabel: string = totalItems > 0 ? `${totalItems} pontos de interesse listados` : 'atrações, restaurantes e pontos de interesse';
      return `Explora ${zoneName} em ${parkName}: ${itemLabel} nesta zona do parque.`;
    }
  }
};

const PARK_REFERENCE_SEO_COPY: Record<string, ParkReferenceSeoCopy> = {
  en: {
    breadcrumbLabel: 'Reference',
    kindLabels: {
      founder: 'founder',
      operator: 'operator',
      manufacturer: 'manufacturer'
    },
    title: (referenceName: string, kindLabel: string): string => `${referenceName} ${kindLabel}`,
    description: (referenceName: string, kindLabel: string, legalName: string | null, attractionCount: number): string => {
      const legalLabel: string = legalName ? ` also known as ${legalName}` : '';
      const attractionLabel: string = attractionCount > 0 ? ` and ${attractionCount} linked attractions` : '';
      return `Explore ${referenceName}${legalLabel}: public ${kindLabel} details${attractionLabel}.`;
    }
  },
  fr: {
    breadcrumbLabel: 'Référence',
    kindLabels: {
      founder: 'fondateur',
      operator: 'exploitant',
      manufacturer: 'constructeur'
    },
    title: (referenceName: string, kindLabel: string): string => `${referenceName}, ${kindLabel}`,
    description: (referenceName: string, kindLabel: string, legalName: string | null, attractionCount: number): string => {
      const legalLabel: string = legalName ? ` aussi référencé comme ${legalName}` : '';
      const attractionLabel: string = attractionCount > 0 ? ` et ${attractionCount} attractions liées` : '';
      return `Découvre ${referenceName}${legalLabel} : fiche publique ${kindLabel}${attractionLabel}.`;
    }
  },
  es: {
    breadcrumbLabel: 'Referencia',
    kindLabels: {
      founder: 'fundador',
      operator: 'operador',
      manufacturer: 'fabricante'
    },
    title: (referenceName: string, kindLabel: string): string => `${referenceName}, ${kindLabel}`,
    description: (referenceName: string, kindLabel: string, legalName: string | null, attractionCount: number): string => {
      const legalLabel: string = legalName ? ` también conocido como ${legalName}` : '';
      const attractionLabel: string = attractionCount > 0 ? ` y ${attractionCount} atracciones vinculadas` : '';
      return `Consulta ${referenceName}${legalLabel}: ficha pública de ${kindLabel}${attractionLabel}.`;
    }
  },
  de: {
    breadcrumbLabel: 'Referenz',
    kindLabels: {
      founder: 'Gründer',
      operator: 'Betreiber',
      manufacturer: 'Hersteller'
    },
    title: (referenceName: string, kindLabel: string): string => `${referenceName}, ${kindLabel}`,
    description: (referenceName: string, kindLabel: string, legalName: string | null, attractionCount: number): string => {
      const legalLabel: string = legalName ? ` auch bekannt als ${legalName}` : '';
      const attractionLabel: string = attractionCount > 0 ? ` und ${attractionCount} verknüpfte Attraktionen` : '';
      return `Entdecke ${referenceName}${legalLabel}: öffentliche ${kindLabel}-Infos${attractionLabel}.`;
    }
  },
  it: {
    breadcrumbLabel: 'Riferimento',
    kindLabels: {
      founder: 'fondatore',
      operator: 'operatore',
      manufacturer: 'costruttore'
    },
    title: (referenceName: string, kindLabel: string): string => `${referenceName}, ${kindLabel}`,
    description: (referenceName: string, kindLabel: string, legalName: string | null, attractionCount: number): string => {
      const legalLabel: string = legalName ? ` noto anche come ${legalName}` : '';
      const attractionLabel: string = attractionCount > 0 ? ` e ${attractionCount} attrazioni collegate` : '';
      return `Scopri ${referenceName}${legalLabel}: scheda pubblica ${kindLabel}${attractionLabel}.`;
    }
  },
  nl: {
    breadcrumbLabel: 'Referentie',
    kindLabels: {
      founder: 'oprichter',
      operator: 'operator',
      manufacturer: 'bouwer'
    },
    title: (referenceName: string, kindLabel: string): string => `${referenceName}, ${kindLabel}`,
    description: (referenceName: string, kindLabel: string, legalName: string | null, attractionCount: number): string => {
      const legalLabel: string = legalName ? ` ook bekend als ${legalName}` : '';
      const attractionLabel: string = attractionCount > 0 ? ` en ${attractionCount} gekoppelde attracties` : '';
      return `Bekijk ${referenceName}${legalLabel}: openbare ${kindLabel}-fiche${attractionLabel}.`;
    }
  },
  pl: {
    breadcrumbLabel: 'Referencja',
    kindLabels: {
      founder: 'założyciel',
      operator: 'operator',
      manufacturer: 'producent'
    },
    title: (referenceName: string, kindLabel: string): string => `${referenceName}, ${kindLabel}`,
    description: (referenceName: string, kindLabel: string, legalName: string | null, attractionCount: number): string => {
      const legalLabel: string = legalName ? ` znany także jako ${legalName}` : '';
      const attractionLabel: string = attractionCount > 0 ? ` i ${attractionCount} powiązanych atrakcji` : '';
      return `Przeglądaj ${referenceName}${legalLabel}: publiczna karta typu ${kindLabel}${attractionLabel}.`;
    }
  },
  pt: {
    breadcrumbLabel: 'Referência',
    kindLabels: {
      founder: 'fundador',
      operator: 'operador',
      manufacturer: 'fabricante'
    },
    title: (referenceName: string, kindLabel: string): string => `Perfil de ${referenceName}, ${kindLabel}`,
    description: (referenceName: string, kindLabel: string, legalName: string | null, attractionCount: number): string => {
      const legalLabel: string = legalName ? ` também conhecido como ${legalName}` : '';
      const attractionLabel: string = attractionCount > 0 ? ` e ${attractionCount} atrações ligadas` : '';
      return `Explora ${referenceName}${legalLabel}: ficha pública de ${kindLabel}${attractionLabel}.`;
    }
  }
};

const PARK_DETAIL_SEO_COPY: Record<string, ParkDetailSeoCopy> = {
  en: {
    title: (parkName: string, locationLabel: string): string => `Park guide: ${parkName}${locationLabel}`,
    intentionsTitle: (parkName: string, locationLabel: string, intentionsLabel: string): string =>
      `${parkName}${locationLabel}: ${intentionsLabel}`,
    description: (parkName: string, locationLabel: string, intentionsLabel: string | null): string => intentionsLabel
      ? `Explore ${parkName}${locationLabel}: ${intentionsLabel}, attractions, restaurants, hotels and park map.`
      : `Explore ${parkName}${locationLabel}: practical information, attractions, restaurants, hotels and park map.`
  },
  fr: {
    title: (parkName: string, locationLabel: string): string => `Guide de ${parkName}${locationLabel}`,
    intentionsTitle: (parkName: string, locationLabel: string, intentionsLabel: string): string =>
      `${parkName}${locationLabel} : ${intentionsLabel}`,
    description: (parkName: string, locationLabel: string, intentionsLabel: string | null): string => intentionsLabel
      ? `Découvre ${parkName}${locationLabel} : ${intentionsLabel}, attractions, restaurants, hôtels et carte du parc.`
      : `Découvre ${parkName}${locationLabel} : infos pratiques, attractions, restaurants, hôtels et carte du parc.`
  },
  es: {
    title: (parkName: string, locationLabel: string): string => `Guía de ${parkName}${locationLabel}`,
    intentionsTitle: (parkName: string, locationLabel: string, intentionsLabel: string): string =>
      `${parkName}${locationLabel}: ${intentionsLabel}`,
    description: (parkName: string, locationLabel: string, intentionsLabel: string | null): string => intentionsLabel
      ? `Explora ${parkName}${locationLabel}: ${intentionsLabel}, atracciones, restaurantes, hoteles y mapa del parque.`
      : `Explora ${parkName}${locationLabel}: información práctica, atracciones, restaurantes, hoteles y mapa del parque.`
  },
  de: {
    title: (parkName: string, locationLabel: string): string => `Parkprofil ${parkName}${locationLabel}`,
    intentionsTitle: (parkName: string, locationLabel: string, intentionsLabel: string): string =>
      `${parkName}${locationLabel}: ${intentionsLabel}`,
    description: (parkName: string, locationLabel: string, intentionsLabel: string | null): string => intentionsLabel
      ? `Entdecke ${parkName}${locationLabel}: ${intentionsLabel}, Attraktionen, Restaurants, Hotels und Parkkarte.`
      : `Entdecke ${parkName}${locationLabel}: praktische Infos, Attraktionen, Restaurants, Hotels und Parkkarte.`
  },
  it: {
    title: (parkName: string, locationLabel: string): string => `Scheda di ${parkName}${locationLabel}`,
    intentionsTitle: (parkName: string, locationLabel: string, intentionsLabel: string): string =>
      `${parkName}${locationLabel}: ${intentionsLabel}`,
    description: (parkName: string, locationLabel: string, intentionsLabel: string | null): string => intentionsLabel
      ? `Scopri ${parkName}${locationLabel}: ${intentionsLabel}, attrazioni, ristoranti, hotel e mappa del parco.`
      : `Scopri ${parkName}${locationLabel}: informazioni pratiche, attrazioni, ristoranti, hotel e mappa del parco.`
  },
  pl: {
    title: (parkName: string, locationLabel: string): string => `Przewodnik po ${parkName}${locationLabel}`,
    intentionsTitle: (parkName: string, locationLabel: string, intentionsLabel: string): string =>
      `${parkName}${locationLabel}: ${intentionsLabel}`,
    description: (parkName: string, locationLabel: string, intentionsLabel: string | null): string => intentionsLabel
      ? `Poznaj ${parkName}${locationLabel}: ${intentionsLabel}, atrakcje, restauracje, hotele i mapa parku.`
      : `Poznaj ${parkName}${locationLabel}: informacje praktyczne, atrakcje, restauracje, hotele i mapa parku.`
  },
  nl: {
    title: (parkName: string, locationLabel: string): string => `Parkgids voor ${parkName}${locationLabel}`,
    intentionsTitle: (parkName: string, locationLabel: string, intentionsLabel: string): string =>
      `${parkName}${locationLabel}: ${intentionsLabel}`,
    description: (parkName: string, locationLabel: string, intentionsLabel: string | null): string => intentionsLabel
      ? `Ontdek ${parkName}${locationLabel}: ${intentionsLabel}, attracties, restaurants, hotels en parkkaart.`
      : `Ontdek ${parkName}${locationLabel}: praktische info, attracties, restaurants, hotels en parkkaart.`
  },
  pt: {
    title: (parkName: string, locationLabel: string): string => `Guia de ${parkName}${locationLabel}`,
    intentionsTitle: (parkName: string, locationLabel: string, intentionsLabel: string): string =>
      `${parkName}${locationLabel}: ${intentionsLabel}`,
    description: (parkName: string, locationLabel: string, intentionsLabel: string | null): string => intentionsLabel
      ? `Explora ${parkName}${locationLabel}: ${intentionsLabel}, atrações, restaurantes, hotéis e mapa do parque.`
      : `Explora ${parkName}${locationLabel}: informação prática, atrações, restaurantes, hotéis e mapa do parque.`
  }
};

const PARK_DETAIL_INTENTIONS_COPY: Record<string, ParkDetailIntentionsCopy> = {
  en: { openingHours: 'opening hours', pricing: 'prices', weather: 'weather', conjunction: 'and' },
  fr: { openingHours: 'horaires', pricing: 'tarifs', weather: 'météo', conjunction: 'et' },
  es: { openingHours: 'horarios', pricing: 'precios', weather: 'tiempo', conjunction: 'y' },
  de: { openingHours: 'Öffnungszeiten', pricing: 'Preise', weather: 'Wetter', conjunction: 'und' },
  it: { openingHours: 'orari', pricing: 'prezzi', weather: 'meteo', conjunction: 'e' },
  pl: { openingHours: 'godziny otwarcia', pricing: 'ceny', weather: 'pogoda', conjunction: 'i' },
  nl: { openingHours: 'openingstijden', pricing: 'prijzen', weather: 'weer', conjunction: 'en' },
  pt: { openingHours: 'horários', pricing: 'preços', weather: 'meteorologia', conjunction: 'e' }
};

const PARK_DETAIL_TITLE_MAX_LENGTH: number = 78;

const PARK_LIFECYCLE_SEO_COPY: Record<string, ParkLifecycleSeoCopy> = {
  en: {
    statusLabels: {
      Planned: 'planned project',
      UnderConstruction: 'under construction',
      TemporarilyClosed: 'temporarily closed',
      ClosedDefinitively: 'permanently closed',
      Cancelled: 'cancelled project'
    },
    title: (parkName: string, locationLabel: string, statusLabel: string): string => `${parkName}${locationLabel}: ${statusLabel}`,
    description: (parkName: string, locationLabel: string, statusLabel: string): string =>
      `${parkName}${locationLabel} is listed as a ${statusLabel}. Find its current lifecycle information and known history.`
  },
  fr: {
    statusLabels: {
      Planned: 'projet annoncé',
      UnderConstruction: 'en construction',
      TemporarilyClosed: 'fermé temporairement',
      ClosedDefinitively: 'fermé définitivement',
      Cancelled: 'projet annulé'
    },
    title: (parkName: string, locationLabel: string, statusLabel: string): string => `${parkName}${locationLabel} : ${statusLabel}`,
    description: (parkName: string, locationLabel: string, statusLabel: string): string =>
      `${parkName}${locationLabel} est répertorié comme ${statusLabel}. Retrouve son état actuel et les éléments historiques connus.`
  },
  de: {
    statusLabels: {
      Planned: 'geplantes Projekt',
      UnderConstruction: 'im Bau',
      TemporarilyClosed: 'vorübergehend geschlossen',
      ClosedDefinitively: 'dauerhaft geschlossen',
      Cancelled: 'abgesagtes Projekt'
    },
    title: (parkName: string, locationLabel: string, statusLabel: string): string => `${parkName}${locationLabel}: ${statusLabel}`,
    description: (parkName: string, locationLabel: string, statusLabel: string): string =>
      `${parkName}${locationLabel} ist als ${statusLabel} verzeichnet. Entdecke den aktuellen Projektstand und die bekannte Geschichte.`
  },
  nl: {
    statusLabels: {
      Planned: 'aangekondigd project',
      UnderConstruction: 'in aanbouw',
      TemporarilyClosed: 'tijdelijk gesloten',
      ClosedDefinitively: 'definitief gesloten',
      Cancelled: 'geannuleerd project'
    },
    title: (parkName: string, locationLabel: string, statusLabel: string): string => `${parkName}${locationLabel}: ${statusLabel}`,
    description: (parkName: string, locationLabel: string, statusLabel: string): string =>
      `${parkName}${locationLabel} staat vermeld als ${statusLabel}. Bekijk de huidige projectstatus en de bekende geschiedenis.`
  },
  it: {
    statusLabels: {
      Planned: 'progetto annunciato',
      UnderConstruction: 'in costruzione',
      TemporarilyClosed: 'temporaneamente chiuso',
      ClosedDefinitively: 'chiuso definitivamente',
      Cancelled: 'progetto annullato'
    },
    title: (parkName: string, locationLabel: string, statusLabel: string): string => `${parkName}${locationLabel}: ${statusLabel}`,
    description: (parkName: string, locationLabel: string, statusLabel: string): string =>
      `${parkName}${locationLabel} è indicato come ${statusLabel}. Consulta lo stato attuale del progetto e la storia conosciuta.`
  },
  es: {
    statusLabels: {
      Planned: 'proyecto anunciado',
      UnderConstruction: 'en construcción',
      TemporarilyClosed: 'cerrado temporalmente',
      ClosedDefinitively: 'cerrado definitivamente',
      Cancelled: 'proyecto cancelado'
    },
    title: (parkName: string, locationLabel: string, statusLabel: string): string => `${parkName}${locationLabel}: ${statusLabel}`,
    description: (parkName: string, locationLabel: string, statusLabel: string): string =>
      `${parkName}${locationLabel} figura como ${statusLabel}. Consulta su estado actual y la historia conocida.`
  },
  pl: {
    statusLabels: {
      Planned: 'zapowiedziany projekt',
      UnderConstruction: 'w budowie',
      TemporarilyClosed: 'tymczasowo zamknięty',
      ClosedDefinitively: 'zamknięty na stałe',
      Cancelled: 'anulowany projekt'
    },
    title: (parkName: string, locationLabel: string, statusLabel: string): string => `${parkName}${locationLabel}: ${statusLabel}`,
    description: (parkName: string, locationLabel: string, statusLabel: string): string =>
      `${parkName}${locationLabel} figuruje jako ${statusLabel}. Sprawdź aktualny etap projektu i znaną historię.`
  },
  pt: {
    statusLabels: {
      Planned: 'projeto anunciado',
      UnderConstruction: 'em construção',
      TemporarilyClosed: 'encerrado temporariamente',
      ClosedDefinitively: 'encerrado definitivamente',
      Cancelled: 'projeto cancelado'
    },
    title: (parkName: string, locationLabel: string, statusLabel: string): string => `${parkName}${locationLabel}: ${statusLabel}`,
    description: (parkName: string, locationLabel: string, statusLabel: string): string =>
      `${parkName}${locationLabel} está registado como ${statusLabel}. Consulta o estado atual do projeto e a história conhecida.`
  }
};

const PARK_UNAVAILABLE_FEATURE_SEO_COPY: Record<string, ParkUnavailableFeatureSeoCopy> = {
  en: {
    weatherTitle: (parkName: string): string => `Weather unavailable for ${parkName}`,
    weatherDescription: (parkName: string, statusLabel: string): string =>
      `Visit-planning weather is not available because ${parkName} is currently listed as ${statusLabel}.`,
    openingHoursTitle: (parkName: string): string => `Opening hours unavailable for ${parkName}`,
    openingHoursDescription: (parkName: string, statusLabel: string): string =>
      `Current opening hours are not available because ${parkName} is currently listed as ${statusLabel}.`,
    pricingTitle: (parkName: string): string => `Current prices unavailable for ${parkName}`,
    pricingDescription: (parkName: string, statusLabel: string): string =>
      `Current ticket prices are not available because ${parkName} is currently listed as ${statusLabel}.`
  },
  fr: {
    weatherTitle: (parkName: string): string => `Météo indisponible pour ${parkName}`,
    weatherDescription: (parkName: string, statusLabel: string): string =>
      `La météo de visite n’est pas proposée car ${parkName} est actuellement répertorié comme ${statusLabel}.`,
    openingHoursTitle: (parkName: string): string => `Horaires indisponibles pour ${parkName}`,
    openingHoursDescription: (parkName: string, statusLabel: string): string =>
      `Les horaires actuels ne sont pas proposés car ${parkName} est actuellement répertorié comme ${statusLabel}.`,
    pricingTitle: (parkName: string): string => `Tarifs actuels indisponibles pour ${parkName}`,
    pricingDescription: (parkName: string, statusLabel: string): string =>
      `Les tarifs actuels ne sont pas proposés car ${parkName} est actuellement répertorié comme ${statusLabel}.`
  },
  de: {
    weatherTitle: (parkName: string): string => `Wetter für ${parkName} nicht verfügbar`,
    weatherDescription: (parkName: string, statusLabel: string): string =>
      `Besuchswetter ist nicht verfügbar, da ${parkName} derzeit als ${statusLabel} geführt wird.`,
    openingHoursTitle: (parkName: string): string => `Öffnungszeiten für ${parkName} nicht verfügbar`,
    openingHoursDescription: (parkName: string, statusLabel: string): string =>
      `Aktuelle Öffnungszeiten sind nicht verfügbar, da ${parkName} derzeit als ${statusLabel} geführt wird.`,
    pricingTitle: (parkName: string): string => `Aktuelle Preise für ${parkName} nicht verfügbar`,
    pricingDescription: (parkName: string, statusLabel: string): string =>
      `Aktuelle Ticketpreise sind nicht verfügbar, da ${parkName} derzeit als ${statusLabel} geführt wird.`
  },
  nl: {
    weatherTitle: (parkName: string): string => `Weer voor ${parkName} niet beschikbaar`,
    weatherDescription: (parkName: string, statusLabel: string): string =>
      `Bezoekweer is niet beschikbaar omdat ${parkName} momenteel vermeld staat als ${statusLabel}.`,
    openingHoursTitle: (parkName: string): string => `Openingstijden voor ${parkName} niet beschikbaar`,
    openingHoursDescription: (parkName: string, statusLabel: string): string =>
      `Actuele openingstijden zijn niet beschikbaar omdat ${parkName} momenteel vermeld staat als ${statusLabel}.`,
    pricingTitle: (parkName: string): string => `Actuele prijzen voor ${parkName} niet beschikbaar`,
    pricingDescription: (parkName: string, statusLabel: string): string =>
      `Actuele ticketprijzen zijn niet beschikbaar omdat ${parkName} momenteel vermeld staat als ${statusLabel}.`
  },
  it: {
    weatherTitle: (parkName: string): string => `Meteo non disponibile per ${parkName}`,
    weatherDescription: (parkName: string, statusLabel: string): string =>
      `Il meteo per la visita non è disponibile perché ${parkName} risulta attualmente ${statusLabel}.`,
    openingHoursTitle: (parkName: string): string => `Orari non disponibili per ${parkName}`,
    openingHoursDescription: (parkName: string, statusLabel: string): string =>
      `Gli orari attuali non sono disponibili perché ${parkName} risulta attualmente ${statusLabel}.`,
    pricingTitle: (parkName: string): string => `Prezzi attuali non disponibili per ${parkName}`,
    pricingDescription: (parkName: string, statusLabel: string): string =>
      `I prezzi attuali dei biglietti non sono disponibili perché ${parkName} risulta attualmente ${statusLabel}.`
  },
  es: {
    weatherTitle: (parkName: string): string => `Tiempo no disponible para ${parkName}`,
    weatherDescription: (parkName: string, statusLabel: string): string =>
      `El tiempo para planificar una visita no está disponible porque ${parkName} figura actualmente como ${statusLabel}.`,
    openingHoursTitle: (parkName: string): string => `Horarios no disponibles para ${parkName}`,
    openingHoursDescription: (parkName: string, statusLabel: string): string =>
      `Los horarios actuales no están disponibles porque ${parkName} figura actualmente como ${statusLabel}.`,
    pricingTitle: (parkName: string): string => `Precios actuales no disponibles para ${parkName}`,
    pricingDescription: (parkName: string, statusLabel: string): string =>
      `Los precios actuales de las entradas no están disponibles porque ${parkName} figura actualmente como ${statusLabel}.`
  },
  pl: {
    weatherTitle: (parkName: string): string => `Pogoda dla ${parkName} jest niedostępna`,
    weatherDescription: (parkName: string, statusLabel: string): string =>
      `Pogoda do planowania wizyty nie jest dostępna, ponieważ ${parkName} ma obecnie status: ${statusLabel}.`,
    openingHoursTitle: (parkName: string): string => `Godziny otwarcia ${parkName} są niedostępne`,
    openingHoursDescription: (parkName: string, statusLabel: string): string =>
      `Aktualne godziny otwarcia nie są dostępne, ponieważ ${parkName} ma obecnie status: ${statusLabel}.`,
    pricingTitle: (parkName: string): string => `Aktualne ceny dla ${parkName} są niedostępne`,
    pricingDescription: (parkName: string, statusLabel: string): string =>
      `Aktualne ceny biletów nie są dostępne, ponieważ ${parkName} ma obecnie status: ${statusLabel}.`
  },
  pt: {
    weatherTitle: (parkName: string): string => `Meteorologia indisponível para ${parkName}`,
    weatherDescription: (parkName: string, statusLabel: string): string =>
      `A meteorologia para planear uma visita não está disponível porque ${parkName} está atualmente registado como ${statusLabel}.`,
    openingHoursTitle: (parkName: string): string => `Horários indisponíveis para ${parkName}`,
    openingHoursDescription: (parkName: string, statusLabel: string): string =>
      `Os horários atuais não estão disponíveis porque ${parkName} está atualmente registado como ${statusLabel}.`,
    pricingTitle: (parkName: string): string => `Preços atuais indisponíveis para ${parkName}`,
    pricingDescription: (parkName: string, statusLabel: string): string =>
      `Os preços atuais dos bilhetes não estão disponíveis porque ${parkName} está atualmente registado como ${statusLabel}.`
  }
};

const PARK_ITEM_DETAIL_SEO_COPY: Record<string, ParkItemDetailSeoCopy> = {
  en: {
    parkContextPrefix: 'at',
    title: (itemName: string, parkLabel: string): string => `Guide to ${itemName}${parkLabel}`,
    description: (itemName: string, parkLabel: string): string =>
      `${itemName}${parkLabel}: category, type, practical details, photos and map information.`
  },
  fr: {
    parkContextPrefix: 'à',
    title: (itemName: string, parkLabel: string): string => `Guide de ${itemName}${parkLabel}`,
    description: (itemName: string, parkLabel: string): string =>
      `${itemName}${parkLabel} : catégorie, type, infos pratiques, photos et repères sur la carte.`
  },
  es: {
    parkContextPrefix: 'en',
    title: (itemName: string, parkLabel: string): string => `Ficha de ${itemName}${parkLabel}`,
    description: (itemName: string, parkLabel: string): string =>
      `${itemName}${parkLabel}: categoría, tipo, datos prácticos, fotos e información en el mapa.`
  },
  de: {
    parkContextPrefix: 'in',
    title: (itemName: string, parkLabel: string): string => `Detailseite ${itemName}${parkLabel}`,
    description: (itemName: string, parkLabel: string): string =>
      `${itemName}${parkLabel}: Kategorie, Typ, praktische Details, Fotos und Karteninfos.`
  },
  it: {
    parkContextPrefix: 'a',
    title: (itemName: string, parkLabel: string): string => `Scheda di ${itemName}${parkLabel}`,
    description: (itemName: string, parkLabel: string): string =>
      `${itemName}${parkLabel}: categoria, tipo, dettagli pratici, foto e informazioni sulla mappa.`
  },
  pl: {
    parkContextPrefix: 'w',
    title: (itemName: string, parkLabel: string): string => `Przewodnik po ${itemName}${parkLabel}`,
    description: (itemName: string, parkLabel: string): string =>
      `${itemName}${parkLabel}: kategoria, typ, praktyczne szczegóły, zdjęcia i informacje na mapie.`
  },
  nl: {
    parkContextPrefix: 'in',
    title: (itemName: string, parkLabel: string): string => `Gids voor ${itemName}${parkLabel}`,
    description: (itemName: string, parkLabel: string): string =>
      `${itemName}${parkLabel}: categorie, type, praktische details, foto's en kaartinformatie.`
  },
  pt: {
    parkContextPrefix: 'em',
    title: (itemName: string, parkLabel: string): string => `Perfil de ${itemName}${parkLabel}`,
    description: (itemName: string, parkLabel: string): string =>
      `${itemName}${parkLabel}: categoria, tipo, detalhes práticos, fotos e informação no mapa.`
  }
};

const STANDALONE_ATTRACTION_SEO_COPY: Record<string, StandaloneAttractionSeoCopy> = {
  en: {
    fallbackName: 'Standalone attraction',
    title: (attractionName: string, locationLabel: string): string => `Attraction guide: ${attractionName}${locationLabel ? ` in ${locationLabel}` : ''}`,
    description: (attractionName: string, locationLabel: string): string =>
      `${attractionName}${locationLabel ? ` in ${locationLabel}` : ''}: standalone fixed attraction profile with location and technical information.`
  },
  fr: {
    fallbackName: 'Attraction isolée',
    title: (attractionName: string, locationLabel: string): string => `Guide de ${attractionName}${locationLabel ? ` à ${locationLabel}` : ''}`,
    description: (attractionName: string, locationLabel: string): string =>
      `${attractionName}${locationLabel ? ` à ${locationLabel}` : ''} : fiche d’attraction fixe isolée avec localisation et données techniques.`
  },
  es: {
    fallbackName: 'Atracción aislada',
    title: (attractionName: string, locationLabel: string): string => `Ficha de ${attractionName}${locationLabel ? ` en ${locationLabel}` : ''}`,
    description: (attractionName: string, locationLabel: string): string =>
      `${attractionName}${locationLabel ? ` en ${locationLabel}` : ''}: ficha de atracción fija aislada con ubicación e información técnica.`
  },
  de: {
    fallbackName: 'Eigenständige Attraktion',
    title: (attractionName: string, locationLabel: string): string => `Attraktionsprofil ${attractionName}${locationLabel ? ` in ${locationLabel}` : ''}`,
    description: (attractionName: string, locationLabel: string): string =>
      `${attractionName}${locationLabel ? ` in ${locationLabel}` : ''}: eigenständige feste Attraktion mit Standort und technischen Daten.`
  },
  it: {
    fallbackName: 'Attrazione isolata',
    title: (attractionName: string, locationLabel: string): string => `Scheda di ${attractionName}${locationLabel ? ` a ${locationLabel}` : ''}`,
    description: (attractionName: string, locationLabel: string): string =>
      `${attractionName}${locationLabel ? ` a ${locationLabel}` : ''}: attrazione fissa isolata con posizione e informazioni tecniche.`
  },
  pl: {
    fallbackName: 'Samodzielna atrakcja',
    title: (attractionName: string, locationLabel: string): string => `Przewodnik po ${attractionName}${locationLabel ? ` w ${locationLabel}` : ''}`,
    description: (attractionName: string, locationLabel: string): string =>
      `${attractionName}${locationLabel ? ` w ${locationLabel}` : ''}: samodzielna stała atrakcja z lokalizacją i informacjami technicznymi.`
  },
  nl: {
    fallbackName: 'Losstaande attractie',
    title: (attractionName: string, locationLabel: string): string => `Gids voor ${attractionName}${locationLabel ? ` in ${locationLabel}` : ''}`,
    description: (attractionName: string, locationLabel: string): string =>
      `${attractionName}${locationLabel ? ` in ${locationLabel}` : ''}: losstaande vaste attractie met locatie en technische gegevens.`
  },
  pt: {
    fallbackName: 'Atração isolada',
    title: (attractionName: string, locationLabel: string): string => `Perfil de ${attractionName}${locationLabel ? ` em ${locationLabel}` : ''}`,
    description: (attractionName: string, locationLabel: string): string =>
      `${attractionName}${locationLabel ? ` em ${locationLabel}` : ''}: atração fixa isolada com localização e informação técnica.`
  }
};

const VIDEO_DETAIL_SEO_COPY: Record<string, VideoDetailSeoCopy> = {
  en: {
    parkFallback: 'Park',
    itemFallback: 'Point of interest',
    videoFallback: 'Video',
    parkTitle: (videoTitle: string, parkName: string): string => `Video: ${videoTitle} at ${parkName}`,
    itemTitle: (videoTitle: string, itemName: string, parkName: string): string => `Video: ${videoTitle} for ${itemName} at ${parkName}`,
    parkDescription: (videoTitle: string, parkName: string): string => `Watch ${videoTitle} from ${parkName}.`,
    itemDescription: (videoTitle: string, itemName: string, parkName: string): string => `Watch ${videoTitle} for ${itemName} at ${parkName}.`
  },
  fr: {
    parkFallback: 'Parc',
    itemFallback: 'Point d’intérêt',
    videoFallback: 'Vidéo',
    parkTitle: (videoTitle: string, parkName: string): string => `Vidéo : ${videoTitle} à ${parkName}`,
    itemTitle: (videoTitle: string, itemName: string, parkName: string): string => `Vidéo : ${videoTitle} pour ${itemName} à ${parkName}`,
    parkDescription: (videoTitle: string, parkName: string): string => `Regarde ${videoTitle} de ${parkName}.`,
    itemDescription: (videoTitle: string, itemName: string, parkName: string): string => `Regarde ${videoTitle} pour ${itemName} à ${parkName}.`
  },
  es: {
    parkFallback: 'Parque',
    itemFallback: 'Punto de interés',
    videoFallback: 'Vídeo',
    parkTitle: (videoTitle: string, parkName: string): string => `Vídeo de ${videoTitle} en ${parkName}`,
    itemTitle: (videoTitle: string, itemName: string, parkName: string): string => `Vídeo de ${videoTitle} para ${itemName} en ${parkName}`,
    parkDescription: (videoTitle: string, parkName: string): string => `Mira ${videoTitle} de ${parkName}.`,
    itemDescription: (videoTitle: string, itemName: string, parkName: string): string => `Mira ${videoTitle} de ${itemName} en ${parkName}.`
  },
  de: {
    parkFallback: 'Park',
    itemFallback: 'Sehenswürdigkeit',
    videoFallback: 'Video',
    parkTitle: (videoTitle: string, parkName: string): string => `Parkvideo ${videoTitle} von ${parkName}`,
    itemTitle: (videoTitle: string, itemName: string, parkName: string): string => `Video ${videoTitle} zu ${itemName} in ${parkName}`,
    parkDescription: (videoTitle: string, parkName: string): string => `Sieh dir ${videoTitle} von ${parkName} an.`,
    itemDescription: (videoTitle: string, itemName: string, parkName: string): string => `Sieh dir ${videoTitle} zu ${itemName} in ${parkName} an.`
  },
  it: {
    parkFallback: 'Parco',
    itemFallback: 'Punto di interesse',
    videoFallback: 'Video',
    parkTitle: (videoTitle: string, parkName: string): string => `Video ${videoTitle} di ${parkName}`,
    itemTitle: (videoTitle: string, itemName: string, parkName: string): string => `Video ${videoTitle} per ${itemName} a ${parkName}`,
    parkDescription: (videoTitle: string, parkName: string): string => `Guarda ${videoTitle} di ${parkName}.`,
    itemDescription: (videoTitle: string, itemName: string, parkName: string): string => `Guarda ${videoTitle} per ${itemName} a ${parkName}.`
  },
  pl: {
    parkFallback: 'Park',
    itemFallback: 'Ciekawe miejsce',
    videoFallback: 'Wideo',
    parkTitle: (videoTitle: string, parkName: string): string => `Wideo: ${videoTitle} z ${parkName}`,
    itemTitle: (videoTitle: string, itemName: string, parkName: string): string => `Wideo: ${videoTitle} dla ${itemName} w ${parkName}`,
    parkDescription: (videoTitle: string, parkName: string): string => `Obejrzyj ${videoTitle} z ${parkName}.`,
    itemDescription: (videoTitle: string, itemName: string, parkName: string): string => `Obejrzyj ${videoTitle} dla ${itemName} w ${parkName}.`
  },
  nl: {
    parkFallback: 'Park',
    itemFallback: 'Bezienswaardigheid',
    videoFallback: 'Video',
    parkTitle: (videoTitle: string, parkName: string): string => `Videobeeld: ${videoTitle} van ${parkName}`,
    itemTitle: (videoTitle: string, itemName: string, parkName: string): string => `Videobeeld: ${videoTitle} voor ${itemName} in ${parkName}`,
    parkDescription: (videoTitle: string, parkName: string): string => `Bekijk ${videoTitle} van ${parkName}.`,
    itemDescription: (videoTitle: string, itemName: string, parkName: string): string => `Bekijk ${videoTitle} voor ${itemName} in ${parkName}.`
  },
  pt: {
    parkFallback: 'Parque',
    itemFallback: 'Ponto de interesse',
    videoFallback: 'Vídeo',
    parkTitle: (videoTitle: string, parkName: string): string => `Vídeo sobre ${videoTitle} em ${parkName}`,
    itemTitle: (videoTitle: string, itemName: string, parkName: string): string => `Vídeo sobre ${videoTitle} para ${itemName} em ${parkName}`,
    parkDescription: (videoTitle: string, parkName: string): string => `Vê ${videoTitle} de ${parkName}.`,
    itemDescription: (videoTitle: string, itemName: string, parkName: string): string => `Vê ${videoTitle} para ${itemName} em ${parkName}.`
  }
};

const STATIC_SEO_COPY: Record<string, Record<string, StaticSeoCopy>> = {
  en: {
    home: {
      title: 'Amusement Parks Fun — Explore parks, rides and destinations',
      description: DEFAULT_DESCRIPTION,
    },
    news: {
      title: 'Park and leisure news — Amusement Parks Fun',
      description: 'Follow amusement park, fairground and leisure news: openings, projects, safety and events, with cited sources.',
    },
    parks: {
      title: 'Amusement parks around the world — Amusement Parks Fun',
      description: 'Explore amusement parks, water parks and zoos around the world: opening hours, prices, weather, photos and attractions for every park, to plan your visit.',
    },
    sitemap: {
      title: 'Site map - Amusement Parks Fun',
      description: 'Explore the public sitemap for Amusement Parks Fun with parks, interactive maps, technical guides and reference pages.',
    },
    rankings: {
      title: 'Visitor rankings — Amusement Parks Fun',
      description: 'Discover parks, attractions, restaurants, hotels and services that visitors consistently rate highly.',
    },
    ratingMethodology: {
      title: 'How visitor rankings are calculated — Amusement Parks Fun',
      description: 'Understand the public rating scale, Bayesian score, evidence thresholds, park weights, ties and methodology history behind visitor rankings.',
    },
    technical: {
      title: 'Technical attraction guides - Amusement Parks Fun',
      description: 'Understand attraction systems, coaster lifts, restraints, trains, materials and other technical elements.',
    },
    manufacturers: {
      title: 'Attraction manufacturers — Amusement Parks Fun',
      description: 'Browse attraction and coaster manufacturers with their public profile, history and useful links.',
    },
    about: {
      title: 'About Amusement Parks Fun — Project and data approach',
      description: 'Learn about the Amusement Parks Fun project, its purpose, its public park portfolio and its careful data publication approach.',
    },
    contact: {
      title: 'Contact and requests — Amusement Parks Fun',
      description: 'Contact Amusement Parks Fun by email or leave a short protected message for the project administrators.',
    },
    versions: {
      title: 'Version history — Amusement Parks Fun',
      description: 'Follow the public version history of Amusement Parks Fun with short notes for each release.',
    },
    privacy: {
      title: 'Privacy policy — Amusement Parks Fun',
      description: 'Read how Amusement Parks Fun handles privacy, cookies, authentication data and analytics consent.',
    },
    notFound: {
      title: 'Page not found — Amusement Parks Fun',
      description: 'The requested page does not exist or is no longer available on Amusement Parks Fun.',
    },
    account: {
      title: 'Private account — Amusement Parks Fun',
      description: 'Private account page for Amusement Parks Fun users.',
    },
    admin: {
      title: 'Private administration — Amusement Parks Fun',
      description: 'Private administration page for Amusement Parks Fun.',
    },
  },
  fr: {
    manufacturers: {
      title: "Constructeurs d'attractions — Amusement Parks Fun",
      description: "Parcours les constructeurs d'attractions et de coasters avec leur fiche publique, leur histoire et leurs liens utiles.",
    },
    home: {
      title: 'Amusement Parks Fun — Explorer les parcs, attractions et destinations',
      description: 'Explore les parcs de loisirs du monde entier : horaires, tarifs, météo, photos, attractions et guides pratiques pour préparer ta visite.',
    },
    news: {
      title: 'Actualités des parcs et des loisirs — Amusement Parks Fun',
      description: 'Suis l’actualité des parcs d’attractions, des fêtes foraines et des loisirs : ouvertures, projets, sécurité et événements, avec des sources citées.',
    },
    parks: {
      title: 'Parcs de loisirs dans le monde — Amusement Parks Fun',
      description: 'Explore les parcs d\'attractions, parcs aquatiques et zoos du monde entier : horaires, tarifs, météo, photos et attractions de chaque parc pour préparer ta visite.',
    },
    sitemap: {
      title: 'Plan du site - Amusement Parks Fun',
      description: 'Explore le plan public d’Amusement Parks Fun avec les parcs, cartes interactives, dossiers techniques et pages de référence.',
    },
    rankings: {
      title: 'Classements — Amusement Parks Fun',
      description: 'Découvre les parcs, attractions, restaurants, hôtels et services les plus régulièrement appréciés des visiteurs.',
    },
    ratingMethodology: {
      title: 'Comment les classements sont calculés — Amusement Parks Fun',
      description: 'Comprends l’échelle de notes, le score bayésien, les seuils de preuve, les pondérations des parcs, les égalités et l’historique de la méthodologie.',
    },
    technical: {
      title: 'Dossiers techniques - Amusement Parks Fun',
      description: 'Explore les lifts, retenues, trains, matériaux et autres systèmes techniques des attractions.',
    },
    about: {
      title: 'À propos — Amusement Parks Fun',
      description: 'Découvre le projet Amusement Parks Fun, son objectif, son portefeuille public de parcs et sa démarche de publication des données.',
    },
    contact: {
      title: 'Contact et demandes — Amusement Parks Fun',
      description: 'Contacte Amusement Parks Fun par email ou laisse un message court et protégé aux administrateurs du projet.',
    },
    versions: {
      title: 'Historique des versions — Amusement Parks Fun',
      description: "Suis l'historique public des versions d'Amusement Parks Fun avec une note courte pour chaque mise en ligne.",
    },
    privacy: {
      title: 'Politique de confidentialité — Amusement Parks Fun',
      description: 'Consulte la manière dont Amusement Parks Fun gère la confidentialité, les cookies, les données de connexion et le consentement analytics.',
    },
    notFound: {
      title: 'Page introuvable — Amusement Parks Fun',
      description: 'La page demandée n’existe pas ou n’est plus disponible sur Amusement Parks Fun.',
    },
    account: {
      title: 'Compte privé — Amusement Parks Fun',
      description: 'Page privée de compte utilisateur Amusement Parks Fun.',
    },
    admin: {
      title: 'Administration privée — Amusement Parks Fun',
      description: 'Page privée d’administration Amusement Parks Fun.',
    },
  },

  es: {
    manufacturers: { title: 'Fabricantes de atracciones — Amusement Parks Fun', description: 'Explora fabricantes de atracciones y coasters con su ficha pública, historia y enlaces útiles.' },
    home: { title: 'Amusement Parks Fun — Explora parques, atracciones y destinos', description: 'Explora parques de ocio de todo el mundo: horarios, precios, tiempo, fotos, atracciones y guías prácticas para preparar tu visita.' },
    news: { title: 'Noticias de parques y ocio — Amusement Parks Fun', description: 'Sigue la actualidad de parques de atracciones, ferias y ocio: aperturas, proyectos, seguridad y eventos, con fuentes citadas.' },
    parks: { title: 'Parques de ocio del mundo — Amusement Parks Fun', description: 'Explora parques de atracciones, parques acuáticos y zoológicos de todo el mundo: horarios, precios, tiempo, fotos y atracciones de cada parque para preparar tu visita.' },
    sitemap: { title: 'Mapa del sitio - Amusement Parks Fun', description: 'Explora el mapa público de Amusement Parks Fun con parques, mapas interactivos, guías técnicas y páginas de referencia.' },
    rankings: { title: 'Clasificaciones — Amusement Parks Fun', description: 'Descubre parques, atracciones, restaurantes, hoteles y servicios valorados de forma constante por visitantes.' },
    ratingMethodology: { title: 'Cómo se calculan las clasificaciones — Amusement Parks Fun', description: 'Conoce la escala, la puntuación bayesiana, los umbrales de prueba, las ponderaciones, los empates y el historial de la metodología.' },
    technical: { title: 'Guías técnicas - Amusement Parks Fun', description: 'Explora lifts, sujeciones, trenes, materiales y otros sistemas técnicos de las atracciones.' },
    about: { title: 'Acerca de Amusement Parks Fun — Proyecto y datos', description: 'Conoce el proyecto Amusement Parks Fun, su objetivo y su enfoque cuidadoso de publicación de datos.' },
    contact: { title: 'Contacto y solicitudes — Amusement Parks Fun', description: 'Contacta con Amusement Parks Fun por correo o deja un mensaje breve y protegido para los administradores.' },
    versions: { title: 'Historial de versiones — Amusement Parks Fun', description: 'Sigue el historial público de versiones de Amusement Parks Fun con una nota breve por lanzamiento.' },
    privacy: { title: 'Política de privacidad — Amusement Parks Fun', description: 'Consulta cómo Amusement Parks Fun gestiona privacidad, cookies, datos de autenticación y consentimiento analítico.' },
    notFound: { title: 'Página no encontrada — Amusement Parks Fun', description: 'La página solicitada no existe o ya no está disponible en Amusement Parks Fun.' },
    account: { title: 'Cuenta — Amusement Parks Fun', description: 'Página privada de cuenta de usuario de Amusement Parks Fun.' },
    admin: { title: 'Administración — Amusement Parks Fun', description: 'Página privada de administración de Amusement Parks Fun.' },
  },
  de: {
    manufacturers: { title: 'Hersteller von Attraktionen — Amusement Parks Fun', description: 'Durchsuche Hersteller von Attraktionen und Coastern mit Profil, Geschichte und nützlichen Links.' },
    home: { title: 'Amusement Parks Fun — Parks, Attraktionen und Reiseziele entdecken', description: 'Entdecke Freizeitparks weltweit: Öffnungszeiten, Preise, Wetter, Fotos, Attraktionen und praktische Guides für deinen Besuch.' },
    news: { title: 'Aktuelles aus Parks und Freizeit — Amusement Parks Fun', description: 'Nachrichten aus Freizeitparks, von Volksfesten und Freizeitangeboten: Eröffnungen, Projekte, Sicherheit und Veranstaltungen, mit Quellenangaben.' },
    parks: { title: 'Freizeitparks weltweit — Amusement Parks Fun', description: 'Entdecke Freizeitparks, Wasserparks und Zoos weltweit: Öffnungszeiten, Preise, Wetter, Fotos und Attraktionen zu jedem Park für deine Besuchsplanung.' },
    sitemap: { title: 'Seitenübersicht - Amusement Parks Fun', description: 'Erkunde die öffentliche Sitemap von Amusement Parks Fun mit Parks, interaktiven Karten, Technik-Guides und Referenzseiten.' },
    rankings: { title: 'Ranglisten — Amusement Parks Fun', description: 'Entdecke Parks, Attraktionen, Restaurants, Hotels und Services, die Besucher dauerhaft hoch bewerten.' },
    ratingMethodology: { title: 'So werden Ranglisten berechnet — Amusement Parks Fun', description: 'Verstehe Skala, bayesschen Wert, Evidenzschwellen, Parkgewichtung, Gleichstände und den Verlauf der Ranglisten-Methodik.' },
    technical: { title: 'Technik-Guides - Amusement Parks Fun', description: 'Entdecke Lifts, Rückhaltesysteme, Züge, Materialien und weitere technische Systeme von Attraktionen.' },
    about: { title: 'Über Amusement Parks Fun — Projekt und Datenansatz', description: 'Erfahre mehr über das Projekt Amusement Parks Fun, seinen Zweck und seine sorgfältige Veröffentlichung von Daten.' },
    contact: { title: 'Kontakt und Anfragen — Amusement Parks Fun', description: 'Kontaktiere Amusement Parks Fun per E-Mail oder sende eine kurze geschützte Nachricht an die Administration.' },
    versions: { title: 'Versionsverlauf — Amusement Parks Fun', description: 'Verfolge den öffentlichen Versionsverlauf von Amusement Parks Fun mit kurzen Hinweisen je Version.' },
    privacy: { title: 'Datenschutzerklärung — Amusement Parks Fun', description: 'Lies, wie Amusement Parks Fun Datenschutz, Cookies, Anmeldedaten und Analytics-Zustimmung verarbeitet.' },
    notFound: { title: 'Seite nicht gefunden — Amusement Parks Fun', description: 'Die angeforderte Seite existiert nicht oder ist auf Amusement Parks Fun nicht mehr verfügbar.' },
    account: { title: 'Konto — Amusement Parks Fun', description: 'Private Kontoseite für Benutzer von Amusement Parks Fun.' },
    admin: { title: 'Adminbereich — Amusement Parks Fun', description: 'Private Administrationsseite von Amusement Parks Fun.' },
  },
  it: {
    manufacturers: { title: 'Costruttori di attrazioni — Amusement Parks Fun', description: 'Sfoglia costruttori di attrazioni e coaster con scheda pubblica, storia e link utili.' },
    home: { title: 'Amusement Parks Fun — Esplora parchi, attrazioni e destinazioni', description: 'Esplora parchi divertimento in tutto il mondo: orari, prezzi, meteo, foto, attrazioni e guide pratiche per preparare la tua visita.' },
    news: { title: 'Notizie su parchi e tempo libero — Amusement Parks Fun', description: 'Segui le notizie su parchi divertimento, fiere e tempo libero: aperture, progetti, sicurezza ed eventi, con fonti citate.' },
    parks: { title: 'Parchi divertimento nel mondo — Amusement Parks Fun', description: 'Esplora parchi divertimento, parchi acquatici e zoo in tutto il mondo: orari, prezzi, meteo, foto e attrazioni di ogni parco per preparare la tua visita.' },
    sitemap: { title: 'Mappa del sito - Amusement Parks Fun', description: 'Esplora la mappa pubblica di Amusement Parks Fun con parchi, mappe interattive, guide tecniche e pagine di riferimento.' },
    rankings: { title: 'Classifiche — Amusement Parks Fun', description: 'Scopri parchi, attrazioni, ristoranti, hotel e servizi valutati con continuità dai visitatori.' },
    ratingMethodology: { title: 'Come vengono calcolate le classifiche — Amusement Parks Fun', description: 'Comprendi scala, punteggio bayesiano, soglie di prova, pesi dei parchi, parità e cronologia della metodologia.' },
    technical: { title: 'Guide tecniche - Amusement Parks Fun', description: 'Esplora lift, sistemi di ritenuta, treni, materiali e altri sistemi tecnici delle attrazioni.' },
    about: { title: 'Informazioni su Amusement Parks Fun — Progetto e dati', description: 'Scopri il progetto Amusement Parks Fun, il suo obiettivo e il suo approccio prudente alla pubblicazione dei dati.' },
    contact: { title: 'Contatto — Amusement Parks Fun', description: 'Contatta Amusement Parks Fun via email o lascia un breve messaggio protetto agli amministratori.' },
    versions: { title: 'Cronologia versioni — Amusement Parks Fun', description: 'Segui la cronologia pubblica delle versioni di Amusement Parks Fun con brevi note per ogni rilascio.' },
    privacy: { title: 'Informativa sulla privacy — Amusement Parks Fun', description: 'Leggi come Amusement Parks Fun gestisce privacy, cookie, dati di autenticazione e consenso analytics.' },
    notFound: { title: 'Pagina non trovata — Amusement Parks Fun', description: 'La pagina richiesta non esiste o non è più disponibile su Amusement Parks Fun.' },
    account: { title: 'Area account — Amusement Parks Fun', description: 'Pagina privata dell’account utente Amusement Parks Fun.' },
    admin: { title: 'Amministrazione — Amusement Parks Fun', description: 'Pagina privata di amministrazione Amusement Parks Fun.' },
  },
  pl: {
    manufacturers: { title: 'Producenci atrakcji — Amusement Parks Fun', description: 'Przeglądaj producentów atrakcji i coasterów z publicznym profilem, historią i przydatnymi linkami.' },
    home: { title: 'Amusement Parks Fun — Odkrywaj parki, atrakcje i kierunki', description: 'Odkrywaj parki rozrywki na całym świecie: godziny otwarcia, ceny, pogoda, zdjęcia, atrakcje i praktyczne przewodniki do planowania wizyty.' },
    news: { title: 'Aktualności o parkach i rekreacji — Amusement Parks Fun', description: 'Śledź aktualności o parkach rozrywki, jarmarkach i rekreacji: otwarcia, projekty, bezpieczeństwo i wydarzenia, z podanymi źródłami.' },
    parks: { title: 'Parki rozrywki na świecie — Amusement Parks Fun', description: 'Odkryj parki rozrywki, aquaparki i zoo na całym świecie: godziny otwarcia, ceny, pogoda, zdjęcia i atrakcje każdego parku, aby zaplanować wizytę.' },
    sitemap: { title: 'Mapa strony - Amusement Parks Fun', description: 'Przeglądaj publiczną mapę Amusement Parks Fun z parkami, interaktywnymi mapami, przewodnikami technicznymi i stronami referencyjnymi.' },
    rankings: { title: 'Rankingi — Amusement Parks Fun', description: 'Odkrywaj parki, atrakcje, restauracje, hotele i usługi stale wysoko oceniane przez odwiedzających.' },
    ratingMethodology: { title: 'Jak obliczamy rankingi — Amusement Parks Fun', description: 'Poznaj skalę ocen, wynik bayesowski, progi dowodów, wagi parków, remisy i historię metodologii.' },
    technical: { title: 'Przewodniki techniczne - Amusement Parks Fun', description: 'Poznaj windy, zabezpieczenia, pociągi, materiały i inne systemy techniczne atrakcji.' },
    about: { title: 'O Amusement Parks Fun — Projekt i dane', description: 'Poznaj projekt Amusement Parks Fun, jego cel oraz ostrożne podejście do publikacji danych.' },
    contact: { title: 'Kontakt i zgłoszenia — Amusement Parks Fun', description: 'Skontaktuj się z Amusement Parks Fun e-mailem lub zostaw krótką chronioną wiadomość dla administratorów.' },
    versions: { title: 'Historia wersji — Amusement Parks Fun', description: 'Śledź publiczną historię wersji Amusement Parks Fun z krótkimi notatkami dla każdego wydania.' },
    privacy: { title: 'Polityka prywatności — Amusement Parks Fun', description: 'Sprawdź, jak Amusement Parks Fun zarządza prywatnością, cookies, danymi logowania i zgodą analityczną.' },
    notFound: { title: 'Nie znaleziono strony — Amusement Parks Fun', description: 'Żądana strona nie istnieje albo nie jest już dostępna w Amusement Parks Fun.' },
    account: { title: 'Konto użytkownika — Amusement Parks Fun', description: 'Prywatna strona konta użytkownika Amusement Parks Fun.' },
    admin: { title: 'Administracja — Amusement Parks Fun', description: 'Prywatna strona administracyjna Amusement Parks Fun.' },
  },
  nl: {
    manufacturers: { title: 'Attractiebouwers — Amusement Parks Fun', description: 'Bekijk attractie- en coasterbouwers met publiek profiel, geschiedenis en nuttige links.' },
    home: { title: 'Amusement Parks Fun — Ontdek parken, attracties en bestemmingen', description: 'Ontdek pretparken over de hele wereld: openingstijden, prijzen, weer, foto\'s, attracties en praktische gidsen voor je bezoek.' },
    news: { title: 'Nieuws over parken en vrije tijd — Amusement Parks Fun', description: 'Volg het nieuws over pretparken, kermissen en vrijetijdsbesteding: openingen, projecten, veiligheid en evenementen, met bronvermelding.' },
    parks: { title: 'Pretparken wereldwijd — Amusement Parks Fun', description: 'Ontdek attractieparken, waterparken en dierentuinen over de hele wereld: openingstijden, prijzen, weer, foto\'s en attracties van elk park om je bezoek voor te bereiden.' },
    sitemap: { title: 'Websitekaart - Amusement Parks Fun', description: 'Bekijk de publieke sitemap van Amusement Parks Fun met parken, interactieve kaarten, technische gidsen en referentiepagina’s.' },
    rankings: { title: 'Ranglijsten — Amusement Parks Fun', description: 'Ontdek parken, attracties, restaurants, hotels en services die bezoekers blijvend hoog beoordelen.' },
    ratingMethodology: { title: 'Hoe ranglijsten worden berekend — Amusement Parks Fun', description: 'Begrijp de schaal, Bayesiaanse score, bewijsdrempels, parkweging, gelijke standen en geschiedenis van de methodologie.' },
    technical: { title: 'Technische gidsen - Amusement Parks Fun', description: 'Ontdek liften, beugels, treinen, materialen en andere technische systemen van attracties.' },
    about: { title: 'Over Amusement Parks Fun — Project en data-aanpak', description: 'Lees meer over het Amusement Parks Fun-project, het doel en de zorgvuldige aanpak voor datapublicatie.' },
    contact: { title: 'Contact opnemen — Amusement Parks Fun', description: 'Neem contact op met Amusement Parks Fun per e-mail of laat een kort beschermd bericht achter voor de beheerders.' },
    versions: { title: 'Versiegeschiedenis — Amusement Parks Fun', description: 'Volg de publieke versiegeschiedenis van Amusement Parks Fun met korte notities per release.' },
    privacy: { title: 'Privacybeleid — Amusement Parks Fun', description: 'Lees hoe Amusement Parks Fun omgaat met privacy, cookies, authenticatiegegevens en analytics-toestemming.' },
    notFound: { title: 'Pagina niet gevonden — Amusement Parks Fun', description: 'De gevraagde pagina bestaat niet of is niet meer beschikbaar op Amusement Parks Fun.' },
    account: { title: 'Gebruikersaccount — Amusement Parks Fun', description: 'Privé-accountpagina voor gebruikers van Amusement Parks Fun.' },
    admin: { title: 'Administratie — Amusement Parks Fun', description: 'Privé-administratiepagina van Amusement Parks Fun.' },
  },
  pt: {
    manufacturers: { title: 'Fabricantes de atrações — Amusement Parks Fun', description: 'Explore fabricantes de atrações e coasters com perfil público, história e links úteis.' },
    home: { title: 'Amusement Parks Fun — Explore parques, atrações e destinos', description: 'Explore parques de diversão em todo o mundo: horários, preços, meteorologia, fotos, atrações e guias práticos para preparar a tua visita.' },
    news: { title: 'Notícias de parques e lazer — Amusement Parks Fun', description: 'Acompanhe as notícias de parques de diversões, feiras e lazer: aberturas, projetos, segurança e eventos, com fontes citadas.' },
    parks: { title: 'Parques de diversão no mundo — Amusement Parks Fun', description: 'Explora parques de diversões, parques aquáticos e zoológicos de todo o mundo: horários, preços, meteorologia, fotos e atrações de cada parque para preparares a tua visita.' },
    sitemap: { title: 'Mapa do site - Amusement Parks Fun', description: 'Explora o mapa público do Amusement Parks Fun com parques, mapas interativos, guias técnicos e páginas de referência.' },
    rankings: { title: 'Classificações — Amusement Parks Fun', description: 'Descubra parques, atrações, restaurantes, hotéis e serviços avaliados de forma consistente pelos visitantes.' },
    ratingMethodology: { title: 'Como são calculadas as classificações — Amusement Parks Fun', description: 'Compreende a escala, a pontuação bayesiana, os limiares de prova, os pesos dos parques, os empates e o histórico da metodologia.' },
    technical: { title: 'Guias técnicos - Amusement Parks Fun', description: 'Explora lifts, retenções, trens, materiais e outros sistemas técnicos das atrações.' },
    about: { title: 'Sobre o Amusement Parks Fun — Projeto e dados', description: 'Conheça o projeto Amusement Parks Fun, seu objetivo e sua abordagem cuidadosa de publicação de dados.' },
    contact: { title: 'Contacto e pedidos — Amusement Parks Fun', description: 'Contacte o Amusement Parks Fun por email ou deixe uma mensagem curta e protegida para a administração.' },
    versions: { title: 'Histórico de versões — Amusement Parks Fun', description: 'Acompanhe o histórico público de versões do Amusement Parks Fun com notas curtas por lançamento.' },
    privacy: { title: 'Política de privacidade — Amusement Parks Fun', description: 'Leia como o Amusement Parks Fun trata privacidade, cookies, dados de autenticação e consentimento analítico.' },
    notFound: { title: 'Página não encontrada — Amusement Parks Fun', description: 'A página solicitada não existe ou já não está disponível no Amusement Parks Fun.' },
    account: { title: 'Conta — Amusement Parks Fun', description: 'Página privada da conta de usuário do Amusement Parks Fun.' },
    admin: { title: 'Administração — Amusement Parks Fun', description: 'Página privada de administração do Amusement Parks Fun.' },
  },
};

@Injectable({
  providedIn: 'root'
})
export class SeoService {
  private readonly managedAlternateSelector: string = 'link[rel="alternate"][data-managed-by="amusementpark-seo"]';
  private readonly managedOpenGraphLocaleAlternateSelector: string = 'meta[property="og:locale:alternate"][data-managed-by="amusementpark-seo"]';
  private readonly canonicalSelector: string = 'link[rel="canonical"]';

  constructor(
    private readonly title: Title,
    private readonly meta: Meta,
    private readonly canonicalUrlService: CanonicalUrlService,
    private readonly hreflangService: HreflangService,
    private readonly jsonLdService: JsonLdService,
    private readonly routePolicy: SeoRoutePolicyService,
    private readonly ssrRedirectService: SsrRedirectService,
    @Inject(DOCUMENT) private readonly document: Document
  ) {
  }

  applyRouteDefaults(url: string): void {
    const language: string = this.resolveLanguageFromUrl(url);

    if (this.routePolicy.isLanguageEntryRoute(url)) {
      this.apply({
        title: LANGUAGE_ENTRY_TITLE,
        description: LANGUAGE_ENTRY_DESCRIPTION,
        canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl('/'),
        robots: 'index,follow',
        alternates: this.hreflangService.buildAlternates('/'),
        openGraphLocale: null
      });
      return;
    }

    if (this.isAdminRoute(url)) {
      this.apply(this.buildStaticRouteData('admin', language, url, 'noindex,nofollow'));
      return;
    }

    if (this.isAccountRoute(url)) {
      this.apply(this.buildStaticRouteData('account', language, url, 'noindex,nofollow'));
      return;
    }

    if (this.routePolicy.isTripInvitationRoute(url)) {
      const canonicalPath: string = `/${language}/trip-invitations`;
      this.apply({
        title: SITE_NAME,
        description: DEFAULT_DESCRIPTION,
        canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(canonicalPath),
        robots: 'noindex,nofollow,noarchive',
        alternates: [],
        jsonLd: [this.buildBreadcrumbJsonLd([
          {
            name: this.resolveHomeBreadcrumbLabel(language),
            url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`)
          },
          {
            name: this.resolveTripInvitationBreadcrumbLabel(language),
            url: this.canonicalUrlService.buildAbsoluteUrl(canonicalPath)
          }
        ])]
      });
      return;
    }

    if (this.routePolicy.isSharedUserRankingRoute(url) || this.routePolicy.isSharedVisitRecapRoute(url)) {
      this.apply({
        title: SITE_NAME,
        description: DEFAULT_DESCRIPTION,
        canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(url),
        robots: 'noindex,nofollow,noarchive',
        alternates: []
      });
      return;
    }

    if (this.isFilteredPublicParkItemsRoute(url) || this.isFilteredPublicParkZonesRoute(url) || this.isFilteredPublicParkZoneRoute(url) || this.isFilteredPublicParkImagesRoute(url) || this.isFilteredPublicParkItemImagesRoute(url) || this.isFilteredPublicParkVideosRoute(url) || this.isFilteredPublicParkItemVideosRoute(url) || this.isFilteredPublicParkWeatherRoute(url) || this.isFilteredPublicParkOpeningHoursRoute(url)) {
      this.apply({
        title: SITE_NAME,
        description: DEFAULT_DESCRIPTION,
        canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(url),
        robots: 'noindex,follow',
        alternates: [],
      });
      return;
    }

    const staticRouteKey: string | null = this.resolveStaticRouteKey(url);
    if (staticRouteKey === 'notFound' || staticRouteKey === 'sitemap' || staticRouteKey === 'parks' || staticRouteKey === 'manufacturers') {
      // Paginated public lists become indexable only after their requested page has loaded.
      this.applyNoindexFallbackSeo(staticRouteKey, language);
      return;
    }

    if (staticRouteKey) {
      const isIndexableStaticPage: boolean = !this.hasSignificantQueryString(url);
      const routeData: SeoRouteData = this.buildStaticRouteData(
        staticRouteKey,
        language,
        url,
        isIndexableStaticPage ? 'index,follow' : 'noindex,follow'
      );
      this.apply(isIndexableStaticPage ? routeData : { ...routeData, alternates: [], jsonLd: [] });
      return;
    }

    if (this.routePolicy.isDynamicPublicDetailRoute(url)) {
      this.applyPendingDynamicRouteSeo(language);
      return;
    }

    this.applyNoindexFallbackSeo('notFound', language);
  }

  applyHomeSeo(language: string, url: string): void {
    this.apply(this.buildStaticRouteData('home', language, url, 'index,follow'));
  }

  /** Called only for a successfully resolved, nonempty HTML sitemap page. */
  applyPublicSitemapSeo(language: string, nodeIds: readonly string[], page: number, breadcrumbLabels: readonly string[]): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const rootPath: string = `/${normalizedLanguage}/sitemap`;
    const rootUrl: string = this.canonicalUrlService.buildAbsoluteUrl(rootPath);
    const rootCopy: StaticSeoCopy = this.resolveStaticCopy('sitemap', normalizedLanguage);
    const copy = resolvePublicSitemapSeoCopy(normalizedLanguage);
    const context: string = breadcrumbLabels.map(label => normalizeSeoText(label, copy.label)).join(' · ');
    const pageLabel: string = `${copy.pageLabel} ${page}`;
    const canonicalUrl: string = buildPublicSitemapCanonicalUrl(rootUrl, nodeIds, page);
    const breadcrumbs: Array<{ name: string; url: string }> = [
      { name: copy.label, url: rootUrl },
      ...breadcrumbLabels.map((label: string, index: number) => ({
        name: label,
        url: buildPublicSitemapCanonicalUrl(rootUrl, nodeIds.slice(0, index + 1))
      })),
      ...(page > 1 ? [{ name: pageLabel, url: canonicalUrl }] : [])
    ];

    this.apply({
      title: context || page > 1
        ? `${context ? `${context} — ` : ''}${copy.label}${page > 1 ? ` · ${pageLabel}` : ''} — ${SITE_NAME}`
        : rootCopy.title,
      description: `${context ? copy.description(context) : rootCopy.description}${page > 1 ? ` ${pageLabel}.` : ''}`,
      canonicalUrl,
      robots: 'index,follow',
      // Branch IDs, translations and page counts do not establish real cross-language equivalents.
      alternates: nodeIds.length === 0 && page === 1 ? this.hreflangService.buildAlternates(rootPath) : [],
      jsonLd: [this.buildBreadcrumbJsonLd(breadcrumbs)]
    });
  }

  applyParkFitSeo(title: string, description: string, url: string): void {
    this.apply({
      title: truncateSeoText(normalizeSeoText(title, SITE_NAME), 70),
      description: truncateSeoText(normalizeSeoText(description, DEFAULT_DESCRIPTION), 170),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(url),
      robots: 'noindex,nofollow,noarchive',
      alternates: [],
      jsonLd: []
    });
  }

  applyParkFitResultsSeo(
    title: string,
    description: string,
    url: string,
    language: string,
    homeLabel: string,
    parkFitLabel: string,
    resultsLabel: string
  ): void {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    this.apply({
      title: truncateSeoText(normalizeSeoText(title, SITE_NAME), 70),
      description: truncateSeoText(normalizeSeoText(description, DEFAULT_DESCRIPTION), 170),
      canonicalUrl,
      robots: 'noindex,nofollow,noarchive',
      alternates: [],
      jsonLd: [this.buildBreadcrumbJsonLd([
        {
          name: normalizeSeoText(homeLabel, 'Home'),
          url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`)
        },
        {
          name: normalizeSeoText(parkFitLabel, 'Park Fit'),
          url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/park-fit`)
        },
        {
          name: normalizeSeoText(resultsLabel, title),
          url: canonicalUrl
        }
      ])]
    });
  }

  applyParkFitComparisonSeo(
    title: string,
    description: string,
    url: string,
    language: string,
    homeLabel: string,
    parkFitLabel: string,
    resultsLabel: string,
    comparisonLabel: string
  ): void {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    this.apply({
      title: truncateSeoText(normalizeSeoText(title, SITE_NAME), 70),
      description: truncateSeoText(normalizeSeoText(description, DEFAULT_DESCRIPTION), 170),
      canonicalUrl,
      robots: 'noindex,nofollow,noarchive',
      alternates: [],
      jsonLd: [this.buildBreadcrumbJsonLd([
        { name: normalizeSeoText(homeLabel, 'Home'), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
        { name: normalizeSeoText(parkFitLabel, 'Park Fit'), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/park-fit`) },
        { name: normalizeSeoText(resultsLabel, 'Results'), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/park-fit/results`) },
        { name: normalizeSeoText(comparisonLabel, title), url: canonicalUrl }
      ])]
    });
  }

  applySharedUserRankingSeo(
    title: string,
    description: string,
    url: string,
    imageUrl: string,
    imageAlt: string
  ): void {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const absoluteImageUrl: string = new URL(imageUrl, canonicalUrl).href;
    this.apply({
      title: truncateSeoText(normalizeSeoText(title, SITE_NAME), 70),
      description: truncateSeoText(normalizeSeoText(description, title), 170),
      canonicalUrl,
      robots: 'noindex,nofollow,noarchive',
      alternates: [],
      imageUrl: absoluteImageUrl,
      imageAlt: normalizeSeoText(imageAlt, title),
      jsonLd: []
    });
  }

  applySharedVisitRecapSeo(
    title: string,
    description: string,
    url: string,
    imageUrl: string,
    imageAlt: string,
    breadcrumbs: unknown[]
  ): void {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    this.apply({
      title: truncateSeoText(normalizeSeoText(title, SITE_NAME), 70),
      description: truncateSeoText(normalizeSeoText(description, title), 170),
      canonicalUrl,
      robots: 'noindex,nofollow,noarchive',
      alternates: [],
      imageUrl: new URL(imageUrl, canonicalUrl).href,
      imageAlt: normalizeSeoText(imageAlt, title),
      jsonLd: breadcrumbs
    });
  }

  applyParkListSeo(language: string, url: string, resolvedPage: number | null = null, stats: ParksDirectorySeoStats | null = null): void {
    this.applyPublicDirectorySeo('parks', language, url, resolvedPage, stats);
  }

  applyManufacturersListSeo(language: string, url: string, resolvedPage: number | null = null): void {
    this.applyPublicDirectorySeo('manufacturers', language, url, resolvedPage);
  }

  private applyPublicDirectorySeo(directory: PublicDirectoryKind, language: string, url: string, resolvedPage: number | null, stats: ParksDirectorySeoStats | null = null): void {
    const params: URLSearchParams = new URL(url, 'https://amusement-parks.fun').searchParams;
    const location = resolvePublicDirectoryLocation({
      keys: Array.from(params.keys()), get: key => params.get(key), getAll: key => params.getAll(key)
    });
    if (!location.isValid || resolvedPage === null || resolvedPage !== location.page) {
      this.applyNoindexFallbackSeo(directory, language);
      return;
    }

    const normalizedLanguage: string = this.normalizeLanguage(language);
    const rootPath: string = buildPublicDirectoryPagePath(normalizedLanguage, directory, 1);
    const rootUrl: string = this.canonicalUrlService.buildAbsoluteUrl(rootPath);
    const canonicalUrl: string = `${rootUrl}${resolvedPage > 1 ? `?page=${resolvedPage}` : ''}`;
    const routeData = this.buildStaticRouteData(directory, normalizedLanguage, rootPath, location.isIndexable ? 'index,follow' : 'noindex,follow');
    const directoryDescription: string = directory === 'parks' && stats && stats.totalParks > 0 && stats.countryCount > 0
      ? (PARKS_DIRECTORY_SEO_COPY[normalizedLanguage] ?? PARKS_DIRECTORY_SEO_COPY[SEO_DEFAULT_LANGUAGE])
        .coverageDescription(stats.totalParks, stats.countryCount)
      : routeData.description;
    const pageLabel: string = `${resolvePaginationLabels(normalizedLanguage).page} ${resolvedPage}`;
    const listLabel: string = directory === 'parks'
      ? this.resolveParksBreadcrumbLabel(normalizedLanguage)
      : this.resolveManufacturersBreadcrumbLabel(normalizedLanguage);
    this.apply({
      ...routeData,
      description: directoryDescription,
      title: `${routeData.title}${resolvedPage > 1 ? ` · ${pageLabel}` : ''}`,
      canonicalUrl,
      // A validated tracking variant still needs its clean canonical for normal SSR readiness/cache.
      alternates: location.isIndexable && resolvedPage === 1 ? routeData.alternates : [],
      jsonLd: location.isIndexable ? [this.buildBreadcrumbJsonLd([
        { name: this.resolveHomeBreadcrumbLabel(normalizedLanguage), url: this.canonicalUrlService.buildAbsoluteUrl(`/${normalizedLanguage}/home`) },
        { name: listLabel, url: rootUrl },
        ...(resolvedPage > 1 ? [{ name: pageLabel, url: canonicalUrl }] : [])
      ])] : []
    });
  }

  applyTechnicalPageSeo(page: TechnicalPage, language: string, url: string): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: TechnicalPageSeoCopy = TECHNICAL_PAGE_SEO_COPY[normalizedLanguage] ?? TECHNICAL_PAGE_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const pageTitle: string = this.normalizeOptionalText(resolveLocalizedText(page.titles, normalizedLanguage, page.slug)) ?? page.slug;
    const pageDescription: string = this.resolveExactLocalizedText(page.summaries, normalizedLanguage)
      ?? copy.description(pageTitle);

    this.apply({
      title: `${copy.title(pageTitle)} - ${SITE_NAME}`,
      description: truncateSeoText(pageDescription, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(url),
      robots: 'index,follow',
      alternates: this.hreflangService.buildAlternates(url),
      imageUrl: this.resolveImageIdAbsoluteUrl(this.resolveTechnicalPageImageId(page)) ?? undefined,
      imageAlt: pageTitle,
      jsonLd: [this.buildTechnicalPageBreadcrumbJsonLd(pageTitle, url)]
    });
  }

  applyNotFoundSeo(language: string, url: string): void {
    if (this.isAdminRoute(url) || this.isAccountRoute(url)) {
      this.applyRouteDefaults(url);
      return;
    }

    this.applyNoindexFallbackSeo('notFound', language);
  }

  applyParkDetailSeo(
    park: ParkDetailViewModel,
    language: string,
    url: string,
    canonicalPath: string | null = null,
    socialImageId: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkDetailSeoCopy = PARK_DETAIL_SEO_COPY[normalizedLanguage] ?? PARK_DETAIL_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const lifecycleCopy: ParkLifecycleSeoCopy = PARK_LIFECYCLE_SEO_COPY[normalizedLanguage]
      ?? PARK_LIFECYCLE_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const locationLabel: string = this.buildParkDetailLocationLabel(park, normalizedLanguage);
    const lifecycleStatus: NonOperatingParkStatus | null = park.status === 'Operating' ? null : park.status;
    const lifecycleStatusLabel: string | null = lifecycleStatus ? lifecycleCopy.statusLabels[lifecycleStatus] : null;
    const intentionKeys: ParkDetailIntentionKey[] = lifecycleStatusLabel
      ? []
      : this.resolveParkDetailIntentionKeys(park);
    const intentionsLabel: string | null = intentionKeys.length > 0
      ? this.joinParkDetailIntentions(intentionKeys, normalizedLanguage)
      : null;
    const title: string = lifecycleStatusLabel
      ? lifecycleCopy.title(park.name, locationLabel, lifecycleStatusLabel)
      : this.buildParkDetailTitle(copy, park.name, locationLabel, intentionKeys, normalizedLanguage);
    const descriptionFallback: string = lifecycleStatusLabel
      ? lifecycleCopy.description(park.name, locationLabel, lifecycleStatusLabel)
      : copy.description(park.name, locationLabel, intentionsLabel);
    const descriptionSource: string | null = lifecycleStatusLabel ? null : park.description;
    const description: string = truncateSeoText(normalizeSeoDescription(descriptionSource, descriptionFallback), 160);
    const imageUrl: string | undefined = this.resolveImageIdAbsoluteUrl(this.resolveParkDetailSocialImageId(park, socialImageId)) ?? undefined;

    this.apply({
      title: `${title} — ${SITE_NAME}`,
      description,
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: 'index,follow',
      alternates: this.hreflangService.buildAlternates(seoUrl),
      imageUrl,
      imageAlt: park.name,
      jsonLd: this.buildParkDetailJsonLd(park, seoUrl, description, imageUrl)
    });
  }

  applyParkImagesSeo(
    park: Park,
    language: string,
    url: string,
    totalImages: number = 0,
    socialImageId: string | null = null,
    canonicalPath: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkImagesSeoCopy = PARK_IMAGES_SEO_COPY[normalizedLanguage] ?? PARK_IMAGES_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const parkName: string = this.normalizeOptionalText(park.name) ?? copy.parkFallback;
    const locationLabel: string = this.buildLocalizedLocationLabel(park, normalizedLanguage);
    const titleSuffix: string = locationLabel ? ` — ${locationLabel}` : '';
    const description: string = copy.description(parkName, locationLabel, totalImages);
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && isParkImageGalleryPageIndexable();

    this.apply({
      title: `${copy.titlePrefix} ${parkName}${titleSuffix} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(socialImageId) ?? undefined,
      imageAlt: parkName,
      jsonLd: isIndexable
        ? [this.buildParkSubpageBreadcrumbJsonLd(park, seoUrl, this.resolveParkImagesBreadcrumbLabel(normalizedLanguage, parkName))]
        : []
    });
  }

  applyParkItemImagesSeo(
    item: ParkItem,
    park: Park,
    language: string,
    url: string,
    totalImages: number = 0,
    socialImageId: string | null = null,
    canonicalPath: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkItemImagesSeoCopy = PARK_ITEM_IMAGES_SEO_COPY[normalizedLanguage] ?? PARK_ITEM_IMAGES_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const itemName: string = this.normalizeOptionalText(item.name) ?? copy.itemFallback;
    const parkName: string = this.normalizeOptionalText(park.name) ?? '';
    const locationLabel: string = this.buildLocalizedLocationLabel(park, normalizedLanguage);
    const titleContext: string = [parkName, locationLabel].filter((value: string) => value.length > 0).join(' — ');
    const titleSuffix: string = titleContext ? ` — ${titleContext}` : '';
    const description: string = copy.description(itemName, parkName, locationLabel, totalImages);
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && isParkItemImageGalleryPageIndexable();

    this.apply({
      title: `${copy.titlePrefix} ${itemName}${titleSuffix} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(socialImageId) ?? undefined,
      imageAlt: itemName,
      jsonLd: isIndexable
        ? [this.buildParkItemImagesBreadcrumbJsonLd(item, park, seoUrl, this.resolveParkItemImagesBreadcrumbLabel(normalizedLanguage, itemName))]
        : []
    });
  }

  applyParkVideosSeo(
    park: Park,
    language: string,
    url: string,
    totalVideos: number = 0,
    primaryVideoThumbnailPathOrUrl: string | null = null,
    parkImageId: string | null = null,
    canonicalPath: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkVideosSeoCopy = PARK_VIDEOS_SEO_COPY[normalizedLanguage] ?? PARK_VIDEOS_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const parkName: string = this.normalizeOptionalText(park.name) ?? copy.parkFallback;
    const locationLabel: string = this.buildLocalizedLocationLabel(park, normalizedLanguage);
    const titleSuffix: string = locationLabel ? ` — ${locationLabel}` : '';
    const description: string = copy.description(parkName, locationLabel, totalVideos);
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && isCollectionIndexable(totalVideos);

    this.apply({
      title: `${copy.titlePrefix} ${parkName}${titleSuffix} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl) : [],
      imageUrl: this.resolveInternalImageIdAbsoluteUrl(primaryVideoThumbnailPathOrUrl)
        ?? this.resolveImageIdAbsoluteUrl(parkImageId)
        ?? undefined,
      imageAlt: parkName,
      jsonLd: isIndexable
        ? [this.buildParkSubpageBreadcrumbJsonLd(park, seoUrl, this.resolveParkVideosBreadcrumbLabel(normalizedLanguage, parkName))]
        : []
    });
  }

  applyParkItemVideosSeo(
    item: ParkItem,
    park: Park,
    language: string,
    url: string,
    totalVideos: number = 0,
    primaryVideoThumbnailPathOrUrl: string | null = null,
    itemImageId: string | null = null,
    parkImageId: string | null = null,
    canonicalPath: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkItemVideosSeoCopy = PARK_ITEM_VIDEOS_SEO_COPY[normalizedLanguage] ?? PARK_ITEM_VIDEOS_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const itemName: string = this.normalizeOptionalText(item.name) ?? copy.itemFallback;
    const parkName: string = this.normalizeOptionalText(park.name) ?? '';
    const locationLabel: string = this.buildLocalizedLocationLabel(park, normalizedLanguage);
    const titleContext: string = [parkName, locationLabel].filter((value: string) => value.length > 0).join(' — ');
    const titleSuffix: string = titleContext ? ` — ${titleContext}` : '';
    const description: string = copy.description(itemName, parkName, locationLabel, totalVideos);
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && isCollectionIndexable(totalVideos);

    this.apply({
      title: `${copy.titlePrefix} ${itemName}${titleSuffix} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl) : [],
      imageUrl: this.resolveInternalImageIdAbsoluteUrl(primaryVideoThumbnailPathOrUrl)
        ?? this.resolveImageIdAbsoluteUrl(itemImageId)
        ?? this.resolveImageIdAbsoluteUrl(parkImageId)
        ?? undefined,
      imageAlt: itemName,
      jsonLd: isIndexable
        ? [this.buildParkItemSubpageBreadcrumbJsonLd(item, park, seoUrl, this.resolveParkItemVideosBreadcrumbLabel(normalizedLanguage, itemName))]
        : []
    });
  }

  applyCommentsSeo(
    thread: CommentThread,
    language: string,
    url: string,
    canonicalPath: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: CommentsSeoCopy = COMMENTS_SEO_COPY[normalizedLanguage] ?? COMMENTS_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const targetName: string = this.normalizeOptionalText(thread.targetName) ?? 'Amusement Parks Fun';
    const officialBody: string = resolveLocalizedText(
      thread.comments.find((comment) => comment.isOfficial)?.bodies,
      normalizedLanguage,
      ''
    );
    const description: string = normalizeSeoText(
      stripHtml(officialBody),
      copy.description(targetName, thread.comments.length)
    );
    const park: Park = {
      id: thread.parkId,
      name: thread.parkName ?? targetName
    } as Park;
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && isCommentThreadIndexable(thread.comments.length);
    const jsonLd: unknown = thread.targetType === 'ParkItem'
      ? this.buildParkItemSubpageBreadcrumbJsonLd(
        { id: thread.targetId, parkId: thread.parkId, name: targetName } as ParkItem,
        park,
        seoUrl,
        copy.breadcrumbLabel
      )
      : this.buildParkSubpageBreadcrumbJsonLd(park, seoUrl, copy.breadcrumbLabel);

    this.apply({
      title: `${copy.title(targetName)} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl) : [],
      jsonLd: isIndexable ? [jsonLd] : []
    });
  }

  applyParkVideoSeo(
    video: VideoDto,
    park: Park,
    language: string,
    url: string,
    parkImageId: string | null = null,
    canonicalPath: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: VideoDetailSeoCopy = VIDEO_DETAIL_SEO_COPY[normalizedLanguage] ?? VIDEO_DETAIL_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const videoTitle: string = this.resolveVideoTitle(video, normalizedLanguage);
    const parkName: string = this.normalizeOptionalText(park.name) ?? copy.parkFallback;
    const description: string = this.resolveVideoDescription(video, normalizedLanguage)
      ?? copy.parkDescription(videoTitle, parkName);

    this.apply({
      title: `${copy.parkTitle(videoTitle, parkName)} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: 'index,follow',
      alternates: this.hreflangService.buildAlternates(seoUrl),
      imageUrl: this.resolveVideoInternalThumbnailAbsoluteUrl(video)
        ?? this.resolveImageIdAbsoluteUrl(parkImageId)
        ?? undefined,
      imageAlt: videoTitle,
      jsonLd: this.buildParkVideoJsonLd(video, park, seoUrl, videoTitle, description)
    });
  }

  applyParkItemVideoSeo(
    video: VideoDto,
    item: ParkItem,
    park: Park,
    language: string,
    url: string,
    itemImageId: string | null = null,
    parkImageId: string | null = null,
    canonicalPath: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: VideoDetailSeoCopy = VIDEO_DETAIL_SEO_COPY[normalizedLanguage] ?? VIDEO_DETAIL_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const videoTitle: string = this.resolveVideoTitle(video, normalizedLanguage);
    const itemName: string = this.normalizeOptionalText(item.name) ?? copy.itemFallback;
    const parkName: string = this.normalizeOptionalText(park.name) ?? copy.parkFallback;
    const description: string = this.resolveVideoDescription(video, normalizedLanguage)
      ?? copy.itemDescription(videoTitle, itemName, parkName);

    this.apply({
      title: `${copy.itemTitle(videoTitle, itemName, parkName)} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: 'index,follow',
      alternates: this.hreflangService.buildAlternates(seoUrl),
      imageUrl: this.resolveVideoInternalThumbnailAbsoluteUrl(video)
        ?? this.resolveImageIdAbsoluteUrl(itemImageId)
        ?? this.resolveImageIdAbsoluteUrl(parkImageId)
        ?? undefined,
      imageAlt: videoTitle,
      jsonLd: this.buildParkItemVideoJsonLd(video, item, park, seoUrl, videoTitle, description)
    });
  }

  applyParkMapSeo(
    park: Park,
    language: string,
    url: string,
    parkImageId: string | null = null,
    canonicalPath: string | null = null,
    markerCount: number = MINIMUM_INDEXABLE_COLLECTION_ENTRIES,
    hasOfficialMaps: boolean = false
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkMapSeoCopy = PARK_MAP_SEO_COPY[normalizedLanguage] ?? PARK_MAP_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const parkName: string = this.normalizeOptionalText(park.name) ?? copy.parkFallback;
    const locationLabel: string = this.buildLocalizedLocationLabel(park, normalizedLanguage);
    const titleSuffix: string = locationLabel ? ` — ${locationLabel}` : '';
    const hasInteractiveMarkers: boolean = markerCount > 0;
    const description: string = hasOfficialMaps
      ? hasInteractiveMarkers
        ? copy.description(parkName, locationLabel)
        : copy.officialDescription(parkName, locationLabel)
      : copy.interactiveDescription(parkName, locationLabel);
    const titlePrefix: string = hasOfficialMaps
      ? hasInteractiveMarkers
        ? copy.titlePrefix
        : copy.officialTitlePrefix
      : copy.interactiveTitlePrefix;
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && isParkMapPageIndexable();

    this.apply({
      title: `${titlePrefix} ${parkName}${titleSuffix} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(parkImageId) ?? undefined,
      imageAlt: parkName,
      jsonLd: isIndexable
        ? [this.buildParkSubpageBreadcrumbJsonLd(park, seoUrl, this.resolveParkMapBreadcrumbLabel(normalizedLanguage, parkName))]
        : []
    });
  }

  applyParkItemsSeo(
    parkName: string,
    language: string,
    url: string,
    parkImageId: string | null = null,
    canonicalPath: string | null = null,
    totalItems: number = 0
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkItemsSeoCopy = PARK_ITEMS_SEO_COPY[normalizedLanguage] ?? PARK_ITEMS_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const normalizedParkName: string = this.normalizeOptionalText(parkName) ?? copy.parkFallback;
    const title: string = this.buildParkSubpageTitle(copy.title(normalizedParkName), copy.shortTitle(normalizedParkName));
    const description: string = copy.description(normalizedParkName, totalItems);
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && isParkItemListPageIndexable();

    this.apply({
      title,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(parkImageId) ?? undefined,
      imageAlt: normalizedParkName,
      jsonLd: isIndexable
        ? [this.buildParkSubpageBreadcrumbJsonLd({ name: normalizedParkName } as Park, seoUrl, this.resolveParkItemsBreadcrumbLabel(normalizedLanguage, normalizedParkName))]
        : []
    });
  }

  applyParkWeatherSeo(
    parkName: string,
    language: string,
    url: string,
    totalDays: number = 0,
    parkImageId: string | null = null,
    canonicalPath: string | null = null,
    summary: ParkWeatherSeoSummary | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkWeatherSeoCopy = PARK_WEATHER_SEO_COPY[normalizedLanguage] ?? PARK_WEATHER_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const normalizedParkName: string = this.normalizeOptionalText(parkName) ?? copy.parkFallback;
    const title: string = this.buildParkSubpageTitle(copy.title(normalizedParkName, totalDays));
    const baseDescription: string = copy.description(normalizedParkName, totalDays);
    const todaySentence: string | null = summary
      && summary.todayMinCelsius !== null
      && summary.todayMaxCelsius !== null
      && Number.isFinite(summary.todayMinCelsius)
      && Number.isFinite(summary.todayMaxCelsius)
      ? copy.todaySentence(
        this.formatSeoTemperatureLabel(summary.todayMinCelsius),
        this.formatSeoTemperatureLabel(summary.todayMaxCelsius))
      : null;
    const description: string = this.appendSeoDescriptionFragment(baseDescription, todaySentence);
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && isWeatherForecastIndexable(totalDays);

    this.apply({
      title,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(parkImageId) ?? undefined,
      imageAlt: normalizedParkName,
      jsonLd: isIndexable
        ? [this.buildParkSubpageBreadcrumbJsonLd({ name: normalizedParkName } as Park, seoUrl, this.resolveParkWeatherBreadcrumbLabel(normalizedLanguage, normalizedParkName))]
        : []
    });
  }

  applyParkOpeningHoursSeo(
    parkName: string,
    language: string,
    url: string,
    totalDays: number = 0,
    parkImageId: string | null = null,
    canonicalPath: string | null = null,
    hasScheduleData: boolean | null = null,
    summary: ParkOpeningHoursSeoSummary | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkOpeningHoursSeoCopy = PARK_OPENING_HOURS_SEO_COPY[normalizedLanguage] ?? PARK_OPENING_HOURS_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const normalizedParkName: string = this.normalizeOptionalText(parkName) ?? copy.parkFallback;
    const title: string = this.buildParkSubpageTitle(copy.title(normalizedParkName));
    const baseDescription: string = copy.description(normalizedParkName, totalDays);
    const nextOpenDateLabel: string | null = summary?.nextOpenLocalDate
      ? this.formatSeoLocalDateLabel(summary.nextOpenLocalDate, normalizedLanguage)
      : null;
    const nextOpenTimeRangeLabel: string | null = summary?.nextOpenOpensAt && summary?.nextOpenClosesAt
      ? `${summary.nextOpenOpensAt}–${summary.nextOpenClosesAt}`
      : null;
    let description: string = baseDescription;

    if (nextOpenDateLabel) {
      description = this.appendSeoDescriptionFragment(
        baseDescription,
        copy.nextOpeningSentence(nextOpenDateLabel, nextOpenTimeRangeLabel));

      if (description === baseDescription && nextOpenTimeRangeLabel) {
        description = this.appendSeoDescriptionFragment(
          baseDescription,
          copy.nextOpeningSentence(nextOpenDateLabel, null));
      }
    }
    const isIndexable: boolean = !this.hasSignificantQueryString(url)
      && isParkOpeningHoursIndexable(hasScheduleData ?? totalDays > 0);

    this.apply({
      title,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(parkImageId) ?? undefined,
      imageAlt: normalizedParkName,
      jsonLd: isIndexable
        ? [this.buildParkSubpageBreadcrumbJsonLd({ name: normalizedParkName } as Park, seoUrl, this.resolveParkOpeningHoursBreadcrumbLabel(normalizedLanguage, normalizedParkName))]
        : []
    });
  }

  applyParkPricingSeo(
    parkName: string,
    language: string,
    url: string,
    offerCount: number = 0,
    parkImageId: string | null = null,
    canonicalPath: string | null = null,
    summary: ParkPricingSeoSummary | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkPricingSeoCopy = PARK_PRICING_SEO_COPY[normalizedLanguage] ?? PARK_PRICING_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const normalizedParkName: string = this.normalizeOptionalText(parkName) ?? copy.parkFallback;
    const title: string = this.buildParkSubpageTitle(copy.title(normalizedParkName));
    let description: string = copy.description(normalizedParkName);

    if (summary && summary.lowestAdmissionAmount !== null && Number.isFinite(summary.lowestAdmissionAmount) && summary.currencyCode) {
      description = this.appendSeoDescriptionFragment(description, copy.fromPriceSentence(
        this.formatSeoPriceLabel(summary.lowestAdmissionAmount, summary.currencyCode, normalizedLanguage)));
    }

    if (summary && summary.annualPassCount > 0) {
      description = this.appendSeoDescriptionFragment(description, copy.annualPassSentence);
    }

    if (summary && summary.parkingOfferCount > 0) {
      description = this.appendSeoDescriptionFragment(description, copy.parkingSentence);
    }
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && offerCount > 0;

    this.apply({
      title,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(parkImageId) ?? undefined,
      imageAlt: normalizedParkName,
      jsonLd: isIndexable
        ? [this.buildParkSubpageBreadcrumbJsonLd({ name: normalizedParkName } as Park, seoUrl, this.resolveParkPricingBreadcrumbLabel(normalizedLanguage, normalizedParkName))]
        : []
    });
  }

  applyParkUnavailableFeatureSeo(
    park: Pick<Park, 'name' | 'status'>,
    feature: ParkUnavailableFeature,
    language: string,
    url: string,
    parkImageId: string | null = null,
    parkDetailCanonicalPath: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkUnavailableFeatureSeoCopy = PARK_UNAVAILABLE_FEATURE_SEO_COPY[normalizedLanguage]
      ?? PARK_UNAVAILABLE_FEATURE_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const lifecycleCopy: ParkLifecycleSeoCopy = PARK_LIFECYCLE_SEO_COPY[normalizedLanguage]
      ?? PARK_LIFECYCLE_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const parkName: string = this.normalizeOptionalText(park.name) ?? 'Park';
    const lifecycleStatus: NonOperatingParkStatus | null = park.status && park.status !== 'Operating'
      ? park.status
      : null;
    const statusLabel: string = lifecycleStatus
      ? lifecycleCopy.statusLabels[lifecycleStatus]
      : park.status ?? 'unavailable';
    const title: string = feature === 'weather'
      ? copy.weatherTitle(parkName)
      : feature === 'pricing'
        ? copy.pricingTitle(parkName)
        : copy.openingHoursTitle(parkName);
    const description: string = feature === 'weather'
      ? copy.weatherDescription(parkName, statusLabel)
      : feature === 'pricing'
        ? copy.pricingDescription(parkName, statusLabel)
        : copy.openingHoursDescription(parkName, statusLabel);
    const seoUrl: string = this.resolveSeoUrl(url, parkDetailCanonicalPath);

    this.apply({
      title: this.buildParkSubpageTitle(title),
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: 'noindex,follow',
      alternates: [],
      imageUrl: this.resolveImageIdAbsoluteUrl(parkImageId) ?? undefined,
      imageAlt: parkName,
      jsonLd: []
    });
  }

  applyParkZonesSeo(
    parkName: string,
    language: string,
    url: string,
    parkImageId: string | null = null,
    zoneCount: number = 0,
    totalItems: number = 0,
    canonicalPath: string | null = null,
    indexableZoneCount: number | null = null,
    indexableZoneCountByLanguage: Readonly<Record<string, number>> | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkZonesSeoCopy = PARK_ZONES_SEO_COPY[normalizedLanguage] ?? PARK_ZONES_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const normalizedParkName: string = this.normalizeOptionalText(parkName) ?? copy.parkFallback;
    const title: string = `${copy.title(normalizedParkName)} — ${SITE_NAME}`;
    const description: string = copy.description(normalizedParkName, zoneCount, totalItems);
    const allLanguages: string[] = SEO_LANGUAGES.map((language: SeoLanguageDefinition): string => language.language);
    const indexableLanguages: string[] = indexableZoneCountByLanguage
      ? resolveIndexableParkZoneListLanguages(indexableZoneCountByLanguage, allLanguages)
      : (isParkZoneListIndexable(indexableZoneCount ?? zoneCount) ? allLanguages : []);
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && indexableLanguages.includes(normalizedLanguage);

    this.apply({
      title,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl, indexableLanguages) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(parkImageId) ?? undefined,
      imageAlt: normalizedParkName,
      jsonLd: isIndexable
        ? [this.buildParkSubpageBreadcrumbJsonLd({ name: normalizedParkName } as Park, seoUrl, this.resolveParkZonesBreadcrumbLabel(normalizedLanguage, normalizedParkName))]
        : []
    });
  }

  applyParkZoneSeo(
    parkName: string,
    zoneName: string,
    language: string,
    url: string,
    parkImageId: string | null = null,
    totalItems: number = 0,
    canonicalPath: string | null = null,
    zoneDescriptionLength: number = 0,
    zoneDescriptionLengthByLanguage: Readonly<Record<string, number>> | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkZoneSeoCopy = PARK_ZONE_SEO_COPY[normalizedLanguage] ?? PARK_ZONE_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const normalizedParkName: string = this.normalizeOptionalText(parkName) ?? copy.parkFallback;
    const normalizedZoneName: string = this.normalizeOptionalText(zoneName) ?? copy.zoneFallback;
    const title: string = `${copy.title(normalizedZoneName, normalizedParkName)} — ${SITE_NAME}`;
    const description: string = copy.description(normalizedZoneName, normalizedParkName, totalItems);
    const allLanguages: string[] = SEO_LANGUAGES.map((language: SeoLanguageDefinition): string => language.language);
    const indexableLanguages: string[] = zoneDescriptionLengthByLanguage
      ? resolveIndexableParkZoneLanguages(totalItems, zoneDescriptionLengthByLanguage, allLanguages)
      : (isParkZoneIndexable(totalItems, zoneDescriptionLength) ? allLanguages : []);
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && indexableLanguages.includes(normalizedLanguage);

    this.apply({
      title,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl, indexableLanguages) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(parkImageId) ?? undefined,
      imageAlt: normalizedZoneName,
      jsonLd: isIndexable
        ? [this.buildParkSubpageBreadcrumbJsonLd({ name: normalizedParkName } as Park, seoUrl, normalizedZoneName)]
        : []
    });
  }

  applyParkReferenceSeo(
    reference: ParkReferenceDetailViewModel,
    language: string,
    url: string,
    canonicalPath: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkReferenceSeoCopy = PARK_REFERENCE_SEO_COPY[normalizedLanguage] ?? PARK_REFERENCE_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const referenceName: string = this.normalizeOptionalText(reference.name) ?? SITE_NAME;
    const kindLabel: string = copy.kindLabels[reference.kind] ?? copy.kindLabels.operator;
    const attractionCount: number = reference.attractionsPagination?.totalItems ?? reference.attractions?.length ?? 0;
    const fallbackDescription: string = copy.description(
      referenceName,
      kindLabel,
      this.normalizeOptionalText(reference.legalName),
      attractionCount
    );
    const description: string = normalizeSeoDescription(reference.richDescription, fallbackDescription);
    const imageId: string | null = this.normalizeOptionalText(reference.heroLogoImageId)
      ?? this.normalizeOptionalText(reference.photos?.[0]?.imageId);
    const indexableLanguages: string[] = resolveIndexableReferenceLanguages(
      reference.linkCount ?? 0,
      reference.descriptionLengthByLanguage ?? {},
      SEO_LANGUAGES.map((language: SeoLanguageDefinition): string => language.language)
    );
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && indexableLanguages.includes(normalizedLanguage);

    this.apply({
      title: `${copy.title(referenceName, kindLabel)} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl, indexableLanguages) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(imageId) ?? undefined,
      imageAlt: referenceName,
      jsonLd: isIndexable ? this.buildParkReferenceJsonLd(reference, seoUrl, referenceName, description) : []
    });
  }

  applyParkItemDetailSeo(detail: ParkItemDetailViewModel, language: string, url: string, canonicalPath: string | null = null): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: ParkItemDetailSeoCopy = PARK_ITEM_DETAIL_SEO_COPY[normalizedLanguage] ?? PARK_ITEM_DETAIL_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const parkLabel: string = detail.parkName ? ` ${copy.parkContextPrefix} ${detail.parkName}` : '';
    const title: string = `${copy.title(detail.name, parkLabel)} — ${SITE_NAME}`;
    const specSummary: string = this.buildParkItemSpecSummary(detail);
    const descriptionFallback: string = specSummary
      ? this.buildParkItemSpecDescription(normalizedLanguage, detail.name, parkLabel, specSummary)
      : copy.description(detail.name, parkLabel, specSummary);
    const indexableLanguages: string[] = detail.seoSignals
      ? resolveIndexableParkItemLanguages(
        {
          category: detail.category,
          isPublishable: detail.seoSignals.isPublishable,
          hasPhoto: detail.seoSignals.hasPhoto,
          hasTechnicalCharacteristics: detail.seoSignals.hasTechnicalCharacteristics,
          descriptionLengthByLanguage: detail.seoSignals.descriptionLengthByLanguage,
          status: detail.seoSignals.status,
          adminReviewStatus: detail.seoSignals.adminReviewStatus
        } satisfies ParkItemSeoValueSignals,
        SEO_LANGUAGES.map((language: SeoLanguageDefinition): string => language.language)
      )
      : [];
    const isIndexable: boolean = !this.hasSignificantQueryString(url) && indexableLanguages.includes(normalizedLanguage);

    this.apply({
      title,
      description: truncateSeoText(normalizeSeoDescription(detail.description, descriptionFallback), 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl, indexableLanguages) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(detail.heroPhoto?.imageId) ?? undefined,
      imageAlt: detail.name,
      jsonLd: isIndexable ? this.buildParkItemDetailJsonLd(detail, seoUrl) : []
    });
  }

  applyStandaloneAttractionSeo(
    attraction: StandaloneAttraction,
    language: string,
    url: string,
    canonicalPath: string | null = null,
    socialImageId: string | null = null
  ): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: StandaloneAttractionSeoCopy = STANDALONE_ATTRACTION_SEO_COPY[normalizedLanguage] ?? STANDALONE_ATTRACTION_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const attractionName: string = this.normalizeOptionalText(attraction.name) ?? copy.fallbackName;
    const locationLabel: string = [attraction.city, attraction.countryCode]
      .filter((value: string | null | undefined): value is string => !!this.normalizeOptionalText(value))
      .join(', ');
    const fallbackDescription: string = copy.description(attractionName, locationLabel);
    const localizedDescription: string = resolveLocalizedText(attraction.descriptions, normalizedLanguage, '');
    const description: string = normalizeSeoDescription(localizedDescription, fallbackDescription);

    this.apply({
      title: `${copy.title(attractionName, locationLabel)} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: 'index,follow',
      alternates: this.hreflangService.buildAlternates(seoUrl),
      imageUrl: this.resolveImageIdAbsoluteUrl(socialImageId) ?? undefined,
      imageAlt: attractionName,
      jsonLd: this.buildStandaloneAttractionJsonLd(attraction, seoUrl, attractionName, description)
    });
  }

  applyHistoryTimelineSeo(timeline: HistoryTimelinePageViewModel, language: string, url: string, canonicalPath: string | null = null): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: HistorySeoCopy = HISTORY_SEO_COPY[normalizedLanguage] ?? HISTORY_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const titleSubject: string = this.resolveHistoryTimelineTitleSubject(timeline);
    const pageLabel: string | null = this.resolveHistoryTimelinePaginationLabel(timeline, normalizedLanguage);
    const paginatedTitleSubject: string = pageLabel ? `${titleSubject} - ${pageLabel}` : titleSubject;
    const contextLabel: string = this.resolveHistoryTimelineContextLabel(timeline) ?? timeline.ownerName;
    const title: string = `${copy.timelineTitle(paginatedTitleSubject)} — ${SITE_NAME}`;
    const description: string = `${copy.timelineDescription(contextLabel)}${this.resolveHistoryTimelinePaginationDescriptionSuffix(timeline, normalizedLanguage)}`;
    const imageId: string | null = this.resolveHistoryTimelineSocialImageId(timeline);
    const totalEvents: number = timeline.pagination?.totalItems ?? timeline.events.length;
    const allLanguages: string[] = SEO_LANGUAGES.map((language: SeoLanguageDefinition): string => language.language);
    const indexableLanguages: string[] = timeline.hasDecisionSnapshots === false
      ? []
      : timeline.summaryLengthsByLanguage
        ? resolveIndexableHistoryTimelineLanguages(totalEvents, timeline.summaryLengthsByLanguage, url, allLanguages)
        : (!this.hasSignificantQueryString(url) && isCollectionIndexable(totalEvents) ? allLanguages : []);
    const isIndexable: boolean = indexableLanguages.includes(normalizedLanguage);

    this.apply({
      title,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexable ? 'index,follow' : 'noindex,follow',
      alternates: isIndexable ? this.hreflangService.buildAlternates(seoUrl, indexableLanguages) : [],
      imageUrl: this.resolveImageIdAbsoluteUrl(imageId) ?? undefined,
      imageAlt: contextLabel,
      jsonLd: isIndexable ? [
        this.buildHistoryTimelineBreadcrumbJsonLd(timeline, seoUrl),
        this.buildHistoryTimelineJsonLd(timeline, seoUrl, description)
      ] : []
    });
  }

  applyHistoricalLineageSeo(title: string, description: string, url: string, canonicalPath: string): void {
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    this.apply({
      title: `${title} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: 'noindex,follow',
      alternates: [],
      imageAlt: title,
      jsonLd: []
    });
  }

  applyParkHistoricalSnapshotSeo(
    title: string,
    description: string,
    contextLabel: string,
    isIndexableKeyYear: boolean,
    url: string,
    canonicalPath: string
  ): void {
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    this.apply({
      title: `${title} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: isIndexableKeyYear ? 'index,follow' : 'noindex,follow',
      alternates: isIndexableKeyYear ? this.hreflangService.buildAlternates(seoUrl) : [],
      imageAlt: contextLabel,
      jsonLd: isIndexableKeyYear ? [{
        '@context': 'https://schema.org',
        '@type': 'WebPage',
        name: title,
        description,
        url: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl)
      }] : []
    });
  }

  applyHistoryComparisonSeo(title: string, description: string, url: string, canonicalPath: string): void {
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    this.apply({
      title: `${title} — ${SITE_NAME}`,
      description: truncateSeoText(description, 160),
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: 'noindex,follow',
      alternates: [],
      imageAlt: title,
      jsonLd: []
    });
  }

  applyHistoryArticleSeo(article: HistoryArticlePageViewModel, language: string, url: string, canonicalPath: string | null = null): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: HistorySeoCopy = HISTORY_SEO_COPY[normalizedLanguage] ?? HISTORY_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const seoUrl: string = this.resolveSeoUrl(url, canonicalPath);
    const titleContextLabel: string | null = this.resolveHistoryArticleContextLabel(article, true);
    const descriptionContextLabel: string | null = this.resolveHistoryArticleContextLabel(article, false);
    const titleSubject: string = titleContextLabel ? `${article.title} - ${titleContextLabel}` : article.title;
    const descriptionOwner: string = descriptionContextLabel ?? article.ownerName;
    const descriptionFallback: string = copy.articleDescription(descriptionOwner, article.dateLabel);
    const description: string = truncateSeoText(normalizeSeoText(article.summary, descriptionFallback), 160);
    const imageId: string | null = this.resolveHistoryArticleSocialImageId(article);

    this.apply({
      title: `${copy.articleTitle(titleSubject)} — ${SITE_NAME}`,
      description,
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: 'index,follow',
      alternates: this.hreflangService.buildAlternates(seoUrl),
      openGraphType: 'article',
      imageUrl: this.resolveImageIdAbsoluteUrl(imageId) ?? undefined,
      imageAlt: titleSubject,
      jsonLd: [
        this.buildHistoryArticleBreadcrumbJsonLd(article, seoUrl),
        this.buildHistoryArticleJsonLd(article, seoUrl, description)
      ]
    });
  }

  applyNewsListSeo(language: string, url: string): void {
    this.apply(this.buildStaticRouteData('news', language, url, 'index,follow'));
  }

  applyNewsArticleSeo(article: NewsArticlePageViewModel, language: string, url: string): void {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    // L'URL canonique d'un article est toujours construite depuis le
    // slug de la langue courante, jamais depuis l'URL visitée : la
    // recherche par slug accepte les slugs de toutes les langues, donc
    // /en/actualites/<slug-français> peut servir l'article anglais. Sans
    // cette construction, cette URL deviendrait canonique et indexable
    // en double de /en/actualites/<slug-anglais>.
    const localizedEntry = article.languageSlugs.find((entry) => entry.language === normalizedLanguage);
    const fallbackEntry = article.languageSlugs.find((entry) => entry.language === SEO_DEFAULT_LANGUAGE)
      ?? article.languageSlugs[0];
    const canonicalEntry = localizedEntry ?? fallbackEntry;
    const seoUrl: string = canonicalEntry
      ? `/${canonicalEntry.language}/actualites/${canonicalEntry.slug}`
      : this.resolveSeoUrl(url, null);
    const description: string = truncateSeoText(
      normalizeSeoText(article.metaDescription ?? article.standfirst, article.title),
      160);
    const imageId: string | null = article.heroImageId;

    this.apply({
      title: `${article.title} — ${SITE_NAME}`,
      description,
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(seoUrl),
      robots: localizedEntry ? 'index,follow' : 'noindex,follow',
      alternates: this.buildNewsArticleAlternates(article, normalizedLanguage),
      openGraphType: 'article',
      imageUrl: this.resolveImageIdAbsoluteUrl(imageId) ?? undefined,
      imageAlt: article.title,
      jsonLd: [
        this.buildNewsArticleBreadcrumbJsonLd(article, seoUrl, normalizedLanguage),
        this.buildNewsArticleJsonLd(article, seoUrl, description)
      ]
    });
  }

  private buildNewsArticleAlternates(article: NewsArticlePageViewModel, currentLanguage: string): SeoAlternateLink[] {
    const alternates: SeoAlternateLink[] = article.languageSlugs.map((entry) => ({
      hreflang: entry.language,
      href: this.canonicalUrlService.buildAbsoluteUrl(`/${entry.language}/actualites/${entry.slug}`)
    }));

    const defaultEntry = article.languageSlugs.find((entry) => entry.language === SEO_DEFAULT_LANGUAGE)
      ?? article.languageSlugs.find((entry) => entry.language === currentLanguage)
      ?? article.languageSlugs[0];
    if (defaultEntry) {
      alternates.push({
        hreflang: 'x-default',
        href: this.canonicalUrlService.buildAbsoluteUrl(`/${defaultEntry.language}/actualites/${defaultEntry.slug}`)
      });
    }

    return alternates;
  }

  private buildNewsArticleBreadcrumbJsonLd(article: NewsArticlePageViewModel, url: string, language: string): unknown {
    const copy: NewsSeoCopy = NEWS_SEO_COPY[language] ?? NEWS_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);

    return {
      '@context': 'https://schema.org',
      '@type': 'BreadcrumbList',
      itemListElement: [
        {
          '@type': 'ListItem',
          position: 1,
          name: copy.homeLabel,
          item: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`)
        },
        {
          '@type': 'ListItem',
          position: 2,
          name: copy.listLabel,
          item: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/actualites`)
        },
        {
          '@type': 'ListItem',
          position: 3,
          name: article.title,
          item: canonicalUrl
        }
      ]
    };
  }

  private buildNewsArticleJsonLd(article: NewsArticlePageViewModel, url: string, description: string): unknown {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const siteUrl: string = this.canonicalUrlService.buildAbsoluteUrl('/');
    const authorName: string = article.authorName?.trim() ?? '';
    const articleJsonLd: Record<string, unknown> = {
      '@context': 'https://schema.org',
      '@type': 'NewsArticle',
      headline: article.title,
      description,
      url: canonicalUrl,
      mainEntityOfPage: canonicalUrl,
      datePublished: article.publishedAtUtc ?? article.eventDateUtc,
      dateModified: article.updatedAtUtc,
      articleSection: article.category,
      author: authorName.length > 0
        ? {
          '@type': 'Person',
          name: authorName
        }
        : {
          '@type': 'Organization',
          name: SITE_NAME,
          url: siteUrl
        },
      publisher: {
        '@type': 'Organization',
        name: SITE_NAME,
        url: siteUrl,
        logo: {
          '@type': 'ImageObject',
          url: this.canonicalUrlService.buildAbsoluteUrl(DEFAULT_SOCIAL_IMAGE_PATH)
        }
      }
    };

    const imageUrl: string | null = this.resolveImageIdAbsoluteUrl(article.heroImageId);
    if (imageUrl) {
      articleJsonLd['image'] = imageUrl;
    }

    return articleJsonLd;
  }

  setHtmlLanguage(language: string): void {
    const normalizedLanguage: string = language?.trim() || SEO_DEFAULT_LANGUAGE;
    this.document.documentElement.lang = normalizedLanguage;
  }

  private apply(data: SeoRouteData): void {
    this.title.setTitle(data.title);
    this.meta.updateTag({ name: 'description', content: data.description });
    this.meta.updateTag({ name: 'robots', content: data.robots });
    this.meta.updateTag({ name: 'googlebot', content: data.robots });
    const socialImage: SocialImageMetadata = this.buildSocialImage(data.imageUrl);
    const socialImageAlt: string = this.resolveSocialImageAlt(data);
    const locale: string | null = data.openGraphLocale === undefined
      ? this.resolveOpenGraphLocale(data.canonicalUrl)
      : data.openGraphLocale;

    this.meta.updateTag({ property: 'og:site_name', content: SITE_NAME });
    this.meta.updateTag({ property: 'og:title', content: data.title });
    this.meta.updateTag({ property: 'og:description', content: data.description });
    this.meta.updateTag({ property: 'og:url', content: data.canonicalUrl });
    this.meta.updateTag({ property: 'og:type', content: data.openGraphType ?? 'website' });
    if (locale === null) {
      this.meta.removeTag('property="og:locale"');
    } else {
      this.meta.updateTag({ property: 'og:locale', content: locale });
    }
    this.setOpenGraphLocaleAlternates(data.alternates, locale);
    this.meta.updateTag({ property: 'og:image', content: socialImage.url });
    this.meta.updateTag({ property: 'og:image:secure_url', content: socialImage.url });
    this.updateOpenGraphImageContentType(socialImage.contentType);
    this.updateOpenGraphImageDimension('width', socialImage.width);
    this.updateOpenGraphImageDimension('height', socialImage.height);
    this.meta.updateTag({ property: 'og:image:alt', content: socialImageAlt });
    this.meta.updateTag({ name: 'twitter:card', content: 'summary_large_image' });
    this.meta.updateTag({ name: 'twitter:title', content: data.title });
    this.meta.updateTag({ name: 'twitter:description', content: data.description });
    this.meta.updateTag({ name: 'twitter:image', content: socialImage.url });
    this.meta.updateTag({ name: 'twitter:image:alt', content: socialImageAlt });
    this.setCanonical(data.canonicalUrl);
    this.setAlternates(data.alternates);
    this.jsonLdService.setJsonLd(data.jsonLd ?? []);
  }

  private applyNoindexFallbackSeo(routeKey: string, language: string): void {
    const copy: StaticSeoCopy = this.resolveStaticCopy(routeKey, language);

    this.applyNoindexPurgeSeo(copy.title, copy.description);
  }

  /**
   * Transient state for a dynamic public page whose entity is still being
   * resolved: same protective purge as the not-found fallback (noindex, no
   * canonical, no social metadata), but with a neutral title. Claiming
   * "page not found" here flashed that title on every park page during
   * loading; the page applies its real SEO, or the not-found SEO when the
   * entity is genuinely missing, as soon as it has decided.
   */
  private applyPendingDynamicRouteSeo(language: string): void {
    const copy: StaticSeoCopy = this.resolveStaticCopy('home', language);

    this.applyNoindexPurgeSeo(SITE_NAME, copy.description);
  }

  private applyNoindexPurgeSeo(title: string, description: string): void {
    this.title.setTitle(title);
    this.meta.updateTag({ name: 'description', content: description });
    this.meta.updateTag({ name: 'robots', content: 'noindex,follow' });
    this.meta.updateTag({ name: 'googlebot', content: 'noindex,follow' });
    this.removeCanonical();
    this.setAlternates([]);
    this.removeSocialMetadata();
    this.jsonLdService.setJsonLd([]);
  }

  private buildSocialImage(imageUrl: string | undefined): SocialImageMetadata {
    const fallbackImage: SocialImageMetadata = {
      url: this.canonicalUrlService.buildAbsoluteUrl(DEFAULT_SOCIAL_IMAGE_PATH),
      width: DEFAULT_SOCIAL_IMAGE_WIDTH,
      height: DEFAULT_SOCIAL_IMAGE_HEIGHT,
      contentType: 'image/png'
    };
    const normalizedImageUrl: string | null = this.normalizeOptionalText(imageUrl);

    if (normalizedImageUrl === null) {
      return fallbackImage;
    }

    try {
      const parsedUrl: URL = new URL(normalizedImageUrl);
      const normalizedPath: string = parsedUrl.pathname.toLowerCase();

      if (normalizedPath === DEFAULT_SOCIAL_IMAGE_PATH) {
        return {
          ...fallbackImage,
          url: parsedUrl.href
        };
      }

      if (/^\/api\/ratings\/shared\/[^/]+\/preview\.png$/i.test(normalizedPath)) {
        return {
          url: parsedUrl.href,
          width: 1200,
          height: 630,
          contentType: 'image/png'
        };
      }

      if (/^\/api\/sharing\/social-images\/(?:visit|year|passport)\/[^/]+\/v[1-9]\d*\/t[1-9]\d*\/(?:de|en|es|fr|it|nl|pl|pt)\.png$/i.test(normalizedPath)) {
        return {
          url: parsedUrl.href,
          width: 1200,
          height: 630,
          contentType: 'image/png'
        };
      }

      const managedBinaryImageMatch: RegExpMatchArray | null = parsedUrl.pathname.match(
        /^(.*\/images\/binary\/[^/]+)$/i,
      );
      if (managedBinaryImageMatch !== null) {
        parsedUrl.pathname = `${managedBinaryImageMatch[1]}/${SOCIAL_PREVIEW_PATH_VERSION}`;
        parsedUrl.search = '';

        return {
          url: parsedUrl.href,
          width: null,
          height: null,
          contentType: 'image/jpeg'
        };
      }

      if (normalizedPath.startsWith('/images/') || normalizedPath.startsWith('/api/images/')) {
        parsedUrl.searchParams.set('width', '960');
        parsedUrl.searchParams.set('v', RESPONSIVE_IMAGE_VERSION);

        return {
          url: parsedUrl.href,
          width: null,
          height: null,
          contentType: null
        };
      }

      return {
        url: parsedUrl.href,
        width: null,
        height: null,
        contentType: null
      };
    } catch {
      return fallbackImage;
    }
  }

  private updateOpenGraphImageContentType(contentType: string | null): void {
    if (contentType === null) {
      this.meta.removeTag('property="og:image:type"');
      return;
    }

    this.meta.updateTag({ property: 'og:image:type', content: contentType });
  }

  private updateOpenGraphImageDimension(dimension: 'width' | 'height', value: number | null): void {
    if (value === null) {
      this.meta.removeTag(`property="og:image:${dimension}"`);
      return;
    }

    this.meta.updateTag({ property: `og:image:${dimension}`, content: String(value) });
  }

  private resolveSocialImageAlt(data: SeoRouteData): string {
    return truncateSeoText(this.normalizeOptionalText(data.imageAlt) ?? data.title, 420);
  }

  private resolveOpenGraphLocale(url: string): string {
    const language: string = this.resolveLanguageFromUrl(url);

    switch (language) {
      case 'fr':
        return 'fr_FR';
      case 'es':
        return 'es_ES';
      case 'de':
        return 'de_DE';
      case 'it':
        return 'it_IT';
      case 'pl':
        return 'pl_PL';
      case 'nl':
        return 'nl_NL';
      case 'pt':
        return 'pt_PT';
      default:
        return 'en_US';
    }
  }

  private buildLocalizedLocationLabel(park: Park, language: string): string {
    return [
      this.normalizeOptionalText(park.city),
      this.resolveLocalizedCountryName(park.countryCode, language)
    ]
      .filter((value: string | null): value is string => value !== null)
      .join(', ');
  }

  private resolveParkDetailIntentionKeys(park: ParkDetailViewModel): ParkDetailIntentionKey[] {
    // An intention is only advertised when the underlying data really exists on the
    // park page itself: current priced offers for prices (the pricing link is only
    // built then), a loaded opening hours calendar for opening hours and a loaded
    // forecast with at least one day for the weather.
    const intentionKeys: ParkDetailIntentionKey[] = [];

    if (park.openingHoursLink && park.hasOpeningHoursData) {
      intentionKeys.push('openingHours');
    }

    if (park.pricingLink) {
      intentionKeys.push('pricing');
    }

    if (park.weatherLink && park.hasWeatherForecast) {
      intentionKeys.push('weather');
    }

    return intentionKeys;
  }

  private joinParkDetailIntentions(intentionKeys: ParkDetailIntentionKey[], language: string): string {
    const copy: ParkDetailIntentionsCopy = PARK_DETAIL_INTENTIONS_COPY[language]
      ?? PARK_DETAIL_INTENTIONS_COPY[SEO_DEFAULT_LANGUAGE];
    const words: string[] = intentionKeys.map((intentionKey: ParkDetailIntentionKey): string => copy[intentionKey]);

    if (words.length === 1) {
      return words[0];
    }

    return `${words.slice(0, -1).join(', ')} ${copy.conjunction} ${words[words.length - 1]}`;
  }

  private buildParkSubpageTitle(titleLabel: string, shortTitleLabel?: string): string {
    const brandSuffix: string = ` — ${SITE_NAME}`;

    if (titleLabel.length + brandSuffix.length <= PARK_DETAIL_TITLE_MAX_LENGTH) {
      return `${titleLabel}${brandSuffix}`;
    }

    if (shortTitleLabel && shortTitleLabel.length + brandSuffix.length <= PARK_DETAIL_TITLE_MAX_LENGTH) {
      return `${shortTitleLabel}${brandSuffix}`;
    }

    const fallbackLabel: string = shortTitleLabel ?? titleLabel;
    return `${truncateSeoText(fallbackLabel, PARK_DETAIL_TITLE_MAX_LENGTH - brandSuffix.length)}${brandSuffix}`;
  }

  private appendSeoDescriptionFragment(description: string, fragment: string | null): string {
    if (!fragment) {
      return description;
    }

    const candidate: string = `${description} ${fragment}`;
    return candidate.length <= 160 ? candidate : description;
  }

  private formatSeoLocalDateLabel(localDate: string, language: string): string | null {
    const parsedDate: Date = new Date(`${localDate}T12:00:00`);

    if (Number.isNaN(parsedDate.getTime())) {
      return null;
    }

    try {
      return new Intl.DateTimeFormat(language, { weekday: 'long', day: 'numeric', month: 'long' }).format(parsedDate);
    } catch {
      return new Intl.DateTimeFormat(SEO_DEFAULT_LANGUAGE, { weekday: 'long', day: 'numeric', month: 'long' }).format(parsedDate);
    }
  }

  private formatSeoPriceLabel(amount: number, currencyCode: string, language: string): string {
    try {
      return new Intl.NumberFormat(language, {
        style: 'currency',
        currency: currencyCode,
        minimumFractionDigits: Number.isInteger(amount) ? 0 : 2,
        maximumFractionDigits: 2
      }).format(amount);
    } catch {
      return `${amount} ${currencyCode}`;
    }
  }

  private formatSeoTemperatureLabel(celsius: number): string {
    return `${Math.round(celsius)} °C`;
  }

  private buildParkDetailTitle(
    copy: ParkDetailSeoCopy,
    parkName: string,
    locationLabel: string,
    intentionKeys: ParkDetailIntentionKey[],
    language: string
  ): string {
    if (intentionKeys.length === 0) {
      return copy.title(parkName, locationLabel);
    }

    const brandSuffix: string = ` — ${SITE_NAME}`;
    const activeIntentionKeys: ParkDetailIntentionKey[] = [...intentionKeys];
    let activeLocationLabel: string = locationLabel;

    while (activeIntentionKeys.length > 0) {
      const intentionsLabel: string = this.joinParkDetailIntentions(activeIntentionKeys, language);
      const candidate: string = copy.intentionsTitle(parkName, activeLocationLabel, intentionsLabel);

      if (candidate.length + brandSuffix.length <= PARK_DETAIL_TITLE_MAX_LENGTH) {
        return candidate;
      }

      if (activeLocationLabel) {
        activeLocationLabel = '';
        continue;
      }

      activeIntentionKeys.pop();
    }

    return copy.title(parkName, locationLabel);
  }

  private buildParkDetailLocationLabel(park: ParkDetailViewModel, language: string): string {
    const city: string | null = this.normalizeOptionalText(park.city);
    const country: string | null = this.normalizeOptionalText(park.countryName ?? park.countryCode);

    if (language !== 'fr') {
      const neutralLocationLabel: string = [city, country]
        .filter((value: string | null): value is string => value !== null)
        .join(', ');
      return neutralLocationLabel ? ` — ${neutralLocationLabel}` : '';
    }

    if (city && country) {
      return ` à ${city}, ${this.buildFrenchCountryLocationLabel(park.countryCode, country)}`;
    }

    if (country) {
      return ` ${this.buildFrenchCountryLocationLabel(park.countryCode, country)}`;
    }

    return city ? ` à ${city}` : '';
  }

  private buildFrenchCountryLocationLabel(
    countryCode: string | null | undefined,
    countryName: string
  ): string {
    const preposition: 'à' | 'à l’' | 'à la' | 'en' | 'au' | 'aux' =
      this.resolveFrenchCountryPreposition(countryCode);

    return preposition === 'à l’'
      ? `${preposition}${countryName}`
      : `${preposition} ${countryName}`;
  }

  private resolveFrenchCountryPreposition(
    countryCode: string | null | undefined
  ): 'à' | 'à l’' | 'à la' | 'en' | 'au' | 'aux' {
    const normalizedCountryCode: string | null = this.normalizeOptionalText(countryCode)?.toUpperCase() ?? null;

    if (normalizedCountryCode && FRENCH_A_COUNTRY_CODES.has(normalizedCountryCode)) {
      return 'à';
    }

    if (normalizedCountryCode && FRENCH_A_L_COUNTRY_CODES.has(normalizedCountryCode)) {
      return 'à l’';
    }

    if (normalizedCountryCode && FRENCH_A_LA_COUNTRY_CODES.has(normalizedCountryCode)) {
      return 'à la';
    }

    if (normalizedCountryCode && FRENCH_AUX_COUNTRY_CODES.has(normalizedCountryCode)) {
      return 'aux';
    }

    if (normalizedCountryCode && FRENCH_AU_COUNTRY_CODES.has(normalizedCountryCode)) {
      return 'au';
    }

    return 'en';
  }

  private resolveLocalizedCountryName(countryCode: string | null | undefined, language: string): string | null {
    const normalizedCountryCode: string | null = this.normalizeOptionalText(countryCode)?.toUpperCase() ?? null;

    if (!normalizedCountryCode) {
      return null;
    }

    const displayNamesConstructor = (Intl as unknown as IntlWithDisplayNames).DisplayNames;

    if (!displayNamesConstructor) {
      return normalizedCountryCode;
    }

    try {
      const regionDisplayNames: RegionDisplayNames = new displayNamesConstructor([language], { type: 'region' });
      return regionDisplayNames.of(normalizedCountryCode) ?? normalizedCountryCode;
    } catch {
      return normalizedCountryCode;
    }
  }

  private normalizeOptionalText(value: string | null | undefined): string | null {
    const normalized: string = value?.trim() ?? '';
    return normalized.length > 0 ? normalized : null;
  }

  private resolveExactLocalizedText(
    items: readonly { languageCode?: string | null; value?: string | null }[] | null | undefined,
    language: string
  ): string | null {
    return this.normalizeOptionalText(
      items?.find((item: { languageCode?: string | null; value?: string | null }): boolean =>
        item.languageCode?.trim().toLowerCase() === language
      )?.value
    );
  }

  private normalizeLanguage(language: string | null | undefined): string {
    const normalizedLanguage: string = language?.trim().toLowerCase() ?? '';
    return normalizedLanguage in PARK_IMAGES_SEO_COPY ? normalizedLanguage : SEO_DEFAULT_LANGUAGE;
  }

  private normalizeLanguageCode(language: string | null | undefined): string {
    const normalizedLanguage: string = language?.trim().toLowerCase() ?? '';
    return normalizedLanguage.length >= 2 ? normalizedLanguage.slice(0, 2) : normalizedLanguage;
  }

  private resolveSeoUrl(url: string, canonicalPath: string | null | undefined): string {
    const resolvedCanonicalPath: string | null = this.normalizeOptionalText(canonicalPath);

    if (resolvedCanonicalPath !== null) {
      // A requested URL that differs from the canonical URL only by a wrong
      // entity slug is answered with a permanent redirect to the canonical
      // URL during server rendering, instead of a 200 duplicate. The
      // content-changing query parameters of the requested URL (history
      // month/day, pagination, filters...) are preserved on the redirect
      // target, because they select the rendered content; tracking
      // parameters are dropped.
      const slugRedirectPath: string | null = resolveSlugRedirectPath(url, resolvedCanonicalPath);

      if (slugRedirectPath !== null) {
        const redirectUrl: string = this.canonicalUrlService.buildAbsoluteUrl(slugRedirectPath);
        const significantQueryString: string | null = extractSignificantQueryString(url);

        this.ssrRedirectService.setPermanentRedirect(
          significantQueryString !== null ? `${redirectUrl}?${significantQueryString}` : redirectUrl
        );
      }
    }

    return resolvedCanonicalPath ?? url;
  }

  private buildParkItemSpecSummary(detail: ParkItemDetailViewModel): string {
    const values: string[] = [];

    this.pushUniqueSeoValue(values, detail.manufacturerName);
    this.pushUniqueSeoValue(values, detail.modelName);
    this.pushUniqueSeoValue(values, detail.zoneName);

    for (const row of detail.spotlightRows ?? []) {
      this.pushUniqueSeoValue(values, row.value);
    }

    for (const condition of detail.accessConditions ?? []) {
      for (const metric of condition.metrics ?? []) {
        this.pushUniqueSeoValue(values, metric.value);
      }
    }

    return values.slice(0, 5).join(', ');
  }

  private pushUniqueSeoValue(values: string[], value: string | null | undefined): void {
    const normalizedValue: string | null = this.normalizeOptionalText(value);

    if (!normalizedValue) {
      return;
    }

    if (values.some((existingValue: string): boolean => existingValue.toLowerCase() === normalizedValue.toLowerCase())) {
      return;
    }

    values.push(normalizedValue);
  }

  private buildParkItemSpecDescription(language: string, itemName: string, parkLabel: string, specSummary: string): string {
    if (language === 'fr') {
      return `${itemName}${parkLabel} : ${specSummary}. Photos, repères et infos utiles.`;
    }

    if (language === 'es') {
      return `${itemName}${parkLabel}: ${specSummary}. Fotos, ubicación y datos útiles.`;
    }

    if (language === 'de') {
      return `${itemName}${parkLabel}: ${specSummary}. Fotos, Standort und praktische Infos.`;
    }

    if (language === 'it') {
      return `${itemName}${parkLabel}: ${specSummary}. Foto, posizione e dettagli utili.`;
    }

    if (language === 'nl') {
      return `${itemName}${parkLabel}: ${specSummary}. Foto's, locatie en praktische info.`;
    }

    if (language === 'pl') {
      return `${itemName}${parkLabel}: ${specSummary}. Zdjecia, lokalizacja i praktyczne informacje.`;
    }

    if (language === 'pt') {
      return `${itemName}${parkLabel}: ${specSummary}. Fotos, localização e informação útil.`;
    }

    return `${itemName}${parkLabel}: ${specSummary}. Photos, location and visit details.`;
  }

  private resolveParkDetailSocialImageId(park: ParkDetailViewModel, socialImageId: string | null): string | null {
    return this.normalizeOptionalText(socialImageId)
      ?? this.normalizeOptionalText(park.primaryPhoto?.imageId);
  }

  private buildParkDetailJsonLd(park: ParkDetailViewModel, url: string, seoDescription: string, imageUrl: string | undefined): unknown[] {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const language: string = this.resolveLanguageFromUrl(url);
    const jsonLd: unknown[] = [this.buildBreadcrumbJsonLd([
      { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
      { name: this.resolveParksBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/parks`) },
      { name: park.name, url: canonicalUrl }
    ])];

    const parkJsonLd: Record<string, unknown> = {
      '@context': 'https://schema.org',
      '@type': this.resolveParkSchemaType(park.status),
      name: park.name,
      url: canonicalUrl
    };

    const description: string = normalizeSeoText(seoDescription, '');
    if (description) {
      parkJsonLd['description'] = truncateSeoText(description, 300);
    }

    if (imageUrl) {
      parkJsonLd['image'] = imageUrl;
    }

    parkJsonLd['additionalProperty'] = {
      '@type': 'PropertyValue',
      name: 'lifecycleStatus',
      value: park.status
    };

    if (park.websiteUrl) {
      parkJsonLd['sameAs'] = [park.websiteUrl];
    }

    const address: Record<string, string> = {};
    if (park.street) {
      address['streetAddress'] = park.street;
    }
    if (park.city) {
      address['addressLocality'] = park.city;
    }
    if (park.postalCode) {
      address['postalCode'] = park.postalCode;
    }
    if (park.countryCode) {
      address['addressCountry'] = park.countryCode;
    }
    if (Object.keys(address).length > 0) {
      parkJsonLd['address'] = { '@type': 'PostalAddress', ...address };
    }

    if (park.latitude !== null && park.longitude !== null) {
      parkJsonLd['geo'] = {
        '@type': 'GeoCoordinates',
        latitude: park.latitude,
        longitude: park.longitude
      };
    }

    const openingHoursSpecifications: unknown[] = this.buildOpeningHoursSpecifications(park);
    if (openingHoursSpecifications.length > 0) {
      parkJsonLd['openingHoursSpecification'] = openingHoursSpecifications;
    }

    jsonLd.push(parkJsonLd);
    return jsonLd;
  }

  private buildOpeningHoursSpecifications(park: ParkDetailViewModel): unknown[] {
    if (!park.isOpenToVisitors) {
      return [];
    }

    const rules: ParkOpeningHoursWeeklyRule[] = [...(park.openingHoursWeeklyRules ?? [])]
      .sort((left: ParkOpeningHoursWeeklyRule, right: ParkOpeningHoursWeeklyRule): number => left.sortOrder - right.sortOrder);
    const specifications: unknown[] = [];

    for (const rule of rules) {
      if (rule.isClosed) {
        continue;
      }

      const daysOfWeek: string[] = this.normalizeOpeningHoursDaysOfWeek(rule.daysOfWeek);
      if (daysOfWeek.length === 0) {
        continue;
      }

      const timeRanges: ParkOpeningHoursTimeRange[] = rule.timeRanges ?? [];
      for (const range of timeRanges) {
        const opens: string | null = this.normalizeOpeningHoursTime(range.opensAt);
        const closes: string | null = this.normalizeOpeningHoursTime(range.closesAt);
        if (!opens || !closes) {
          continue;
        }

        specifications.push({
          '@type': 'OpeningHoursSpecification',
          dayOfWeek: daysOfWeek,
          opens,
          closes
        });
      }
    }

    return specifications;
  }

  private normalizeOpeningHoursDaysOfWeek(daysOfWeek: string[] | null | undefined): string[] {
    const canonicalDays: string[] = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
    const matched: Set<string> = new Set<string>();

    for (const value of daysOfWeek ?? []) {
      const normalized: string | undefined = canonicalDays.find(
        (day: string): boolean => day.toLowerCase() === (value ?? '').trim().toLowerCase()
      );
      if (normalized) {
        matched.add(normalized);
      }
    }

    return canonicalDays.filter((day: string): boolean => matched.has(day));
  }

  private normalizeOpeningHoursTime(value: string | null | undefined): string | null {
    const normalized: string = (value ?? '').trim();
    return /^\d{2}:\d{2}(:\d{2})?$/.test(normalized) ? normalized : null;
  }


  private buildParkSubpageBreadcrumbJsonLd(park: Park, url: string, pageLabel: string): unknown {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const language: string = this.resolveLanguageFromUrl(url);
    const segments: string[] = this.getPathSegments(url);
    const parkDetailPath: string = segments.length >= 4
      ? `/${segments.slice(0, 4).join('/')}`
      : `/${language}/parks`;

    return this.buildBreadcrumbJsonLd([
      { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
      { name: this.resolveParksBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/parks`) },
      { name: park.name ?? 'Park', url: this.canonicalUrlService.buildAbsoluteUrl(parkDetailPath) },
      { name: pageLabel, url: canonicalUrl }
    ]);
  }

  private buildParkItemImagesBreadcrumbJsonLd(item: ParkItem, park: Park, url: string, pageLabel: string): unknown {
    return this.buildParkItemSubpageBreadcrumbJsonLd(item, park, url, pageLabel);
  }

  private buildParkItemSubpageBreadcrumbJsonLd(item: ParkItem, park: Park, url: string, pageLabel: string): unknown {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const language: string = this.resolveLanguageFromUrl(url);
    const segments: string[] = this.getPathSegments(url);
    const parkDetailPath: string = segments.length >= 4
      ? `/${segments.slice(0, 4).join('/')}`
      : `/${language}/parks`;
    const itemDetailPath: string = segments.length >= 7
      ? `/${segments.slice(0, 7).join('/')}`
      : parkDetailPath;

    return this.buildBreadcrumbJsonLd([
      { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
      { name: this.resolveParksBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/parks`) },
      { name: park.name ?? 'Park', url: this.canonicalUrlService.buildAbsoluteUrl(parkDetailPath) },
      { name: item.name ?? 'Item', url: this.canonicalUrlService.buildAbsoluteUrl(itemDetailPath) },
      { name: pageLabel, url: canonicalUrl }
    ]);
  }

  private buildHistoryTimelineBreadcrumbJsonLd(timeline: HistoryTimelinePageViewModel, url: string): unknown {
    const language: string = this.resolveLanguageFromUrl(url);
    const label: string = this.resolveHistoryBreadcrumbLabel(language, timeline.ownerName);

    if (timeline.parkItem && timeline.park) {
      return this.buildParkItemSubpageBreadcrumbJsonLd(timeline.parkItem, timeline.park, url, label);
    }

    return this.buildParkSubpageBreadcrumbJsonLd(timeline.park ?? { name: timeline.ownerName } as Park, url, label);
  }

  private buildHistoryArticleBreadcrumbJsonLd(article: HistoryArticlePageViewModel, url: string): unknown {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const language: string = this.resolveLanguageFromUrl(url);
    const segments: string[] = this.getPathSegments(url);
    const parkDetailPath: string = segments.length >= 4
      ? `/${segments.slice(0, 4).join('/')}`
      : `/${language}/parks`;
    if (article.standaloneAttraction) {
      const historyPath: string = `${parkDetailPath}/history`;
      return this.buildBreadcrumbJsonLd([
        { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
        { name: article.standaloneAttraction.name, url: this.canonicalUrlService.buildAbsoluteUrl(parkDetailPath) },
        { name: this.resolveHistoryBreadcrumbLabel(language, article.ownerName), url: this.canonicalUrlService.buildAbsoluteUrl(historyPath) },
        { name: article.title, url: canonicalUrl }
      ]);
    }

    const isItemArticle: boolean = !!article.parkItem;
    const itemDetailPath: string = isItemArticle && segments.length >= 7
      ? `/${segments.slice(0, 7).join('/')}`
      : parkDetailPath;
    const timelinePath: string = isItemArticle && segments.length >= 8
      ? `/${segments.slice(0, 8).join('/')}`
      : segments.length >= 5
        ? `/${segments.slice(0, 5).join('/')}`
        : parkDetailPath;
    const items: Array<{ name: string; url: string }> = [
      { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
      { name: this.resolveParksBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/parks`) },
      { name: article.park?.name ?? article.contextPark?.name ?? 'Park', url: this.canonicalUrlService.buildAbsoluteUrl(parkDetailPath) }
    ];

    if (article.parkItem) {
      items.push({
        name: article.parkItem.name,
        url: this.canonicalUrlService.buildAbsoluteUrl(itemDetailPath)
      });
    }

    items.push(
      { name: this.resolveHistoryBreadcrumbLabel(language, article.ownerName), url: this.canonicalUrlService.buildAbsoluteUrl(timelinePath) },
      { name: article.title, url: canonicalUrl }
    );

    return this.buildBreadcrumbJsonLd(items);
  }

  private buildHistoryTimelineJsonLd(timeline: HistoryTimelinePageViewModel, url: string, description: string): unknown {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const decisionEligibleEvents: HistoryTimelineEventViewModel[] = timeline.events.filter(
      (event: HistoryTimelineEventViewModel): boolean => event.isDecisionEligible !== false
    );
    const itemOffset: number = timeline.pagination
      ? Math.max(0, (timeline.pagination.currentPage - 1) * timeline.pagination.itemsPerPage)
      : 0;

    return {
      '@context': 'https://schema.org',
      '@type': 'ItemList',
      name: timeline.title,
      description,
      url: canonicalUrl,
      numberOfItems: decisionEligibleEvents.length,
      itemListElement: decisionEligibleEvents.map((event, index) => ({
        '@type': 'ListItem',
        position: itemOffset + index + 1,
        name: event.title,
        description: event.summary || event.eventTypeLabel,
        url: event.articleLink
          ? this.canonicalUrlService.buildAbsoluteUrl(event.articleLink.join('/'))
          : canonicalUrl
      }))
    };
  }

  private buildHistoryArticleJsonLd(article: HistoryArticlePageViewModel, url: string, description: string): unknown {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const contextLabel: string | null = this.resolveHistoryArticleContextLabel(article, false);
    const siteUrl: string = this.canonicalUrlService.buildAbsoluteUrl('/');
    const articleJsonLd: Record<string, unknown> = {
      '@context': 'https://schema.org',
      '@type': 'Article',
      headline: article.title,
      description,
      url: canonicalUrl,
      mainEntityOfPage: canonicalUrl,
      datePublished: article.event.createdAtUtc,
      dateModified: article.event.updatedAtUtc,
      author: {
        '@type': 'Organization',
        name: SITE_NAME,
        url: siteUrl
      },
      publisher: {
        '@type': 'Organization',
        name: SITE_NAME,
        url: siteUrl,
        logo: {
          '@type': 'ImageObject',
          url: this.canonicalUrlService.buildAbsoluteUrl(DEFAULT_SOCIAL_IMAGE_PATH)
        }
      },
      about: contextLabel ?? article.ownerName
    };

    const imageUrl: string | null = this.resolveImageIdAbsoluteUrl(this.resolveHistoryArticleSocialImageId(article));
    if (imageUrl) {
      articleJsonLd['image'] = imageUrl;
    }

    return articleJsonLd;
  }

  private resolveHistoryTimelineTitleSubject(timeline: HistoryTimelinePageViewModel): string {
    const title: string = this.normalizeOptionalText(timeline.title) ?? timeline.ownerName;
    const contextLabel: string | null = this.resolveHistoryTimelineContextLabel(timeline, true);
    return contextLabel ? `${title} - ${contextLabel}` : title;
  }

  private resolveHistoryTimelinePaginationLabel(timeline: HistoryTimelinePageViewModel, language: string): string | null {
    const currentPage: number | null = this.resolveHistoryTimelineSeoPage(timeline);
    if (currentPage === null) {
      return null;
    }

    const range: string | null = this.resolveHistoryTimelineSeoYearRange(timeline);
    const pageWord: string = this.resolveHistoryTimelineSeoPageWord(language);
    return range ? `${pageWord} ${currentPage}, ${range}` : `${pageWord} ${currentPage}`;
  }

  private resolveHistoryTimelinePaginationDescriptionSuffix(timeline: HistoryTimelinePageViewModel, language: string): string {
    const currentPage: number | null = this.resolveHistoryTimelineSeoPage(timeline);
    if (currentPage === null) {
      return '';
    }

    const range: string | null = this.resolveHistoryTimelineSeoYearRange(timeline);
    if (!range) {
      return ` ${this.resolveHistoryTimelineSeoPageWord(language)} ${currentPage}.`;
    }

    if (language === 'fr') {
      return ` Page ${currentPage} : repères ${range}.`;
    }

    if (language === 'de') {
      return ` Seite ${currentPage}: Meilensteine ${range}.`;
    }

    if (language === 'nl') {
      return ` Pagina ${currentPage}: mijlpalen ${range}.`;
    }

    if (language === 'it') {
      return ` Pagina ${currentPage}: tappe ${range}.`;
    }

    if (language === 'es') {
      return ` Página ${currentPage}: hitos ${range}.`;
    }

    if (language === 'pl') {
      return ` Strona ${currentPage}: wydarzenia ${range}.`;
    }

    if (language === 'pt') {
      return ` Página ${currentPage}: marcos ${range}.`;
    }

    return ` Page ${currentPage}: milestones from ${range}.`;
  }

  private resolveHistoryTimelineSeoPage(timeline: HistoryTimelinePageViewModel): number | null {
    const pagination = timeline.pagination;
    if (!pagination || pagination.totalPages <= 1) {
      return null;
    }

    return Math.max(1, pagination.currentPage);
  }

  private resolveHistoryTimelineSeoYearRange(timeline: HistoryTimelinePageViewModel): string | null {
    const currentPage: number = timeline.pagination?.currentPage ?? 1;
    const currentRange = timeline.pageRanges.find(range => range.page === currentPage || range.isCurrent);
    if (!currentRange) {
      return null;
    }

    return currentRange.startYear === currentRange.endYear
      ? String(currentRange.startYear)
      : `${currentRange.startYear}-${currentRange.endYear}`;
  }

  private resolveHistoryTimelineSeoPageWord(language: string): string {
    if (language === 'de') {
      return 'Seite';
    }

    if (language === 'pl') {
      return 'strona';
    }

    if (language === 'es' || language === 'pt') {
      return 'página';
    }

    if (language === 'it' || language === 'nl') {
      return 'pagina';
    }

    return 'page';
  }

  private resolveHistoryTimelineContextLabel(timeline: HistoryTimelinePageViewModel, omitNamesAlreadyInTitle: boolean = false): string | null {
    const names: string[] = [];
    const title: string | null = omitNamesAlreadyInTitle ? timeline.title : null;
    this.appendUniqueHistoryContextName(names, timeline.parkItem?.name, title);
    this.appendUniqueHistoryContextName(names, timeline.park?.name, title);

    if (names.length > 0) {
      return names.join(' - ');
    }

    return omitNamesAlreadyInTitle ? null : timeline.ownerName;
  }

  private resolveHistoryTimelineSocialImageId(timeline: HistoryTimelinePageViewModel): string | null {
    for (const event of timeline.events) {
      const eventImageId: string | null = this.normalizeOptionalText(event.mainImageId)
        ?? this.normalizeOptionalText(event.mainImage?.id);

      if (eventImageId) {
        return eventImageId;
      }
    }

    return this.normalizeOptionalText(timeline.parkItem?.mainImageId)
      ?? this.normalizeOptionalText(timeline.park?.currentLogoImageId);
  }

  private resolveHistoryArticleContextLabel(article: HistoryArticlePageViewModel, omitNamesAlreadyInTitle: boolean): string | null {
    const names: string[] = [];
    this.appendUniqueHistoryContextName(names, article.parkItem?.name, omitNamesAlreadyInTitle ? article.title : null);
    this.appendUniqueHistoryContextName(names, article.contextPark?.name, omitNamesAlreadyInTitle ? article.title : null);
    this.appendUniqueHistoryContextName(names, article.park?.name, omitNamesAlreadyInTitle ? article.title : null);

    return names.length > 0 ? names.join(' - ') : null;
  }

  private resolveHistoryArticleSocialImageId(article: HistoryArticlePageViewModel): string | null {
    return this.normalizeOptionalText(article.mainImageId)
      ?? this.normalizeOptionalText(article.mainImage?.id)
      ?? this.normalizeOptionalText(article.parkItem?.mainImageId)
      ?? this.normalizeOptionalText(article.contextPark?.currentLogoImageId)
      ?? this.normalizeOptionalText(article.park?.currentLogoImageId);
  }

  private appendUniqueHistoryContextName(names: string[], value: string | null | undefined, title: string | null): void {
    const normalizedValue: string | null = this.normalizeOptionalText(value);

    if (!normalizedValue) {
      return;
    }

    if (title && title.toLocaleLowerCase().includes(normalizedValue.toLocaleLowerCase())) {
      return;
    }

    if (!names.some((existingValue: string): boolean => existingValue.toLocaleLowerCase() === normalizedValue.toLocaleLowerCase())) {
      names.push(normalizedValue);
    }
  }

  private resolveHistoryBreadcrumbLabel(language: string, ownerName: string): string {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const copy: HistorySeoCopy = HISTORY_SEO_COPY[normalizedLanguage] ?? HISTORY_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    return copy.breadcrumbLabel(ownerName);
  }

  private resolveParkImagesBreadcrumbLabel(language: string, parkLabel: string): string {
    const labels: Record<string, string> = {
      fr: `Images de ${parkLabel}`,
      en: `${parkLabel} images`,
      es: `Imágenes de ${parkLabel}`,
      de: `Bilder von ${parkLabel}`,
      it: `Immagini di ${parkLabel}`,
      nl: `Afbeeldingen van ${parkLabel}`,
      pl: `Zdjęcia ${parkLabel}`,
      pt: `Imagens de ${parkLabel}`
    };

    return labels[language] ?? labels['en'];
  }

  private resolveParkItemImagesBreadcrumbLabel(language: string, itemLabel: string): string {
    const labels: Record<string, string> = {
      fr: `Images de ${itemLabel}`,
      en: `${itemLabel} images`,
      es: `Imágenes de ${itemLabel}`,
      de: `Bilder von ${itemLabel}`,
      it: `Immagini di ${itemLabel}`,
      nl: `Afbeeldingen van ${itemLabel}`,
      pl: `Zdjęcia ${itemLabel}`,
      pt: `Imagens de ${itemLabel}`
    };

    return labels[language] ?? labels['en'];
  }

  private resolveParkVideosBreadcrumbLabel(language: string, parkLabel: string): string {
    const labels: Record<string, string> = {
      fr: `Vidéos de ${parkLabel}`,
      en: `${parkLabel} videos`,
      es: `Vídeos de ${parkLabel}`,
      de: `Videos von ${parkLabel}`,
      it: `Video di ${parkLabel}`,
      nl: `Video's van ${parkLabel}`,
      pl: `Filmy z ${parkLabel}`,
      pt: `Vídeos de ${parkLabel}`
    };

    return labels[language] ?? labels['en'];
  }

  private resolveParkMapBreadcrumbLabel(language: string, parkLabel: string): string {
    const labels: Record<string, string> = {
      fr: `Carte de ${parkLabel}`,
      en: `${parkLabel} map`,
      es: `Mapa de ${parkLabel}`,
      de: `Karte von ${parkLabel}`,
      it: `Mappa di ${parkLabel}`,
      nl: `Kaart van ${parkLabel}`,
      pl: `Mapa ${parkLabel}`,
      pt: `Mapa de ${parkLabel}`
    };

    return labels[language] ?? labels['en'];
  }

  private resolveParkItemVideosBreadcrumbLabel(language: string, itemLabel: string): string {
    const labels: Record<string, string> = {
      fr: `Vidéos de ${itemLabel}`,
      en: `${itemLabel} videos`,
      es: `Vídeos de ${itemLabel}`,
      de: `Videos von ${itemLabel}`,
      it: `Video di ${itemLabel}`,
      nl: `Video's van ${itemLabel}`,
      pl: `Filmy z ${itemLabel}`,
      pt: `Vídeos de ${itemLabel}`
    };

    return labels[language] ?? labels['en'];
  }

  private resolveParkItemsBreadcrumbLabel(language: string, parkLabel: string): string {
    const labels: Record<string, string> = {
      fr: `Points d’intérêt de ${parkLabel}`,
      en: `Points of interest at ${parkLabel}`,
      es: `Puntos de interés de ${parkLabel}`,
      de: `Sehenswürdigkeiten in ${parkLabel}`,
      it: `Punti di interesse di ${parkLabel}`,
      nl: `Bezienswaardigheden in ${parkLabel}`,
      pl: `Ciekawe miejsca w ${parkLabel}`,
      pt: `Pontos de interesse de ${parkLabel}`
    };

    return labels[language] ?? labels['en'];
  }

  private resolveParkWeatherBreadcrumbLabel(language: string, parkLabel: string): string {
    const labels: Record<string, string> = {
      fr: `Météo de ${parkLabel}`,
      en: `Weather for ${parkLabel}`,
      es: `Tiempo de ${parkLabel}`,
      de: `Wetter für ${parkLabel}`,
      it: `Meteo di ${parkLabel}`,
      nl: `Weer voor ${parkLabel}`,
      pl: `Pogoda dla ${parkLabel}`,
      pt: `Meteorologia de ${parkLabel}`
    };

    return labels[language] ?? labels['en'];
  }

  private resolveParkOpeningHoursBreadcrumbLabel(language: string, parkLabel: string): string {
    const labels: Record<string, string> = {
      fr: `Dates et horaires de ${parkLabel}`,
      en: `Opening hours for ${parkLabel}`,
      es: `Fechas y horarios de ${parkLabel}`,
      de: `Öffnungszeiten von ${parkLabel}`,
      it: `Date e orari di ${parkLabel}`,
      nl: `Datums en openingstijden van ${parkLabel}`,
      pl: `Godziny otwarcia ${parkLabel}`,
      pt: `Datas e horários de ${parkLabel}`
    };

    return labels[language] ?? labels['en'];
  }

  private resolveParkPricingBreadcrumbLabel(language: string, parkLabel: string): string {
    const labels: Record<string, string> = {
      fr: `Tarifs et billets de ${parkLabel}`,
      en: `Prices and tickets for ${parkLabel}`,
      es: `Precios y entradas de ${parkLabel}`,
      de: `Preise und Tickets für ${parkLabel}`,
      it: `Prezzi e biglietti di ${parkLabel}`,
      nl: `Prijzen en tickets voor ${parkLabel}`,
      pl: `Ceny i bilety do ${parkLabel}`,
      pt: `Preços e bilhetes de ${parkLabel}`
    };

    return labels[language] ?? labels['en'];
  }

  private resolveParkZonesBreadcrumbLabel(language: string, parkLabel: string): string {
    const labels: Record<string, string> = {
      fr: `Zones de ${parkLabel}`,
      en: `${parkLabel} zones`,
      es: `Zonas de ${parkLabel}`,
      de: `Bereiche von ${parkLabel}`,
      it: `Zone di ${parkLabel}`,
      nl: `Zones van ${parkLabel}`,
      pl: `Strefy ${parkLabel}`,
      pt: `Zonas de ${parkLabel}`
    };

    return labels[language] ?? labels['en'];
  }

  private buildParkVideoJsonLd(video: VideoDto, park: Park, url: string, videoTitle: string, description: string): unknown[] {
    const jsonLd: unknown[] = [
      this.buildParkVideoBreadcrumbJsonLd(park, url, videoTitle)
    ];
    const videoObject: Record<string, unknown> | null = this.buildVideoObjectJsonLd(video, url, videoTitle, description);

    if (videoObject) {
      jsonLd.push(videoObject);
    }

    return jsonLd;
  }

  private buildParkItemVideoJsonLd(video: VideoDto, item: ParkItem, park: Park, url: string, videoTitle: string, description: string): unknown[] {
    const jsonLd: unknown[] = [
      this.buildParkItemVideoBreadcrumbJsonLd(item, park, url, videoTitle)
    ];
    const videoObject: Record<string, unknown> | null = this.buildVideoObjectJsonLd(video, url, videoTitle, description);

    if (videoObject) {
      jsonLd.push(videoObject);
    }

    return jsonLd;
  }

  private buildVideoObjectJsonLd(video: VideoDto, url: string, videoTitle: string, description: string): Record<string, unknown> | null {
    const thumbnailUrl: string | null = this.resolveVideoThumbnailAbsoluteUrl(video);
    const uploadDate: string | null = this.resolveVideoUploadDate(video);

    if (!thumbnailUrl || !uploadDate) {
      return null;
    }

    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const videoObject: Record<string, unknown> = {
      '@context': 'https://schema.org',
      '@type': 'VideoObject',
      name: videoTitle,
      description: truncateSeoText(description, 300),
      thumbnailUrl: [thumbnailUrl],
      uploadDate,
      url: canonicalUrl
    };

    const duration: string | null = this.formatVideoDuration(video.durationSeconds);
    const embedUrl: string | null = this.normalizeHttpsUrl(video.embedUrl);
    const contentUrl: string | null = this.normalizeHttpsUrl(video.canonicalUrl) ?? this.normalizeHttpsUrl(video.originalUrl);
    const viewCount: number | null = this.resolveVideoViewCount(video);

    if (duration) {
      videoObject['duration'] = duration;
    }

    if (embedUrl) {
      videoObject['embedUrl'] = embedUrl;
    }

    if (contentUrl) {
      videoObject['contentUrl'] = contentUrl;
    }

    if (viewCount !== null) {
      videoObject['interactionStatistic'] = {
        '@type': 'InteractionCounter',
        interactionType: { '@type': 'WatchAction' },
        userInteractionCount: viewCount
      };
    }

    return videoObject;
  }

  private buildParkVideoBreadcrumbJsonLd(park: Park, url: string, videoLabel: string): unknown {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const language: string = this.resolveLanguageFromUrl(url);
    const breadcrumbUrl: string = buildCanonicalVideoRouteRedirectPath(url) ?? url;
    const segments: string[] = this.getPathSegments(breadcrumbUrl);
    const parkDetailPath: string = segments.length >= 4
      ? `/${segments.slice(0, 4).join('/')}`
      : `/${language}/parks`;
    const videosPath: string = segments.length >= 5
      ? `/${segments.slice(0, 5).join('/')}`
      : parkDetailPath;

    return this.buildBreadcrumbJsonLd([
      { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
      { name: this.resolveParksBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/parks`) },
      { name: park.name ?? 'Park', url: this.canonicalUrlService.buildAbsoluteUrl(parkDetailPath) },
      { name: this.resolveParkVideosBreadcrumbLabel(language, park.name ?? 'Park'), url: this.canonicalUrlService.buildAbsoluteUrl(videosPath) },
      { name: videoLabel, url: canonicalUrl }
    ]);
  }

  private buildParkItemVideoBreadcrumbJsonLd(item: ParkItem, park: Park, url: string, videoLabel: string): unknown {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const language: string = this.resolveLanguageFromUrl(url);
    const breadcrumbUrl: string = buildCanonicalVideoRouteRedirectPath(url) ?? url;
    const segments: string[] = this.getPathSegments(breadcrumbUrl);
    const parkDetailPath: string = segments.length >= 4
      ? `/${segments.slice(0, 4).join('/')}`
      : `/${language}/parks`;
    const itemDetailPath: string = segments.length >= 7
      ? `/${segments.slice(0, 7).join('/')}`
      : parkDetailPath;
    const videosPath: string = segments.length >= 8
      ? `/${segments.slice(0, 8).join('/')}`
      : itemDetailPath;

    return this.buildBreadcrumbJsonLd([
      { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
      { name: this.resolveParksBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/parks`) },
      { name: park.name ?? 'Park', url: this.canonicalUrlService.buildAbsoluteUrl(parkDetailPath) },
      { name: item.name ?? 'Item', url: this.canonicalUrlService.buildAbsoluteUrl(itemDetailPath) },
      { name: this.resolveParkItemVideosBreadcrumbLabel(language, item.name ?? 'Item'), url: this.canonicalUrlService.buildAbsoluteUrl(videosPath) },
      { name: videoLabel, url: canonicalUrl }
    ]);
  }

  private buildParkReferenceJsonLd(
    reference: ParkReferenceDetailViewModel,
    url: string,
    referenceName: string,
    description: string
  ): unknown[] {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const language: string = this.resolveLanguageFromUrl(url);
    const parentPath: string = reference.kind === 'manufacturer'
      ? `/${language}/manufacturers`
      : `/${language}/parks`;
    const referenceJsonLd: Record<string, unknown> = {
      '@context': 'https://schema.org',
      '@type': reference.kind === 'founder' ? 'Person' : 'Organization',
      name: referenceName,
      url: canonicalUrl
    };

    const normalizedDescription: string | null = this.normalizeOptionalText(description);
    if (normalizedDescription) {
      referenceJsonLd['description'] = truncateSeoText(normalizedDescription, 300);
    }

    const legalName: string | null = this.normalizeOptionalText(reference.legalName);
    if (legalName && referenceJsonLd['@type'] === 'Organization') {
      referenceJsonLd['legalName'] = legalName;
    }

    return [
      this.buildBreadcrumbJsonLd([
        { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
        { name: reference.kind === 'manufacturer' ? this.resolveManufacturersBreadcrumbLabel(language) : this.resolveParksBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(parentPath) },
        { name: referenceName, url: canonicalUrl }
      ]),
      referenceJsonLd
    ];
  }

  private buildParkItemDetailJsonLd(detail: ParkItemDetailViewModel, url: string): unknown[] {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const language: string = this.resolveLanguageFromUrl(url);
    const breadcrumbItems = [
      { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
      { name: this.resolveParksBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/parks`) }
    ];

    if (detail.parkName && detail.parkLink) {
      breadcrumbItems.push({ name: detail.parkName, url: this.canonicalUrlService.buildAbsoluteUrl(detail.parkLink.join('/')) });
    }

    breadcrumbItems.push({ name: detail.name, url: canonicalUrl });

    const schemaType: ParkItemSchemaType = resolveParkItemSchemaType(detail.category, this.isConceptualParkStatus(detail.parkStatus));
    const itemJsonLd: Record<string, unknown> = {
      '@context': 'https://schema.org',
      '@type': schemaType,
      name: detail.name,
      url: canonicalUrl
    };

    if (schemaType !== 'Thing' && detail.parkStatus && detail.parkStatus !== 'Operating') {
      itemJsonLd['additionalProperty'] = {
        '@type': 'PropertyValue',
        name: 'parentParkLifecycleStatus',
        value: detail.parkStatus
      };
    }

    const description: string = normalizeSeoDescription(detail.description, '');
    if (description) {
      itemJsonLd['description'] = truncateSeoText(description, 300);
    }

    if (schemaType !== 'Thing' && detail.parkName) {
      itemJsonLd['containedInPlace'] = {
        '@type': this.resolveParkSchemaType(detail.parkStatus),
        name: detail.parkName
      };
    }

    return [this.buildBreadcrumbJsonLd(breadcrumbItems), itemJsonLd];
  }

  private resolveParkSchemaType(status: ParkStatus | null | undefined): 'AmusementPark' | 'Place' {
    return this.isConceptualParkStatus(status) ? 'Place' : 'AmusementPark';
  }

  private isConceptualParkStatus(status: ParkStatus | null | undefined): boolean {
    return status === 'Planned' || status === 'UnderConstruction' || status === 'Cancelled';
  }

  private buildStandaloneAttractionJsonLd(attraction: StandaloneAttraction, url: string, attractionName: string, description: string): unknown[] {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const language: string = this.resolveLanguageFromUrl(url);
    const itemJsonLd: Record<string, unknown> = {
      '@context': 'https://schema.org',
      '@type': 'TouristAttraction',
      name: attractionName,
      url: canonicalUrl
    };

    const normalizedDescription: string | null = this.normalizeOptionalText(description);
    if (normalizedDescription) {
      itemJsonLd['description'] = truncateSeoText(normalizedDescription, 300);
    }

    if (attraction.latitude !== null && attraction.latitude !== undefined && attraction.longitude !== null && attraction.longitude !== undefined) {
      itemJsonLd['geo'] = {
        '@type': 'GeoCoordinates',
        latitude: attraction.latitude,
        longitude: attraction.longitude
      };
    }

    const hasAddress: boolean = !!(
      this.normalizeOptionalText(attraction.street)
      || this.normalizeOptionalText(attraction.city)
      || this.normalizeOptionalText(attraction.postalCode)
      || this.normalizeOptionalText(attraction.countryCode)
    );

    if (hasAddress) {
      itemJsonLd['address'] = {
        '@type': 'PostalAddress',
        streetAddress: this.normalizeOptionalText(attraction.street) ?? undefined,
        addressLocality: this.normalizeOptionalText(attraction.city) ?? undefined,
        postalCode: this.normalizeOptionalText(attraction.postalCode) ?? undefined,
        addressCountry: this.normalizeOptionalText(attraction.countryCode) ?? undefined
      };
    }

    return [
      this.buildBreadcrumbJsonLd([
        { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
        { name: attractionName, url: canonicalUrl }
      ]),
      itemJsonLd
    ];
  }

  private buildTechnicalPageBreadcrumbJsonLd(pageLabel: string, url: string): unknown {
    const canonicalUrl: string = this.canonicalUrlService.buildCanonicalFromCurrentUrl(url);
    const language: string = this.resolveLanguageFromUrl(url);
    const technicalPath: string = `/${language}/technical`;

    return this.buildBreadcrumbJsonLd([
      { name: this.resolveHomeBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(`/${language}/home`) },
      { name: this.resolveTechnicalBreadcrumbLabel(language), url: this.canonicalUrlService.buildAbsoluteUrl(technicalPath) },
      { name: pageLabel, url: canonicalUrl }
    ]);
  }

  private resolveHomeBreadcrumbLabel(language: string): string {
    const labels: Record<string, string> = {
      fr: 'Accueil',
      en: 'Home',
      es: 'Inicio',
      de: 'Startseite',
      it: 'Home',
      nl: 'Startpagina',
      pl: 'Strona główna',
      pt: 'Início'
    };

    return labels[language] ?? labels['en'];
  }

  private resolveParksBreadcrumbLabel(language: string): string {
    const labels: Record<string, string> = {
      fr: 'Liste des parcs',
      en: 'Parks list',
      es: 'Lista de parques',
      de: 'Parkliste',
      it: 'Elenco dei parchi',
      nl: 'Parkenlijst',
      pl: 'Lista parków',
      pt: 'Lista de parques'
    };

    return labels[language] ?? labels['en'];
  }

  private resolveTripInvitationBreadcrumbLabel(language: string): string {
    const labels: Record<string, string> = {
      fr: 'Invitation privée',
      en: 'Private invitation',
      es: 'Invitación privada',
      de: 'Private Einladung',
      it: 'Invito privato',
      nl: 'Privé-uitnodiging',
      pl: 'Prywatne zaproszenie',
      pt: 'Convite privado'
    };

    return labels[language] ?? labels['en'];
  }

  private resolveManufacturersBreadcrumbLabel(language: string): string {
    const labels: Record<string, string> = {
      fr: 'Constructeurs',
      en: 'Manufacturers',
      es: 'Fabricantes',
      de: 'Hersteller',
      it: 'Costruttori',
      nl: 'Bouwers',
      pl: 'Producenci',
      pt: 'Fabricantes'
    };

    return labels[language] ?? labels['en'];
  }

  private resolveTechnicalBreadcrumbLabel(language: string): string {
    const labels: Record<string, string> = {
      fr: 'Technique',
      en: 'Technical guides',
      es: 'Guías técnicas',
      de: 'Technik',
      it: 'Guide tecniche',
      nl: 'Techniek',
      pl: 'Technika',
      pt: 'Guias técnicos'
    };

    return labels[language] ?? labels['en'];
  }

  private resolveTechnicalPageImageId(page: TechnicalPage): string | null {
    return this.resolveTechnicalBlockImageId(page.contentBlocks);
  }

  private resolveTechnicalBlockImageId(blocks: TechnicalContentBlock[] | null | undefined): string | null {
    for (const block of blocks ?? []) {
      const imageId: string | null = this.normalizeOptionalText(block.imageId);
      if (imageId) {
        return imageId;
      }

      const nestedImageId: string | null = this.resolveTechnicalBlockImageId(block.columns);
      if (nestedImageId) {
        return nestedImageId;
      }
    }

    return null;
  }

  private resolveVideoTitle(video: VideoDto, language: string): string {
    const localizedTitle: string = resolveLocalizedText(video.titles, language, video.title || 'Video');
    return this.normalizeOptionalText(localizedTitle) ?? this.normalizeOptionalText(video.title) ?? 'Video';
  }

  private resolveVideoDescription(video: VideoDto, language: string): string | null {
    const normalizedLanguage: string = this.normalizeLanguage(language);
    const localizedDescription: string | null = this.normalizeOptionalText(stripHtml(
      video.descriptions?.find((description) => {
        return this.normalizeLanguageCode(description.languageCode) === normalizedLanguage
          && this.normalizeOptionalText(description.value) !== null;
      })?.value
    ));

    if (localizedDescription) {
      return localizedDescription;
    }

    if (normalizedLanguage !== SEO_DEFAULT_LANGUAGE) {
      return null;
    }

    const defaultLocalizedDescription: string = resolveLocalizedText(video.descriptions, SEO_DEFAULT_LANGUAGE, video.description ?? '');
    return this.normalizeOptionalText(stripHtml(defaultLocalizedDescription));
  }

  private resolveVideoThumbnailAbsoluteUrl(video: VideoDto): string | null {
    const thumbnailImageId: string | null = this.normalizeOptionalText(video.thumbnailImageId);

    if (thumbnailImageId) {
      return this.resolveImageIdAbsoluteUrl(thumbnailImageId);
    }

    return this.normalizeHttpsUrl(video.thumbnailUrl);
  }

  private resolveVideoInternalThumbnailAbsoluteUrl(video: VideoDto): string | null {
    return this.resolveImageIdAbsoluteUrl(video.thumbnailImageId);
  }

  private resolveInternalImageIdAbsoluteUrl(value: string | null | undefined): string | null {
    const normalizedValue: string | null = this.normalizeOptionalText(value);

    if (!normalizedValue) {
      return null;
    }

    return this.isAbsoluteUrl(normalizedValue) ? null : this.resolveImageIdAbsoluteUrl(normalizedValue);
  }

  private resolveImageIdAbsoluteUrl(imageId: string | null | undefined): string | null {
    const normalizedImageId: string | null = this.normalizeOptionalText(imageId);

    if (!normalizedImageId) {
      return null;
    }

    return this.buildAbsoluteAssetUrl(`${environment.imagesBaseUrl}/${encodeURIComponent(normalizedImageId)}`);
  }

  private resolveVideoUploadDate(video: VideoDto): string | null {
    const dateValue: string | null = this.normalizeOptionalText(video.publishedAtUtc)
      ?? this.normalizeOptionalText(video.createdAt);

    if (!dateValue) {
      return null;
    }

    const date: Date = new Date(dateValue);
    return Number.isNaN(date.getTime()) ? null : date.toISOString();
  }

  private formatVideoDuration(durationSeconds: number | null | undefined): string | null {
    if (durationSeconds === null || durationSeconds === undefined || !Number.isFinite(durationSeconds) || durationSeconds <= 0) {
      return null;
    }

    let remainingSeconds: number = Math.round(durationSeconds);
    const hours: number = Math.floor(remainingSeconds / 3600);
    remainingSeconds -= hours * 3600;
    const minutes: number = Math.floor(remainingSeconds / 60);
    const seconds: number = remainingSeconds - minutes * 60;
    const parts: string[] = ['PT'];

    if (hours > 0) {
      parts.push(`${hours}H`);
    }

    if (minutes > 0) {
      parts.push(`${minutes}M`);
    }

    if (seconds > 0 || parts.length === 1) {
      parts.push(`${seconds}S`);
    }

    return parts.join('');
  }

  private resolveVideoViewCount(video: VideoDto): number | null {
    const viewCount: number | null | undefined = video.externalMetadata?.providerViewCount;

    if (viewCount === null || viewCount === undefined || !Number.isFinite(viewCount) || viewCount < 0) {
      return null;
    }

    return Math.round(viewCount);
  }

  private normalizeHttpsUrl(value: string | null | undefined): string | null {
    const normalizedValue: string | null = this.normalizeOptionalText(value);

    if (!normalizedValue) {
      return null;
    }

    try {
      const parsedUrl: URL = new URL(normalizedValue);
      return parsedUrl.protocol === 'https:' ? parsedUrl.href : null;
    } catch {
      return null;
    }
  }

  private isAbsoluteUrl(value: string): boolean {
    try {
      new URL(value);
      return true;
    } catch {
      return false;
    }
  }

  private buildAbsoluteAssetUrl(pathOrUrl: string): string {
    try {
      const parsedUrl: URL = new URL(pathOrUrl);
      return parsedUrl.href;
    } catch {
      return this.canonicalUrlService.buildAbsoluteUrl(pathOrUrl);
    }
  }

  private buildBreadcrumbJsonLd(items: Array<{ name: string; url: string }>): unknown {
    return {
      '@context': 'https://schema.org',
      '@type': 'BreadcrumbList',
      itemListElement: items.map((item: { name: string; url: string }, index: number) => ({
        '@type': 'ListItem',
        position: index + 1,
        name: item.name,
        item: item.url
      }))
    };
  }

  private buildStaticRouteData(routeKey: string, language: string, url: string, robots: SeoRouteData['robots']): SeoRouteData {
    const copy: StaticSeoCopy = this.resolveStaticCopy(routeKey, language);
    const routeData: SeoRouteData = {
      title: copy.title,
      description: copy.description,
      canonicalUrl: this.canonicalUrlService.buildCanonicalFromCurrentUrl(url),
      robots,
      alternates: this.hreflangService.buildAlternates(url),
    };

    if (routeKey === 'home') {
      routeData.jsonLd = this.buildSiteJsonLd(language);
    }

    return routeData;
  }

  private buildSiteJsonLd(language: string): unknown[] {
    const siteUrl: string = this.canonicalUrlService.buildAbsoluteUrl('/');

    return [
      {
        '@context': 'https://schema.org',
        '@type': 'WebSite',
        name: SITE_NAME,
        url: siteUrl,
        inLanguage: language
      },
      {
        '@context': 'https://schema.org',
        '@type': 'Organization',
        name: SITE_NAME,
        url: siteUrl,
        logo: this.canonicalUrlService.buildAbsoluteUrl(DEFAULT_SOCIAL_IMAGE_PATH)
      }
    ];
  }

  private resolveStaticCopy(routeKey: string, language: string): StaticSeoCopy {
    const localizedCopy: Record<string, StaticSeoCopy> | undefined = STATIC_SEO_COPY[language] ?? STATIC_SEO_COPY[SEO_DEFAULT_LANGUAGE];
    const fallbackCopy: StaticSeoCopy = STATIC_SEO_COPY[SEO_DEFAULT_LANGUAGE]?.['home'] ?? {
      title: SITE_NAME,
      description: DEFAULT_DESCRIPTION,
    };

    return localizedCopy?.[routeKey] ?? fallbackCopy;
  }

  private setCanonical(url: string): void {
    let linkElement: HTMLLinkElement | null = this.document.head.querySelector<HTMLLinkElement>(this.canonicalSelector);

    if (!linkElement) {
      linkElement = this.document.createElement('link');
      linkElement.setAttribute('rel', 'canonical');
      this.document.head.appendChild(linkElement);
    }

    linkElement.setAttribute('href', url);
  }

  private removeCanonical(): void {
    this.document.head.querySelector<HTMLLinkElement>(this.canonicalSelector)?.remove();
  }

  private setAlternates(alternates: SeoAlternateLink[]): void {
    this.document.head.querySelectorAll<HTMLLinkElement>(this.managedAlternateSelector)
      .forEach((element: HTMLLinkElement): void => element.remove());

    for (const alternate of alternates) {
      const linkElement: HTMLLinkElement = this.document.createElement('link');
      linkElement.setAttribute('rel', 'alternate');
      linkElement.setAttribute('hreflang', alternate.hreflang);
      linkElement.setAttribute('href', alternate.href);
      linkElement.setAttribute('data-managed-by', 'amusementpark-seo');
      this.document.head.appendChild(linkElement);
    }
  }

  private setOpenGraphLocaleAlternates(alternates: SeoAlternateLink[], currentLocale: string | null): void {
    this.document.head.querySelectorAll<HTMLMetaElement>(this.managedOpenGraphLocaleAlternateSelector)
      .forEach((element: HTMLMetaElement): void => element.remove());

    if (currentLocale === null) {
      return;
    }

    const alternateLocales: string[] = Array.from(new Set<string>(
      alternates
        .filter((alternate: SeoAlternateLink): boolean => alternate.hreflang !== 'x-default')
        .map((alternate: SeoAlternateLink): string => this.resolveOpenGraphLocale(alternate.href))
        .filter((locale: string): boolean => locale !== currentLocale)
    ));

    for (const alternateLocale of alternateLocales) {
      const metaElement: HTMLMetaElement = this.document.createElement('meta');
      metaElement.setAttribute('property', 'og:locale:alternate');
      metaElement.setAttribute('content', alternateLocale);
      metaElement.setAttribute('data-managed-by', 'amusementpark-seo');
      this.document.head.appendChild(metaElement);
    }
  }

  private removeSocialMetadata(): void {
    [
      'property="og:site_name"',
      'property="og:title"',
      'property="og:description"',
      'property="og:url"',
      'property="og:type"',
      'property="og:locale"',
      'property="og:image"',
      'property="og:image:secure_url"',
      'property="og:image:type"',
      'property="og:image:width"',
      'property="og:image:height"',
      'property="og:image:alt"',
      'name="twitter:card"',
      'name="twitter:title"',
      'name="twitter:description"',
      'name="twitter:image"',
      'name="twitter:image:alt"'
    ].forEach((selector: string): void => this.meta.removeTag(selector));

    this.document.head.querySelectorAll<HTMLMetaElement>(this.managedOpenGraphLocaleAlternateSelector)
      .forEach((element: HTMLMetaElement): void => element.remove());
  }

  private resolveLanguageFromUrl(url: string): string {
    return this.routePolicy.resolveLanguage(url);
  }

  private resolveStaticRouteKey(url: string): string | null {
    return this.routePolicy.resolveStaticRouteKey(url);
  }

  private isAdminRoute(url: string): boolean {
    return this.routePolicy.isAdminRoute(url);
  }

  private isAccountRoute(url: string): boolean {
    return this.routePolicy.isAccountRoute(url);
  }

  private isFilteredPublicParkItemsRoute(url: string): boolean {
    return this.routePolicy.isFilteredPublicParkRoute(url);
  }

  private isFilteredPublicParkZonesRoute(url: string): boolean {
    return this.routePolicy.isFilteredPublicParkRoute(url);
  }

  private isFilteredPublicParkZoneRoute(url: string): boolean {
    return this.routePolicy.isFilteredPublicParkRoute(url);
  }

  private isFilteredPublicParkWeatherRoute(url: string): boolean {
    return this.routePolicy.isFilteredPublicParkRoute(url);
  }

  private isFilteredPublicParkOpeningHoursRoute(url: string): boolean {
    return this.routePolicy.isFilteredPublicParkRoute(url);
  }

  private isFilteredPublicParkImagesRoute(url: string): boolean {
    return this.routePolicy.isFilteredPublicParkRoute(url);
  }

  private isFilteredPublicParkItemImagesRoute(url: string): boolean {
    return this.routePolicy.isFilteredPublicParkRoute(url);
  }

  private isFilteredPublicParkVideosRoute(url: string): boolean {
    return this.routePolicy.isFilteredPublicParkRoute(url);
  }

  private isFilteredPublicParkItemVideosRoute(url: string): boolean {
    return this.routePolicy.isFilteredPublicParkRoute(url);
  }

  private hasSignificantQueryString(url: string): boolean {
    return this.routePolicy.hasSignificantQueryString(url);
  }

  private getPathSegments(url: string): string[] {
    return this.routePolicy.getPathSegments(url);
  }
}
