import { ParkItemCategory } from '@app/models/parks/park-item-category';
import { ParkStatus } from '@app/models/parks/park-status';
import { UiPrimitiveTone } from '@ui/primitives/models/ui-primitive-variant.model';

export interface ParkCardMetricModel {
  category: ParkItemCategory;
  count: number;
  labelKey: string;
}

export interface ParkCardModel {
  id: string | null;
  name: string;
  countryCode: string | null;
  city: string | null;
  status: ParkStatus;
  statusLabelKey: string | null;
  statusIconClass: string | null;
  statusTone: UiPrimitiveTone;
  latitude: number | null;
  longitude: number | null;
  logoImageId: string | null;
  photoImageId?: string | null;
  websiteUrl: string | null;
  locationLine: string | null;
  addressLine: string | null;
  coordinatesLine: string | null;
  distanceLine?: string | null;
  travelDurationLine?: string | null;
  shortDescription: string | null;
  metrics: ParkCardMetricModel[];
  isClosedDefinitively: boolean;
  isOpenToVisitors: boolean;
}
