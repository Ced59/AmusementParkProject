import { ImageDto } from '@app/models/images/image-dto';
import { Park } from '@app/models/parks/park';
import { ParkItem } from '@app/models/parks/park-item';
import { ParkItemSiblingNavigation } from '@app/models/parks/park-item-sibling-navigation';
import { TechnicalPage } from '@app/models/technical-pages/technical-page';
import { MeasurementSystem, DEFAULT_MEASUREMENT_SYSTEM } from '@shared/models/measurements/measurement-system.model';
import { MeasurementConversionService } from '@shared/services/measurements/measurement-conversion.service';
import { NaturalTextTruncatorService } from '@shared/services/text/natural-text-truncator.service';
import {
  getParkItemCategoryTranslationKey,
  getParkItemTypeTranslationKey,
  resolveParkItemRichDescription
} from '@shared/utils/display/park-item-presentation.helpers';
import {
  ParkItemDetailRowViewModel,
  ParkItemDetailSpecGroupViewModel,
  ParkItemDetailViewModel,
  ParkItemLocationPointViewModel,
  ParkItemPhotoViewModel
} from '../models/park-item-detail-view.model';
import { buildAccessConditions } from './park-item-detail-access.mapper';
import { trimOrNull } from './park-item-detail-formatters';
import { buildLocationPoints, buildMapMarkers, resolveMapCenter } from './park-item-detail-location.mapper';
import {
  buildCategoryNavigation,
  buildCommentsLink,
  buildHistoryLink,
  buildImagesLink,
  buildItemsLink,
  buildParkLink,
  buildSearchNavigation,
  buildSiblingNavigation,
  buildTypeNavigation,
  buildVideosLink,
  buildZoneNavigation
} from './park-item-detail-navigation.mapper';
import { buildPhotos } from './park-item-detail-photos.mapper';
import { resolveParkItemTypeIconClass, resolveParkItemTypeTone } from './park-item-detail-presentation.mapper';
import { resolveParkItemRatingContextHintKey } from '@features/public/ratings/utils/rating-lifecycle.helpers';
import {
  hasParkItemTechnicalCharacteristics,
  measureParkItemDescriptionLengths
} from '@core/seo/seo-page-value-policy';
import { ParkItemDetailSeoSignalsViewModel } from '../models/park-item-detail-view.model';
import { buildRelatedItems } from './park-item-detail-related.mapper';
import { canLogParkItemRide } from './park-item-passport-ride.mapper';
import {
  buildExperienceRows,
  buildPerformanceRows,
  buildSpecGroups,
  buildSpotlightRows,
  buildSummaryRows,
  buildTechnicalRows
} from './park-item-detail-rows.mapper';

export function mapParkItemToDetailViewModel(
  item: ParkItem | null,
  park: Park | null,
  manufacturerName: string | null,
  zoneName: string | null,
  currentLanguage: string,
  relatedItems: ParkItem[] = [],
  siblingNavigation: ParkItemSiblingNavigation | null = null,
  photos: ImageDto[] = [],
  textTruncator: NaturalTextTruncatorService | null = null,
  measurementSystem: MeasurementSystem = DEFAULT_MEASUREMENT_SYSTEM,
  measurementConversionService: MeasurementConversionService = new MeasurementConversionService(),
  hasVideos: boolean = false,
  technicalPages: TechnicalPage[] = [],
  hasHistory: boolean = false
): ParkItemDetailViewModel | null {
  if (!item) {
    return null;
  }

  const technicalRows: ParkItemDetailRowViewModel[] = buildTechnicalRows(item, manufacturerName, currentLanguage, technicalPages);
  const performanceRows: ParkItemDetailRowViewModel[] = buildPerformanceRows(
    item,
    currentLanguage,
    measurementSystem,
    measurementConversionService
  );
  const experienceRows: ParkItemDetailRowViewModel[] = buildExperienceRows(item, currentLanguage);
  const locationPoints: ParkItemLocationPointViewModel[] = buildLocationPoints(item, currentLanguage);
  const specGroups: ParkItemDetailSpecGroupViewModel[] = buildSpecGroups(technicalRows, performanceRows, experienceRows);
  if (locationPoints.length === 0) {
    specGroups.push(buildNoGeolocationSpecGroup());
  }

  const hasPreciseLocations: boolean = locationPoints.some((point: ParkItemLocationPointViewModel) => !point.isGeneralFallback);
  const galleryPhotos: ParkItemPhotoViewModel[] = buildPhotos(photos, []);
  const heroPhoto: ParkItemPhotoViewModel | null = galleryPhotos.find((photo: ParkItemPhotoViewModel) => photo.isCurrent) ?? galleryPhotos[0] ?? null;
  const itemsLink: string[] | null = buildItemsLink(park, currentLanguage);
  const parkLink: string[] | null = buildParkLink(park, currentLanguage);
  const imagesLink: string[] | null = heroPhoto ? buildImagesLink(park, item, currentLanguage) : null;
  const videosLink: string[] | null = hasVideos ? buildVideosLink(park, item, currentLanguage) : null;
  const historyLink: string[] | null = hasHistory ? buildHistoryLink(park, item, currentLanguage) : null;
  const commentsLink: string[] | null = buildCommentsLink(park, item, currentLanguage);

  return {
    id: item.id ?? null,
    parkId: item.parkId ?? park?.id ?? null,
    name: item.name?.trim() ?? '',
    category: item.category,
    categoryLabelKey: getParkItemCategoryTranslationKey(item.category),
    typeLabelKey: getParkItemTypeTranslationKey(item.type),
    typeIconClass: resolveParkItemTypeIconClass(item.type),
    typeTone: resolveParkItemTypeTone(item.type, item.category),
    canLogRide: canLogParkItemRide(item, park?.id),
    parkName: park?.name?.trim() ?? null,
    parkStatus: park?.status ?? 'Operating',
    homeLink: ['/', currentLanguage, 'home'],
    parkLink,
    itemsLink,
    imagesLink,
    videosLink,
    historyLink,
    commentsLink,
    siblingNavigation: buildSiblingNavigation(siblingNavigation, park, currentLanguage),
    categoryNavigation: buildCategoryNavigation(itemsLink, item.category),
    typeNavigation: buildTypeNavigation(itemsLink, item.type),
    subtypeNavigation: buildSearchNavigation(itemsLink, item.subtype),
    zoneNavigation: buildZoneNavigation(itemsLink, item.zoneId),
    description: resolveParkItemRichDescription(item, currentLanguage),
    rating: item.rating ?? null,
    ratingContextHintKey: resolveParkItemRatingContextHintKey(park?.status, item.attractionDetails?.status),
    manufacturerName,
    modelName: trimOrNull(item.attractionDetails?.model),
    status: trimOrNull(item.attractionDetails?.status),
    zoneName,
    subtype: trimOrNull(item.subtype),
    spotlightRows: buildSpotlightRows(item, performanceRows),
    summaryRows: buildSummaryRows(item, park, manufacturerName, zoneName, currentLanguage),
    specGroups,
    heroPhoto,
    accessConditions: buildAccessConditions(item, currentLanguage, measurementSystem, measurementConversionService),
    locationPoints,
    mapMarkers: buildMapMarkers(locationPoints, item.name),
    mapCenter: resolveMapCenter(locationPoints, item, park),
    mapZoom: locationPoints.length > 1 ? 17 : 18,
    hasPreciseLocations,
    relatedItems: buildRelatedItems(
      item,
      park,
      relatedItems,
      currentLanguage,
      zoneName,
      textTruncator,
      measurementSystem,
      measurementConversionService
    ),
    seoSignals: buildSeoSignals(item, galleryPhotos.length > 0)
  };
}

function buildSeoSignals(item: ParkItem, hasPhoto: boolean): ParkItemDetailSeoSignalsViewModel {
  return {
    type: item.type,
    isPublishable: isParkItemPublishable(item),
    hasPhoto,
    hasTechnicalCharacteristics: hasParkItemTechnicalCharacteristics(item.attractionDetails),
    descriptionLengthByLanguage: measureParkItemDescriptionLengths(item.descriptions),
    status: trimOrNull(item.attractionDetails?.status),
    adminReviewStatus: item.adminReviewStatus ?? null
  };
}

/**
 * Replique exacte de `ParkItem.EvaluateContentQuality().IsPublishable` cote
 * API : structure complete (parc, nom, categorie precise), au moins une
 * description et un type precis.
 */
function isParkItemPublishable(item: ParkItem): boolean {
  const structureComplete: boolean = !!item.parkId?.trim()
    && !!item.name?.trim()
    && item.category !== 'Other';
  const hasAnyDescription: boolean = (item.descriptions ?? []).some(
    (description): boolean => !!description.languageCode?.trim() && !!description.value?.trim()
  );
  const hasPreciseType: boolean = item.type !== 'Other' && item.type !== 'Attraction';
  return structureComplete && hasAnyDescription && hasPreciseType;
}

function buildNoGeolocationSpecGroup(): ParkItemDetailSpecGroupViewModel {
  return {
    titleKey: 'parkItems.detail.locationTitle',
    iconClass: 'pi pi-map-marker',
    rows: [{
      labelKey: 'parkItems.fields.coordinates',
      value: '',
      valueKey: 'parkItems.detail.noGeolocationMessage',
      iconClass: 'pi pi-map-marker',
      isTextualValue: true
    }]
  };
}
