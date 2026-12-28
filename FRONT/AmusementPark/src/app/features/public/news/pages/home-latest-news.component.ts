import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { TranslationService } from '@app/services/translation.service';
import { PageStateComponent } from '@shared/components/page-state/page-state.component';
import { UiArticleCardComponent } from '@ui/cards';
import { UiButtonDirective, UiSectionHeaderComponent, UiSurfaceDirective } from '@ui/primitives';
import { NewsLatestStateFacade } from '../state/news-latest-state.facade';

@Component({
  selector: 'app-home-latest-news',
  templateUrl: './home-latest-news.component.html',
  styleUrl: './home-latest-news.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [NewsLatestStateFacade],
  imports: [
    RouterLink,
    TranslateModule,
    PageStateComponent,
    UiArticleCardComponent,
    UiButtonDirective,
    UiSectionHeaderComponent,
    UiSurfaceDirective
  ]
})
export class HomeLatestNewsComponent implements OnInit {
  protected readonly currentLang = signal<string>('en');
  protected readonly latestNewsState = this.stateFacade.state;
  protected readonly latestNews = this.stateFacade.cards;

  private readonly destroyRef: DestroyRef = inject(DestroyRef);

  constructor(
    private readonly stateFacade: NewsLatestStateFacade,
    private readonly translationService: TranslationService
  ) {
  }

  ngOnInit(): void {
    const currentLanguage: string = this.translationService.getCurrentLang() || 'en';
    this.currentLang.set(currentLanguage);
    this.stateFacade.setCurrentLanguage(currentLanguage);
    this.stateFacade.loadLatest();

    this.translationService.languageChanged
      .pipe(takeUntilDestroyed(this.destroyRef))
      .subscribe((language: string) => {
        this.currentLang.set(language);
        this.stateFacade.setCurrentLanguage(language);
      });
  }
}
