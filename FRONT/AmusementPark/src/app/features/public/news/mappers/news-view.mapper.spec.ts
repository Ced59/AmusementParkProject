import { NewsArticle, NewsArticleSummary } from '@app/models/news/news.models';
import { mapNewsArticleToPage, mapNewsSummaryToCard, mapNewsSummaryToHomeCard } from './news-view.mapper';

function buildSummary(): NewsArticleSummary {
  return {
    id: 'article-1',
    category: 'Safety',
    slugs: [
      { languageCode: 'fr', value: 'accident-grande-motte' },
      { languageCode: 'en', value: 'accident-grande-motte-en' }
    ],
    titles: [
      { languageCode: 'fr', value: 'Titre français' },
      { languageCode: 'en', value: 'English title' }
    ],
    standfirsts: [
      { languageCode: 'fr', value: 'Chapô français' },
      { languageCode: 'en', value: 'English standfirst' }
    ],
    authorName: 'Rédaction',
    eventDateUtc: '2026-12-27T11:30:00Z',
    publishedAtUtc: '2026-12-28T07:00:00Z',
    updatedAtUtc: '2026-12-28T07:00:00Z',
    place: { name: 'Village des enfants', city: 'La Grande-Motte', country: 'France' },
    heroImage: null,
    heroImageCredit: null,
    heroImageIsIllustration: true,
    linkedParkIds: [],
    linkedParkItemIds: []
  };
}

function buildArticle(): NewsArticle {
  const summary: NewsArticleSummary = buildSummary();

  return {
    ...summary,
    status: 'Published',
    blocks: [
      { id: 'b2', type: 'Paragraph', sortOrder: 2, headingLevel: null, texts: [{ languageCode: 'fr', value: 'Second' }], imageId: null },
      { id: 'b1', type: 'Heading', sortOrder: 1, headingLevel: 2, texts: [{ languageCode: 'fr', value: 'Premier' }], imageId: null }
    ],
    metaDescriptions: [{ languageCode: 'fr', value: 'Méta' }],
    authorId: null,
    createdAtUtc: '2026-12-28T06:00:00Z',
    sources: [{ title: 'Parquet de Montpellier', publisher: 'Parquet', publishedAtUtc: null, url: 'https://example.com/source' }],
    linkedParks: [],
    linkedParkItems: []
  };
}

describe('news-view.mapper', () => {
  it('maps a summary to a card in the requested language with a news detail link', () => {
    const card = mapNewsSummaryToCard(buildSummary(), 'fr');

    expect(card.title).toBe('Titre français');
    expect(card.standfirst).toBe('Chapô français');
    expect(card.slug).toBe('accident-grande-motte');
    expect(card.detailLink).toEqual(['/', 'fr', 'actualites', 'accident-grande-motte']);
    expect(card.placeLabel).toBe('Village des enfants, La Grande-Motte, France');
    expect(card.publishedLabel).toBeTruthy();
  });

  it('uses the slug of the requested language, never another language slug', () => {
    const card = mapNewsSummaryToCard(buildSummary(), 'en');

    expect(card.detailLink).toEqual(['/', 'en', 'actualites', 'accident-grande-motte-en']);
  });

  it('maps a summary to the shared home card model', () => {
    const card = mapNewsSummaryToHomeCard(buildSummary(), 'fr', 0);

    expect(card.title).toBe('Titre français');
    expect(card.detailLink).toEqual(['/', 'fr', 'actualites', 'accident-grande-motte']);
    expect(card.tone).toBe('sky');
  });

  it('maps an article page with sorted blocks and per-language slugs', () => {
    const page = mapNewsArticleToPage(buildArticle(), 'fr');

    expect(page.blocks.map((block) => block.id)).toEqual(['b1', 'b2']);
    expect(page.languageSlugs).toEqual([
      { language: 'fr', slug: 'accident-grande-motte' },
      { language: 'en', slug: 'accident-grande-motte-en' }
    ]);
    expect(page.sources).toHaveLength(1);
    expect(page.heroImageIsIllustration).toBe(true);
  });
});
