import { ComponentFixture, TestBed } from '@angular/core/testing';
import { TranslateService } from '@ngx-translate/core';

import { COMMON_TEST_IMPORTS, provideCommonTestDependencies } from '@app/testing/common-test-providers';
import {
  ParkItemsMapMarkerViewModel,
  ParkItemsMapViewModel
} from '../models/park-items-map-view.model';
import { ParkItemsMapSectionComponent } from './park-items-map-section.component';

describe('ParkItemsMapSectionComponent', () => {
  let fixture: ComponentFixture<ParkItemsMapSectionComponent>;
  let component: ParkItemsMapSectionComponent;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [...COMMON_TEST_IMPORTS, ParkItemsMapSectionComponent],
      providers: [...provideCommonTestDependencies()]
    }).compileComponents();

    const translateService: TranslateService = TestBed.inject(TranslateService);
    translateService.setDefaultLang('fr');
    translateService.setTranslation('fr', {
      parks: {
        map: { navigate: 'Itinéraire', openDetail: 'Voir la fiche' },
        detail: {
          itemsMap: {
            badge: 'Points d’intérêt du parc',
            title: 'Carte des points d’intérêt du parc',
            subtitle: 'Sous-titre',
            categoriesTitle: 'Catégories',
            emptyTitle: 'Aucun point d’intérêt géolocalisé',
            emptyMessage: 'Aucun point d’intérêt géolocalisé ne correspond actuellement aux filtres sélectionnés.',
            noGeolocatedMessage: 'Aucun point d’intérêt de ce parc n’est géolocalisé pour le moment.'
          }
        }
      },
      parkItems: { filters: { allZones: 'Toutes les zones', allCategories: 'Toutes les catégories' } }
    });
    translateService.use('fr');

    fixture = TestBed.createComponent(ParkItemsMapSectionComponent);
    component = fixture.componentInstance;
  });

  function createMarker(category: string): ParkItemsMapMarkerViewModel {
    return {
      id: 'marker-1',
      itemId: 'item-1',
      itemName: 'Grande Roue',
      lat: 48.1,
      lng: 2.1,
      title: 'Grande Roue',
      subtitle: category,
      category,
      zoneId: null
    };
  }

  function createMap(markers: ParkItemsMapMarkerViewModel[]): ParkItemsMapViewModel {
    return {
      parkId: 'park-1',
      parkName: 'Example Park',
      language: 'fr',
      isOpenToVisitors: true,
      center: [48.1, 2.1],
      markers,
      unlocatedItems: [],
      categoryFilters: markers.length > 0
        ? [{ key: 'Attraction', labelKey: null, labelText: 'Attractions', iconClass: 'pi pi-star', count: markers.length }]
        : [],
      zoneFilters: [],
      hasItemMarkers: markers.length > 0
    };
  }

  it('shows a compact note instead of the map slot when the park has no geolocated point of interest', () => {
    component.map = createMap([]);
    fixture.detectChanges();

    const host: HTMLElement = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('app-ui-map-slot')).toBeNull();
    expect(host.querySelector('app-leaflet-map')).toBeNull();

    const emptyState: HTMLElement | null = host.querySelector('app-empty-state');
    expect(emptyState).not.toBeNull();
    expect(emptyState?.textContent).toContain('Aucun point d’intérêt géolocalisé');
    expect(emptyState?.textContent).toContain('n’est géolocalisé pour le moment');
  });

  it('keeps the full-height map when markers are visible', () => {
    component.map = createMap([createMarker('Attraction')]);
    fixture.detectChanges();

    const host: HTMLElement = fixture.nativeElement as HTMLElement;
    const slot: HTMLElement | null = host.querySelector('.app-map-slot');
    expect(slot).not.toBeNull();
    expect(slot?.style.minHeight).toBe('28rem');
    expect(host.querySelector('app-empty-state')).toBeNull();
  });

  it('shrinks the slot to a proportionate placeholder when the filters hide every marker', () => {
    const map: ParkItemsMapViewModel = createMap([createMarker('Attraction')]);
    map.categoryFilters = [
      { key: 'Attraction', labelKey: null, labelText: 'Attractions', iconClass: 'pi pi-star', count: 1 },
      { key: 'Restaurant', labelKey: null, labelText: 'Restaurants', iconClass: 'pi pi-shopping-cart', count: 0 }
    ];
    component.map = map;
    fixture.detectChanges();

    const host: HTMLElement = fixture.nativeElement as HTMLElement;
    const categoryButtons: NodeListOf<HTMLButtonElement> = host.querySelectorAll('.park-items-map__category-button');
    expect(categoryButtons.length).toBe(3);
    categoryButtons[2].click();
    fixture.detectChanges();

    const slot: HTMLElement | null = host.querySelector('.app-map-slot');
    expect(slot).not.toBeNull();
    expect(slot?.style.minHeight).toBe('12rem');
    expect(host.querySelector('.app-map-slot__placeholder')?.textContent)
      .toContain('aux filtres sélectionnés');
    expect(host.querySelector('app-empty-state')).toBeNull();
  });
});
