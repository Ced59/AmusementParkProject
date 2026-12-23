// Detects the single case where a requested public URL must permanently
// redirect to its canonical URL: both paths have exactly the same shape and
// differ only on segments that are the slug following an entity id (park,
// zone, item, video, event or reference pages). Any structural difference
// (extra or missing segment, different sub-page, different year...) means the
// canonical URL points to another page on purpose and must not redirect.

const ENTITY_ID_SEGMENT_PATTERN: RegExp = /^(?:[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}|[0-9a-f]{32})$/i;

export function resolveSlugRedirectPath(requestedUrl: string, canonicalPath: string | null | undefined): string | null {
  const canonical: string | null = normalizePublicPath(canonicalPath);
  const requested: string | null = normalizePublicPath(requestedUrl);

  if (canonical === null || requested === null || requested === canonical) {
    return null;
  }

  const requestedSegments: string[] = requested.split('/').filter((segment: string): boolean => segment.length > 0);
  const canonicalSegments: string[] = canonical.split('/').filter((segment: string): boolean => segment.length > 0);

  if (requestedSegments.length !== canonicalSegments.length || canonicalSegments.length < 2) {
    return null;
  }

  let hasSlugDifference: boolean = false;

  for (let index: number = 0; index < canonicalSegments.length; index += 1) {
    if (requestedSegments[index] === canonicalSegments[index]) {
      continue;
    }

    if (index === 0 || !ENTITY_ID_SEGMENT_PATTERN.test(canonicalSegments[index - 1])) {
      return null;
    }

    hasSlugDifference = true;
  }

  return hasSlugDifference ? canonical : null;
}

function normalizePublicPath(value: string | null | undefined): string | null {
  const trimmedValue: string = value?.trim() ?? '';

  if (!trimmedValue) {
    return null;
  }

  const withoutHash: string = trimmedValue.split('#')[0] ?? '';
  const withoutQuery: string = withoutHash.split('?')[0] ?? '';
  const withLeadingSlash: string = withoutQuery.startsWith('/') ? withoutQuery : `/${withoutQuery}`;
  const normalizedSlashes: string = withLeadingSlash.replace(/\/+/g, '/');

  return normalizedSlashes.length > 1 && normalizedSlashes.endsWith('/')
    ? normalizedSlashes.slice(0, -1)
    : normalizedSlashes;
}
