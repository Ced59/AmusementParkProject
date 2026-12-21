import { ChangeDetectionStrategy, Component, Input } from '@angular/core';

import { ImageDisplayComponent } from '@shared/components/image-display/image-display.component';
import { UiSurfaceDirective } from '@ui/primitives/surface/ui-surface.directive';
import {
  PARK_DETAIL_HERO_IMAGE_SIZES,
  PARK_DETAIL_HERO_IMAGE_WIDTH
} from '../models/park-detail-image-layout';

@Component({
  selector: 'app-park-subpage-hero',
  templateUrl: './park-subpage-hero.component.html',
  styleUrls: ['./park-subpage-hero.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ImageDisplayComponent, UiSurfaceDirective]
})
export class ParkSubpageHeroComponent {
  @Input() imageId: string | null = null;
  @Input() imageAlt: string | null | undefined = '';

  protected get resolvedImageAlt(): string {
    return this.imageAlt ?? '';
  }

  protected readonly heroImageSizes: string = PARK_DETAIL_HERO_IMAGE_SIZES;
  protected readonly heroImageSrcWidth: number = PARK_DETAIL_HERO_IMAGE_WIDTH;
  protected readonly heroImageResponsiveWidths: readonly number[] = [320, 480, 640, 800, 960, 1280];
}
