import { ImageDto } from '@app/models/images/image-dto';
import { Park } from '@app/models/parks/park';
import { ParkItem } from '@app/models/parks/park-item';
import { StandaloneAttraction } from '@app/models/standalone-attractions/standalone-attraction';
import { PaginationContract } from '@shared/models/contracts';
import {
  HistoryArticleBlock,
  HistoryArticleContent,
  HistoryEntityType,
  HistoryEvent,
  HistorySourceReference
} from '@app/models/history/history.models';

export interface HistoryTimelinePageViewModel {
  entityType: HistoryEntityType | string;
  title: string;
  subtitle: string;
  ownerName: string;
  park: Park | null;
  parkItem: ParkItem | null;
  standaloneAttraction?: StandaloneAttraction | null;
  includedParkItems: ParkItem[];
  showParkItemControls: boolean;
  events: HistoryTimelineEventViewModel[];
  pagination: PaginationContract | null;
  pageRanges: HistoryTimelinePageRangeViewModel[];
  yearStart: number;
  yearEnd: number;
  hasDecisionSnapshots?: boolean;
  summaryLengthsByLanguage?: Record<string, number>;
}

export interface HistoryTimelinePageRangeViewModel {
  page: number;
  label: string;
  startYear: number;
  endYear: number;
  eventCount: number;
  isCurrent: boolean;
}

export interface HistoryTimelineEventViewModel {
  id: string;
  key: string;
  title: string;
  summary: string;
  dateLabel: string;
  year: number;
  month: number | null;
  day: number | null;
  eventType: string;
  eventTypeLabel: string;
  entityType: HistoryEntityType | string;
  isMajor: boolean;
  ownerName: string;
  contextParkName: string | null;
  parkItemName: string | null;
  mainImageId: string | null;
  mainImage: ImageDto | null;
  articleLink: string[] | null;
  sourceCount: number;
  positionPercent: number;
  isFirstInYear: boolean;
  isDecisionEligible?: boolean;
}

export interface HistoryArticlePageViewModel {
  title: string;
  subtitle: string;
  summary: string;
  dateLabel: string;
  eventTypeLabel: string;
  ownerName: string;
  park: Park | null;
  parkItem: ParkItem | null;
  contextPark: Park | null;
  standaloneAttraction?: StandaloneAttraction | null;
  mainImageId: string | null;
  mainImage: ImageDto | null;
  blocks: HistoryArticleBlockViewModel[];
  sources: HistorySourceReference[];
  timelineLink: string[] | null;
  canonicalPath: string | null;
  event: HistoryEvent;
  article: HistoryArticleContent;
}

export interface HistoryArticleBlockViewModel {
  id: string;
  type: string;
  sortOrder: number;
  headingLevel: number;
  text: string;
  imageId: string | null;
  imageIds: string[];
  caption: string;
  source: HistoryArticleBlock;
}
