import { ImageCategory } from '@app/models/images/image-category';
import { ImageDto } from '@app/models/images/image-dto';
import { ImageOwnerType } from '@app/models/images/image-owner-type';
import { ParkItem } from '@app/models/parks/park-item';
import { ParkItemDetailViewModel } from '../models/park-item-detail-view.model';
import { mapParkItemToDetailViewModel } from './park-item-detail-view.mapper';

describe('park item detail view mapper SEO signals', () => {
  it('computes raw value signals from the item and its photos', () => {
    const detail: ParkItemDetailViewModel | null = mapParkItemToDetailViewModel(
      buildItem(),
      null,
      null,
      null,
      'fr',
      [],
      null,
      [buildPhoto(true)]
    );

    expect(detail?.seoSignals).toEqual({
      type: 'RollerCoaster',
      isPublishable: true,
      hasPhoto: true,
      hasTechnicalCharacteristics: true,
      descriptionLengthByLanguage: { fr: 320, en: 5 },
      status: 'Removed',
      adminReviewStatus: 'Validated'
    });
  });

  it('ignores unpublished photos and keeps the first description per language', () => {
    const item: ParkItem = buildItem();
    item.descriptions = [
      { languageCode: 'fr', value: 'a'.repeat(120) },
      { languageCode: 'FR', value: 'b'.repeat(900) }
    ];

    const detail: ParkItemDetailViewModel | null = mapParkItemToDetailViewModel(
      item,
      null,
      null,
      null,
      'fr',
      [],
      null,
      [buildPhoto(false)]
    );

    expect(detail?.seoSignals.hasPhoto).toBe(false);
    expect(detail?.seoSignals.descriptionLengthByLanguage).toEqual({ fr: 120 });
  });

  it('consumes the API-provided publishable eligibility without recomputing it', () => {
    const item: ParkItem = buildItem();
    item.type = 'Attraction';
    item.descriptions = [];

    const detail: ParkItemDetailViewModel | null = mapParkItemToDetailViewModel(item, null, null, null, 'fr');

    expect(detail?.seoSignals.isPublishable).toBe(true);
  });

  it.each([false, undefined])('treats a %s API publishable flag as not eligible', (isPublishable: boolean | undefined) => {
    const item: ParkItem = buildItem();
    item.isPublishable = isPublishable;

    const detail: ParkItemDetailViewModel | null = mapParkItemToDetailViewModel(item, null, null, null, 'fr');

    expect(detail?.seoSignals.isPublishable).toBe(false);
  });
});

function buildItem(): ParkItem {
  return {
    id: 'item-1',
    parkId: 'park-1',
    zoneId: 'zone-1',
    name: 'Big Coaster',
    category: 'Attraction',
    type: 'RollerCoaster',
    latitude: null,
    longitude: null,
    descriptions: [
      { languageCode: 'fr', value: `<p>${'a'.repeat(320)}</p>` },
      { languageCode: 'en', value: 'short' }
    ],
    attractionDetails: {
      status: 'Removed',
      heightInMeters: 30,
      accessConditions: []
    },
    isVisible: true,
    isPublishable: true,
    adminReviewStatus: 'Validated'
  };
}

function buildPhoto(isPublished: boolean): ImageDto {
  return {
    id: 'image-1',
    category: ImageCategory.PARK_ITEM,
    ownerType: ImageOwnerType.PARK_ITEM,
    ownerId: 'item-1',
    path: 'items/image-1.jpg',
    isCurrent: true,
    isWatermarked: false,
    isPublished,
    width: 1200,
    height: 800,
    sizeInBytes: 1000,
    originalFileName: 'image-1.jpg',
    contentType: 'image/jpeg',
    geoLocation: null,
    altTexts: [],
    captions: [],
    credits: [],
    tagIds: [],
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z'
  };
}
