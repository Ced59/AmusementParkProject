import { ChangeDetectionStrategy, Component, Input } from '@angular/core';
import { RouterLink } from '@angular/router';
import { TranslateModule } from '@ngx-translate/core';

import { ParkItemCardViewModel } from '@features/public/park-items/models/park-item-card.model';
import { UiButtonDirective, UiChipComponent } from '@ui/primitives';

@Component({
  selector: 'app-ui-item-card',
  templateUrl: './ui-item-card.component.html',
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [RouterLink, TranslateModule, UiButtonDirective, UiChipComponent]
})
export class UiItemCardComponent {
  @Input() card: ParkItemCardViewModel | null = null;
  @Input() actionLabelKey: string = 'parkItems.actions.viewDetails';

  /** Chips are capped at three visible entries; the rest is summarized. */
  protected get chipCount(): number {
    if (!this.card) {
      return 0;
    }

    return (this.card.lifecycleStatus ? 1 : 0) + 2 + (this.card.zoneName ? 1 : 0);
  }

  protected get hiddenChipCount(): number {
    return Math.max(0, this.chipCount - 3);
  }

  protected get showZoneChip(): boolean {
    return !!this.card?.zoneName && this.hiddenChipCount === 0;
  }
}
