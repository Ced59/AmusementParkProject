import { ParkZoneViewComponent } from './park-zone-view.component';

describe('Park zone hero layout', () => {
  it('spans the hero photo across both hero columns from tablet widths up', () => {
    const styles = (ParkZoneViewComponent as unknown as { ɵcmp: { styles: string[] } }).ɵcmp.styles.join('\n');
    expect(styles).toContain('@media (min-width: 760px)');
    expect(styles).toContain('grid-template-columns: minmax(0, 1fr) auto');
    expect(styles).toContain('.zone-hero__media');
    expect(styles).toContain('grid-column: 1/-1');
  });
});
