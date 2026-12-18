import { MapMarker } from '@app/models/map/map-marker';
import { ImageCategory } from '@app/models/images/image-category';
import { RatingSummary } from '@app/models/ratings/rating.models';
import { UiPhotoCarouselImage } from '@ui/media';
import { ParkItemCardViewModel } from './park-item-card.model';
import { ParkStatus } from '@app/models/parks/park-status';
import { ParkItemCategory } from '@app/models/parks/park-item-category';
import { ParkItemType } from '@app/models/parks/park-item-type';
import { AdminReviewStatus } from '@app/models/admin/admin-review-status';

export interface ParkItemDetailRowViewModel {
  labelKey: string;
  value: string;
  valueKey?: string | null;
  iconClass?: string | null;
  isTextualValue?: boolean;
  routerLink?: string[] | null;
  queryParams?: Record<string, string> | null;
}

export interface ParkItemDetailNavigationLinkViewModel {
  routerLink: string[];
  queryParams?: Record<string, string> | null;
}

export interface ParkItemDetailSiblingNavigationItemViewModel {
  name: string;
  routerLink: string[];
}

export interface ParkItemDetailSiblingNavigationViewModel {
  currentPosition: number;
  totalItems: number;
  remainingItems: number;
  previous: ParkItemDetailSiblingNavigationItemViewModel | null;
  next: ParkItemDetailSiblingNavigationItemViewModel | null;
}

export interface ParkItemDetailSpecGroupViewModel {
  titleKey: string;
  iconClass: string;
  rows: ParkItemDetailRowViewModel[];
}

export interface ParkItemLocationPointViewModel {
  id: string;
  labelKey: string;
  iconClass: string;
  latitude: number;
  longitude: number;
  coordinatesLabel: string;
  isGeneralFallback: boolean;
}

export interface ParkItemPhotoCategoryOptionViewModel {
  key: string;
  labelKey: string;
  count: number;
}

export interface ParkItemPhotoViewModel extends UiPhotoCarouselImage {
  category: ImageCategory;
}

export interface ParkItemAccessConditionMetricViewModel {
  labelKey: string;
  value: string;
  helperKey: string | null;
  iconClass: string;
}

export interface ParkItemAccessConditionViewModel {
  title: string | null;
  titleKey: string;
  description: string | null;
  rows: ParkItemDetailRowViewModel[];
  metrics: ParkItemAccessConditionMetricViewModel[];
  kind: 'height' | 'restriction' | 'default';
  iconClass: string;
  tone: string;
}

/**
 * Signaux bruts du seuil de valeur SEO, calcules depuis l'element brut et
 * ses photos. La description affichee (resolue avec fallback) ne permet pas
 * d'evaluer le seuil par langue exacte, d'ou les longueurs par langue.
 */
export interface ParkItemDetailSeoSignalsViewModel {
  type: ParkItemType;
  /** Éligibilité domaine fournie par l'API (`ParkItem.isPublishable`). */
  isPublishable: boolean;
  hasPhoto: boolean;
  hasTechnicalCharacteristics: boolean;
  descriptionLengthByLanguage: Record<string, number>;
  status: string | null;
  adminReviewStatus: AdminReviewStatus | null;
}

export interface ParkItemDetailViewModel {
  id: string | null;
  parkId: string | null;
  name: string;
  categoryLabelKey: string;
  category: ParkItemCategory;
  typeLabelKey: string;
  typeIconClass: string;
  typeTone: string;
  canLogRide: boolean;
  parkName: string | null;
  parkStatus: ParkStatus;
  homeLink: string[];
  parkLink: string[] | null;
  itemsLink: string[] | null;
  imagesLink: string[] | null;
  videosLink: string[] | null;
  historyLink: string[] | null;
  commentsLink: string[] | null;
  siblingNavigation: ParkItemDetailSiblingNavigationViewModel | null;
  categoryNavigation: ParkItemDetailNavigationLinkViewModel | null;
  typeNavigation: ParkItemDetailNavigationLinkViewModel | null;
  subtypeNavigation: ParkItemDetailNavigationLinkViewModel | null;
  zoneNavigation: ParkItemDetailNavigationLinkViewModel | null;
  description: string | null;
  rating: RatingSummary | null;
  ratingContextHintKey: string | null;
  manufacturerName: string | null;
  modelName: string | null;
  status: string | null;
  zoneName: string | null;
  subtype: string | null;
  spotlightRows: ParkItemDetailRowViewModel[];
  summaryRows: ParkItemDetailRowViewModel[];
  specGroups: ParkItemDetailSpecGroupViewModel[];
  heroPhoto: ParkItemPhotoViewModel | null;
  accessConditions: ParkItemAccessConditionViewModel[];
  locationPoints: ParkItemLocationPointViewModel[];
  mapMarkers: MapMarker[];
  mapCenter: [number, number];
  mapZoom: number;
  hasPreciseLocations: boolean;
  relatedItems: ParkItemCardViewModel[];
  seoSignals: ParkItemDetailSeoSignalsViewModel;
}
