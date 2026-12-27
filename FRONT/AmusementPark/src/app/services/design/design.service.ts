import { Inject, Injectable, Optional, PLATFORM_ID, REQUEST } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';

/**
 * Design variant service ("fun" design migration).
 *
 * Since the global switch (lot 9, site 7.0.0) the "fun" design (v2)
 * is the design of the whole site, and the lot 10 cleanup removed the
 * preview mechanism entirely (design cookie, secret activation links,
 * SSR cache variant, preview marker, showcase page): the `design-v2`
 * class — the single switch every v2 style is scoped under — is now
 * resolved from the route family only, and no cookie can change it.
 *
 * The admin routes are the one remaining exception: they keep the
 * legacy design until their own migration lot (lot 11), so the class
 * is never applied while an admin route is active. The first-paint
 * script in index.html applies the exact same resolution before the
 * first paint; on the server the variant is seeded from the request
 * URL so server-rendered markup already carries the resolved state.
 */
@Injectable({
  providedIn: 'root'
})
export class DesignService {
  private readonly designV2ClassName: string = 'design-v2';
  private readonly serverDesignV2: boolean;

  constructor(
    @Inject(PLATFORM_ID) private readonly platformId: object,
    @Optional() @Inject(REQUEST) private readonly request: Request | null = null
  ) {
    this.serverDesignV2 = isPlatformBrowser(this.platformId)
      ? false
      : !this.isAdminRoute(this.request?.url ?? '');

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
   * does. AppComponent calls this on every navigation start, so
   * components snapshotting the variant while the target page is being
   * built already see that page's design.
   */
  syncDesignWithRoute(url: string): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    this.applyDesignClass(!this.isAdminRoute(url));
  }

  isDesignV2Active(): boolean {
    if (!isPlatformBrowser(this.platformId)) {
      // SSR seeds the variant from the request URL (admin routes are
      // the only legacy-design surface left).
      return this.serverDesignV2;
    }

    return document.body.classList.contains(this.designV2ClassName);
  }

  getCurrentDesign(): 'v1' | 'v2' {
    return this.isDesignV2Active() ? 'v2' : 'v1';
  }

  private applyDesignClass(active: boolean): void {
    document.documentElement.classList.toggle(this.designV2ClassName, active);
    document.body.classList.toggle(this.designV2ClassName, active);
  }

  private isAdminRoute(url: string): boolean {
    const segments: string[] = this.extractPath(url)
      .split('/')
      .filter((segment: string): boolean => segment.length > 0);

    return segments.length >= 2 && segments[1] === 'admin';
  }

  private extractPath(url: string): string {
    const withoutQuery: string = url.split(/[?#]/, 1)[0] ?? '';
    const schemeIndex: number = withoutQuery.indexOf('://');
    if (schemeIndex < 0) {
      return withoutQuery;
    }

    const pathStart: number = withoutQuery.indexOf('/', schemeIndex + 3);
    return pathStart >= 0 ? withoutQuery.slice(pathStart) : '/';
  }
}
