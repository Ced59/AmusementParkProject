import { ChangeDetectionStrategy, Component, EventEmitter, Input, Output } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';
import { SafeExternalUrlPipe, SafeRichHtmlPipe } from '@shared/pipes';

import {
  PublicContextualBlockMarker,
  PublicContextualBlockType
} from '@features/public/contextual-editing/models/public-contextual-block-marker.model';
import { PublicContextualBlockDirective } from '@features/public/contextual-editing/ui/public-contextual-block.directive';
import { ImageDisplayComponent } from '@shared/components/image-display/image-display.component';
import { LogoMatteDirective } from '@shared/directives/logo-matte/logo-matte.directive';
import { PageStateComponent } from '@shared/components/page-state/page-state.component';
import { ScreenState } from '@shared/models/contracts/screen-state.model';
import { ParkOpeningHoursCalendar } from '@app/models/parks/park-opening-hours';
import { ParkWeatherForecast } from '@app/models/parks/park-weather';
import { UiButtonDirective, UiChipComponent, UiKickerComponent, UiStatCardComponent } from '@ui/primitives';
import { ParkContentSummaryViewModel } from '../models/park-content-summary.model';
import { ParkDetailViewModel } from '../models/park-detail-view.model';
import { ParkContentSummaryComponent } from './park-content-summary.component';
import { ParkDetailGlanceComponent } from './park-detail-glance.component';
import { ParkLocationSectionComponent } from './park-location-section.component';
import { ParkNearbySectionComponent } from './park-nearby-section.component';
import { ParkOpeningHoursCardComponent } from './park-opening-hours-card.component';
import { ParkWeatherCardComponent } from './park-weather-card.component';
import { PublicSharePanelComponent } from '@ui/sharing/public-share-panel/public-share-panel.component';
import { RatingStarsComponent } from '@features/public/ratings/ui/rating-stars.component';
import { CommentSummaryLinkComponent } from '@features/public/comments/ui/comment-summary-link.component';
import { ParkLifecycleNoticeComponent } from './park-lifecycle-notice.component';
import { UserCollectionActionsComponent } from '@features/collections/ui/user-collection-actions.component';
import { WatchSubscriptionActionComponent } from '@features/watchlists/ui/watch-subscription-action.component';
import { PublicLiveViewState } from '@features/public/live/models/public-live-view-state.model';
import { PublicLivePanelComponent } from '@features/public/live/ui/public-live-panel.component';
import { PARK_DETAIL_HERO_IMAGE_SIZES, PARK_DETAIL_HERO_IMAGE_WIDTH, PARK_DETAIL_MAIN_PHOTO_SIZES } from '../models/park-detail-image-layout';

@Component({
  selector: 'app-park-detail-view',
  templateUrl: './park-detail-view.component.html',
  styleUrls: ['./park-detail-view.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [
    PageStateComponent,
    ImageDisplayComponent,
    LogoMatteDirective,
    ParkContentSummaryComponent,
    ParkDetailGlanceComponent,
    ParkLocationSectionComponent,
    ParkNearbySectionComponent,
    ParkOpeningHoursCardComponent,
    ParkWeatherCardComponent,
    TranslateModule,
    SafeExternalUrlPipe,
    SafeRichHtmlPipe,
    RouterLink,
    UiButtonDirective,
    UiChipComponent,
    UiKickerComponent,
    UiStatCardComponent,
    PublicSharePanelComponent,
    RatingStarsComponent,
    CommentSummaryLinkComponent,
    ParkLifecycleNoticeComponent,
    PublicContextualBlockDirective,
    UserCollectionActionsComponent,
    WatchSubscriptionActionComponent,
    PublicLivePanelComponent
  ]
})
export class ParkDetailViewComponent {
  @Input() state: ScreenState<unknown, string> | null = null;
  @Input() park: ParkDetailViewModel | null = null;
  @Input() summary: ParkContentSummaryViewModel | null = null;
  @Input() weather: ParkWeatherForecast | null = null;
  @Input() weatherState: ScreenState<unknown, string> | null = null;
  @Input() openingHours: ParkOpeningHoursCalendar | null = null;
  @Input() openingHoursState: ScreenState<unknown, string> | null = null;
  @Input() liveState: PublicLiveViewState | null = null;
  @Input() currentLang: string = 'en';
  @Input() heroImageResponsiveWidths: readonly number[] = [320, 480, 640, 800, 960, 1280];
  @Input() heroImageSizes: string = PARK_DETAIL_HERO_IMAGE_SIZES;
  @Input() heroImageSrcWidth: number | null = PARK_DETAIL_HERO_IMAGE_WIDTH;
  protected readonly mainPhotoSizes: string = PARK_DETAIL_MAIN_PHOTO_SIZES;
  @Output() backClicked: EventEmitter<void> = new EventEmitter<void>();
  @Output() exploreClicked: EventEmitter<void> = new EventEmitter<void>();
  @Output() visitCreateClicked: EventEmitter<void> = new EventEmitter<void>();
  @Output() liveRefreshClicked: EventEmitter<void> = new EventEmitter<void>();

  goBack(): void {
    this.backClicked.emit();
  }

  goToExplore(): void {
    this.exploreClicked.emit();
  }

  createVisit(): void {
    this.visitCreateClicked.emit();
  }

  refreshLiveData(): void {
    this.liveRefreshClicked.emit();
  }

  protected getContextualBlock(type: PublicContextualBlockType, currentPark: ParkDetailViewModel): PublicContextualBlockMarker {
    return {
      type,
      parkId: currentPark.id,
      contextLabel: currentPark.name,
      languageCode: this.currentLang,
      locationFallbackCenter: this.resolveLocationFallbackCenter(currentPark)
    };
  }

  private resolveLocationFallbackCenter(currentPark: ParkDetailViewModel): readonly [number, number] | null {
    return this.isValidCoordinatePair(currentPark.latitude, currentPark.longitude)
      ? [currentPark.latitude as number, currentPark.longitude as number]
      : null;
  }

  private isValidCoordinatePair(latitude: number | null, longitude: number | null): boolean {
    return latitude !== null &&
      longitude !== null &&
      Number.isFinite(latitude) &&
      Number.isFinite(longitude) &&
      latitude >= -90 &&
      latitude <= 90 &&
      longitude >= -180 &&
      longitude <= 180;
  }
}
