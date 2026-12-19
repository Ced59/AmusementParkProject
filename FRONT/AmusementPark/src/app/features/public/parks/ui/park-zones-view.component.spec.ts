import { signal } from '@angular/core';
import { TranslateService } from '@ngx-translate/core';

import { ScreenState } from '@shared/models/contracts/screen-state.model';
import { ParkZoneOverviewCardViewModel, ParkZonesPageViewModel } from '../models/park-zone-page.model';
import { ParkZonesViewComponent } from './park-zones-view.component';

function createZone(name: string, description: string | null): ParkZoneOverviewCardViewModel {
  return {
    id: name,
    name,
    slug: name,
    description,
    imageUrl: null,
    imageSrcSet: null,
    totalItems: 4,
    typeHighlights: [],
    zoneLink: null,
    itemsLink: null,
    itemsQueryParams: null
  };
}

function createComponent(zones: ParkZoneOverviewCardViewModel[]): ParkZonesViewComponent {
  const translateStub = { currentLang: 'fr', defaultLang: 'en' } as unknown as TranslateService;
  const component = new ParkZonesViewComponent(translateStub);
  const page: ParkZonesPageViewModel = {
    parkName: 'Europa-Park',
    parkStatus: 'Operating',
    parkLink: null,
    itemsLink: null,
    zoneCount: zones.length,
    indexableZoneCount: zones.length,
    indexableZoneCountByLanguage: {},
    totalItems: zones.length * 4,
    zones
  };

  component.state = signal<ScreenState<unknown, string>>({ kind: 'ready' } as ScreenState<unknown, string>);
  component.page = signal<ParkZonesPageViewModel | null>(page);
  return component;
}

interface FilterProbe {
  filteredZones(): ParkZoneOverviewCardViewModel[];
  hasActiveSearch(): boolean;
}

describe('ParkZonesViewComponent zone search', () => {
  it('returns every zone when the search is empty', () => {
    const component = createComponent([createZone('France', null), createZone('Italie', null)]);

    expect((component as unknown as FilterProbe).filteredZones()).toHaveLength(2);
    expect((component as unknown as FilterProbe).hasActiveSearch()).toBe(false);
  });

  it('filters zones by name, case-insensitively', () => {
    const component = createComponent([createZone('France', null), createZone('Italie', null)]);

    component.onSearchInput({ target: { value: 'ital' } } as unknown as Event);

    const filtered: ParkZoneOverviewCardViewModel[] = (component as unknown as FilterProbe).filteredZones();
    expect(filtered).toHaveLength(1);
    expect(filtered[0].name).toBe('Italie');
  });

  it('filters zones by description text without matching html tags', () => {
    const component = createComponent([
      createZone('France', '<p>Un quartier au bord de la Seine.</p>'),
      createZone('Grèce', '<p>Temples antiques.</p>')
    ]);

    component.onSearchInput({ target: { value: 'seine' } } as unknown as Event);
    let filtered: ParkZoneOverviewCardViewModel[] = (component as unknown as FilterProbe).filteredZones();
    expect(filtered).toHaveLength(1);
    expect(filtered[0].name).toBe('France');

    component.onSearchInput({ target: { value: '<p>' } } as unknown as Event);
    filtered = (component as unknown as FilterProbe).filteredZones();
    expect(filtered).toHaveLength(0);
  });

  it('restores every zone when the search is cleared', () => {
    const component = createComponent([createZone('France', null), createZone('Italie', null)]);

    component.onSearchInput({ target: { value: 'ital' } } as unknown as Event);
    component.onSearchCleared();

    expect((component as unknown as FilterProbe).filteredZones()).toHaveLength(2);
  });
});
