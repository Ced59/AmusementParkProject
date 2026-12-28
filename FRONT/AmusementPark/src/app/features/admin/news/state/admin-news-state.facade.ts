import { DestroyRef, Inject, Injectable, Signal, computed, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Observable } from 'rxjs';

import { NewsArticle, NewsArticleUpsertRequest } from '@app/models/news/news.models';
import { PagedResult } from '@shared/models/contracts';
import { SignalScreenStateStore } from '@shared/state/signal-screen-state.store';
import { ADMIN_NEWS_DATA_PORT, AdminNewsDataPort } from './admin-news-data.ports';

interface AdminNewsListViewModel {
  items: NewsArticle[];
  totalItems: number;
}

@Injectable()
export class AdminNewsStateFacade {
  public static readonly PageSize: number = 20;

  private readonly listStateStore = new SignalScreenStateStore<AdminNewsListViewModel>();
  private readonly pageSignal = signal(1);
  private readonly statusSignal = signal<string | null>(null);
  private readonly searchSignal = signal<string | null>(null);
  private readonly busySignal = signal(false);
  private readonly errorSignal = signal<string | null>(null);

  public readonly state = this.listStateStore.state;
  public readonly page: Signal<number> = this.pageSignal.asReadonly();
  public readonly busy: Signal<boolean> = this.busySignal.asReadonly();
  public readonly errorMessage: Signal<string | null> = this.errorSignal.asReadonly();
  public readonly items: Signal<NewsArticle[]> = computed(() => this.listStateStore.data()?.items ?? []);
  public readonly totalItems: Signal<number> = computed(() => this.listStateStore.data()?.totalItems ?? 0);
  public readonly totalPages: Signal<number> = computed(() =>
    Math.max(1, Math.ceil(this.totalItems() / AdminNewsStateFacade.PageSize)));

  constructor(
    @Inject(ADMIN_NEWS_DATA_PORT) private readonly dataPort: AdminNewsDataPort,
    private readonly destroyRef: DestroyRef
  ) {
  }

  loadPage(page: number, status: string | null, search: string | null): void {
    this.pageSignal.set(Math.max(1, page));
    this.statusSignal.set(status);
    this.searchSignal.set(search);
    const previousData: AdminNewsListViewModel | undefined = this.listStateStore.data();
    this.listStateStore.setLoading(previousData);

    this.dataPort.getAdminPage({
      page: this.pageSignal(),
      pageSize: AdminNewsStateFacade.PageSize,
      status,
      search
    }).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (result: PagedResult<NewsArticle>) => {
        const viewModel: AdminNewsListViewModel = { items: result.items, totalItems: result.pagination.totalItems };
        result.items.length > 0
          ? this.listStateStore.setReady(viewModel)
          : this.listStateStore.setEmpty(viewModel);
      },
      error: (error: unknown) => {
        console.error('Error loading admin news articles', error);
        this.listStateStore.setError('admin.news.errorMessage', previousData);
      }
    });
  }

  publish(articleId: string): void {
    this.runAction(() => this.dataPort.publish(articleId));
  }

  retract(articleId: string): void {
    this.runAction(() => this.dataPort.retract(articleId));
  }

  delete(articleId: string): void {
    this.runAction(() => this.dataPort.delete(articleId));
  }

  loadArticle(articleId: string, onLoaded: (article: NewsArticle) => void): void {
    this.busySignal.set(true);
    this.errorSignal.set(null);
    this.dataPort.getAdminById(articleId).pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (article: NewsArticle) => {
        this.busySignal.set(false);
        onLoaded(article);
      },
      error: (error: unknown) => {
        console.error('Error loading news article', error);
        this.busySignal.set(false);
        this.errorSignal.set('admin.news.loadError');
      }
    });
  }

  save(articleId: string | null, request: NewsArticleUpsertRequest, onSaved: (article: NewsArticle) => void): void {
    this.busySignal.set(true);
    this.errorSignal.set(null);
    const request$ = articleId ? this.dataPort.update(articleId, request) : this.dataPort.create(request);
    request$.pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: (article: NewsArticle) => {
        this.busySignal.set(false);
        onSaved(article);
      },
      error: (error: unknown) => {
        console.error('Error saving news article', error);
        this.busySignal.set(false);
        this.errorSignal.set('admin.news.saveError');
      }
    });
  }

  private runAction(action: () => Observable<unknown>): void {
    this.busySignal.set(true);
    this.errorSignal.set(null);
    action().pipe(takeUntilDestroyed(this.destroyRef)).subscribe({
      next: () => {
        this.busySignal.set(false);
        this.loadPage(this.pageSignal(), this.statusSignal(), this.searchSignal());
      },
      error: (error: unknown) => {
        console.error('Error running news action', error);
        this.busySignal.set(false);
        this.errorSignal.set('admin.news.actionError');
      }
    });
  }
}
