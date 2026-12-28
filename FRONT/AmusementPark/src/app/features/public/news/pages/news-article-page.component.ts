import { ChangeDetectionStrategy, Component, DestroyRef, OnInit, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { ActivatedRoute, Data, ParamMap, Router, RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { combineLatest } from 'rxjs';

import { NewsArticle } from '@app/models/news/news.models';
import { TranslationService } from '@app/services/translation.service';
import { SeoService } from '@core/seo/seo.service';
import { ImageDisplayComponent } from '@shared/components/image-display/image-display.component';
import { PageStateComponent } from '@shared/components/page-state/page-state.component';
import { resolveLanguageFromActivatedRoute } from '@shared/utils/routing/route-language.utils';
import { UiChipComponent } from '@ui/primitives';
import { NewsArticleBlockViewModel } from '../models/news-view.model';
import { NEWS_ARTICLE_ROUTE_DATA_KEY } from '../state/news-article.resolver';
import { NewsArticleStateFacade } from '../state/news-article-state.facade';

@Component({
  selector: 'app-news-article-page',
  templateUrl: './news-article-page.component.html',
  styleUrl: './news-article-page.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [NewsArticleStateFacade],
  imports: [
    RouterLink,
    TranslateModule,
    PageStateComponent,
    ImageDisplayComponent,
    UiChipComponent
  ]
})
export class NewsArticlePageComponent implements OnInit {
  protected readonly state = this.stateFacade.state;
  protected readonly article = this.stateFacade.article;
  protected readonly currentLanguage = signal<string>('en');

  private readonly destroyRef: DestroyRef = inject(DestroyRef);

  constructor(
    private readonly route: ActivatedRoute,
    private readonly router: Router,
    private readonly translationService: TranslationService,
    private readonly stateFacade: NewsArticleStateFacade,
    private readonly seoService: SeoService
  ) {
    effect((): void => {
      const currentArticle = this.article();

      if (!currentArticle || currentArticle.slug.length === 0) {
        return;
      }

      this.seoService.applyNewsArticleSeo(currentArticle, this.currentLanguage(), this.router.url);
    });
  }

  ngOnInit(): void {
    const initialLanguage: string = resolveLanguageFromActivatedRoute(this.route, this.translationService.getCurrentLang() || 'en');
    this.currentLanguage.set(initialLanguage);
    this.stateFacade.setCurrentLanguage(initialLanguage);

    combineLatest([this.route.paramMap, this.route.data]).pipe(takeUntilDestroyed(this.destroyRef)).subscribe(([params, routeData]: [ParamMap, Data]): void => {
      const slug: string | null = params.get('slug');

      if (!slug) {
        return;
      }

      const resolvedArticle: NewsArticle | null | undefined = this.resolveRouteDataArticle(routeData);
      if (resolvedArticle !== undefined) {
        this.stateFacade.setResolvedArticle(resolvedArticle);
        return;
      }

      this.stateFacade.loadArticle(slug);
    });

    this.translationService.languageChanged.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((language: string): void => {
      this.currentLanguage.set(language);
      this.stateFacade.setCurrentLanguage(language);
    });
  }

  protected isHeading(block: NewsArticleBlockViewModel): boolean {
    return block.type === 'Heading';
  }

  protected isImage(block: NewsArticleBlockViewModel): boolean {
    return block.type === 'Image';
  }

  protected isQuote(block: NewsArticleBlockViewModel): boolean {
    return block.type === 'Quote';
  }

  protected isFactBox(block: NewsArticleBlockViewModel): boolean {
    return block.type === 'FactBox';
  }

  private resolveRouteDataArticle(routeData: Data): NewsArticle | null | undefined {
    if (!(NEWS_ARTICLE_ROUTE_DATA_KEY in routeData)) {
      return undefined;
    }

    const candidate: unknown = routeData[NEWS_ARTICLE_ROUTE_DATA_KEY];
    return (candidate as NewsArticle | null) ?? null;
  }
}
