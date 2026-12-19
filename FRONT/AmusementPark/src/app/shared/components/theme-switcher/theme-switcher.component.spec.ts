import { ComponentFixture, TestBed } from '@angular/core/testing';

import { ThemeSwitcherComponent } from './theme-switcher.component';
import { COMMON_TEST_IMPORTS, provideCommonTestDependencies } from '@app/testing/common-test-providers';

describe('ThemeSwitcherComponent', () => {
  let component: ThemeSwitcherComponent;
  let fixture: ComponentFixture<ThemeSwitcherComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [...COMMON_TEST_IMPORTS, ThemeSwitcherComponent],
      providers: provideCommonTestDependencies(),
    }).compileComponents();

    fixture = TestBed.createComponent(ThemeSwitcherComponent);
    component = fixture.componentInstance;
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('shows the target theme icon in light mode so icon and label agree', () => {
    document.body.classList.add('light-mode');
    document.body.classList.remove('dark-mode');
    const lightFixture: ComponentFixture<ThemeSwitcherComponent> = TestBed.createComponent(ThemeSwitcherComponent);
    lightFixture.detectChanges();

    const button: HTMLButtonElement = lightFixture.nativeElement.querySelector('button');
    expect(button.querySelector('i')?.classList.contains('pi-moon')).toBe(true);
    expect(button.querySelector('i')?.classList.contains('pi-sun')).toBe(false);
    lightFixture.destroy();
    document.body.classList.remove('light-mode');
  });

  it('shows the target theme icon in dark mode so icon and label agree', () => {
    document.body.classList.add('dark-mode');
    document.body.classList.remove('light-mode');
    const darkFixture: ComponentFixture<ThemeSwitcherComponent> = TestBed.createComponent(ThemeSwitcherComponent);
    darkFixture.detectChanges();

    const button: HTMLButtonElement = darkFixture.nativeElement.querySelector('button');
    expect(button.querySelector('i')?.classList.contains('pi-sun')).toBe(true);
    expect(button.querySelector('i')?.classList.contains('pi-moon')).toBe(false);
    darkFixture.destroy();
    document.body.classList.remove('dark-mode');
  });
});
