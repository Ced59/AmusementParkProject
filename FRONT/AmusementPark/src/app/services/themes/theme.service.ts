import { Inject, Injectable, Optional, PLATFORM_ID, REQUEST } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';

@Injectable({
  providedIn: 'root'
})
export class ThemeService {
  private readonly storageKey: string = 'amusement-park-theme';
  private readonly themeCookieName: string = 'amusementpark_theme';
  private readonly themeCookieMaxAgeSeconds: number = 365 * 24 * 60 * 60;
  private readonly serverTheme: 'light' | 'dark' | null;

  constructor(
    @Inject(PLATFORM_ID) private readonly platformId: object,
    @Optional() @Inject(REQUEST) private readonly request: Request | null = null
  ) {
    this.serverTheme = isPlatformBrowser(this.platformId)
      ? null
      : this.readRequestCookieTheme();

    if (isPlatformBrowser(this.platformId)) {
      this.initializeTheme();
    }
  }

  initializeTheme(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    let savedTheme: string | null = null;
    try {
      savedTheme = localStorage.getItem(this.storageKey);
    } catch {
      // The system preference remains usable when browser storage is blocked.
    }

    if (savedTheme === 'light' || savedTheme === 'dark') {
      this.changeTheme(savedTheme);
      return;
    }

    // Same fallback as the inline first-paint script: the theme cookie is
    // shared across subdomains where localStorage is not, so it wins over
    // the system preference when storage has no saved theme.
    const cookieTheme: 'light' | 'dark' | null = this.readBrowserCookieTheme();
    if (cookieTheme) {
      this.changeTheme(cookieTheme);
      return;
    }

    this.setThemeBasedOnSystem();
  }

  setThemeBasedOnSystem(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    const prefersDark: boolean = window.matchMedia('(prefers-color-scheme: dark)').matches;
    this.changeTheme(prefersDark ? 'dark' : 'light');
  }

  getCurrentTheme(): 'light' | 'dark' {
    if (!isPlatformBrowser(this.platformId)) {
      // SSR renders the switcher before any browser state exists: seed it
      // from the theme cookie so the rendered icon and label already match
      // the visitor's stored preference instead of flashing at hydration.
      return this.serverTheme ?? 'dark';
    }

    return document.body.classList.contains('light-mode') ? 'light' : 'dark';
  }

  changeTheme(genericTheme: string): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    const normalizedTheme: 'light' | 'dark' = genericTheme === 'light' ? 'light' : 'dark';
    const documentElement: HTMLElement = document.documentElement;
    const body: HTMLElement = document.body;

    documentElement.classList.remove('light-mode', 'dark-mode');
    documentElement.classList.add(`${normalizedTheme}-mode`);

    body.classList.remove('light-mode', 'dark-mode');
    body.classList.add(`${normalizedTheme}-mode`);

    try {
      localStorage.setItem(this.storageKey, normalizedTheme);
    } catch {
      // Changing the visible theme must not depend on storage availability.
    }

    this.writeThemeCookie(normalizedTheme);
  }

  /**
   * Server-side initial theme: the theme cookie written with every applied
   * theme lets SSR render the switcher in the visitor's theme, so the first
   * paint already shows the matching icon and label.
   */
  private readRequestCookieTheme(): 'light' | 'dark' | null {
    const cookieHeader: string | null = this.request?.headers?.get('cookie') ?? null;
    return this.parseThemeCookie(cookieHeader);
  }

  private readBrowserCookieTheme(): 'light' | 'dark' | null {
    try {
      return this.parseThemeCookie(document.cookie);
    } catch {
      return null;
    }
  }

  private parseThemeCookie(cookieHeader: string | null): 'light' | 'dark' | null {
    if (!cookieHeader) {
      return null;
    }

    const cookiePrefix: string = `${this.themeCookieName}=`;
    const rawCookie: string | undefined = cookieHeader
      .split(';')
      .map((cookie: string): string => cookie.trim())
      .find((cookie: string): boolean => cookie.startsWith(cookiePrefix));
    if (!rawCookie) {
      return null;
    }

    let theme: string;
    try {
      theme = decodeURIComponent(rawCookie.slice(cookiePrefix.length)).trim().toLowerCase();
    } catch {
      return null;
    }

    return theme === 'light' || theme === 'dark' ? theme : null;
  }

  private writeThemeCookie(theme: 'light' | 'dark'): void {
    try {
      const domainAttribute: string = this.resolveCookieDomainAttribute();
      document.cookie = `${this.themeCookieName}=${encodeURIComponent(theme)}; Max-Age=${this.themeCookieMaxAgeSeconds}; Path=/; SameSite=Lax${domainAttribute}`;
    } catch {
      // The cookie only seeds the SSR render; localStorage remains the
      // browser-side source when cookie writes are blocked.
    }
  }

  private resolveCookieDomainAttribute(): string {
    const hostname: string = window.location.hostname.toLowerCase();
    if (hostname === 'amusement-parks.fun' || hostname.endsWith('.amusement-parks.fun')) {
      return '; Domain=.amusement-parks.fun';
    }

    return '';
  }
}
