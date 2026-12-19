import { NgClass } from '@angular/common';
import { ChangeDetectionStrategy, Component } from '@angular/core';
import { TranslateModule } from '@ngx-translate/core';

import { ThemeService } from '@app/services/themes/theme.service';

@Component({
  selector: 'app-theme-switcher',
  templateUrl: './theme-switcher.component.html',
  styleUrls: ['./theme-switcher.component.scss'],
  changeDetection: ChangeDetectionStrategy.OnPush,
  imports: [NgClass, TranslateModule]
})
export class ThemeSwitcherComponent {
  currentTheme: 'light' | 'dark';

  constructor(private readonly themeService: ThemeService) {
    // Resolve the theme at construction time, not in ngOnInit: on the server
    // the service seeds it from the theme cookie, and in the browser the
    // initial theme is already applied, so the first render (SSR included)
    // shows the icon and label matching the active theme.
    this.currentTheme = this.themeService.getCurrentTheme();
  }

  toggleTheme(): void {
    const nextTheme: 'light' | 'dark' = this.currentTheme === 'light' ? 'dark' : 'light';
    this.currentTheme = nextTheme;
    this.themeService.changeTheme(nextTheme);
  }
}
