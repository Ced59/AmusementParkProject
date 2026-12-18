import { LocalizedItem } from '../shared/localized-item';
import { AttractionDetails } from './attraction-details';
import { AttractionLocations } from './attraction-locations';
import { AdminReviewStatus } from '@app/models/admin/admin-review-status';
import { ParkItemCategory } from './park-item-category';
import { ParkItemType } from './park-item-type';
import { RatingSummary } from '@app/models/ratings/rating.models';

export interface ParkItem {
  id?: string;
  parkId: string;
  zoneId?: string | null;
  name: string;
  category: ParkItemCategory;
  type: ParkItemType;
  subtype?: string | null;
  latitude: number | null;
  longitude: number | null;
  descriptions?: LocalizedItem<string>[];
  attractionDetails?: AttractionDetails | null;
  attractionLocations?: AttractionLocations | null;
  isVisible?: boolean;
  /**
   * Éligibilité de publication calculée par le domaine côté API
   * (`ParkItem.EvaluateContentQuality().IsPublishable`), fournie dans le
   * contrat public. Le front ne la recalcule jamais : champ absent ou
   * `false` = non éligible (noindex, hors sitemap).
   */
  isPublishable?: boolean;
  adminReviewStatus?: AdminReviewStatus;
  rating?: RatingSummary | null;
  mainImageId?: string | null;
}
