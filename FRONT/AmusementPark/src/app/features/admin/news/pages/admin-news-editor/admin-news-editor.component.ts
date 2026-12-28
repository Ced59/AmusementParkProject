import { ChangeDetectionStrategy, Component, OnInit, signal } from '@angular/core';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { LocalizedItem } from '@app/models/shared/localized-item';
import {
  NEWS_ARTICLE_CATEGORIES,
  NewsArticle,
  NewsArticleBlock,
  NewsArticleCategory,
  NewsArticleSource,
  NewsArticleUpsertRequest
} from '@app/models/news/news.models';
import { AdminNewsStateFacade } from '@features/admin/news/state/admin-news-state.facade';
import { UiButtonDirective } from '@ui/primitives';

interface EditorBlock {
  // Identité du bloc d'origine : elle survit aux suppressions et aux
  // réordonnancements dans l'éditeur, pour que les textes localisés
  // retrouvés à l'enregistrement soient ceux du bon bloc.
  id: string;
  type: string;
  headingLevel: number;
  text: string;
  imageId: string;
}

interface EditorSource {
  title: string;
  publisher: string;
  url: string;
  publishedAt: string;
}

const SOURCE_LANGUAGE = 'fr';
const BLOCK_TYPES: readonly string[] = ['Heading', 'Paragraph', 'Quote', 'Image', 'FactBox', 'SourceNote'];

@Component({
  selector: 'app-admin-news-editor',
  templateUrl: './admin-news-editor.component.html',
  styleUrl: './admin-news-editor.component.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
  providers: [AdminNewsStateFacade],
  imports: [RouterLink, TranslateModule, UiButtonDirective]
})
export class AdminNewsEditorComponent implements OnInit {
  protected readonly categories: readonly NewsArticleCategory[] = NEWS_ARTICLE_CATEGORIES;
  protected readonly blockTypes: readonly string[] = BLOCK_TYPES;
  protected readonly busy = this.facade.busy;
  protected readonly errorMessage = this.facade.errorMessage;
  protected readonly saved = signal(false);

  protected readonly articleId = signal<string | null>(null);
  protected readonly backLink = signal<string[]>(['..']);
  protected readonly category = signal<string>('News');
  protected readonly authorName = signal('');
  protected readonly eventDate = signal('');
  protected readonly slugFr = signal('');
  protected readonly titleFr = signal('');
  protected readonly standfirstFr = signal('');
  protected readonly metaFr = signal('');
  protected readonly placeName = signal('');
  protected readonly placeCity = signal('');
  protected readonly placeCountry = signal('');
  protected readonly heroImageId = signal('');
  protected readonly heroImageCredit = signal('');
  protected readonly heroIsIllustration = signal(false);
  protected readonly linkedParkIds = signal('');
  protected readonly linkedParkItemIds = signal('');
  protected readonly blocks = signal<EditorBlock[]>([{ id: '', type: 'Paragraph', headingLevel: 2, text: '', imageId: '' }]);
  protected readonly sources = signal<EditorSource[]>([{ title: '', publisher: '', url: '', publishedAt: '' }]);

  private original: NewsArticle | null = null;

  constructor(
    private readonly facade: AdminNewsStateFacade,
    private readonly route: ActivatedRoute,
    private readonly router: Router
  ) {
  }

  ngOnInit(): void {
    const articleId: string | null = this.route.snapshot.paramMap.get('articleId');
    if (articleId) {
      this.articleId.set(articleId);
      this.backLink.set(['../..']);
      this.facade.loadArticle(articleId, (article: NewsArticle) => this.hydrate(article));
    }
  }

  protected addBlock(): void {
    this.blocks.update((current: EditorBlock[]) => [...current, { id: '', type: 'Paragraph', headingLevel: 2, text: '', imageId: '' }]);
  }

  protected removeBlock(index: number): void {
    this.blocks.update((current: EditorBlock[]) => current.filter((_, i: number) => i !== index));
  }

  protected updateBlock(index: number, patch: Partial<EditorBlock>): void {
    this.blocks.update((current: EditorBlock[]) => current.map((block: EditorBlock, i: number) => i === index ? { ...block, ...patch } : block));
  }

  protected addSource(): void {
    this.sources.update((current: EditorSource[]) => [...current, { title: '', publisher: '', url: '', publishedAt: '' }]);
  }

  protected removeSource(index: number): void {
    this.sources.update((current: EditorSource[]) => current.filter((_, i: number) => i !== index));
  }

  protected updateSource(index: number, patch: Partial<EditorSource>): void {
    this.sources.update((current: EditorSource[]) => current.map((source: EditorSource, i: number) => i === index ? { ...source, ...patch } : source));
  }

  protected save(): void {
    const request: NewsArticleUpsertRequest = this.buildRequest();
    this.facade.save(this.articleId(), request, (article: NewsArticle) => {
      this.saved.set(true);
      this.original = article;
      this.articleId.set(article.id);
      void this.router.navigate(this.backLink(), { relativeTo: this.route });
    });
  }

  private hydrate(article: NewsArticle): void {
    this.original = article;
    this.category.set(article.category);
    this.authorName.set(article.authorName);
    this.eventDate.set(toLocalInputValue(article.eventDateUtc));
    this.slugFr.set(localizedValue(article.slugs));
    this.titleFr.set(localizedValue(article.titles));
    this.standfirstFr.set(localizedValue(article.standfirsts));
    this.metaFr.set(localizedValue(article.metaDescriptions));
    this.placeName.set(article.place?.name ?? '');
    this.placeCity.set(article.place?.city ?? '');
    this.placeCountry.set(article.place?.country ?? '');
    this.heroImageId.set(article.heroImage?.id ?? '');
    this.heroImageCredit.set(article.heroImageCredit ?? '');
    this.heroIsIllustration.set(article.heroImageIsIllustration);
    this.linkedParkIds.set(article.linkedParks.map((park) => park.id ?? '').filter((id: string) => id.length > 0).join(', '));
    this.linkedParkItemIds.set(article.linkedParkItems.map((item) => item.id ?? '').filter((id: string) => id.length > 0).join(', '));
    this.blocks.set(article.blocks
      .slice()
      .sort((left: NewsArticleBlock, right: NewsArticleBlock) => left.sortOrder - right.sortOrder)
      .map((block: NewsArticleBlock) => ({
        id: block.id,
        type: block.type,
        headingLevel: block.headingLevel ?? 2,
        text: localizedValue(block.texts),
        imageId: block.imageId ?? ''
      })));
    this.sources.set(article.sources.map((source: NewsArticleSource) => ({
      title: source.title,
      publisher: source.publisher,
      url: source.url,
      publishedAt: source.publishedAtUtc ? toLocalInputValue(source.publishedAtUtc) : ''
    })));
  }

  private buildRequest(): NewsArticleUpsertRequest {
    const original: NewsArticle | null = this.original;

    return {
      category: this.category(),
      slugs: replaceLocalized(original?.slugs ?? [], this.slugFr()),
      titles: replaceLocalized(original?.titles ?? [], this.titleFr()),
      standfirsts: replaceLocalized(original?.standfirsts ?? [], this.standfirstFr()),
      metaDescriptions: replaceLocalized(original?.metaDescriptions ?? [], this.metaFr()),
      blocks: this.blocks().map((block: EditorBlock, index: number): NewsArticleBlock => {
        // Le bloc est retrouvé par son identité, jamais par sa position :
        // supprimer un bloc ne doit pas décaler les textes localisés des
        // blocs suivants sur les identifiants de leurs voisins.
        const existing: NewsArticleBlock | undefined = block.id
          ? original?.blocks.find((candidate: NewsArticleBlock) => candidate.id === block.id)
          : undefined;
        return {
          id: existing?.id ?? '',
          type: block.type,
          sortOrder: index,
          headingLevel: block.type === 'Heading' ? block.headingLevel : null,
          texts: replaceLocalized(existing?.texts ?? [], block.text),
          imageId: block.imageId.trim() || null
        };
      }),
      authorName: this.authorName().trim(),
      authorId: original?.authorId ?? null,
      eventDateUtc: new Date(this.eventDate()).toISOString(),
      place: this.placeName().trim() || this.placeCity().trim() || this.placeCountry().trim()
        ? { name: this.placeName().trim(), city: this.placeCity().trim(), country: this.placeCountry().trim() }
        : null,
      sources: this.sources()
        .filter((source: EditorSource) => source.title.trim().length > 0 && source.url.trim().length > 0)
        .map((source: EditorSource): NewsArticleSource => ({
          title: source.title.trim(),
          publisher: source.publisher.trim(),
          url: source.url.trim(),
          publishedAtUtc: source.publishedAt ? new Date(source.publishedAt).toISOString() : null
        })),
      heroImageId: this.heroImageId().trim() || null,
      heroImageCredit: this.heroImageCredit().trim() || null,
      heroImageIsIllustration: this.heroIsIllustration(),
      linkedParkIds: splitIds(this.linkedParkIds()),
      linkedParkItemIds: splitIds(this.linkedParkItemIds())
    };
  }
}

function localizedValue(values: LocalizedItem<string>[]): string {
  return values.find((entry: LocalizedItem<string>) => entry.languageCode === SOURCE_LANGUAGE)?.value ?? '';
}

function replaceLocalized(values: LocalizedItem<string>[], frValue: string): LocalizedItem<string>[] {
  const others: LocalizedItem<string>[] = values.filter((entry: LocalizedItem<string>) => entry.languageCode !== SOURCE_LANGUAGE);
  return frValue.trim().length > 0
    ? [...others, { languageCode: SOURCE_LANGUAGE, value: frValue }]
    : others;
}

function splitIds(value: string): string[] {
  return value.split(',').map((part: string) => part.trim()).filter((part: string) => part.length > 0);
}

function toLocalInputValue(iso: string): string {
  const date: Date = new Date(iso);
  if (Number.isNaN(date.getTime())) {
    return '';
  }

  const pad = (part: number): string => String(part).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}
