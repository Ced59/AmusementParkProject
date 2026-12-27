import { ChangeDetectionStrategy, Component, OnInit, signal } from '@angular/core';
import { Meta } from '@angular/platform-browser';
import { TranslateModule } from '@ngx-translate/core';

import { DesignService } from '@app/services/design/design.service';

/**
 * Design v2 showcase page (redesign lot 1, "fun" design migration).
 *
 * Owner-only validation surface for the v2 shells and primitives. The
 * route is client-rendered (see app.routes.server.ts), is never linked
 * from any menu, never appears in a sitemap, and carries a noindex
 * robots tag. Without the owner's explicit activation cookie the page
 * shows a plain inactive notice and none of the v2 blocks; with the
 * cookie it renders every primitive, including both themes side by
 * side in forced-theme panels, so the owner can validate the lot
 * without toggling the site theme. The lot 9 global switch made v2
 * the site default but deliberately kept this page on the explicit
 * cookie, so its public behaviour is exactly what it was during the
 * preview phase.
 */
@Component({
  selector: 'app-design-preview-page',
  templateUrl: './design-preview-page.component.html',
  styleUrls: ['./design-preview-page.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [TranslateModule]
})
export class DesignPreviewPageComponent implements OnInit {
  protected readonly isPreviewActive = signal<boolean>(false);

  constructor(
    private readonly designService: DesignService,
    private readonly meta: Meta
  ) {
  }

  ngOnInit(): void {
    this.meta.updateTag({ name: 'robots', content: 'noindex,nofollow' });
    this.isPreviewActive.set(this.designService.hasExplicitV2DesignCookie());
  }
}
