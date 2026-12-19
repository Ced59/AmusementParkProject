import type { Mock, MockedObject } from 'vitest';
import { isPlatformBrowser, NgComponentOutlet } from '@angular/common';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Component, NO_ERRORS_SCHEMA, PLATFORM_ID, Type } from '@angular/core';
import { of } from 'rxjs';

import {
  COMMON_TEST_IMPORTS,
  provideCommonTestDependencies,
} from '@app/testing/common-test-providers';
import { AuthService } from '@app/services/auth/auth.service';
import { SharedService } from '@app/services/shared/shared.service';
import { AdminPublicViewModeFacade } from '@features/admin/contextual-editing/state/admin-public-view-mode.facade';
import { PublicParkNavigationTreeFacade } from '@features/public/navigation/state/public-park-navigation-tree.facade';
import { PublicAppLayoutComponent } from './public-app-layout.component';
import { PublicParkNavigationTreeFacadeStub } from './test-helpers/public-app-layout.component/public-park-navigation-tree-facade-stub';
import { TestAdminPublicViewToolbarComponent } from './test-helpers/public-app-layout.component/test-admin-public-view-toolbar-component';
import { PublicAgentToolsService } from '@features/public/agent-discovery/public-agent-tools.service';

describe('PublicAppLayoutComponent', () => {
  let authService: MockedObject<AuthService>;
  let fixture: ComponentFixture<PublicAppLayoutComponent>;

  beforeEach(async () => {
    authService = {
      hasRole: vi.fn().mockName('AuthService.hasRole'),
      isLoggedIn: vi.fn().mockName('AuthService.isLoggedIn'),
    } as unknown as MockedObject<AuthService>;
    authService.isLoggedIn.mockReturnValue(false);
    authService.hasRole.mockReturnValue(false);

    const sharedService: MockedObject<SharedService> = {
      getLoginStatusListener: vi
        .fn()
        .mockName('SharedService.getLoginStatusListener'),
    } as unknown as MockedObject<SharedService>;
    sharedService.getLoginStatusListener.mockReturnValue(of());

    TestBed.overrideComponent(PublicAppLayoutComponent, {
      set: {
        imports: [NgComponentOutlet],
        providers: [
          {
            provide: PublicParkNavigationTreeFacade,
            useClass: PublicParkNavigationTreeFacadeStub,
          },
        ],
        schemas: [NO_ERRORS_SCHEMA],
      },
    });

    await TestBed.configureTestingModule({
      imports: [...COMMON_TEST_IMPORTS, PublicAppLayoutComponent],
      providers: [
        ...provideCommonTestDependencies(),
        AdminPublicViewModeFacade,
        { provide: PublicAgentToolsService, useValue: { initialize: vi.fn() } },
        { provide: AuthService, useValue: authService },
        { provide: SharedService, useValue: sharedService },
        {
          provide: PublicParkNavigationTreeFacade,
          useClass: PublicParkNavigationTreeFacadeStub,
        },
        { provide: PLATFORM_ID, useValue: 'browser' },
      ],
      schemas: [NO_ERRORS_SCHEMA],
    }).compileComponents();
  });

  it('does not render the admin toolbar for anonymous visitors', async () => {
    fixture = TestBed.createComponent(PublicAppLayoutComponent);
    fixture.detectChanges();

    await fixture.whenStable();
    fixture.detectChanges();

    const publicParkNavigationTreeFacade: PublicParkNavigationTreeFacadeStub =
      getNavigationTreeFacade(fixture);
    const host: HTMLElement = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('app-admin-public-view-toolbar')).toBeNull();
    expect(publicParkNavigationTreeFacade.initialize).toHaveBeenCalled();
  });

  it('uses wider desktop content while preserving compact mobile gutters', () => {
    const styles: string = (
      PublicAppLayoutComponent as unknown as { ɵcmp: { styles: string[] } }
    ).ɵcmp.styles.join('\n');

    expect(styles).toMatch(/--content-max-width:\s*clamp\(1160px,\s*(?:calc\()?100vw - 48px\)?,\s*1760px\)/);
    expect(styles).toContain('--content-wide-max-width: 1840px');
    expect(styles).toContain('@media (min-width: 2560px)');
    expect(styles).toContain('--content-max-width: min(92vw, 2400px)');
    expect(styles).toContain('width: min(100% - 48px, var(--content-max-width))');
    expect(styles).toContain('width: min(100% - 30px, var(--content-max-width))');
    expect(styles).toContain('width: calc(100% - 28px)');
  });

  it('lazy-renders the admin toolbar for authenticated admins in the browser', async () => {
    expect(isPlatformBrowser(TestBed.inject(PLATFORM_ID))).toBe(true);
    authService.isLoggedIn.mockReturnValue(true);
    authService.hasRole.mockReturnValue(true);

    fixture = TestBed.createComponent(PublicAppLayoutComponent);
    vi.spyOn(
      getPublicAppLayoutPrivateApi(fixture),
      'loadAdminToolbarComponent',
    ).mockReturnValue(Promise.resolve(TestAdminPublicViewToolbarComponent));
    fixture.detectChanges();

    await fixture.whenStable();
    fixture.detectChanges();

    const host: HTMLElement = fixture.nativeElement as HTMLElement;
    expect(host.querySelector('.admin-public-view-toolbar')).not.toBeNull();
    expect(authService.hasRole).toHaveBeenCalledWith('ADMIN');
  });

  it('does not lazy-load the admin toolbar during SSR even for admins', async () => {
    TestBed.overrideProvider(PLATFORM_ID, { useValue: 'server' });
    authService.isLoggedIn.mockReturnValue(true);
    authService.hasRole.mockReturnValue(true);

    fixture = TestBed.createComponent(PublicAppLayoutComponent);
    const loadToolbarSpy: Mock = vi
      .spyOn(getPublicAppLayoutPrivateApi(fixture), 'loadAdminToolbarComponent')
      .mockReturnValue(Promise.resolve(TestAdminPublicViewToolbarComponent));
    fixture.detectChanges();

    await fixture.whenStable();
    fixture.detectChanges();

    const host: HTMLElement = fixture.nativeElement as HTMLElement;
    expect(isPlatformBrowser(TestBed.inject(PLATFORM_ID))).toBe(false);
    expect(loadToolbarSpy).not.toHaveBeenCalled();
    expect(host.querySelector('.admin-public-view-toolbar')).toBeNull();
  });
});

function getNavigationTreeFacade(
  fixture: ComponentFixture<PublicAppLayoutComponent>,
): PublicParkNavigationTreeFacadeStub {
  return fixture.debugElement.injector.get(
    PublicParkNavigationTreeFacade,
  ) as unknown as PublicParkNavigationTreeFacadeStub;
}

function getPublicAppLayoutPrivateApi(
  fixture: ComponentFixture<PublicAppLayoutComponent>,
): {
  loadAdminToolbarComponent: () => Promise<Type<unknown>>;
} {
  return fixture.componentInstance as unknown as {
    loadAdminToolbarComponent: () => Promise<Type<unknown>>;
  };
}
