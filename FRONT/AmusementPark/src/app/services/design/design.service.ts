import { Inject, Injectable, Optional, PLATFORM_ID, REQUEST } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';

/**
 * Design variant service ("fun" design migration).
 *
 * Since the global switch (lot 9, site 7.0.0) the "fun" design (v2) is
 * the default for every visitor: the service adds the `design-v2` class
 * to the document — the single switch every v2 style is scoped under —
 * unless the visitor carries the owner's explicit legacy fallback
 * cookie (`amusementpark_design=v1`, set only through the secret
 * deactivation link in server.ts and kept for the observation window).
 * The SSR page cache mirrors the same resolution: the plain key serves
 * v2, only the explicit v1 fallback gets a suffixed variant entry.
 *
 * The admin routes are the second exception: they keep the legacy
 * design until their own migration lot (lot 11), so the class is never
 * applied while an admin route is active. The first-paint script in
 * index.html applies the exact same resolution before the first paint.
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
      : this.readRequestCookieDesignV2();

    if (isPlatformBrowser(this.platformId)) {
      this.initializeDesign();
    }
  }

  initializeDesign(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    this.syncDesignWithRoute(window.location.pathname);
  }

  /**
   * Re-resolves the design class for a navigation target: admin routes
   * never carry it (legacy design until lot 11), every other route
   * follows the cookie resolution. AppComponent calls this on every
   * navigation start, so components snapshotting the variant while the
   * target page is being built already see that page's design.
   */
  syncDesignWithRoute(url: string): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    this.applyDesignClass(!this.isAdminRoute(url) && this.readBrowserCookieDesignV2());
  }

  isDesignV2Active(): boolean {
    if (!isPlatformBrowser(this.platformId)) {
      // SSR seeds the variant from the request cookie so server-rendered
      // markup already carries the resolved design state.
      return this.serverDesignV2;
    }

    return document.body.classList.contains(this.designV2ClassName);
  }

  getCurrentDesign(): 'v1' | 'v2' {
    return this.isDesignV2Active() ? 'v2' : 'v1';
  }

  /**
   * The preview tooling (marker, showcase page) predates the switch and
   * stays bound to the owner's explicit activation cookie
   * (`amusementpark_design=v2`): its behaviour is exactly what it was
   * during the preview phase — invisible and inactive for everyone
   * without that cookie, the public included.
   */
  hasExplicitV2DesignCookie(): boolean {
    const value: string | null = isPlatformBrowser(this.platformId)
      ? this.readBrowserCookieValue()
      : this.readRequestCookieValue();

    return value === 'v2';
  }

  /**
   * The preview marker is a fixed pill that must never stay over the
   * shells it validates (above all the mobile bottom navigation): one
   * click on it hides it for the rest of the browser session. The
   * dismissal lives in sessionStorage only — it never survives the
   * session and never affects the design itself, just the marker.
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

  private isAdminRoute(url: string): boolean {
    const path: string = url.split(/[?#]/, 1)[0] ?? '';
    const segments: string[] = path
      .split('/')
      .filter((segment: string): boolean => segment.length > 0);

    return segments.length >= 2 && segments[1] === 'admin';
  }

  private readRequestCookieDesignV2(): boolean {
    return this.readRequestCookieValue() !== 'v1';
  }

  private readBrowserCookieDesignV2(): boolean {
    try {
      return this.readBrowserCookieValue() !== 'v1';
    } catch {
      return true;
    }
  }

  private readRequestCookieValue(): string | null {
    const cookieHeader: string | null = this.request?.headers?.get('cookie') ?? null;
    return this.parseDesignCookieValue(cookieHeader);
  }

  private readBrowserCookieValue(): string | null {
    try {
      return this.parseDesignCookieValue(document.cookie);
    } catch {
      return null;
    }
  }

  private parseDesignCookieValue(cookieHeader: string | null): string | null {
    if (!cookieHeader) {
      return null;
    }

    const cookiePrefix: string = `${this.designCookieName}=`;
    const rawCookie: string | undefined = cookieHeader
      .split(';')
      .map((cookie: string): string => cookie.trim())
      .find((cookie: string): boolean => cookie.startsWith(cookiePrefix));
    if (!rawCookie) {
      return null;
    }

    try {
      const value: string = decodeURIComponent(rawCookie.slice(cookiePrefix.length)).trim().toLowerCase();
      return value === 'v1' || value === 'v2' ? value : null;
    } catch {
      return null;
    }
  }
}
