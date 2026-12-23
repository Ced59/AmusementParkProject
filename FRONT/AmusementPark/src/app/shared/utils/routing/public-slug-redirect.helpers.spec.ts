import { resolveSlugRedirectPath } from './public-slug-redirect.helpers';

const PARK_ID = '81643366-3581-44a0-8b9b-78d5dcd513cf';
const ITEM_ID = '0754b388-b0d0-4db1-ad3a-f428cd3d3357';
const VIDEO_ID = '9b4a83623f1743ca81b574bf99242136';
const EVENT_ID = '48f111c7-999a-4f50-90e2-a40b42863bf5';

describe('public slug redirect', () => {
  it('redirects a wrong park slug to the canonical park path', () => {
    expect(resolveSlugRedirectPath(`/fr/park/${PARK_ID}/slug-faux`, `/fr/park/${PARK_ID}/europa-park`))
      .toBe(`/fr/park/${PARK_ID}/europa-park`);
  });

  it('redirects when both the park slug and the item slug are wrong', () => {
    expect(resolveSlugRedirectPath(
      `/fr/park/${PARK_ID}/faux/item/${ITEM_ID}/aussi-faux`,
      `/fr/park/${PARK_ID}/europa-park/item/${ITEM_ID}/outback-challenge`
    )).toBe(`/fr/park/${PARK_ID}/europa-park/item/${ITEM_ID}/outback-challenge`);
  });

  it('redirects a wrong video slug after a 32 hex video id', () => {
    expect(resolveSlugRedirectPath(
      `/fr/park/${PARK_ID}/europa-park/videos/${VIDEO_ID}/faux`,
      `/fr/park/${PARK_ID}/europa-park/videos/${VIDEO_ID}/le-vrai-titre`
    )).toBe(`/fr/park/${PARK_ID}/europa-park/videos/${VIDEO_ID}/le-vrai-titre`);
  });

  it('redirects a wrong history article slug', () => {
    expect(resolveSlugRedirectPath(
      `/fr/park/${PARK_ID}/europa-park/history/${EVENT_ID}/faux`,
      `/fr/park/${PARK_ID}/europa-park/history/${EVENT_ID}/ouverture-du-parc`
    )).toBe(`/fr/park/${PARK_ID}/europa-park/history/${EVENT_ID}/ouverture-du-parc`);
  });

  it('ignores query strings and trailing slashes when comparing', () => {
    expect(resolveSlugRedirectPath(`/fr/park/${PARK_ID}/europa-park/?utm_source=mail`, `/fr/park/${PARK_ID}/europa-park`))
      .toBeNull();
    expect(resolveSlugRedirectPath(`/fr/park/${PARK_ID}/slug-faux?utm_source=mail`, `/fr/park/${PARK_ID}/europa-park`))
      .toBe(`/fr/park/${PARK_ID}/europa-park`);
  });

  it('does not redirect when the requested path already is the canonical path', () => {
    expect(resolveSlugRedirectPath(`/fr/park/${PARK_ID}/europa-park`, `/fr/park/${PARK_ID}/europa-park`)).toBeNull();
  });

  it('does not redirect when the canonical path is missing', () => {
    expect(resolveSlugRedirectPath(`/fr/park/${PARK_ID}/slug-faux`, null)).toBeNull();
    expect(resolveSlugRedirectPath(`/fr/park/${PARK_ID}/slug-faux`, '')).toBeNull();
  });

  it('does not redirect a sub-page to the park detail canonical of an unavailable feature', () => {
    expect(resolveSlugRedirectPath(`/fr/park/${PARK_ID}/europa-park/pricing`, `/fr/park/${PARK_ID}/europa-park`)).toBeNull();
  });

  it('does not redirect when a differing segment does not follow an entity id', () => {
    expect(resolveSlugRedirectPath(`/fr/park/${PARK_ID}/europa-park/history/2020`, `/fr/park/${PARK_ID}/europa-park/history/2024`))
      .toBeNull();
    expect(resolveSlugRedirectPath(`/en/park/${PARK_ID}/europa-park`, `/fr/park/${PARK_ID}/europa-park`)).toBeNull();
  });

  it('does not redirect when the entity id itself differs', () => {
    expect(resolveSlugRedirectPath(`/fr/park/${ITEM_ID}/europa-park`, `/fr/park/${PARK_ID}/europa-park`)).toBeNull();
  });
});
