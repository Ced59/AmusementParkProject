import { extractSignificantQueryString, hasSignificantQueryParams, isTrackingQueryParam } from './public-tracking-query-params';

describe('public tracking query params', () => {
  it.each([
    'utm_source', 'utm_medium', 'utm_campaign', 'utm_term', 'utm_content', 'utm_id',
    'UTM_SOURCE', 'Fbclid', 'fbclid', 'gclid', 'dclid', 'gbraid', 'wbraid', 'msclkid',
    'twclid', 'ttclid', 'li_fat_id', 'igshid', 'mc_cid', 'mc_eid', 'yclid', 'gad_source'
  ])('treats %s as a tracking parameter', (key: string) => {
    expect(isTrackingQueryParam(key)).toBe(true);
  });

  it.each(['page', 'node', 'search', 'size', 'sort', 'month', 'day', 'includeParkItems', 'source', 'ref', 'utm', 'utmsource'])(
    'treats %s as a content parameter',
    (key: string) => {
      expect(isTrackingQueryParam(key)).toBe(false);
    }
  );

  it('reports no significant parameter when only tracking parameters are present', () => {
    expect(hasSignificantQueryParams(['utm_source', 'fbclid'])).toBe(false);
    expect(hasSignificantQueryParams([])).toBe(false);
  });

  it('reports a significant parameter as soon as a content parameter is present', () => {
    expect(hasSignificantQueryParams(['utm_source', 'page'])).toBe(true);
    expect(hasSignificantQueryParams(['search'])).toBe(true);
  });

  it('extracts the content parameters of a URL and drops the tracking ones', () => {
    expect(extractSignificantQueryString('/fr/park/park-1/demo/history/2024?month=6&day=15&utm_source=mail&fbclid=abc'))
      .toBe('month=6&day=15');
  });

  it('preserves order and duplicates when extracting content parameters', () => {
    expect(extractSignificantQueryString('/fr/parks?page=2&utm_medium=x&page=3')).toBe('page=2&page=3');
  });

  it('returns null when the URL has no query string or only tracking parameters', () => {
    expect(extractSignificantQueryString('/fr/park/park-1/demo')).toBeNull();
    expect(extractSignificantQueryString('/fr/park/park-1/demo?utm_source=mail&gclid=xyz')).toBeNull();
  });
});
