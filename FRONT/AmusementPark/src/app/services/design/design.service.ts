import { Inject, Injectable, PLATFORM_ID } from '@angular/core';
import { isPlatformBrowser } from '@angular/common';

/**
 * Design variant service ("fun" design migration).
 *
 * Since the global switch (lot 9, site 7.0.0) the "fun" design (v2)
 * is the design of the whole site, and the lot 10 cleanup removed the
 * preview mechanism entirely (design cookie, secret activation links,
 * SSR cache variant, preview marker, showcase page). The admin routes
 * were the one remaining exception, keeping the legacy design until
 * their own migration: lot 11 (7.1.0) migrated the admin too, so the
 * `design-v2` class — the single switch every v2 style is scoped
 * under — now applies on every route without exception. The
 * first-paint script in index.html applies the exact same resolution
 * before the first paint.
 */
@Injectable({
  providedIn: 'root'
})
export class DesignService {
  private readonly designV2ClassName: string = 'design-v2';

  constructor(
    @Inject(PLATFORM_ID) private readonly platformId: object
  ) {
    if (isPlatformBrowser(this.platformId)) {
      this.initializeDesign();
    }
  }

  initializeDesign(): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    this.applyDesignClass();
  }

  /**
   * Re-asserts the design class for a navigation target. Since lot 11
   * every route family carries the v2 design, the resolution no longer
   * depends on the URL; AppComponent still calls this on every
   * navigation start so the class is guaranteed present while the
   * target page is being built.
   */
  syncDesignWithRoute(_url: string): void {
    if (!isPlatformBrowser(this.platformId)) {
      return;
    }

    this.applyDesignClass();
  }

  isDesignV2Active(): boolean {
    if (!isPlatformBrowser(this.platformId)) {
      return true;
    }

    return document.body.classList.contains(this.designV2ClassName);
  }

  getCurrentDesign(): 'v1' | 'v2' {
    return this.isDesignV2Active() ? 'v2' : 'v1';
  }

  private applyDesignClass(): void {
    document.documentElement.classList.toggle(this.designV2ClassName, true);
    document.body.classList.toggle(this.designV2ClassName, true);
  }
}
