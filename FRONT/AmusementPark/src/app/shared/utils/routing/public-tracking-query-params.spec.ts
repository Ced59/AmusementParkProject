import { hasSignificantQueryParams, isTrackingQueryParam } from './public-tracking-query-params';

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
});
