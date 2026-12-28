import { DestroyRef, Inject, Injectable, Signal, computed, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { HomeLatestArticleCardModel } from '@app/models/home/home-latest-article-card.model';
import { HomeLatestArticleModel } from '@app/models/home/home-latest-article.model';
import { NewsArticleSummary } from '@app/models/news/news.models';
import { anonymousHttpOptions } from '@core/http/auth/anonymous-http-options';
import { mapHomeLatestArticleToCardModel } from '@features/public/home/mappers/home-latest-article.mapper';
import { PagedResult } from '@shared/models/contracts';
import { NaturalTextTruncatorService } from '@shared/services/text/natural-text-truncator.service';
import { SignalScreenStateStore } from '@shared/state/signal-screen-state.store';
import { mapNewsSummaryToCard, mapNewsSummaryToHomeCard } from '../mappers/news-view.mapper';
import { NewsCardViewModel } from '../models/news-view.model';
import { NEWS_DATA_PORT, NewsDataPort } from './news-data.ports';

interface NewsListViewModel {
  items: NewsArticleSummary[];
  totalItems: number;
}

interface LatestHistoryArticlesViewModel {
  articles: HomeLatestArticleModel[];
}

@Injectable()
export class NewsListStateFacade {
  public static readonly PageSize: number = 12;
  private static readonly LatestHistoryLimit: number = 3;

  private readonly listStateStore = new SignalScreenStateStore<NewsListViewModel>();
  private readonly historyStateStore = new SignalScreenStateStore<LatestHistoryArticlesViewModel>();
  private readonly currentLanguageSignal = signal('en');
  private readonly pageSignal = signal(1);
  private readonly categorySignal = signal<string | null>(null);

  public readonly state = this.listStateStore.state;
  public readonly historyState = this.historyStateStore.state;
  public readonly page: Signal<number> = this.pageSignal.asReadonly();
  public readonly category: Signal<string | null> = this.categorySignal.asReadonly();
  public readonly totalItems: Signal<number> = computed(() => this.listStateStore.data()?.totalItems ?? 0);
  public readonly totalPages: Signal<number> = computed(() =>
    Math.max(1, Math.ceil(this.totalItems() / NewsListStateFacade.PageSize)));
  public readonly cards: Signal<NewsCardViewModel[]> = computed(() =>
    (this.listStateStore.data()?.items ?? []).map((summary: NewsArticleSummary) =>
      mapNewsSummaryToCard(summary, this.currentLanguageSignal())));
  public readonly homeCards: Signal<HomeLatestArticleCardModel[]> = computed(() =>
    (this.listStateStore.data()?.items ?? []).map((summary: NewsArticleSummary, index: number) =>
      mapNewsSummaryToHomeCard(summary, this.currentLanguageSignal(), index)));
  /**
   * Cartes d'articles d'histoire récents : leurs liens pointent vers
   * l'URL canonique d'histoire (mapper partagé avec l'accueil), jamais
   * vers une route /actualites miroir.
   */
  public readonly historyCards: Signal<HomeLatestArticleCardModel[]> = computed(() =>
    (this.historyStateStore.data()?.articles ?? []).map((article: HomeLatestArticleModel, index: number) =>
      mapHomeLatestArticleToCardModel(article, this.currentLanguageSignal(), this.textTruncator, index)));

  constructor(
    @Inject(NEWS_DATA_PORT) private readonly newsDataPort: NewsDataPort,
    private readonly textTruncator: NaturalTextTruncatorService,
    private readonly destroyRef: DestroyRef
  ) {
  }

  setCurrentLanguage(language: string): void {
    this.currentLanguageSignal.set(language || 'en');
  }

  loadPage(page: number, category: string | null): void {
    this.pageSignal.set(Math.max(1, page));
    this.categorySignal.set(category);
    const previousData: NewsListViewModel | undefined = this.listStateStore.data();
    this.listStateStore.setLoading(previousData);

    this.newsDataPort.getPage({
      page: this.pageSignal(),
      pageSize: NewsListStateFacade.PageSize,
      category
    }, anonymousHttpOptions()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (result: PagedResult<NewsArticleSummary>) => {
        const viewModel: NewsListViewModel = { items: result.items, totalItems: result.pagination.totalItems };
        result.items.length > 0
          ? this.listStateStore.setReady(viewModel)
          : this.listStateStore.setEmpty(viewModel);
      },
      error: (error: unknown) => {
        console.error('Error loading news articles', error);
        this.listStateStore.setError('news.list.errorMessage', previousData);
      }
    });
  }

  loadLatestHistoryArticles(): void {
    const previousData: LatestHistoryArticlesViewModel | undefined = this.historyStateStore.data();
    this.historyStateStore.setLoading(previousData);

    this.newsDataPort.getLatestHistoryArticles(NewsListStateFacade.LatestHistoryLimit, anonymousHttpOptions())
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (articles: HomeLatestArticleModel[]) => {
          const viewModel: LatestHistoryArticlesViewModel = { articles };
          articles.length > 0
            ? this.historyStateStore.setReady(viewModel)
            : this.historyStateStore.setEmpty(viewModel);
        },
        error: (error: unknown) => {
          console.error('Error loading latest history articles', error);
          this.historyStateStore.setError('news.list.errorMessage', previousData);
        }
      });
  }
}
