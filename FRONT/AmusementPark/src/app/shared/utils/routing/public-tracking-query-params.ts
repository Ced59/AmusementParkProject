// Query parameters that never change the rendered content of a public page:
// campaign and click identifiers appended by sharing tools, ad platforms,
// social networks and newsletters (utm_*, fbclid, gclid...). They stay
// transparent for indexation signals (robots directives, hreflang alternates,
// JSON-LD, canonical), unlike parameters that really change the content
// (pagination, filters, directory or history options), which keep their
// own documented behavior.

const TRACKING_QUERY_PARAM_NAMES: ReadonlySet<string> = new Set<string>([
  'fbclid',
  'gclid',
  'dclid',
  'gbraid',
  'wbraid',
  'msclkid',
  'twclid',
  'ttclid',
  'li_fat_id',
  'igshid',
  'mc_cid',
  'mc_eid',
  'yclid',
  '_yclid',
  'gad_source',
  'srsltid'
]);

export function isTrackingQueryParam(key: string): boolean {
  const normalizedKey: string = key.trim().toLowerCase();

  return normalizedKey.startsWith('utm_') || TRACKING_QUERY_PARAM_NAMES.has(normalizedKey);
}

export function hasSignificantQueryParams(keys: Iterable<string>): boolean {
  for (const key of keys) {
    if (!isTrackingQueryParam(key)) {
      return true;
    }
  }

  return false;
}

// Returns the content-changing part of a URL query string (every parameter
// that is not a tracking parameter), preserving order and duplicates, or
// null when the URL carries no such parameter. Used when a redirect rewrites
// the path of a requested URL: the parameters that select the rendered
// content (history month/day, pagination, filters...) must survive the
// redirect, while tracking parameters are dropped.
export function extractSignificantQueryString(url: string): string | null {
  let params: URLSearchParams;

  try {
    params = new URL(url, 'https://amusement-parks.fun').searchParams;
  } catch {
    return null;
  }

  const significantParams: URLSearchParams = new URLSearchParams();

  for (const [key, value] of params.entries()) {
    if (!isTrackingQueryParam(key)) {
      significantParams.append(key, value);
    }
  }

  const queryString: string = significantParams.toString();

  return queryString.length > 0 ? queryString : null;
}
