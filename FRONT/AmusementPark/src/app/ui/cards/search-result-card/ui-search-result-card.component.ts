import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { ImageDisplayComponent } from '@shared/components/image-display/image-display.component';
import { LogoMatteDirective } from '@shared/directives/logo-matte/logo-matte.directive';
import { SafeRichHtmlPipe } from '@shared/pipes';
import { UiButtonDirective, UiChipComponent } from '@ui/primitives';
import { UiSearchResultCardModel } from '../models/ui-search-result-card.model';

@Component({
  selector: 'app-ui-search-result-card',
  templateUrl: './ui-search-result-card.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [ImageDisplayComponent, LogoMatteDirective, RouterLink, TranslateModule, SafeRichHtmlPipe, UiButtonDirective, UiChipComponent]
})
export class UiSearchResultCardComponent {
  @Input() card: UiSearchResultCardModel | null = null;

  protected get toneClass(): string {
    return `ui-search-result-card--${this.card?.tone ?? 'primary'}`;
  }

  protected get hasLogoImage(): boolean {
    return !!this.card?.logoImageId?.trim();
  }
}
