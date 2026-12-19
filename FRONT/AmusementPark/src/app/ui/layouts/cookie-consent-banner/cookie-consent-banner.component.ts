import { ChangeDetectionStrategy, Component, computed, DestroyRef, OnInit, Signal, WritableSignal, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { NavigationEnd, Router, RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { filter } from 'rxjs/operators';

import { CookieConsentService } from '@core/privacy/cookie-consent.service';
import { TranslationService } from '@app/services/translation.service';
import { resolveSupportedLanguageFromUrl } from '@shared/utils/routing/localized-route.helpers';

@Component({
  selector: 'app-cookie-consent-banner',
  templateUrl: './cookie-consent-banner.component.html',
  styleUrl: './cookie-consent-banner.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, TranslateModule]
})
export class CookieConsentBannerComponent implements OnInit {
  // Server and browser agree from the first render: SSR seeds the decision
  // from the consent cookie, the browser from the same stored choice, so a
  // returning visitor never sees the banner flash during hydration.
  protected readonly isVisible: Signal<boolean> = computed((): boolean => this.cookieConsentService.isBannerVisible());
  protected readonly currentLanguage: WritableSignal<string> = signal<string>('en');

  constructor(
    private readonly cookieConsentService: CookieConsentService,
    private readonly router: Router,
    private readonly translationService: TranslationService,
    private readonly destroyRef: DestroyRef
  ) {
  }

  ngOnInit(): void {
    this.currentLanguage.set(this.getLanguageFromUrl());

    this.router.events.pipe(
      filter((event: unknown): event is NavigationEnd => event instanceof NavigationEnd),
      takeUntilDestroyed(this.destroyRef)
    ).subscribe((): void => {
      this.currentLanguage.set(this.getLanguageFromUrl());
    });
  }

  protected acceptOptionalCookies(): void {
    this.cookieConsentService.acceptOptionalCookies();
  }

  protected continueWithNecessaryCookiesOnly(): void {
    this.cookieConsentService.continueWithNecessaryCookiesOnly();
  }

  private getLanguageFromUrl(): string {
    return resolveSupportedLanguageFromUrl(this.router.url, this.translationService.getCurrentLang() || 'en');
  }
}
