import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { Park } from '@app/models/parks/park';
import { ParkItem } from '@app/models/parks/park-item';
import { PublicContextualBlockMarker } from '@features/public/contextual-editing/models/public-contextual-block-marker.model';
import { PublicContextualBlockDirective } from '@features/public/contextual-editing/ui/public-contextual-block.directive';
import { PageStateComponent } from '@shared/components/page-state/page-state.component';
import { ScreenState } from '@shared/models/contracts/screen-state.model';
import { UiPhotoCarouselCategoryOption, UiPhotoCarouselComponent, UiPhotoCarouselImage } from '@ui/media';
import { UiButtonDirective, UiChipComponent, UiKickerComponent, UiSurfaceDirective } from '@ui/primitives';
import { PublicSharePanelComponent } from '@ui/sharing/public-share-panel/public-share-panel.component';
import { ParkLifecycleNoticeComponent } from '@features/public/parks/ui/park-lifecycle-notice.component';
import { ParkSubpageHeroComponent } from '@features/public/parks/ui/park-subpage-hero.component';

@Component({
  selector: 'app-park-item-images-view',
  templateUrl: './park-item-images-view.component.html',
  styleUrls: ['./park-item-images-view.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    PageStateComponent,
    RouterLink,
    TranslateModule,
    UiButtonDirective,
    UiChipComponent,
    UiKickerComponent,
    UiSurfaceDirective,
    UiPhotoCarouselComponent,
    PublicSharePanelComponent,
    PublicContextualBlockDirective,
    ParkLifecycleNoticeComponent,
    ParkSubpageHeroComponent
  ]
})
export class ParkItemImagesViewComponent {
  @Input() state: ScreenState<unknown, string> | null = null;
  @Input() item: ParkItem | null = null;
  @Input() park: Park | null = null;
  @Input() photos: UiPhotoCarouselImage[] = [];
  @Input() heroImageId: string | null = null;
  @Input() categories: UiPhotoCarouselCategoryOption[] = [];
  @Input() totalImages: number = 0;
  @Input() canLoadMore: boolean = false;
  @Input() loadingMore: boolean = false;
  @Input() language: string = 'en';
  @Input() detailLink: string[] | null = null;
  @Input() itemsLink: string[] | null = null;
  @Input() parkLink: string[] | null = null;

  @Output() loadMoreClicked: EventEmitter<void> = new EventEmitter<void>();

  loadMore(): void {
    this.loadMoreClicked.emit();
  }

  protected getImagesContextualBlock(currentItem: ParkItem): PublicContextualBlockMarker {
    return {
      type: 'parkItem.images',
      parkItemId: currentItem.id,
      parkId: currentItem.parkId,
      contextLabel: currentItem.name,
      languageCode: this.language
    };
  }
}
