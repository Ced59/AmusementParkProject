import { DestroyRef } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { NEWS_DATA_PORT } from './news-data.ports';
import { FakeNewsDataPort } from './test-helpers/fake-news-data-port';
import { NewsListStateFacade } from './news-list-state.facade';

describe('NewsListStateFacade', () => {
  let port: FakeNewsDataPort;
  let facade: NewsListStateFacade;

  beforeEach(() => {
    port = new FakeNewsDataPort();
    TestBed.configureTestingModule({
      providers: [
        NewsListStateFacade,
        { provide: NEWS_DATA_PORT, useValue: port },
        { provide: DestroyRef, useValue: { onDestroy: () => undefined } }
      ]
    });
    facade = TestBed.inject(NewsListStateFacade);
  });

  it('loads a page and maps cards in the current language', () => {
    facade.setCurrentLanguage('fr');
    facade.loadPage(1, null);

    expect(port.lastQuery).toEqual({ page: 1, pageSize: 12, category: null });
    expect(facade.state().kind).toBe('ready');
    expect(facade.cards()).toHaveLength(1);
    expect(facade.cards()[0].detailLink).toEqual(['/', 'fr', 'actualites', 'article-1']);
    expect(facade.totalPages()).toBe(1);
  });

  it('passes the category filter to the port', () => {
    facade.loadPage(2, 'Safety');

    expect(port.lastQuery?.category).toBe('Safety');
    expect(port.lastQuery?.page).toBe(2);
    expect(facade.category()).toBe('Safety');
  });

  it('exposes an error state when the port fails', () => {
    port.pageError = new Error('boom');
    facade.loadPage(1, null);

    expect(facade.state().kind).toBe('error');
  });

  it('maps latest history articles to cards with their canonical history links', () => {
    port.historyArticles = [{
      eventId: 'event-1',
      entityType: 'Park',
      parkId: 'park-1',
      parkName: 'Le Fleury',
      parkItemId: null,
      parkItemName: null,
      slug: 'histoire-du-parc',
      titles: [{ languageCode: 'fr', value: 'Histoire du parc' }],
      summaries: [{ languageCode: 'fr', value: 'Résumé' }],
      mainImageId: null
    }];
    facade.setCurrentLanguage('fr');
    facade.loadLatestHistoryArticles();

    expect(facade.historyCards()).toHaveLength(1);
    const link: string[] | null = facade.historyCards()[0].detailLink;
    expect(link).not.toBeNull();
    expect(link?.join('/')).toContain('history');
    expect(link?.join('/')).not.toContain('actualites');
  });
});
