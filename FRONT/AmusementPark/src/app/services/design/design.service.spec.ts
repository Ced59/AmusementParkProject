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

  it('applies the v2 class on admin routes too since lot 11', () => {
    service.syncDesignWithRoute('/fr/admin/parks');

    expect(service.getCurrentDesign()).toBe('v2');
    expect(service.isDesignV2Active()).toBe(true);
    expect(document.documentElement.classList.contains('design-v2')).toBe(true);
    expect(document.body.classList.contains('design-v2')).toBe(true);

    service.syncDesignWithRoute('/fr/admin');

    expect(document.body.classList.contains('design-v2')).toBe(true);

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

  it('resolves the server variant to v2 on every route since lot 11', () => {
    expect(new DesignService('server' as unknown as object).isDesignV2Active()).toBe(true);
    expect(new DesignService('server' as unknown as object).getCurrentDesign()).toBe('v2');
  });
});
