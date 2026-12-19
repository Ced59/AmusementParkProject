import { TestBed } from '@angular/core/testing';

import { ThemeService } from './theme.service';
import { provideCommonTestDependencies } from '@app/testing/common-test-providers';

describe('ThemeService', () => {
  let service: ThemeService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: provideCommonTestDependencies(),
    });

    service = TestBed.inject(ThemeService);
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('can initialize the system theme when reading storage is blocked', () => {
    vi.spyOn(Storage.prototype, 'getItem').mockImplementation(() => {
      throw new Error('Storage is blocked');
    });

    expect(() => service.initializeTheme()).not.toThrow();
    expect(document.documentElement.classList.contains(`${service.getCurrentTheme()}-mode`)).toBe(true);
  });

  it('can change the visible theme when persisting storage is blocked', () => {
    vi.spyOn(Storage.prototype, 'setItem').mockImplementation(() => {
      throw new Error('Storage is blocked');
    });

    expect(() => service.changeTheme('light')).not.toThrow();
    expect(service.getCurrentTheme()).toBe('light');
    expect(document.documentElement.classList.contains('light-mode')).toBe(true);
    expect(document.body.classList.contains('dark-mode')).toBe(false);
  });

  it('persists the applied theme in a cookie so SSR can seed the next render', () => {
    service.changeTheme('light');
    expect(document.cookie).toContain('amusementpark_theme=light');

    service.changeTheme('dark');
    expect(document.cookie).toContain('amusementpark_theme=dark');
  });

  it('honors the theme cookie during browser initialization when storage is empty', () => {
    window.localStorage.removeItem('amusement-park-theme');
    document.cookie = 'amusementpark_theme=light; Path=/';
    const systemSpy = vi.spyOn(service, 'setThemeBasedOnSystem');

    service.initializeTheme();

    expect(systemSpy).not.toHaveBeenCalled();
    expect(service.getCurrentTheme()).toBe('light');
    expect(document.documentElement.classList.contains('light-mode')).toBe(true);
  });

  it('seeds the server theme from the theme cookie so SSR renders the matching switcher state', () => {
    const lightRequest = {
      headers: new Headers({ cookie: 'other=1; amusementpark_theme=light' }),
    } as unknown as Request;
    const darkRequest = {
      headers: new Headers({ cookie: 'amusementpark_theme=dark' }),
    } as unknown as Request;

    expect(new ThemeService('server' as unknown as object, lightRequest).getCurrentTheme()).toBe('light');
    expect(new ThemeService('server' as unknown as object, darkRequest).getCurrentTheme()).toBe('dark');
  });

  it('keeps the dark server default without a valid theme cookie', () => {
    const invalidRequest = {
      headers: new Headers({ cookie: 'amusementpark_theme=blue' }),
    } as unknown as Request;
    const noCookieRequest = {
      headers: new Headers(),
    } as unknown as Request;

    expect(new ThemeService('server' as unknown as object, invalidRequest).getCurrentTheme()).toBe('dark');
    expect(new ThemeService('server' as unknown as object, noCookieRequest).getCurrentTheme()).toBe('dark');
    expect(new ThemeService('server' as unknown as object).getCurrentTheme()).toBe('dark');
  });
});
