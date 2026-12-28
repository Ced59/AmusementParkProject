import { DOCUMENT } from '@angular/common';
import { Inject, Injectable } from '@angular/core';

import { hasSignificantQueryParams } from '@shared/utils/routing/public-tracking-query-params';
import { SEO_DEFAULT_LANGUAGE } from './seo-languages';

@Injectable({
  providedIn: 'root'
})
export class SeoRoutePolicyService {
  constructor(@Inject(DOCUMENT) private readonly document: Document) {
  }

  resolveLanguage(url: string): string {
    const firstSegment: string | undefined = this.getPathSegments(url)[0];
    return firstSegment?.trim() || SEO_DEFAULT_LANGUAGE;
  }

  resolveStaticRouteKey(url: string): string | null {
    const pathSegments: string[] = this.getPathSegments(url);
    const routeSegment: string = pathSegments[1] ?? 'home';
    if (routeSegment === 'rankings' && pathSegments[2] === 'methodology') {
      return 'ratingMethodology';
    }
    const routeKeys: ReadonlyMap<string, string> = new Map<string, string>([
      ['home', 'home'],
      ['parks', 'parks'],
      ['sitemap', 'sitemap'],
      ['rankings', 'rankings'],
      ['technical', 'technical'],
      ['manufacturers', 'manufacturers'],
      ['about', 'about'],
      ['actualites', 'news'],
      ['contact', 'contact'],
      ['versions', 'versions'],
      ['privacy', 'privacy'],
      ['not-found', 'notFound']
    ]);

    return routeSegment === '' ? 'home' : routeKeys.get(routeSegment) ?? null;
  }

  isLanguageEntryRoute(url: string): boolean {
    return this.getPathSegments(url).length === 0;
  }

  /**
   * Public routes whose SEO depends on an entity resolved after navigation
   * (park and item pages, standalone attractions, reference details, history
   * lineages, park-fit). Their pages apply the real SEO once loaded, and the
   * not-found SEO themselves when the entity is genuinely missing.
   */
  isDynamicPublicDetailRoute(url: string): boolean {
    const pathSegments: string[] = this.getPathSegments(url);
    const section: string = pathSegments[1] ?? '';
    if (section === 'history') {
      return pathSegments[2] === 'lineages';
    }

    if (section === 'actualites') {
      return pathSegments.length >= 3;
    }

    return section === 'park'
      || section === 'attraction'
      || section === 'park-operator'
      || section === 'park-founder'
      || section === 'park-manufacturer'
      || section === 'park-fit';
  }

  isAdminRoute(url: string): boolean {
    return /^\/[a-z]{2}\/admin(?:\/|$)/i.test(this.normalizePath(url));
  }

  isAccountRoute(url: string): boolean {
    if (this.isSharedVisitRecapRoute(url)
        || this.isSharedYearRecapRoute(url)
        || this.isSharedPassportProfileRoute(url)
        || this.isSharedProfileComparisonRoute(url)) {
      return false;
    }

    return /^\/[a-z]{2}\/(?:profile|passport|confirm-account|forgot-password|reset-password)(?:\/|$)/i.test(this.normalizePath(url));
  }

  isSharedUserRankingRoute(url: string): boolean {
    return /^\/[a-z]{2}\/rankings\/shared\/[^/]+\/?$/i.test(this.normalizePath(url));
  }

  isSharedVisitRecapRoute(url: string): boolean {
    return /^\/[a-z]{2}\/passport\/shared\/visits\/[^/]+\/?$/i.test(this.normalizePath(url));
  }

  isSharedYearRecapRoute(url: string): boolean {
    return /^\/[a-z]{2}\/passport\/shared\/years\/[^/]+\/?$/i.test(this.normalizePath(url));
  }

  isSharedPassportProfileRoute(url: string): boolean {
    return /^\/[a-z]{2}\/passport\/shared\/profiles\/[^/]+\/?$/i.test(this.normalizePath(url));
  }

  isSharedProfileComparisonRoute(url: string): boolean {
    return /^\/[a-z]{2}\/passport\/shared\/comparisons\/[^/]+\/?$/i.test(this.normalizePath(url));
  }

  isTripInvitationRoute(url: string): boolean {
    return /^\/[a-z]{2}\/trip-invitations\/[^/]+\/?$/i.test(this.normalizePath(url));
  }

  isFilteredPublicParkRoute(url: string): boolean {
    if (!this.hasSignificantQueryString(url)) {
      return false;
    }

    const path: string = this.normalizePath(url);
    const filterablePatterns: ReadonlyArray<RegExp> = [
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/items\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/zones\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/zone\/[^/]+\/[^/]+\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/map\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/weather\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/opening-hours\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/pricing\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/comments\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/images\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/item\/[^/]+\/[^/]+\/images\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/item\/[^/]+\/[^/]+\/comments\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/videos\/?$/i,
      /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/item\/[^/]+\/[^/]+\/videos\/?$/i
    ];

    return filterablePatterns.some((pattern: RegExp): boolean => pattern.test(path));
  }

  /**
   * Whether the URL carries a query parameter that really changes the
   * rendered content. Tracking parameters (utm_*, fbclid...) never change
   * the content and stay transparent for every indexation decision.
   */
  hasSignificantQueryString(url: string): boolean {
    const trimmedUrl: string = url?.trim() ?? '';

    try {
      return hasSignificantQueryParams(new URL(trimmedUrl || '/', this.baseUrl()).searchParams.keys());
    } catch {
      return trimmedUrl.includes('?');
    }
  }

  getPathSegments(url: string): string[] {
    return this.normalizePath(url)
      .split('/')
      .filter((segment: string): boolean => !!segment);
  }

  private normalizePath(url: string): string {
    const rawUrl: string = url?.trim() ?? '';

    if (!rawUrl) {
      return '/';
    }

    try {
      return new URL(rawUrl, this.baseUrl()).pathname.replace(/\/+/g, '/') || '/';
    } catch {
      const withoutHash: string = rawUrl.split('#')[0] ?? '';
      const withoutQuery: string = withoutHash.split('?')[0] ?? '';
      const withLeadingSlash: string = withoutQuery.startsWith('/') ? withoutQuery : `/${withoutQuery}`;
      return withLeadingSlash.replace(/\/+/g, '/');
    }
  }

  private baseUrl(): string {
    const documentOrigin: string | undefined = this.document.location?.origin;
    return documentOrigin && documentOrigin !== 'null' ? documentOrigin : 'https://amusement-parks.fun';
  }
}
