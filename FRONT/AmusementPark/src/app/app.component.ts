import { Component, DestroyRef, OnInit } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, NavigationEnd, NavigationStart, Router, RouterOutlet } from '@angular/router';
import { EMPTY, Observable, switchMap } from 'rxjs';
import { catchError, filter, tap } from 'rxjs/operators';

import { TranslationService } from '@app/services/translation.service';
import { DesignService } from '@app/services/design/design.service';
import { Toast } from '@shared/ui/primitives/toast';
import { CookieConsentBannerComponent } from '@ui/layouts/cookie-consent-banner/cookie-consent-banner.component';
import { SeoService } from '@core/seo/seo.service';
import { resolveLanguageFromActivatedRoute, resolveLanguageFromUrl } from '@shared/utils/routing/route-language.utils';
import { PageJumpButtonComponent } from '@shared/components/page-jump-button/page-jump-button.component';

@Component({
  selector: 'app-root',
  templateUrl: './app.component.html',
  styleUrls: ['./app.component.scss'],
  imports: [RouterOutlet, Toast, CookieConsentBannerComponent, PageJumpButtonComponent]
})
export class AppComponent implements OnInit {
  title: string = 'Amusement Parks Fun';
  isLoading: boolean = true;
  // Redesign lot 0: discreet marker proving the design v2 preview chain
  // (cookie -> SSR variant -> service -> scoped styles). Since the
  // lot 9 switch it stays bound to the owner's explicit activation
  // cookie, exactly as during the preview phase; the public never
  // sees it.
  readonly isDesignPreviewActive: boolean;
  // Audit fix lot: the marker is dismissible for the session so it can
  // never stay over the shells being validated.
  isDesignPreviewMarkerDismissed: boolean;

  constructor(
    private readonly translationService: TranslationService,
    private readonly route: ActivatedRoute,
    private readonly router: Router,
    private readonly seoService: SeoService,
    private readonly destroyRef: DestroyRef,
    private readonly designService: DesignService
  ) {
    this.isDesignPreviewActive = designService.hasExplicitV2DesignCookie();
    this.isDesignPreviewMarkerDismissed = designService.isPreviewMarkerDismissed();
  }

  dismissDesignPreviewMarker(): void {
    this.designService.dismissPreviewMarker();
    this.isDesignPreviewMarkerDismissed = true;
  }

  ngOnInit(): void {
    // Redesign lot 9: the design class follows the navigation target —
    // admin routes keep the legacy design until their own migration
    // lot (lot 11), every other route follows the default/fallback
    // resolution. Synced on navigation start so components built
    // during activation snapshot the variant of the page being built.
    this.router.events.pipe(
      filter((event: unknown): event is NavigationStart => event instanceof NavigationStart),
      tap((event: NavigationStart): void => {
        this.designService.syncDesignWithRoute(event.url);
      }),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe();

    this.applyLanguageForCurrentRoute(this.router.url).pipe(takeUntilDestroyed(this.destroyRef)).subscribe();

    this.router.events.pipe(
      filter((event: unknown): event is NavigationEnd => event instanceof NavigationEnd),
      tap((event: NavigationEnd): void => {
        this.isLoading = true;
        this.seoService.applyRouteDefaults(event.urlAfterRedirects);
      }),
      switchMap((event: NavigationEnd): Observable<unknown> => this.applyLanguageForCurrentRoute(event.urlAfterRedirects)),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe();
  }

  private applyLanguageForCurrentRoute(url: string): Observable<unknown> {
    const routeLanguage: string = resolveLanguageFromActivatedRoute(
      this.route,
      resolveLanguageFromUrl(url, this.translationService.getCurrentLang() || 'en')
    );

    return this.translationService.useLang(routeLanguage).pipe(
      tap((): void => {
        this.isLoading = false;
        this.seoService.setHtmlLanguage(routeLanguage);
      }),
      catchError((error: unknown) => {
        this.isLoading = false;
        console.error('Error loading language:', error);
        return EMPTY;
      })
    );
  }
}
