import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { TranslationService } from '@app/services/translation.service';
import { DesignService } from '@app/services/design/design.service';
import { PageStateComponent } from '@shared/components/page-state/page-state.component';
import { UiArticleCardComponent, UiFeaturedParkCardComponent } from '@ui/cards';
import { UiButtonDirective, UiSectionHeaderComponent, UiSurfaceDirective } from '@ui/primitives';
import { HomeLatestContentStateFacade } from '../state/home-latest-content-state.facade';

@Component({
  selector: 'app-home-latest-content',
  templateUrl: './home-latest-content.component.html',
  styleUrls: ['./home-latest-content.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [HomeLatestContentStateFacade],
  imports: [
    RouterLink,
    TranslateModule,
    PageStateComponent,
    UiArticleCardComponent,
    UiFeaturedParkCardComponent,
    UiButtonDirective,
    UiSectionHeaderComponent,
    UiSurfaceDirective
  ]
})
export class HomeLatestContentComponent implements OnInit {
  protected readonly currentLang = signal<string>('en');
  protected readonly isDesignV2: boolean = this.designService.isDesignV2Active();
  protected readonly latestParksState = this.stateFacade.latestParksState;
  protected readonly latestParks = this.stateFacade.latestParks;
  protected readonly latestArticlesState = this.stateFacade.latestArticlesState;
  protected readonly latestArticles = this.stateFacade.latestArticles;
  protected readonly latestParksCarouselIndex = signal(0);
  protected readonly latestArticlesCarouselIndex = signal(0);

  private readonly destroyRef: DestroyRef = inject(DestroyRef);

  constructor(
    private readonly stateFacade: HomeLatestContentStateFacade,
    private readonly translationService: TranslationService,
    private readonly designService: DesignService
  ) {
  }

  protected onLatestParksCarouselScroll(event: Event): void {
    this.latestParksCarouselIndex.set(this.resolveCarouselIndex(event));
  }

  protected onLatestArticlesCarouselScroll(event: Event): void {
    this.latestArticlesCarouselIndex.set(this.resolveCarouselIndex(event));
  }

  private resolveCarouselIndex(event: Event): number {
    const scroller: HTMLElement = event.currentTarget as HTMLElement;
    const lastIndex: number = Math.max(0, scroller.childElementCount - 1);
    const maxScrollLeft: number = scroller.scrollWidth - scroller.clientWidth;
    if (lastIndex === 0 || maxScrollLeft <= 0) {
      return 0;
    }

    const progress: number = Math.abs(scroller.scrollLeft) / maxScrollLeft;
    return Math.min(lastIndex, Math.round(progress * lastIndex));
  }

  ngOnInit(): void {
    const currentLanguage: string = this.translationService.getCurrentLang() || 'en';
    this.currentLang.set(currentLanguage);
    this.stateFacade.setCurrentLanguage(currentLanguage);
    this.stateFacade.loadLatestContent();

    this.translationService.languageChanged
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((language: string) => {
        this.currentLang.set(language);
        this.stateFacade.setCurrentLanguage(language);
      });
  }
}
