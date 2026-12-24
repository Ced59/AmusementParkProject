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

  it('stays on the current design without the preview cookie', () => {
    expect(service.getCurrentDesign()).toBe('v1');
    expect(service.isDesignV2Active()).toBe(false);
    expect(document.documentElement.classList.contains('design-v2')).toBe(false);
    expect(document.body.classList.contains('design-v2')).toBe(false);
  });

  it('activates the v2 class from the preview cookie during browser initialization', () => {
    document.cookie = 'amusementpark_design=v2; Path=/';

    service.initializeDesign();

    expect(service.getCurrentDesign()).toBe('v2');
    expect(service.isDesignV2Active()).toBe(true);
    expect(document.documentElement.classList.contains('design-v2')).toBe(true);
    expect(document.body.classList.contains('design-v2')).toBe(true);
  });

  it('ignores unknown design cookie values', () => {
    document.cookie = 'amusementpark_design=v3; Path=/';

    service.initializeDesign();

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

  it('seeds the server variant from the request cookie so SSR renders the preview state', () => {
    const previewRequest = {
      headers: new Headers({ cookie: 'other=1; amusementpark_design=v2' }),
    } as unknown as Request;
    const publicRequest = {
      headers: new Headers({ cookie: 'amusementpark_theme=dark' }),
    } as unknown as Request;

    expect(new DesignService('server' as unknown as object, previewRequest).isDesignV2Active()).toBe(true);
    expect(new DesignService('server' as unknown as object, previewRequest).getCurrentDesign()).toBe('v2');
    expect(new DesignService('server' as unknown as object, publicRequest).isDesignV2Active()).toBe(false);
    expect(new DesignService('server' as unknown as object, publicRequest).getCurrentDesign()).toBe('v1');
  });
});
