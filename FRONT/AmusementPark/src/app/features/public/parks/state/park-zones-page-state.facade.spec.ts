import { TestBed } from '@angular/core/testing';
import { Observable, of } from 'rxjs';

import { Park } from '@app/models/parks/park';
import { ParkDetailSummary } from '@app/models/parks/park-detail-summary';
import { ParkExplorer } from '@app/models/parks/park-explorer';
import { ParkItem } from '@app/models/parks/park-item';
import { ParkMapItems } from '@app/models/parks/park-map-items';
import { ParkZone } from '@app/models/parks/park-zone';
import { PagedResult, DEFAULT_PAGINATION } from '@shared/models/contracts';
import { ParkZonesPageStateFacade } from './park-zones-page-state.facade';
import {
  PARK_ZONES_PAGE_STATE_IMAGES_API_SERVICE_PORT,
  PARK_ZONES_PAGE_STATE_PARK_ITEMS_API_SERVICE_PORT,
  PARK_ZONES_PAGE_STATE_PARK_ZONES_API_SERVICE_PORT,
  PARK_ZONES_PAGE_STATE_PARKS_API_SERVICE_PORT,
  ParkZonesPageStateImagesApiServicePort,
  ParkZonesPageStateParkItemsApiServicePort,
  ParkZonesPageStateParkZonesApiServicePort,
  ParkZonesPageStateParksApiServicePort
} from './park-zones-page-state-data.ports';

const park: Park = {
  id: 'park-1',
  name: 'Europa-Park',
  countryCode: 'DE',
  latitude: 48.26,
  longitude: 7.72,
  isVisible: true,
  status: 'Operating'
};

const summary: ParkDetailSummary = {
  park,
  mainImage: null,
  references: {},
  stats: {
    totalItems: 3,
    zoneCount: 2,
    attractionCount: 3,
    restaurantCount: 0,
    showCount: 0,
    shopCount: 0,
    hotelCount: 0,
    countsByCategory: {}
  }
};

function createExplorer(zones: ParkZone[]): ParkExplorer {
  return {
    parkId: park.id!,
    hasZones: zones.length > 0,
    overview: { name: 'Overview', isVirtual: true, totalItems: 3, countsByCategory: [], countsByType: [] },
    zones: zones.map((zone: ParkZone) => ({
      id: zone.id,
      name: zone.name ?? '',
      isVirtual: false,
      totalItems: 1,
      countsByCategory: [],
      countsByType: [{ key: 'RollerCoaster', count: 1 }]
    }))
  };
}

const mapItems: ParkMapItems = { park, items: [], unlocatedItems: [], zones: [] };

function createFacade(zones: ParkZone[], items: ParkItem[]): ParkZonesPageStateFacade {
  const parksPort: ParkZonesPageStateParksApiServicePort = {
    getParkDetailSummary: (): Observable<ParkDetailSummary> => of(summary),
    getParkExplorer: (): Observable<ParkExplorer> => of(createExplorer(zones)),
    getParkMapItems: (): Observable<ParkMapItems> => of(mapItems)
  };
  const zonesPort: ParkZonesPageStateParkZonesApiServicePort = {
    getParkZonesByParkId: (): Observable<ParkZone[]> => of(zones)
  };
  const itemsPort: ParkZonesPageStateParkItemsApiServicePort = {
    getParkItemsByParkIdPage: (): Observable<PagedResult<ParkItem>> => of({ items, pagination: { ...DEFAULT_PAGINATION, totalItems: items.length } })
  };
  const imagesPort: ParkZonesPageStateImagesApiServicePort = {
    buildImageUrl: (imageId: string, options?: { width?: number }): string => `https://images.test/${imageId}?width=${options?.width ?? 0}`,
    buildImageSrcSet: (imageId: string, widths: number[]): string => widths.map((width: number) => `https://images.test/${imageId}?width=${width} ${width}w`).join(', ')
  };

  TestBed.configureTestingModule({
    providers: [
      ParkZonesPageStateFacade,
      { provide: PARK_ZONES_PAGE_STATE_PARKS_API_SERVICE_PORT, useValue: parksPort },
      { provide: PARK_ZONES_PAGE_STATE_PARK_ZONES_API_SERVICE_PORT, useValue: zonesPort },
      { provide: PARK_ZONES_PAGE_STATE_PARK_ITEMS_API_SERVICE_PORT, useValue: itemsPort },
      { provide: PARK_ZONES_PAGE_STATE_IMAGES_API_SERVICE_PORT, useValue: imagesPort }
    ]
  });

  return TestBed.inject(ParkZonesPageStateFacade);
}

describe('ParkZonesPageStateFacade', () => {
  it('builds zone card image urls from the zone photo image id', () => {
    const zones: ParkZone[] = [
      { id: 'zone-1', parkId: 'park-1', name: 'France', photoImageId: 'image-zone-1', isVisible: true, sortOrder: 0 },
      { id: 'zone-2', parkId: 'park-1', name: 'Italie', photoImageId: null, isVisible: true, sortOrder: 1 }
    ];
    const facade: ParkZonesPageStateFacade = createFacade(zones, []);

    facade.loadData('park-1', 'fr');

    const page = facade.zonesPage();
    expect(page).not.toBeNull();
    expect(page!.zoneCount).toBe(2);
    expect(page!.zones[0].imageUrl).toBe('https://images.test/image-zone-1?width=640');
    expect(page!.zones[0].imageSrcSet).toContain('800w');
    expect(page!.zones[1].imageUrl).toBeNull();
    expect(page!.zones[1].imageSrcSet).toBeNull();
  });

  it('keeps counters at zero and no zone card when the park has no zone', () => {
    const facade: ParkZonesPageStateFacade = createFacade([], []);

    facade.loadData('park-1', 'fr');

    const page = facade.zonesPage();
    expect(page).not.toBeNull();
    expect(page!.zoneCount).toBe(0);
    expect(page!.totalItems).toBe(0);
    expect(page!.zones).toEqual([]);
  });

  it('passes item photo urls to zone item cards and the zone hero image', () => {
    const zones: ParkZone[] = [
      { id: 'zone-1', parkId: 'park-1', name: 'France', photoImageId: 'image-zone-1', isVisible: true, sortOrder: 0 }
    ];
    const items: ParkItem[] = [
      {
        id: 'item-1',
        parkId: 'park-1',
        zoneId: 'zone-1',
        name: 'Silver Star',
        category: 'Attraction',
        type: 'RollerCoaster',
        mainImageId: 'image-item-1',
        descriptions: [],
        latitude: 48.26,
        longitude: 7.72,
        isVisible: true
      } as ParkItem
    ];
    const facade: ParkZonesPageStateFacade = createFacade(zones, items);

    facade.loadData('park-1', 'fr');
    facade.setSelectedZone('zone-1');

    const zonePage = facade.zonePage();
    expect(zonePage).not.toBeNull();
    expect(zonePage!.zoneImageUrl).toBe('https://images.test/image-zone-1?width=640');
    expect(zonePage!.items).toHaveLength(1);
    expect(zonePage!.items[0].imageUrl).toBe('https://images.test/image-item-1?width=640');
    expect(zonePage!.items[0].imageSrcSet).toContain('480w');
  });
});
