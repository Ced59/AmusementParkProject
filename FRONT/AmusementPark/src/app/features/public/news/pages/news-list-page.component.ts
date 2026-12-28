import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, ParamMap, RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { environment } from '../../../../../environments/environment';
import { NEWS_ARTICLE_CATEGORIES, NewsArticleCategory } from '@app/models/news/news.models';
import { TranslationService } from '@app/services/translation.service';
import { SeoService } from '@core/seo/seo.service';
import { PageStateComponent } from '@shared/components/page-state/page-state.component';
import { resolveLanguageFromActivatedRoute } from '@shared/utils/routing/route-language.utils';
import { UiArticleCardComponent } from '@ui/cards';
import { UiButtonDirective, UiKickerComponent, UiSurfaceDirective } from '@ui/primitives';
import { NewsListStateFacade } from '../state/news-list-state.facade';

@Component({
  selector: 'app-news-list-page',
  templateUrl: './news-list-page.component.html',
  styleUrl: './news-list-page.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [NewsListStateFacade],
  imports: [
    RouterLink,
    TranslateModule,
    PageStateComponent,
    UiArticleCardComponent,
    UiButtonDirective,
    UiKickerComponent,
    UiSurfaceDirective
  ]
})
export class NewsListPageComponent implements OnInit {
  protected readonly state = this.stateFacade.state;
  protected readonly historyState = this.stateFacade.historyState;
  protected readonly cards = this.stateFacade.homeCards;
  protected readonly historyCards = this.stateFacade.historyCards;
  protected readonly page = this.stateFacade.page;
  protected readonly totalPages = this.stateFacade.totalPages;
  protected readonly category = this.stateFacade.category;
  protected readonly categories: readonly NewsArticleCategory[] = NEWS_ARTICLE_CATEGORIES;
  protected readonly currentLanguage = signal<string>('en');

  private readonly destroyRef: DestroyRef = inject(DestroyRef);

  constructor(
    private readonly route: ActivatedRoute,
    private readonly translationService: TranslationService,
    private readonly stateFacade: NewsListStateFacade,
    private readonly seoService: SeoService
  ) {
  }

  ngOnInit(): void {
    const initialLanguage: string = resolveLanguageFromActivatedRoute(this.route, this.translationService.getCurrentLang() || 'en');
    this.currentLanguage.set(initialLanguage);
    this.stateFacade.setCurrentLanguage(initialLanguage);
    this.seoService.applyNewsListSeo(initialLanguage, `/${initialLanguage}/actualites`);
    this.stateFacade.loadLatestHistoryArticles();

    this.route.queryParamMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params: ParamMap): void => {
      const page: number = Number(params.get('page') ?? '1');
      const category: string | null = params.get('category');
      this.stateFacade.loadPage(Number.isFinite(page) && page > 0 ? Math.floor(page) : 1, category);
    });

    this.translationService.languageChanged.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((language: string): void => {
      this.currentLanguage.set(language);
      this.stateFacade.setCurrentLanguage(language);
    });
  }

  protected feedUrl(): string {
    return `${environment.apiBaseUrl}news/feed/${this.currentLanguage()}.xml`;
  }
}
