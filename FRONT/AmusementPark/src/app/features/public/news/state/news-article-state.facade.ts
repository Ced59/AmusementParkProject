import { DestroyRef, Inject, Injectable, Signal, computed, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';

import { NewsArticle } from '@app/models/news/news.models';
import { anonymousHttpOptions } from '@core/http/auth/anonymous-http-options';
import { SsrHttpStatusService } from '@core/ssr/ssr-http-status.service';
import { applySsrPublicDataErrorStatus } from '@core/ssr/ssr-public-error-status';
import { SignalScreenStateStore } from '@shared/state/signal-screen-state.store';
import { mapNewsArticleToPage } from '../mappers/news-view.mapper';
import { NewsArticlePageViewModel } from '../models/news-view.model';
import { NEWS_DATA_PORT, NewsDataPort } from './news-data.ports';

@Injectable()
export class NewsArticleStateFacade {
  private readonly screenStateStore = new SignalScreenStateStore<NewsArticle>();
  private readonly currentLanguageSignal = signal('en');

  public readonly state = this.screenStateStore.state;
  public readonly article: Signal<NewsArticlePageViewModel | null> = computed(() => {
    const article: NewsArticle | undefined = this.screenStateStore.data();
    return article ? mapNewsArticleToPage(article, this.currentLanguageSignal()) : null;
  });

  constructor(
    @Inject(NEWS_DATA_PORT) private readonly newsDataPort: NewsDataPort,
    private readonly destroyRef: DestroyRef,
    private readonly ssrHttpStatusService: SsrHttpStatusService
  ) {
  }

  setCurrentLanguage(language: string): void {
    this.currentLanguageSignal.set(language || 'en');
  }

  setResolvedArticle(article: NewsArticle | null): void {
    if (article) {
      this.screenStateStore.setReady(article);
      return;
    }

    this.screenStateStore.setError('news.article.errorMessage', this.screenStateStore.data());
  }

  loadArticle(slug: string): void {
    const previousData: NewsArticle | undefined = this.screenStateStore.data();
    this.screenStateStore.setLoading(previousData);

    this.newsDataPort.getBySlug(slug, anonymousHttpOptions()).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (article: NewsArticle) => {
        this.screenStateStore.setReady(article);
      },
      error: (error: unknown) => {
        applySsrPublicDataErrorStatus(error, this.ssrHttpStatusService);
        this.screenStateStore.setError('news.article.errorMessage', previousData);
      }
    });
  }
}
