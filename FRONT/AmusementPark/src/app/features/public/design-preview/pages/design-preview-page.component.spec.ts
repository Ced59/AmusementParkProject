import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Meta } from '@angular/platform-browser';

import { DesignPreviewPageComponent } from './design-preview-page.component';
import { provideCommonTestDependencies } from '@app/testing/common-test-providers';

describe('DesignPreviewPageComponent', () => {
  afterEach(() => {
    document.cookie = 'amusementpark_design=; Max-Age=0; Path=/';
    document.documentElement.classList.remove('design-v2');
    document.body.classList.remove('design-v2');
    document.querySelector('meta[name="robots"]')?.remove();
    vi.restoreAllMocks();
  });

  async function createComponent(): Promise<ComponentFixture<DesignPreviewPageComponent>> {
    await TestBed.configureTestingModule({
      imports: [DesignPreviewPageComponent],
      providers: provideCommonTestDependencies()
    }).compileComponents();

    const fixture: ComponentFixture<DesignPreviewPageComponent> = TestBed.createComponent(DesignPreviewPageComponent);
    fixture.detectChanges();
    return fixture;
  }

  it('shows only the inactive notice without the preview cookie', async () => {
    const fixture: ComponentFixture<DesignPreviewPageComponent> = await createComponent();
    const element: HTMLElement = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('.design-preview__notice')).not.toBeNull();
    expect(element.querySelector('.design-preview')).toBeNull();
    expect(element.querySelector('.apf-ticket-button')).toBeNull();
  });

  it('marks the page noindex,nofollow', async () => {
    await createComponent();

    const meta: Meta = TestBed.inject(Meta);
    expect(meta.getTag('name="robots"')?.content).toBe('noindex,nofollow');
  });

  it('renders every primitive section with the preview cookie', async () => {
    document.cookie = 'amusementpark_design=v2; Path=/';

    const fixture: ComponentFixture<DesignPreviewPageComponent> = await createComponent();
    const element: HTMLElement = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('.design-preview__notice')).toBeNull();
    expect(element.querySelectorAll('.apf-ticket-button').length).toBeGreaterThanOrEqual(4);
    expect(element.querySelector('.apf-ticket-button--coral')).not.toBeNull();
    expect(element.querySelector('.apf-ticket-button--outline')).not.toBeNull();
    expect(element.querySelector('.apf-category-badge')).not.toBeNull();
    expect(element.querySelector('.apf-chip--active')).not.toBeNull();
    expect(element.querySelector('.apf-sticker--coral')).not.toBeNull();
    expect(element.querySelector('.apf-ticket-card__stub')).not.toBeNull();
    expect(element.querySelector('.apf-media-card')).not.toBeNull();
    expect(element.querySelector('.apf-section-heading')).not.toBeNull();
    expect(element.querySelector('.apf-search__input')).not.toBeNull();
    expect(element.querySelector('.apf-input')).not.toBeNull();
    expect(element.querySelector('.apf-pagination__item--active')).not.toBeNull();
  });

  it('presents both themes in forced-theme panels', async () => {
    document.cookie = 'amusementpark_design=v2; Path=/';

    const fixture: ComponentFixture<DesignPreviewPageComponent> = await createComponent();
    const element: HTMLElement = fixture.nativeElement as HTMLElement;

    const darkPanel: HTMLElement | null = element.querySelector('.apf-theme-panel--dark');
    const lightPanel: HTMLElement | null = element.querySelector('.apf-theme-panel--light');
    expect(darkPanel).not.toBeNull();
    expect(lightPanel).not.toBeNull();
    expect(darkPanel?.querySelector('.apf-ticket-button')).not.toBeNull();
    expect(lightPanel?.querySelector('.apf-ticket-button')).not.toBeNull();
    expect(darkPanel?.querySelector('.apf-ticket-card')).not.toBeNull();
    expect(lightPanel?.querySelector('.apf-ticket-card')).not.toBeNull();
  });
});
