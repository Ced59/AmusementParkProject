import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { ImageDisplayComponent } from '@shared/components/image-display/image-display.component';
import { LogoMatteDirective } from '@shared/directives/logo-matte/logo-matte.directive';
import { HomeFeaturedParkCardModel } from '@app/models/home/home-featured-park-card.model';
import { UiButtonDirective, UiChipComponent } from '@ui/primitives';
import { LocalizedPluralPipe } from '@shared/pipes';

@Component({
  selector: 'app-ui-featured-park-card',
  templateUrl: './ui-featured-park-card.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, TranslateModule, ImageDisplayComponent, LogoMatteDirective, UiButtonDirective, UiChipComponent, LocalizedPluralPipe]
})
export class UiFeaturedParkCardComponent {
  readonly logoResponsiveWidths: readonly number[] = [64, 128, 192];
  readonly photoResponsiveWidths: readonly number[] = [320, 480, 640];
  @Input() park: HomeFeaturedParkCardModel | null = null;

  protected get hasLogo(): boolean {
    return !!this.park?.logoImageId?.trim();
  }

  protected get hasPhoto(): boolean {
    return !!this.park?.photoImageId?.trim();
  }

  protected get hasMetrics(): boolean {
    return (this.park?.metrics.length ?? 0) > 0;
  }
}
