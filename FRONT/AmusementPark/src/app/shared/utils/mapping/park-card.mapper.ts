import { Park } from '@app/models/parks/park';
import { ParkCategoryCount } from '@app/models/parks/park-category-count';
import { ParkItemCategory } from '@app/models/parks/park-item-category';
import { ParkCardMetricModel, ParkCardModel } from '@shared/models/parks/park-card.model';
import { CountryDisplayService } from '@shared/services/countries/country-display.service';
import { NaturalTextTruncatorService } from '@shared/services/text/natural-text-truncator.service';
import { normalizeTranslationSegment } from '@shared/utils/display/display-label.helpers';
import { buildParkAddressLine, buildParkLocationLine } from '@shared/utils/display/park-presentation.helpers';
import { resolveLocalizedCountryName } from '@shared/utils/display/country-display.helpers';
import { resolveLocalizedValue, stripHtml } from '@shared/utils/localization';
import { getParkStatusPresentation, ParkStatusPresentation } from '@shared/utils/parks/park-status.presentation';

const PARK_CARD_DESCRIPTION_MAX_LENGTH = 140;

export function mapParkToCardModel(
  park: Park,
  currentLanguage: string,
  countryDisplayService: CountryDisplayService | null = null,
  textTruncator: NaturalTextTruncatorService | null = null
): ParkCardModel {
  const shortDescription: string | null = park.shortDescriptions !== undefined
    ? resolveLocalizedValue(park.shortDescriptions, currentLanguage) ?? null
    : buildShortDescription(
    resolveLocalizedValue(park.descriptions, currentLanguage) ?? null,
    textTruncator
  );
  const hasCoordinates: boolean = Number.isFinite(park.latitude) && Number.isFinite(park.longitude);
  const countryName: string | null = countryDisplayService?.resolveLocalizedCountryName(park.countryCode, currentLanguage)
    ?? resolveLocalizedCountryName(park.countryCode, currentLanguage);
  const statusPresentation: ParkStatusPresentation = getParkStatusPresentation(park.status);

  return {
    id: park.id ?? null,
    name: park.name?.trim() ?? '',
    countryCode: park.countryCode?.trim() ?? null,
    city: park.city?.trim() ?? null,
    status: statusPresentation.status,
    statusLabelKey: statusPresentation.showOnCard ? statusPresentation.labelKey : null,
    statusIconClass: statusPresentation.showOnCard ? statusPresentation.iconClass : null,
    statusTone: statusPresentation.tone,
    latitude: hasCoordinates ? park.latitude : null,
    longitude: hasCoordinates ? park.longitude : null,
    logoImageId: park.currentLogoImageId?.trim() ?? null,
    photoImageId: park.photoImageId?.trim() || null,
    websiteUrl: park.webSiteUrl?.trim() ?? null,
    locationLine: buildParkLocationLine(park, countryName),
    addressLine: buildParkAddressLine(park),
    coordinatesLine: hasCoordinates ? `${park.latitude.toFixed(3)}, ${park.longitude.toFixed(3)}` : null,
    shortDescription,
    metrics: buildCardMetrics(park.countsByCategory),
    isClosedDefinitively: statusPresentation.status === 'ClosedDefinitively',
    isOpenToVisitors: statusPresentation.isOpenToVisitors
  };
}

// Category counters shown on the card, in the same spirit as the home
// featured cards: a counter only exists when the park really has items
// in that category — an absent count or a zero is omitted, never shown.
const PARK_CARD_METRIC_CATEGORY_ORDER: readonly ParkItemCategory[] = [
  'Attraction',
  'Restaurant',
  'Service',
  'Hotel',
  'Show',
  'Shop',
  'Animal',
  'Transport',
  'Other'
];

function buildCardMetrics(countsByCategory: ParkCategoryCount[] | null | undefined): ParkCardMetricModel[] {
  return (countsByCategory ?? [])
    .filter((entry: ParkCategoryCount) => Number.isFinite(entry.count) && entry.count > 0)
    .sort((left: ParkCategoryCount, right: ParkCategoryCount) =>
      PARK_CARD_METRIC_CATEGORY_ORDER.indexOf(left.category) - PARK_CARD_METRIC_CATEGORY_ORDER.indexOf(right.category))
    .map((entry: ParkCategoryCount) => ({
      category: entry.category,
      count: entry.count,
      labelKey: `home.counts.${normalizeTranslationSegment(entry.category, 'other')}`
    }));
}

function buildShortDescription(value: string | null, textTruncator: NaturalTextTruncatorService | null): string | null {
  const plainText: string = stripHtml(value);

  if (!plainText) {
    return null;
  }

  if (textTruncator) {
    return textTruncator.truncate(plainText, { maxLength: PARK_CARD_DESCRIPTION_MAX_LENGTH, ellipsis: '...' });
  }

  if (plainText.length <= PARK_CARD_DESCRIPTION_MAX_LENGTH) {
    return plainText;
  }

  return `${plainText.slice(0, PARK_CARD_DESCRIPTION_MAX_LENGTH - 3).trimEnd()}...`;
}
