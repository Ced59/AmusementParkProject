import {
  HistoryArticle,
  HistoryEvent,
  HistoryTimeline,
} from '@app/models/history/history.models';
import { StandaloneAttraction } from '@app/models/standalone-attractions/standalone-attraction';
import { Park } from '@app/models/parks/park';
import {
  mapHistoryArticleToViewModel,
  mapHistoryTimelineToViewModel,
} from './history-view.mapper';

describe('history-view.mapper', () => {
  for (const language of ['fr', 'en', 'de', 'nl', 'it', 'es', 'pl', 'pt']) {
    it(`links standalone history articles and their canonical parent in ${language}`, () => {
      const article = createStandaloneArticle();
      const timeline: HistoryTimeline = {
        entityType: 'StandaloneAttraction', park: null, parkItem: null,
        standaloneAttraction: article.standaloneAttraction,
        includedParkItems: [], hasParkItemTimelineEvents: false,
        events: [{ event: article.event, contextPark: null, parkItem: null, mainImage: null }]
      };
      const view = mapHistoryArticleToViewModel(article, language)!;
      const expected = ['/', language, 'attraction', 'standalone-1', 'dreamfly-porto', 'history', 'event-1', 'opening-article'];
      expect(mapHistoryTimelineToViewModel(timeline, language).events[0].articleLink).toEqual(expected);
      expect(view.canonicalPath).toBe(`/${language}/attraction/standalone-1/dreamfly-porto/history/event-1/opening-article`);
      expect(view.timelineLink).toEqual(expected.slice(0, 6));
      expect(view.standaloneAttraction?.name).toBe('DreamFly Porto');
    });
  }

  it('deduplicates article sources shared by the article content and its event', () => {
    const article = createStandaloneArticle();
    article.event.sources = [
      { label: 'Official site', url: 'https://example.com/history' },
      { label: 'Press archive', url: 'https://example.com/press' }
    ];
    article.event.article!.sources = [
      { label: 'Official site (duplicate)', url: 'https://example.com/history/' },
      { label: 'Book', url: 'https://example.com/book' }
    ];

    const view = mapHistoryArticleToViewModel(article, 'en')!;

    expect(view.sources.map((source) => source.url)).toEqual([
      'https://example.com/history/',
      'https://example.com/book',
      'https://example.com/press'
    ]);
  });

  it('keeps article sources that differ only by URL fragment', () => {
    const article = createStandaloneArticle();
    article.event.sources = [
      { label: 'History section', url: 'https://example.com/#/history' },
      { label: 'Archives section', url: 'https://example.com/#/archives' }
    ];
    article.event.article!.sources = [
      { label: 'History section (duplicate)', url: 'https://example.com/#/history' }
    ];

    const view = mapHistoryArticleToViewModel(article, 'en')!;

    expect(view.sources.map((source) => source.url)).toEqual([
      'https://example.com/#/history',
      'https://example.com/#/archives'
    ]);
  });

  it('does not manufacture a standalone article route without a resolved owner name', () => {
    const article = createStandaloneArticle();
    article.standaloneAttraction = null;
    const view = mapHistoryArticleToViewModel(article, 'fr')!;
    expect(view.canonicalPath).toBeNull();
    expect(view.timelineLink).toBeNull();
  });

  it('does not link an unpublished standalone article from its timeline', () => {
    const article = createStandaloneArticle();
    article.event.article!.isPublished = false;
    const timeline: HistoryTimeline = {
      entityType: 'StandaloneAttraction', park: null, parkItem: null,
      standaloneAttraction: article.standaloneAttraction,
      includedParkItems: [], hasParkItemTimelineEvents: false,
      events: [{ event: article.event, contextPark: null, parkItem: null, mainImage: null }]
    };
    expect(mapHistoryTimelineToViewModel(timeline, 'fr').events[0].articleLink).toBeNull();
  });

  it('uses a readable timeline title fallback instead of the technical key', () => {
    const timeline: HistoryTimeline = {
      entityType: 'Park',
      park: { id: 'park-1', name: 'Mirapolis' } as Park,
      parkItem: null,
      hasParkItemTimelineEvents: false,
      includedParkItems: [],
      events: [
        {
          event: createHistoryEvent(),
          contextPark: null,
          parkItem: null,
          mainImage: null,
        },
      ],
    };

    const viewModel = mapHistoryTimelineToViewModel(timeline, 'en');

    expect(viewModel.events[0].title).toBe('Opening - Mirapolis');
    expect(viewModel.events[0].title).not.toBe('mirapolis-opening-1987');
  });

  it('shows park item controls from the backend availability flag and marks first events by year', () => {
    const timeline: HistoryTimeline = {
      entityType: 'Park',
      park: { id: 'park-1', name: 'Mirapolis' } as Park,
      parkItem: null,
      hasParkItemTimelineEvents: true,
      includedParkItems: [],
      events: [
        {
          event: createHistoryEvent({
            id: 'event-1987-a',
            key: 'opening',
            year: 1987,
          }),
          contextPark: null,
          parkItem: null,
          mainImage: null,
        },
        {
          event: createHistoryEvent({
            id: 'event-1987-b',
            key: 'operator',
            year: 1987,
            month: 7,
            day: null,
          }),
          contextPark: null,
          parkItem: null,
          mainImage: null,
        },
        {
          event: createHistoryEvent({
            id: 'event-1988',
            key: 'item-opening',
            year: 1988,
            month: null,
            day: null,
          }),
          contextPark: null,
          parkItem: null,
          mainImage: null,
        },
      ],
    };

    const viewModel = mapHistoryTimelineToViewModel(timeline, 'en');

    expect(viewModel.showParkItemControls).toBe(true);
    expect(viewModel.events.map((event) => event.isFirstInYear)).toEqual([
      true,
      false,
      true,
    ]);
  });

  it('maps timeline pagination ranges to readable period labels and global year bounds', () => {
    const timeline: HistoryTimeline = {
      entityType: 'Park',
      park: { id: 'park-1', name: 'Mirapolis' } as Park,
      parkItem: null,
      hasParkItemTimelineEvents: false,
      includedParkItems: [],
      pagination: {
        currentPage: 2,
        itemsPerPage: 2,
        totalItems: 4,
        totalPages: 2,
      },
      pageRanges: [
        { page: 1, startYear: 1970, endYear: 1980, eventCount: 2 },
        { page: 2, startYear: 1981, endYear: 1990, eventCount: 2 },
      ],
      events: [
        {
          event: createHistoryEvent({
            id: 'event-1981',
            key: 'event-1981',
            year: 1981,
          }),
          contextPark: null,
          parkItem: null,
          mainImage: null,
        },
      ],
    };

    const viewModel = mapHistoryTimelineToViewModel(timeline, 'fr');

    expect(viewModel.yearStart).toBe(1970);
    expect(viewModel.yearEnd).toBe(1990);
    expect(
      viewModel.pageRanges.map((range) => ({
        label: range.label,
        isCurrent: range.isCurrent,
      })),
    ).toEqual([
      { label: '1970 à 1980', isCurrent: false },
      { label: '1981 à 1990', isCurrent: true },
    ]);
  });

  it('filters empty article blocks and uses a readable article title fallback', () => {
    const article: HistoryArticle = {
      event: createHistoryEvent({
        article: {
          slug: 'opening-article',
          titles: [],
          subtitles: [],
          summaries: [],
          mainImageId: null,
          isPublished: true,
          sources: [],
          blocks: [
            {
              id: 'empty-block',
              type: 'Paragraph',
              sortOrder: 1,
              texts: [],
              imageId: null,
              imageIds: [],
              captions: [],
            },
            {
              id: 'content-block',
              type: 'Paragraph',
              sortOrder: 2,
              texts: [
                { languageCode: 'en', value: 'Mirapolis opens to visitors.' },
              ],
              imageId: null,
              imageIds: [],
              captions: [],
            },
          ],
        },
      }),
      park: { id: 'park-1', name: 'Mirapolis' } as Park,
      parkItem: null,
      contextPark: null,
      mainImage: null,
    };

    const viewModel = mapHistoryArticleToViewModel(article, 'en');

    expect(viewModel).not.toBeNull();
    expect(viewModel!.title).toBe('Opening - Mirapolis');
    expect(viewModel!.blocks.map((block) => block.id)).toEqual([
      'content-block',
    ]);
  });

  it('builds a canonical article path from resolved owner data', () => {
    const article: HistoryArticle = {
      event: createHistoryEvent({
        article: {
          slug: 'opening-article',
          titles: [{ languageCode: 'en', value: 'Opening day' }],
          subtitles: [],
          summaries: [],
          mainImageId: null,
          isPublished: true,
          sources: [],
          blocks: [],
        },
      }),
      park: { id: 'park-1', name: 'Mirapolis' } as Park,
      parkItem: null,
      contextPark: null,
      mainImage: null,
    };

    const viewModel = mapHistoryArticleToViewModel(article, 'en');

    expect(viewModel).not.toBeNull();
    expect(viewModel!.canonicalPath).toBe(
      '/en/park/park-1/mirapolis/history/event-1/opening-article',
    );
  });

  it('uses the event slug fallback for article canonical paths', () => {
    const article: HistoryArticle = {
      event: createHistoryEvent({
        slug: 'opening-event',
        article: {
          slug: null,
          titles: [{ languageCode: 'en', value: 'Opening day' }],
          subtitles: [],
          summaries: [],
          mainImageId: null,
          isPublished: true,
          sources: [],
          blocks: [],
        },
      }),
      park: { id: 'park-1', name: 'Mirapolis' } as Park,
      parkItem: null,
      contextPark: null,
      mainImage: null,
    };

    const viewModel = mapHistoryArticleToViewModel(article, 'en');

    expect(viewModel).not.toBeNull();
    expect(viewModel!.canonicalPath).toBe(
      '/en/park/park-1/mirapolis/history/event-1/opening-event',
    );
  });

  it('keeps gallery image ids on article blocks', () => {
    const article: HistoryArticle = {
      event: createHistoryEvent({
        article: {
          slug: 'gallery-article',
          titles: [{ languageCode: 'en', value: 'Gallery' }],
          subtitles: [],
          summaries: [],
          mainImageId: null,
          isPublished: true,
          sources: [],
          blocks: [
            {
              id: 'gallery-block',
              type: 'Gallery',
              sortOrder: 1,
              texts: [],
              imageId: null,
              imageIds: ['image-1', 'image-2'],
              captions: [{ languageCode: 'en', value: 'Opening photos' }],
            },
          ],
        },
      }),
      park: { id: 'park-1', name: 'Mirapolis' } as Park,
      parkItem: null,
      contextPark: null,
      mainImage: null,
    };

    const viewModel = mapHistoryArticleToViewModel(article, 'en');

    expect(viewModel).not.toBeNull();
    expect(viewModel!.blocks[0].imageIds).toEqual(['image-1', 'image-2']);
    expect(viewModel!.blocks[0].caption).toBe('Opening photos');
  });
});

function createHistoryEvent(
  overrides: Partial<HistoryEvent> = {},
): HistoryEvent {
  return {
    id: 'event-1',
    key: 'mirapolis-opening-1987',
    entityType: 'Park',
    ownerId: 'park-1',
    parkId: 'park-1',
    parkItemId: null,
    contextParkId: null,
    year: 1987,
    month: 5,
    day: 20,
    datePrecision: 'Day',
    eventType: 'Opening',
    isMajor: true,
    isVisible: true,
    slug: null,
    titles: [],
    summaries: [],
    mainImageId: null,
    previousName: null,
    newName: null,
    previousLogoImageId: null,
    newLogoImageId: null,
    previousOperatorId: null,
    newOperatorId: null,
    locationLabel: null,
    relatedParkIds: [],
    relatedParkItemIds: [],
    sources: [],
    article: null,
    createdAtUtc: '2026-06-30T00:00:00Z',
    updatedAtUtc: '2026-06-30T00:00:00Z',
    ...overrides,
  };
}

function createStandaloneArticle(): HistoryArticle {
  return {
    event: createHistoryEvent({ entityType: 'StandaloneAttraction', ownerId: 'standalone-1', parkId: null,
      article: { slug: 'opening-article', titles: [], subtitles: [], summaries: [], mainImageId: null,
        isPublished: true, sources: [], blocks: [] } }),
    standaloneAttraction: { id: 'standalone-1', name: 'DreamFly Porto' } as StandaloneAttraction,
    park: null, parkItem: null, contextPark: null, mainImage: null
  };
}
