import { Inject, Injectable, Optional, PLATFORM_ID, REQUEST } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';

/**
 * Design variant service (redesign lot 0, "fun" design migration).
 *
 * Mirrors the ThemeService pattern for the theme cookie: the variant is
 * seeded from the `amusementpark_design` cookie, which only the owner's
 * secret activation link sets (see the /design-preview routes in
 * server.ts). Without the cookie the service is completely inert and the
 * current design renders exactly as before; with `amusementpark_design=v2`
 * it adds the `design-v2` class to the document, which is the single
 * switch every v2 style is scoped under.
 */
@Injectable({
  providedIn: 'root'
})
export class DesignService {
  private readonly designCookieName: string = 'amusementpark_design';
  private readonly designV2ClassName: string = 'design-v2';
  private readonly previewMarkerDismissedStorageKey: string = 'apf-design-preview-marker-dismissed';
  private readonly serverDesignV2: boolean;

  constructor(
    @Inject(PLATFORM_ID) private readonly platformId: object,
    @Optional() @Inject(REQUEST) private readonly request: Request | null = null
  ) {
    this.serverDesignV2 = isPlatformBrowser(this.platformId)
      ? false
      : this.readRequestCookieDesign();

    if (isPlatformBrowser(this.platformId)) {
      this.initializeDesign();
    }
  }

  initializeDesign(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    this.applyDesignClass(this.readBrowserCookieDesign());
  }

  isDesignV2Active(): boolean {
    if (!isPlatformBrowser(this.platformId)) {
      // SSR seeds the variant from the request cookie so server-rendered
      // markup can already carry the v2 state for the preview visitor.
      return this.serverDesignV2;
    }

    return document.body.classList.contains(this.designV2ClassName);
  }

  getCurrentDesign(): 'v1' | 'v2' {
    return this.isDesignV2Active() ? 'v2' : 'v1';
  }

  /**
   * The preview marker is a fixed pill that must never stay over the
   * shells it validates (above all the mobile bottom navigation): one
   * click on it hides it for the rest of the browser session. The
   * dismissal lives in sessionStorage only — it never survives the
   * session and never affects the preview itself, just the marker.
   */
  isPreviewMarkerDismissed(): boolean {
    if (!isPlatformBrowser(this.platformId)) {
      return false;
    }

    try {
      return sessionStorage.getItem(this.previewMarkerDismissedStorageKey) === '1';
    } catch {
      return false;
    }
  }

  dismissPreviewMarker(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    try {
      sessionStorage.setItem(this.previewMarkerDismissedStorageKey, '1');
    } catch {
      // The marker simply stays visible when storage is unavailable.
    }
  }

  private applyDesignClass(active: boolean): void {
    document.documentElement.classList.toggle(this.designV2ClassName, active);
    document.body.classList.toggle(this.designV2ClassName, active);
  }

  private readRequestCookieDesign(): boolean {
    const cookieHeader: string | null = this.request?.headers?.get('cookie') ?? null;
    return this.parseDesignCookie(cookieHeader);
  }

  private readBrowserCookieDesign(): boolean {
    try {
      return this.parseDesignCookie(document.cookie);
    } catch {
      return false;
    }
  }

  private parseDesignCookie(cookieHeader: string | null): boolean {
    if (!cookieHeader) {
      return false;
    }

    const cookiePrefix: string = `${this.designCookieName}=`;
    const rawCookie: string | undefined = cookieHeader
      .split(';')
      .map((cookie: string): string => cookie.trim())
      .find((cookie: string): boolean => cookie.startsWith(cookiePrefix));
    if (!rawCookie) {
      return false;
    }

    try {
      return decodeURIComponent(rawCookie.slice(cookiePrefix.length)).trim().toLowerCase() === 'v2';
    } catch {
      return false;
    }
  }
}
