import { TestBed } from '@angular/core/testing';

import { DesignService } from './design.service';
import { provideCommonTestDependencies } from '@app/testing/common-test-providers';

describe('DesignService', () => {
  let service: DesignService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: provideCommonTestDependencies(),
    });

    service = TestBed.inject(DesignService);
  });

  afterEach(() => {
    document.cookie = 'amusementpark_design=; Max-Age=0; Path=/';
    document.documentElement.classList.remove('design-v2');
    document.body.classList.remove('design-v2');
    vi.restoreAllMocks();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('applies the v2 design by default (lot 9 switch)', () => {
    expect(service.getCurrentDesign()).toBe('v2');
    expect(service.isDesignV2Active()).toBe(true);
    expect(document.documentElement.classList.contains('design-v2')).toBe(true);
    expect(document.body.classList.contains('design-v2')).toBe(true);
  });

  it('ignores the removed preview cookie entirely (lot 10 cleanup)', () => {
    document.cookie = 'amusementpark_design=v1; Path=/';

    service.initializeDesign();

    expect(service.getCurrentDesign()).toBe('v2');
    expect(service.isDesignV2Active()).toBe(true);
    expect(document.documentElement.classList.contains('design-v2')).toBe(true);
    expect(document.body.classList.contains('design-v2')).toBe(true);
  });

  it('never applies the v2 class on admin routes and restores it on public routes', () => {
    service.syncDesignWithRoute('/fr/admin/parks');

    expect(service.getCurrentDesign()).toBe('v1');
    expect(document.documentElement.classList.contains('design-v2')).toBe(false);
    expect(document.body.classList.contains('design-v2')).toBe(false);

    service.syncDesignWithRoute('/fr/admin');

    expect(document.body.classList.contains('design-v2')).toBe(false);

    service.syncDesignWithRoute('/fr/parks');

    expect(service.getCurrentDesign()).toBe('v2');
    expect(document.body.classList.contains('design-v2')).toBe(true);
  });

  it('exposes no preview tooling any more (lot 10 cleanup)', () => {
    const candidate = service as unknown as Record<string, unknown>;

    expect(candidate['hasExplicitV2DesignCookie']).toBeUndefined();
    expect(candidate['isPreviewMarkerDismissed']).toBeUndefined();
    expect(candidate['dismissPreviewMarker']).toBeUndefined();
  });

  it('seeds the server variant from the request URL: v2 everywhere except the admin routes', () => {
    const adminRequest = { url: 'https://amusement-parks.fun/fr/admin/parks' } as unknown as Request;
    const publicRequest = { url: 'https://amusement-parks.fun/fr/parks' } as unknown as Request;
    const publicRequestWithLegacyCookie = {
      url: 'https://amusement-parks.fun/fr/parks',
      headers: new Headers({ cookie: 'amusementpark_design=v1' }),
    } as unknown as Request;

    expect(new DesignService('server' as unknown as object, adminRequest).isDesignV2Active()).toBe(false);
    expect(new DesignService('server' as unknown as object, adminRequest).getCurrentDesign()).toBe('v1');
    expect(new DesignService('server' as unknown as object, publicRequest).isDesignV2Active()).toBe(true);
    expect(new DesignService('server' as unknown as object, publicRequest).getCurrentDesign()).toBe('v2');
    expect(new DesignService('server' as unknown as object, publicRequestWithLegacyCookie).isDesignV2Active()).toBe(true);
    expect(new DesignService('server' as unknown as object, null).isDesignV2Active()).toBe(true);
  });
});
