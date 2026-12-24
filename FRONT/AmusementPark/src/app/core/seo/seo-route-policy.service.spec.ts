import { TestBed } from '@angular/core/testing';

import { SeoRoutePolicyService } from './seo-route-policy.service';

describe('SeoRoutePolicyService', (): void => {
  let service: SeoRoutePolicyService;

  beforeEach((): void => {
    TestBed.configureTestingModule({});
    service = TestBed.inject(SeoRoutePolicyService);
  });

  it('classifies private routes without matching similarly named public routes', (): void => {
    expect(service.isAdminRoute('/fr/admin/content')).toBe(true);
    expect(service.isAdminRoute('/fr/administration-guide')).toBe(false);
    expect(service.isAccountRoute('/en/reset-password/token')).toBe(true);
    expect(service.isAccountRoute('/fr/passport/local')).toBe(true);
    expect(service.isAccountRoute('/fr/passport/local/draft-1')).toBe(true);
    expect(service.isAccountRoute('/en/park/reset-password-land')).toBe(false);
  });

  it('recognizes only the neutral root as the language entry route', (): void => {
    expect(service.isLanguageEntryRoute('/')).toBe(true);
    expect(service.isLanguageEntryRoute('/?source=bookmark')).toBe(true);
    expect(service.isLanguageEntryRoute('/fr/home')).toBe(false);
  });

  it('marks only query-filtered park collection and subpage routes', (): void => {
    expect(
      service.isFilteredPublicParkRoute('/fr/park/id/slug/items?page=2'),
    ).toBe(true);
    expect(
      service.isFilteredPublicParkRoute(
        '/fr/park/id/slug/item/item-id/item-slug/images?sort=date',
      ),
    ).toBe(true);
    expect(
      service.isFilteredPublicParkRoute('/fr/park/id/slug/map?closed=all'),
    ).toBe(true);
    expect(
      service.isFilteredPublicParkRoute('/fr/park/id/slug/pricing?campaign=spring'),
    ).toBe(true);
    expect(
      service.isFilteredPublicParkRoute('/fr/park/id/slug/comments?page=2'),
    ).toBe(true);
    expect(service.isFilteredPublicParkRoute('/fr/park/id/slug/items')).toBe(
      false,
    );
    expect(service.isFilteredPublicParkRoute('/fr/park/id/slug?ref=home')).toBe(
      false,
    );
    expect(
      service.isFilteredPublicParkRoute('/fr/park/id/slug/items?utm_source=mail&fbclid=abc'),
    ).toBe(false);
  });

  it('treats only content parameters as significant query strings', (): void => {
    expect(service.hasSignificantQueryString('/fr/park/id/slug')).toBe(false);
    expect(service.hasSignificantQueryString('/fr/park/id/slug?utm_source=mail')).toBe(false);
    expect(service.hasSignificantQueryString('/fr/park/id/slug?fbclid=abc&gclid=xyz')).toBe(false);
    expect(service.hasSignificantQueryString('/fr/park/id/slug?page=2')).toBe(true);
    expect(service.hasSignificantQueryString('/fr/park/id/slug?utm_source=mail&sort=date')).toBe(true);
  });

  it('resolves localized static routes and absolute URLs', (): void => {
    expect(
      service.resolveLanguage(
        'https://amusement-parks.fun/de/privacy?source=test',
      ),
    ).toBe('de');
    expect(service.resolveStaticRouteKey('/de/privacy')).toBe('privacy');
    expect(service.resolveStaticRouteKey('/fr/not-found')).toBe('notFound');
    expect(service.resolveStaticRouteKey('/fr/design-preview')).toBe('designPreview');
    expect(service.resolveStaticRouteKey('/fr/rankings/methodology')).toBe('ratingMethodology');
    expect(service.resolveStaticRouteKey('/fr/rankings/methodology/ratings-2026-01')).toBe('ratingMethodology');
    expect(service.resolveStaticRouteKey('/fr/park/id/slug')).toBeNull();
    expect(service.resolveStaticRouteKey('/fr/constructor')).toBeNull();
  });

  it('normalizes duplicate separators for path segments', (): void => {
    expect(service.getPathSegments('/fr//park///id/slug')).toEqual([
      'fr',
      'park',
      'id',
      'slug',
    ]);
  });

  it('recognizes only shared user ranking detail routes', (): void => {
    expect(service.isSharedUserRankingRoute('/fr/rankings/shared/opaque-token')).toBe(true);
    expect(service.isSharedUserRankingRoute('/fr/rankings/shared/opaque-token?category=Attraction')).toBe(true);
    expect(service.isSharedUserRankingRoute('/fr/rankings/shared')).toBe(false);
    expect(service.isSharedUserRankingRoute('/fr/rankings')).toBe(false);
  });

  it('recognizes shared visit recaps as public noindex pages instead of account pages', (): void => {
    expect(service.isSharedVisitRecapRoute('/fr/passport/shared/visits/opaque-token')).toBe(true);
    expect(service.isSharedVisitRecapRoute('/fr/passport/shared/visits/opaque-token?from=copy')).toBe(true);
    expect(service.isSharedVisitRecapRoute('/fr/passport/shared/visits')).toBe(false);
    expect(service.isAccountRoute('/fr/passport/shared/visits/opaque-token')).toBe(false);
  });

  it('recognizes shared year recaps as public noindex pages instead of account pages', (): void => {
    expect(service.isSharedYearRecapRoute('/fr/passport/shared/years/opaque-token')).toBe(true);
    expect(service.isSharedYearRecapRoute('/fr/passport/shared/years/opaque-token?from=copy')).toBe(true);
    expect(service.isSharedYearRecapRoute('/fr/passport/shared/years')).toBe(false);
    expect(service.isAccountRoute('/fr/passport/shared/years/opaque-token')).toBe(false);
  });

  it('recognizes shared passport profiles as public noindex pages instead of account pages', (): void => {
    expect(service.isSharedPassportProfileRoute('/fr/passport/shared/profiles/opaque-token')).toBe(true);
    expect(service.isSharedPassportProfileRoute('/fr/passport/shared/profiles/opaque-token?from=copy')).toBe(true);
    expect(service.isSharedPassportProfileRoute('/fr/passport/shared/profiles')).toBe(false);
    expect(service.isAccountRoute('/fr/passport/shared/profiles/opaque-token')).toBe(false);
    expect(service.isSharedProfileComparisonRoute('/fr/passport/shared/comparisons/opaque-token')).toBe(true);
    expect(service.isAccountRoute('/fr/passport/shared/comparisons/opaque-token')).toBe(false);
  });

  it('recognizes only complete opaque trip invitation routes', (): void => {
    expect(service.isTripInvitationRoute('/fr/trip-invitations/opaque-token')).toBe(true);
    expect(service.isTripInvitationRoute('/fr/trip-invitations/opaque-token?from=copy')).toBe(true);
    expect(service.isTripInvitationRoute('/fr/trip-invitations')).toBe(false);
    expect(service.isTripInvitationRoute('/fr/trip-invitations/token/extra')).toBe(false);
  });

  it('recognizes dynamic public detail routes without swallowing static or unknown routes', (): void => {
    expect(service.isDynamicPublicDetailRoute('/fr/park/park-1/demo-park')).toBe(true);
    expect(service.isDynamicPublicDetailRoute('/fr/park/park-1/demo-park/zones')).toBe(true);
    expect(service.isDynamicPublicDetailRoute('/fr/attraction/attraction-1/demo')).toBe(true);
    expect(service.isDynamicPublicDetailRoute('/fr/park-operator/operator-1/demo')).toBe(true);
    expect(service.isDynamicPublicDetailRoute('/fr/park-founder/founder-1/demo')).toBe(true);
    expect(service.isDynamicPublicDetailRoute('/fr/park-manufacturer/manufacturer-1/demo')).toBe(true);
    expect(service.isDynamicPublicDetailRoute('/fr/history/lineages/park-1/park/park-1/demo')).toBe(true);
    expect(service.isDynamicPublicDetailRoute('/fr/park-fit')).toBe(true);
    expect(service.isDynamicPublicDetailRoute('/fr/parks')).toBe(false);
    expect(service.isDynamicPublicDetailRoute('/fr/home')).toBe(false);
    expect(service.isDynamicPublicDetailRoute('/fr/history')).toBe(false);
    expect(service.isDynamicPublicDetailRoute('/fr/section-inconnue/quelque-chose')).toBe(false);
    expect(service.isDynamicPublicDetailRoute('/fr/not-found')).toBe(false);
  });
});
