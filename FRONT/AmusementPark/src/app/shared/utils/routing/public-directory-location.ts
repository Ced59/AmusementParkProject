import type { ParamMap } from '@angular/router';

import { isTrackingQueryParam } from './public-tracking-query-params';

export const PUBLIC_PARKS_PAGE_SIZE = 9;
export const PUBLIC_MANUFACTURERS_PAGE_SIZE = 24;
export type PublicDirectoryKind = 'parks' | 'manufacturers';

export interface PublicDirectoryLocation {
  readonly page: number;
  readonly isValid: boolean;
  readonly isIndexable: boolean;
}

export function resolvePublicDirectoryLocation(params: Pick<ParamMap, 'keys' | 'get' | 'getAll'>): PublicDirectoryLocation {
  const rawPage: string = params.get('page') ?? '1';
  const page: number = Number(rawPage);
  const isValid: boolean = params.getAll('page').length <= 1
    && /^[1-9][0-9]{0,5}$/.test(rawPage)
    && Number.isSafeInteger(page);

  // Tracking parameters (utm_*, fbclid...) never change the directory
  // content: they stay transparent for indexability, like an absent query.
  return { page, isValid, isIndexable: isValid && params.keys.every(key => key === 'page' || isTrackingQueryParam(key)) };
}

export function buildPublicDirectoryPagePath(language: string, directory: PublicDirectoryKind, page: number): string {
  return `/${language}/${directory}${page > 1 ? `?page=${page}` : ''}`;
}
