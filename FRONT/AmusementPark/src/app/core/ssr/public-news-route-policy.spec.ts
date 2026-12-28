import { isPublicNewsArticleRoute, isPublicNewsListRoute } from './public-news-route-policy';

describe('news SSR routes', () => {
  it.each(['fr', 'en', 'de', 'nl', 'it', 'es', 'pl', 'pt'])('recognizes the news list in %s', language => {
    const path = `/${language}/actualites`;
    expect(isPublicNewsListRoute(path)).toBe(true);
    expect(isPublicNewsListRoute(path + '/')).toBe(true);
    expect(isPublicNewsArticleRoute(path)).toBe(false);
  });

  it.each(['fr', 'en', 'de', 'nl', 'it', 'es', 'pl', 'pt'])('recognizes a news article in %s', language => {
    const path = `/${language}/actualites/ouverture-du-nouveau-parc`;
    expect(isPublicNewsArticleRoute(path)).toBe(true);
    expect(isPublicNewsArticleRoute(path + '/')).toBe(true);
    expect(isPublicNewsListRoute(path)).toBe(false);
  });

  it.each([
    '/fr/actualites/ouverture-du-nouveau-parc/extra',
    '/fr/actualites-archive',
    '/fr/actualites2',
    '/actualites',
    '/fr/news',
    '/fr/admin/actualites',
    '/fr/parks',
    '/fr/park/123/parc-test',
  ])('does not broaden the news routes to %s', path => {
    expect(isPublicNewsListRoute(path)).toBe(false);
    expect(isPublicNewsArticleRoute(path)).toBe(false);
  });
});
