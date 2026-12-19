import { CookieConsentService } from './cookie-consent.service';

describe('CookieConsentService', () => {
  const storageKey: string = 'amusementpark.cookie-consent.v1';
  const legacyStorageKey: string = 'amusementpark.analytics-consent.v1';
  const consentCookieName: string = 'amusementpark_cookie_consent';

  beforeEach(() => {
    window.localStorage.removeItem(storageKey);
    window.localStorage.removeItem(legacyStorageKey);
    document.cookie = `${consentCookieName}=; Max-Age=0; Path=/; SameSite=Lax`;
  });

  afterEach(() => {
    window.localStorage.removeItem(storageKey);
    window.localStorage.removeItem(legacyStorageKey);
    document.cookie = `${consentCookieName}=; Max-Age=0; Path=/; SameSite=Lax`;
  });

  it('starts with no decision and shows the banner in the browser when consent is required', () => {
    const service = new CookieConsentService('browser' as unknown as object);

    expect(service.decision()).toBeNull();
    expect(service.hasAcceptedOptionalCookies()).toBe(false);
    expect(service.isBannerVisible()).toBe(true);
  });

  it('stores an accepted optional cookie decision', () => {
    const service = new CookieConsentService('browser' as unknown as object);

    service.acceptOptionalCookies();

    expect(service.decision()).toBe('accepted');
    expect(service.hasAcceptedOptionalCookies()).toBe(true);
    expect(service.isBannerVisible()).toBe(false);
    expect(
      JSON.parse(window.localStorage.getItem(storageKey) ?? '{}').decision,
    ).toBe('accepted');
    expect(document.cookie).toContain(`${consentCookieName}=accepted`);
  });

  it('stores a refused decision when the user continues with necessary cookies only', () => {
    const service = new CookieConsentService('browser' as unknown as object);

    service.continueWithNecessaryCookiesOnly();

    expect(service.decision()).toBe('refused');
    expect(service.hasAcceptedOptionalCookies()).toBe(false);
    expect(
      JSON.parse(window.localStorage.getItem(storageKey) ?? '{}').decision,
    ).toBe('refused');
  });

  it('keeps the strictly necessary language preference when optional cookies are refused or reset', () => {
    const languageCookieName: string = 'amusementpark.language';
    document.cookie = `${languageCookieName}=fr; Path=/; SameSite=Lax`;
    const service = new CookieConsentService('browser' as unknown as object);

    service.continueWithNecessaryCookiesOnly();
    expect(document.cookie).toContain(`${languageCookieName}=fr`);

    service.resetCookieChoice();
    expect(document.cookie).toContain(`${languageCookieName}=fr`);
  });

  it('migrates a legacy analytics consent value and removes the old key', () => {
    window.localStorage.setItem(
      legacyStorageKey,
      JSON.stringify({ decision: 'accepted' }),
    );

    const service = new CookieConsentService('browser' as unknown as object);

    expect(service.decision()).toBe('accepted');
    expect(window.localStorage.getItem(legacyStorageKey)).toBeNull();
    expect(
      JSON.parse(window.localStorage.getItem(storageKey) ?? '{}').decision,
    ).toBe('accepted');
  });

  it('migrates a raw legacy accepted value', () => {
    window.localStorage.setItem(legacyStorageKey, 'accepted');

    const service = new CookieConsentService('browser' as unknown as object);

    expect(service.decision()).toBe('accepted');
    expect(window.localStorage.getItem(legacyStorageKey)).toBeNull();
    expect(
      JSON.parse(window.localStorage.getItem(storageKey) ?? '{}').decision,
    ).toBe('accepted');
  });

  it('restores a decision from the consent cookie', () => {
    document.cookie = `${consentCookieName}=refused; Path=/; SameSite=Lax`;

    const service = new CookieConsentService('browser' as unknown as object);

    expect(service.decision()).toBe('refused');
    expect(
      JSON.parse(window.localStorage.getItem(storageKey) ?? '{}').decision,
    ).toBe('refused');
  });

  it('removes malformed stored JSON and keeps the decision empty', () => {
    window.localStorage.setItem(storageKey, '{broken-json');

    const service = new CookieConsentService('browser' as unknown as object);

    expect(service.decision()).toBeNull();
    expect(window.localStorage.getItem(storageKey)).toBeNull();
  });

  it('resets both current and legacy choices', () => {
    window.localStorage.setItem(
      storageKey,
      JSON.stringify({ decision: 'accepted' }),
    );
    window.localStorage.setItem(
      legacyStorageKey,
      JSON.stringify({ decision: 'refused' }),
    );
    const service = new CookieConsentService('browser' as unknown as object);

    service.resetCookieChoice();

    expect(service.decision()).toBeNull();
    expect(window.localStorage.getItem(storageKey)).toBeNull();
    expect(window.localStorage.getItem(legacyStorageKey)).toBeNull();
    expect(document.cookie).not.toContain(consentCookieName);
  });

  it('does not access browser storage on the server platform', () => {
    window.localStorage.setItem(
      storageKey,
      JSON.stringify({ decision: 'accepted' }),
    );

    const service = new CookieConsentService('server' as unknown as object);
    service.acceptOptionalCookies();
    service.resetCookieChoice();

    expect(service.decision()).toBeNull();
    expect(window.localStorage.getItem(storageKey)).not.toBeNull();
  });

  it('seeds the server decision from the consent cookie so SSR hides the banner for returning visitors', () => {
    const request = {
      headers: new Headers({ cookie: `other=1; ${consentCookieName}=refused` }),
    } as unknown as Request;

    const service = new CookieConsentService('server' as unknown as object, request);

    expect(service.decision()).toBe('refused');
    expect(service.isBannerVisible()).toBe(false);
  });

  it('seeds an accepted server decision from the consent cookie', () => {
    const request = {
      headers: new Headers({ cookie: `${consentCookieName}=accepted` }),
    } as unknown as Request;

    const service = new CookieConsentService('server' as unknown as object, request);

    expect(service.decision()).toBe('accepted');
    expect(service.hasAcceptedOptionalCookies()).toBe(true);
    expect(service.isBannerVisible()).toBe(false);
  });

  it('keeps the server decision empty without a valid consent cookie', () => {
    const invalidRequest = {
      headers: new Headers({ cookie: `${consentCookieName}=maybe` }),
    } as unknown as Request;
    const noCookieRequest = {
      headers: new Headers(),
    } as unknown as Request;

    expect(new CookieConsentService('server' as unknown as object, invalidRequest).decision()).toBeNull();
    expect(new CookieConsentService('server' as unknown as object, noCookieRequest).decision()).toBeNull();
    expect(new CookieConsentService('server' as unknown as object).decision()).toBeNull();
    // A first-time visitor still gets the banner in the server render.
    expect(new CookieConsentService('server' as unknown as object, noCookieRequest).isBannerVisible()).toBe(true);
  });
});
