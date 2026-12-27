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
    sessionStorage.clear();
    vi.restoreAllMocks();
  });

  it('should be created', () => {
    expect(service).toBeTruthy();
  });

  it('applies the v2 design by default without any cookie (lot 9 switch)', () => {
    expect(service.getCurrentDesign()).toBe('v2');
    expect(service.isDesignV2Active()).toBe(true);
    expect(document.documentElement.classList.contains('design-v2')).toBe(true);
    expect(document.body.classList.contains('design-v2')).toBe(true);
  });

  it('keeps the v2 design with the explicit v2 cookie', () => {
    document.cookie = 'amusementpark_design=v2; Path=/';

    service.initializeDesign();

    expect(service.getCurrentDesign()).toBe('v2');
    expect(service.isDesignV2Active()).toBe(true);
    expect(document.documentElement.classList.contains('design-v2')).toBe(true);
    expect(document.body.classList.contains('design-v2')).toBe(true);
  });

  it('keeps the legacy design only with the explicit v1 fallback cookie', () => {
    document.cookie = 'amusementpark_design=v1; Path=/';

    service.initializeDesign();

    expect(service.getCurrentDesign()).toBe('v1');
    expect(service.isDesignV2Active()).toBe(false);
    expect(document.documentElement.classList.contains('design-v2')).toBe(false);
    expect(document.body.classList.contains('design-v2')).toBe(false);
  });

  it('falls back to the default design on unknown design cookie values', () => {
    document.cookie = 'amusementpark_design=v3; Path=/';

    service.initializeDesign();

    expect(service.getCurrentDesign()).toBe('v2');
    expect(document.body.classList.contains('design-v2')).toBe(true);
  });

  it('reports the explicit v2 cookie only for the preview tooling', () => {
    expect(service.hasExplicitV2DesignCookie()).toBe(false);

    document.cookie = 'amusementpark_design=v1; Path=/';
    expect(service.hasExplicitV2DesignCookie()).toBe(false);

    document.cookie = 'amusementpark_design=v2; Path=/';
    expect(service.hasExplicitV2DesignCookie()).toBe(true);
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

  it('keeps the legacy design on public routes too while the v1 fallback cookie is set', () => {
    document.cookie = 'amusementpark_design=v1; Path=/';

    service.syncDesignWithRoute('/fr/parks');

    expect(service.getCurrentDesign()).toBe('v1');
    expect(document.body.classList.contains('design-v2')).toBe(false);
  });

  it('keeps the preview marker visible until it is dismissed for the session', () => {
    expect(service.isPreviewMarkerDismissed()).toBe(false);

    service.dismissPreviewMarker();

    expect(service.isPreviewMarkerDismissed()).toBe(true);
    expect(sessionStorage.getItem('apf-design-preview-marker-dismissed')).toBe('1');
  });

  it('never reports the marker as dismissed on the server', () => {
    const serverService = new DesignService('server' as unknown as object, null);

    expect(serverService.isPreviewMarkerDismissed()).toBe(false);
    expect(() => serverService.dismissPreviewMarker()).not.toThrow();
  });

  it('seeds the server variant from the request cookie: v2 by default, v1 only on the explicit fallback', () => {
    const fallbackRequest = {
      headers: new Headers({ cookie: 'other=1; amusementpark_design=v1' }),
    } as unknown as Request;
    const explicitRequest = {
      headers: new Headers({ cookie: 'other=1; amusementpark_design=v2' }),
    } as unknown as Request;
    const publicRequest = {
      headers: new Headers({ cookie: 'amusementpark_theme=dark' }),
    } as unknown as Request;

    expect(new DesignService('server' as unknown as object, fallbackRequest).isDesignV2Active()).toBe(false);
    expect(new DesignService('server' as unknown as object, fallbackRequest).getCurrentDesign()).toBe('v1');
    expect(new DesignService('server' as unknown as object, explicitRequest).isDesignV2Active()).toBe(true);
    expect(new DesignService('server' as unknown as object, explicitRequest).getCurrentDesign()).toBe('v2');
    expect(new DesignService('server' as unknown as object, publicRequest).isDesignV2Active()).toBe(true);
    expect(new DesignService('server' as unknown as object, publicRequest).getCurrentDesign()).toBe('v2');
  });
});
