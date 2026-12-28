import { DatePipe } from '@angular/common';
import { ChangeDetectionStrategy, Component, OnInit, signal } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { NewsArticle } from '@app/models/news/news.models';
import { AdminNewsStateFacade } from '@features/admin/news/state/admin-news-state.facade';
import { PageStateComponent } from '@shared/components/page-state/page-state.component';
import { UiButtonDirective } from '@ui/primitives';

@Component({
  selector: 'app-admin-news',
  templateUrl: './admin-news.component.html',
  styleUrl: './admin-news.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [AdminNewsStateFacade],
  imports: [DatePipe, RouterLink, TranslateModule, PageStateComponent, UiButtonDirective]
})
export class AdminNewsComponent implements OnInit {
  protected readonly state = this.facade.state;
  protected readonly items = this.facade.items;
  protected readonly page = this.facade.page;
  protected readonly totalPages = this.facade.totalPages;
  protected readonly busy = this.facade.busy;
  protected readonly errorMessage = this.facade.errorMessage;
  protected readonly statusFilter = signal<string>('');
  protected readonly searchFilter = signal<string>('');
  protected readonly statuses: readonly string[] = ['Draft', 'InReview', 'Published', 'Retracted'];

  constructor(protected readonly facade: AdminNewsStateFacade) {
  }

  ngOnInit(): void {
    this.load(1);
  }

  protected applyFilters(): void {
    this.load(1);
  }

  protected resetFilters(): void {
    this.statusFilter.set('');
    this.searchFilter.set('');
    this.load(1);
  }

  protected changeStatus(value: string): void {
    this.statusFilter.set(this.statuses.includes(value) ? value : '');
  }

  protected changeSearch(value: string): void {
    this.searchFilter.set(value);
  }

  protected load(page: number): void {
    this.facade.loadPage(page, this.statusFilter() || null, this.searchFilter().trim() || null);
  }

  protected publish(article: NewsArticle): void {
    this.facade.publish(article.id);
  }

  protected retract(article: NewsArticle): void {
    this.facade.retract(article.id);
  }

  protected delete(article: NewsArticle): void {
    this.facade.delete(article.id);
  }

  protected titleOf(article: NewsArticle): string {
    return article.titles.find((entry) => entry.languageCode === 'fr')?.value
      ?? article.titles[0]?.value
      ?? article.id;
  }
}
