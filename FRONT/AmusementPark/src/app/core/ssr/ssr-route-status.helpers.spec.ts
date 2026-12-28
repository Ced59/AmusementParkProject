import {
  isSsrNotFoundRoute,
  resolveSsrRouteStatusCode,
  shouldApplyNoindexFollowHeader,
  resolveXRobotsTagHeader,
} from './ssr-route-status.helpers';

describe('SSR route status helpers', () => {
  it.each(['fr', 'en', 'de', 'nl', 'it', 'es', 'pl', 'pt'])('recognizes news list and article requests in %s', language => {
    const listUrl = `/${language}/actualites`;
    const articleUrl = `/${language}/actualites/ouverture-du-nouveau-parc`;
    expect(resolveSsrRouteStatusCode(listUrl)).toBe(200);
    expect(isSsrNotFoundRoute(listUrl)).toBe(false);
    expect(resolveXRobotsTagHeader(listUrl)).toBeNull();
    expect(resolveSsrRouteStatusCode(articleUrl)).toBe(200);
    expect(isSsrNotFoundRoute(articleUrl)).toBe(false);
    expect(resolveXRobotsTagHeader(articleUrl)).toBeNull();
    expect(resolveXRobotsTagHeader(articleUrl + '?source=test')).toBe('noindex, follow');
    expect(resolveSsrRouteStatusCode(articleUrl + '/extra')).toBe(404);
  });

  it.each(['fr', 'en', 'de', 'nl', 'it', 'es', 'pl', 'pt'])('recognizes direct standalone article requests in %s', language => {
    const url = `/${language}/attraction/standalone-123/dreamfly-porto/history/event-123/opening`;
    expect(resolveSsrRouteStatusCode(url)).toBe(200);
    expect(isSsrNotFoundRoute(url)).toBe(false);
    expect(resolveXRobotsTagHeader(url)).toBeNull();
    expect(resolveXRobotsTagHeader(url + '?source=test')).toBe('noindex, follow');
    expect(resolveSsrRouteStatusCode(url + '/extra')).toBe(404);
  });

  it.each(['/fr/parks', '/fr/parks?page=1', '/en/parks?page=2', '/pl/parks?page=99', '/fr/parks?utm_source=mail', '/fr/parks?page=2&utm_source=mail&fbclid=abc'])('defers valid parks page metadata to Angular: %s', url => {
    expect(resolveXRobotsTagHeader(url)).toBeNull();
    expect(resolveSsrRouteStatusCode(url)).toBe(200);
  });

  it.each(['/fr/parks?page=0', '/fr/parks?page=02', '/fr/parks?page=1&page=2', '/fr/parks?page=2&size=18', '/fr/parks?utm_source=mail&search=parc'])('does not extend indexability to other parks queries: %s', url => {
    expect(resolveXRobotsTagHeader(url)).toBe('noindex, follow');
  });
  it.each(['/fr/manufacturers', '/fr/manufacturers?page=1', '/en/manufacturers?page=2', '/pl/manufacturers?page=99', '/fr/manufacturers?utm_medium=social'])('defers valid manufacturers page metadata to Angular: %s', url => {
    expect(resolveXRobotsTagHeader(url)).toBeNull();
    expect(resolveSsrRouteStatusCode(url)).toBe(200);
  });

  it.each(['/fr/manufacturers?page=0', '/fr/manufacturers?page=02', '/fr/manufacturers?page=1&page=2', '/fr/manufacturers?page=2&size=18'])('does not extend indexability to other manufacturers queries: %s', url => {
    expect(resolveXRobotsTagHeader(url)).toBe('noindex, follow');
  });
  it.each([404, 503])('keeps manufacturers errors excluded with status %s', status => {
    expect(resolveXRobotsTagHeader('/fr/manufacturers?page=2', status)).toBe('noindex, follow');
    expect(resolveXRobotsTagHeader('/fr/manufacturers', status)).toBe('noindex, follow');
  });

  it('keeps the manufacturers CSR fallback excluded', () => {
    expect(resolveXRobotsTagHeader('/fr/manufacturers?page=2', 200, true)).toBe('noindex, follow');
  });

  it.each([
    '/fr/sitemap?node=parks', '/en/sitemap?node=parks&page=2',
    '/pl/sitemap?node=snapshot-sections%2Fsitemap-section:history-pl-1&page=2',
    '/fr/sitemap?node=&page=1'
  ])('lets validated HTML metadata decide sitemap indexability for %s', (url: string) => {
    expect(resolveXRobotsTagHeader(url)).toBeNull();
    expect(shouldApplyNoindexFollowHeader(url)).toBe(false);
  });

  it.each([
    '/fr/sitemap?node=parks&sort=random', '/fr/sitemap?node=parks&node=parks',
    '/fr/sitemap?page=0', '/fr/sitemap?page=01', '/fr/sitemap?page=1&page=2',
    '/fr/sitemap?node=parks%2F%2Freferences', '/fr/sitemap?node=..%2Fadmin',
    '/fr/sitemap?search=park', '/fr/parks?node=parks&page=2'
  ])('keeps invalid sitemap or unrelated filtered queries excluded: %s', (url: string) => {
    expect(resolveXRobotsTagHeader(url)).toBe('noindex, follow');
  });

  it('marks unknown localized routes as 404', () => {
    expect(resolveSsrRouteStatusCode('/fr/page-qui-nexiste-pas-123456')).toBe(
      404,
    );
    expect(
      resolveSsrRouteStatusCode('/fr/page-qui-nexiste-pas-123456?from=test'),
    ).toBe(404);
    expect(resolveSsrRouteStatusCode('/route-inconnue')).toBe(404);
  });

  it('marks unsupported language prefixes as 404, including case variants', () => {
    expect(resolveSsrRouteStatusCode('/zz/home')).toBe(404);
    expect(resolveSsrRouteStatusCode('/zz/page-qui-nexiste-pas-123456')).toBe(
      404,
    );
    expect(resolveSsrRouteStatusCode('/FR/home')).toBe(404);
    expect(resolveSsrRouteStatusCode('/Fr/parks')).toBe(404);
    expect(shouldApplyNoindexFollowHeader('/zz/home')).toBe(true);
  });

  it('keeps tracking-only queries transparent on public pages and the root', () => {
    expect(resolveXRobotsTagHeader('/fr/park/123/parc-test?utm_source=mail&fbclid=abc')).toBeNull();
    expect(resolveXRobotsTagHeader('/fr/home?utm_campaign=noel&gclid=xyz')).toBeNull();
    expect(resolveXRobotsTagHeader('/?utm_source=mail')).toBeNull();
    expect(resolveXRobotsTagHeader('/fr/park/123/parc-test?utm_source=mail&foo=bar')).toBe('noindex, follow');
    expect(resolveXRobotsTagHeader('/?page=2')).toBe('noindex, follow');
  });

  it('serves park history comparison pages with a noindex directive instead of a 404', () => {
    const url: string = '/fr/park/123/parc-test/history/compare/2020/2024';

    expect(resolveSsrRouteStatusCode(url)).toBe(200);
    expect(isSsrNotFoundRoute(url)).toBe(false);
    expect(resolveXRobotsTagHeader(url)).toBe('noindex, follow');
  });

  it('marks explicit not found pages as 404', () => {
    expect(isSsrNotFoundRoute('/fr/not-found')).toBe(true);
    expect(resolveSsrRouteStatusCode('/en/not-found/')).toBe(404);
  });

  it('keeps known public routes successful', () => {
    const knownPublicRoutes: string[] = [
      '/',
      '/fr',
      '/fr/home',
      '/fr/parks',
      '/fr/sitemap',
      '/fr/rankings',
      '/fr/rankings/methodology',
      '/fr/rankings/methodology/ratings-2026-01',
      '/fr/rankings/shared/opaque-token',
      '/fr/passport/shared/comparisons/opaque-token',
      '/fr/manufacturers',
      '/fr/actualites',
      '/fr/actualites/ouverture-du-nouveau-parc',
      '/fr/technical',
      '/fr/technical/chain-lift',
      '/fr/about',
      '/fr/contact',
      '/fr/versions',
      '/fr/privacy',
      '/fr/history/lineages/park-1/parkitem/item-1/ancienne-attraction',
      '/fr/attraction/standalone-123/attraction-test',
      '/fr/attraction/standalone-123/attraction-test/history',
      '/fr/attraction/standalone-123/attraction-test/history/page/2',
      '/fr/park/123/parc-test',
      '/fr/park/123/parc-test/map',
      '/fr/park/123/parc-test/opening-hours',
      '/fr/park/123/parc-test/pricing',
      '/fr/park/123/parc-test/images',
      '/fr/park/123/parc-test/history',
      '/fr/park/123/parc-test/history/1998',
      '/fr/park/123/parc-test/history/event-1/ouverture-1987',
      '/fr/park/123/parc-test/videos/456/video-test',
      '/fr/park/123/parc-test/video/s/456/video-test',
      '/fr/park/123/parc-test/zone/789/zone-test',
      '/fr/park/123/parc-test/item/abc/attraction-test',
      '/fr/park/123/parc-test/item/abc/attraction-test/history',
      '/fr/park/123/parc-test/item/abc/attraction-test/history/event-2/retrack',
      '/fr/park/123/parc-test/item/abc/attraction-test/videos',
      '/fr/park/123/parc-test/item/abc/attraction-test/videos/456/video-test',
      '/fr/park/123/parc-test/item/abc/attraction-test/video/s/456/video-test',
      '/fr/park-manufacturer/42/mack-rides',
    ];

    for (const route of knownPublicRoutes) {
      expect(resolveSsrRouteStatusCode(route), route).toBe(200);
    }
  });

  it('fully excludes shared user rankings from search indexing and archiving', () => {
    expect(resolveXRobotsTagHeader('/fr/rankings/shared/opaque-token')).toBe(
      'noindex, nofollow, noarchive',
    );
    expect(
      resolveXRobotsTagHeader(
        '/fr/rankings/shared/opaque-token?category=Attraction&type=FlatRide',
      ),
    ).toBe('noindex, nofollow, noarchive');
  });

  it('keeps public visit recap links valid but excludes them from indexing and archiving', () => {
    const url: string = '/fr/passport/shared/visits/opaque-token';

    expect(resolveSsrRouteStatusCode(url)).toBe(200);
    expect(resolveXRobotsTagHeader(url)).toBe('noindex, nofollow, noarchive');
  });

  it('keeps public year recap links valid but excludes them from indexing and archiving', () => {
    const url: string = '/fr/passport/shared/years/opaque-token';

    expect(resolveSsrRouteStatusCode(url)).toBe(200);
    expect(resolveXRobotsTagHeader(url)).toBe('noindex, nofollow, noarchive');
  });

  it('keeps public passport profile links valid but excludes them from indexing and archiving', () => {
    const url: string = '/fr/passport/shared/profiles/opaque-token';

    expect(resolveSsrRouteStatusCode(url)).toBe(200);
    expect(resolveXRobotsTagHeader(url)).toBe('noindex, nofollow, noarchive');
  });

  it('keeps public profile comparison links valid but excludes them from indexing and archiving', () => {
    const url: string = '/fr/passport/shared/comparisons/opaque-token';

    expect(resolveSsrRouteStatusCode(url)).toBe(200);
    expect(resolveXRobotsTagHeader(url)).toBe('noindex, nofollow, noarchive');
  });

  it('keeps known private client routes successful for the CSR shell', () => {
    expect(resolveSsrRouteStatusCode('/fr/profile')).toBe(200);
    expect(resolveSsrRouteStatusCode('/fr/profile/visits/visit-123')).toBe(200);
    expect(resolveSsrRouteStatusCode('/fr/passport/local')).toBe(200);
    expect(resolveSsrRouteStatusCode('/fr/passport/local/draft-123')).toBe(200);
    expect(resolveXRobotsTagHeader('/fr/passport/local/draft-123')).toBe('noindex, follow');
    expect(resolveSsrRouteStatusCode('/fr/reset-password')).toBe(200);
    expect(
      resolveSsrRouteStatusCode('/fr/admin/parks/edit/123/items/new'),
    ).toBe(200);
  });

  it('serves invitation links successfully while excluding bearer URLs from indexing and archiving', () => {
    const url: string = '/fr/trip-invitations/opaque-secret?from=email';

    expect(resolveSsrRouteStatusCode(url)).toBe(200);
    expect(resolveXRobotsTagHeader(url)).toBe('noindex, nofollow, noarchive');
    expect(resolveSsrRouteStatusCode('/fr/trip-invitations')).toBe(404);
    expect(resolveSsrRouteStatusCode('/fr/trip-invitations/token/extra')).toBe(404);
  });

  it('serves Park Fit through the CSR shell while excluding its private criteria page from indexing', () => {
    expect(resolveSsrRouteStatusCode('/fr/park-fit')).toBe(200);
    expect(resolveSsrRouteStatusCode('/fr/park-fit/')).toBe(200);
    expect(resolveSsrRouteStatusCode('/fr/park-fit/results')).toBe(200);
    expect(resolveSsrRouteStatusCode('/fr/park-fit/compare')).toBe(200);
    expect(resolveXRobotsTagHeader('/fr/park-fit')).toBe('noindex, nofollow, noarchive');
    expect(resolveXRobotsTagHeader('/fr/park-fit/results')).toBe('noindex, nofollow, noarchive');
    expect(resolveXRobotsTagHeader('/fr/park-fit/compare')).toBe('noindex, nofollow, noarchive');
  });

  it('keeps park and park item comment routes available for SSR', () => {
    const commentRoutes: string[] = [
      '/fr/park/123/parc-test/comments',
      '/fr/park/123/parc-test/item/abc/attraction-test/comments',
    ];

    for (const route of commentRoutes) {
      expect(resolveSsrRouteStatusCode(route), route).toBe(200);
      expect(isSsrNotFoundRoute(route), route).toBe(false);
      expect(shouldApplyNoindexFollowHeader(route), route).toBe(false);
    }
  });

  it('applies noindex follow to public 404 and filtered exploration routes', () => {
    expect(
      shouldApplyNoindexFollowHeader('/fr/page-qui-nexiste-pas-123456'),
    ).toBe(true);
    expect(shouldApplyNoindexFollowHeader('/fr/not-found')).toBe(true);
    expect(
      shouldApplyNoindexFollowHeader('/fr/park/123/parc-test/items?zone=abc'),
    ).toBe(true);
    expect(
      shouldApplyNoindexFollowHeader(
        '/fr/park/123/parc-test/weather?unit=celsius',
      ),
    ).toBe(true);
    expect(
      shouldApplyNoindexFollowHeader(
        '/fr/park/123/parc-test/opening-hours?from=2026-07-01',
      ),
    ).toBe(true);
    expect(
      shouldApplyNoindexFollowHeader(
        '/fr/park/123/parc-test/pricing?campaign=spring',
      ),
    ).toBe(true);
    expect(
      shouldApplyNoindexFollowHeader('/fr/park/123/parc-test/map?closed=all'),
    ).toBe(true);
    expect(
      shouldApplyNoindexFollowHeader('/fr/park/123/parc-test/comments?page=2'),
    ).toBe(true);
    expect(
      shouldApplyNoindexFollowHeader(
        '/fr/park/123/parc-test/item/item-1/item-test/comments?page=2',
      ),
    ).toBe(true);
    expect(shouldApplyNoindexFollowHeader('/fr/parks?search=test')).toBe(true);
    expect(shouldApplyNoindexFollowHeader('/fr/rankings?category=Attraction')).toBe(true);
    expect(shouldApplyNoindexFollowHeader('/fr/park/123/parc-test?tab=details')).toBe(true);
    expect(
      shouldApplyNoindexFollowHeader(
        '/fr/park/123/parc-test/item/item-1/item-test?source=search',
      ),
    ).toBe(true);
    expect(
      shouldApplyNoindexFollowHeader(
        '/fr/park-manufacturer/42/mack-rides?source=directory',
      ),
    ).toBe(true);
    expect(shouldApplyNoindexFollowHeader('/fr/technical/chain-lift?view=compact')).toBe(true);
    expect(shouldApplyNoindexFollowHeader('/?source=bookmark')).toBe(true);
    expect(
      shouldApplyNoindexFollowHeader(
        '/fr/attraction/standalone-123/attraction-test/history?page=2',
      ),
    ).toBe(true);
    expect(shouldApplyNoindexFollowHeader('/fr/profile')).toBe(true);
    expect(shouldApplyNoindexFollowHeader('/fr/profile/visits/visit-123')).toBe(true);
    expect(shouldApplyNoindexFollowHeader('/fr/admin/parks')).toBe(true);
    expect(shouldApplyNoindexFollowHeader('/fr/parks')).toBe(false);
    expect(shouldApplyNoindexFollowHeader('/fr/sitemap')).toBe(false);
    expect(shouldApplyNoindexFollowHeader('/fr/park/123/parc-test/map')).toBe(
      false,
    );
    expect(
      shouldApplyNoindexFollowHeader('/fr/park/123/parc-test/opening-hours'),
    ).toBe(false);
    expect(shouldApplyNoindexFollowHeader('/fr/technical/chain-lift')).toBe(
      false,
    );
  });
});
