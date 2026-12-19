import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output, Signal, computed, signal } from '@angular/core';
import { NgFor, NgIf } from '@angular/common';
import { RouterLink } from '@angular/router';
import { TranslateModule, TranslateService } from '@ngx-translate/core';

import { EmptyStateComponent } from '@shared/components/empty-state/empty-state.component';
import { PageStateComponent } from '@shared/components/page-state/page-state.component';
import { SafeRichHtmlPipe } from '@shared/pipes';
import { ScreenState } from '@shared/models/contracts/screen-state.model';
import { UiButtonDirective, UiChipComponent, UiKickerComponent, UiSurfaceDirective } from '@ui/primitives';
import { PublicSharePanelComponent } from '@ui/sharing/public-share-panel/public-share-panel.component';
import { ParkZoneOverviewCardViewModel, ParkZonesPageViewModel } from '../models/park-zone-page.model';
import { resolveLocalizedPlural } from '@shared/utils/localization/localized-plural.helpers';
import { ParkLifecycleNoticeComponent } from './park-lifecycle-notice.component';
import { ParkSubpageHeroComponent } from './park-subpage-hero.component';

@Component({
  selector: 'app-park-zones-view',
  templateUrl: './park-zones-view.component.html',
  styleUrls: ['./park-zones-view.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    NgFor,
    NgIf,
    RouterLink,
    TranslateModule,
    EmptyStateComponent,
    PageStateComponent,
    SafeRichHtmlPipe,
    UiButtonDirective,
    UiChipComponent,
    UiKickerComponent,
    PublicSharePanelComponent,
    UiSurfaceDirective,
    ParkLifecycleNoticeComponent,
    ParkSubpageHeroComponent
  ]
})
export class ParkZonesViewComponent {
  @Input({ required: true }) state!: Signal<ScreenState<unknown, string>>;
  @Input({ required: true }) page!: Signal<ParkZonesPageViewModel | null>;
  @Input() heroImageId: Signal<string | null> = signal<string | null>(null);
  @Output() backClicked: EventEmitter<void> = new EventEmitter<void>();

  protected readonly searchQuery = signal<string>('');
  protected readonly hasActiveSearch = computed<boolean>(() => this.searchQuery().trim().length > 0);
  protected readonly filteredZones = computed<ParkZoneOverviewCardViewModel[]>(() => {
    const zones: ParkZoneOverviewCardViewModel[] = this.page()?.zones ?? [];
    const query: string = this.searchQuery().trim().toLocaleLowerCase();

    if (query.length === 0) {
      return zones;
    }

    return zones.filter((zone: ParkZoneOverviewCardViewModel) => {
      if (zone.name.toLocaleLowerCase().includes(query)) {
        return true;
      }

      const descriptionText: string = (zone.description ?? '').replace(/<[^>]*>/g, ' ').toLocaleLowerCase();
      return descriptionText.includes(query);
    });
  });

  constructor(private readonly translateService: TranslateService) {
  }

  onSearchInput(event: Event): void {
    this.searchQuery.set((event.target as HTMLInputElement).value);
  }

  onSearchCleared(): void {
    this.searchQuery.set('');
  }

  protected zoneSummary(zoneCount: number, totalItems: number): string {
    const locale: string = this.translateService.currentLang || this.translateService.defaultLang || 'en';
    const zoneCountLabel: string = resolveLocalizedPlural(this.translateService, 'publicCounts.zoneWithCount', zoneCount, locale);
    const placeCountLabel: string = resolveLocalizedPlural(this.translateService, 'publicCounts.placeWithCount', totalItems, locale);
    return resolveLocalizedPlural(
      this.translateService,
      'publicCounts.zoneSummary',
      zoneCount,
      locale,
      { zoneCountLabel, placeCountLabel }
    );
  }

  onBackClicked(): void {
    this.backClicked.emit();
  }
}
