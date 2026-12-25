import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { ImageDisplayComponent } from '@shared/components/image-display/image-display.component';
import { LogoMatteDirective } from '@shared/directives/logo-matte/logo-matte.directive';
import { ParkCardModel } from '@shared/models/parks/park-card.model';
import { LocalizedPluralPipe, SafeExternalUrlPipe } from '@shared/pipes';
import { UiButtonDirective, UiChipComponent } from '@ui/primitives';

@Component({
  selector: 'app-ui-park-card',
  templateUrl: './ui-park-card.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ImageDisplayComponent, LogoMatteDirective, RouterLink, TranslateModule, SafeExternalUrlPipe, LocalizedPluralPipe, UiButtonDirective, UiChipComponent]
})
export class UiParkCardComponent {
  readonly logoResponsiveWidths: readonly number[] = [128, 192, 320];
  readonly photoResponsiveWidths: readonly number[] = [320, 480, 640, 800];
  @Input() park: ParkCardModel | null = null;
  @Input() detailLink: string[] | null = null;
  @Input() compact: boolean = false;
  @Input() showDescriptionInCompact: boolean = false;
  @Input() showWebsiteAction: boolean = true;
  @Input() primaryActionLabelKey: string = 'parks.actions.viewDetails';

  protected get hasImageId(): boolean {
    return !!(this.park?.photoImageId?.trim() || this.park?.logoImageId?.trim());
  }

  protected get hasSecondaryLocation(): boolean {
    return !!this.park?.city && !this.compact;
  }

  protected get hasDescription(): boolean {
    return !!this.park?.shortDescription && (!this.compact || this.showDescriptionInCompact);
  }

  protected get hasDistance(): boolean {
    return !!this.park?.distanceLine;
  }

  protected get hasTravelDuration(): boolean {
    return !!this.park?.travelDurationLine && !this.compact;
  }

  protected get hasCoordinates(): boolean {
    return !!this.park?.coordinatesLine && !this.compact;
  }

  protected get hasMetrics(): boolean {
    return !this.compact && (this.park?.metrics.length ?? 0) > 0;
  }

  protected get canOpenWebsite(): boolean {
    return this.showWebsiteAction && !!this.park?.websiteUrl;
  }
}
