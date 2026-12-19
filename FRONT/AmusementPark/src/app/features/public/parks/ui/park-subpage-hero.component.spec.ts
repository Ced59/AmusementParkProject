import { ParkSubpageHeroComponent } from './park-subpage-hero.component';
import { PARK_DETAIL_HERO_IMAGE_SIZES } from '../models/park-detail-image-layout';

describe('Park subpage hero', () => {
  it('reuses the park detail hero image sizing so subpages pick the same photo resolution', () => {
    const component = new ParkSubpageHeroComponent();
    const sizing = component as unknown as {
      heroImageSizes: string;
      heroImageSrcWidth: number;
      heroImageResponsiveWidths: readonly number[];
    };

    expect(sizing.heroImageSizes).toBe(PARK_DETAIL_HERO_IMAGE_SIZES);
    expect(sizing.heroImageSrcWidth).toBe(1280);
    expect(sizing.heroImageResponsiveWidths).toContain(1280);
  });

  it('keeps the photo as a full-bleed background layer behind the projected content', () => {
    const styles = (ParkSubpageHeroComponent as unknown as { ɵcmp: { styles: string[] } }).ɵcmp.styles.join('\n');
    expect(styles).toContain('.park-subpage-hero-banner__photo');
    expect(styles).toContain('position: absolute');
    expect(styles).toContain('.park-subpage-hero-banner--has-photo');
    expect(styles).toContain('object-fit: cover');
  });
});
