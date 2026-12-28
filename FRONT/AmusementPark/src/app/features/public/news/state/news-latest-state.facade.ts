import { DestroyRef, Inject, Injectable, Signal, computed, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { HomeLatestArticleCardModel } from '@app/models/home/home-latest-article-card.model';
import { NewsArticleSummary } from '@app/models/news/news.models';
import { anonymousHttpOptions } from '@core/http/auth/anonymous-http-options';
import { SignalScreenStateStore } from '@shared/state/signal-screen-state.store';
import { mapNewsSummaryToHomeCard } from '../mappers/news-view.mapper';
import { NEWS_DATA_PORT, NewsDataPort } from './news-data.ports';

interface LatestNewsViewModel {
  items: NewsArticleSummary[];
}

@Injectable()
export class NewsLatestStateFacade {
  private static readonly ContentLimit: number = 3;

  private readonly latestStateStore = new SignalScreenStateStore<LatestNewsViewModel>();
  private readonly currentLanguageSignal = signal<string>('en');

  public readonly state = this.latestStateStore.state;
  public readonly cards: Signal<HomeLatestArticleCardModel[]> = computed(() =>
    (this.latestStateStore.data()?.items ?? []).map((summary: NewsArticleSummary, index: number) =>
      mapNewsSummaryToHomeCard(summary, this.currentLanguageSignal(), index)));

  constructor(
    @Inject(NEWS_DATA_PORT) private readonly newsDataPort: NewsDataPort,
    private readonly destroyRef: DestroyRef
  ) {
  }

  setCurrentLanguage(language: string): void {
    this.currentLanguageSignal.set(language || 'en');
  }

  loadLatest(): void {
    const previousData: LatestNewsViewModel | undefined = this.latestStateStore.data();
    this.latestStateStore.setLoading(previousData);

    this.newsDataPort.getLatest(NewsLatestStateFacade.ContentLimit, anonymousHttpOptions())
      .pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
        next: (items: NewsArticleSummary[]) => {
          const viewModel: LatestNewsViewModel = { items };
          items.length > 0
            ? this.latestStateStore.setReady(viewModel)
            : this.latestStateStore.setEmpty(viewModel);
        },
        error: (error: unknown) => {
          console.error('Error loading latest news', error);
          this.latestStateStore.setError('news.list.errorMessage', previousData);
        }
      });
  }
}
