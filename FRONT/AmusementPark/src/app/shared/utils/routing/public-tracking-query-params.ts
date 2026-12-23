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
