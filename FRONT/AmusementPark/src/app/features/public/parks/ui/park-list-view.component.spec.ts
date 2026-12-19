import { ParkListViewComponent } from './park-list-view.component';
import { PaginationComponent } from '@shared/components/pagination/pagination.component';

describe('Park list pagination layout', () => {
  it('lets the localized trail wrap and keeps existing pagination controls bounded on mobile', () => {
    const trail = (ParkListViewComponent as unknown as { ɵcmp: { styles: string[] } }).ɵcmp.styles.join('\n');
    const pagination = (PaginationComponent as unknown as { ɵcmp: { styles: string[] } }).ɵcmp.styles.join('\n');
    expect(trail).toContain('.parks-pagination-trail');
    expect(trail).toContain('flex-wrap: wrap');
    expect(trail).toContain('overflow-wrap: anywhere');
    expect(trail).toContain('min-width: 0');
    expect(trail).toContain('max-width: 100%');
    expect(pagination).toContain('flex-wrap: wrap');
    expect(pagination).toContain('max-width: 680px');
    expect(pagination).toContain('max-width: 100%');
  });

  it('places filters in a sticky sidebar and compacts park cards on wide desktop', () => {
    const styles = (ParkListViewComponent as unknown as { ɵcmp: { styles: string[] } }).ɵcmp.styles.join('\n');
    expect(styles).toContain('.parks-layout');
    expect(styles).toContain('@media (min-width: 1180px)');
    expect(styles).toContain('grid-template-columns: 19rem minmax(0, 1fr)');
    expect(styles).toContain('"filters results"');
    expect(styles).toContain('position: sticky');
    expect(styles).toContain('.ui-park-card__visual');
    expect(styles).toContain('min-height: 9.5rem');
    expect(styles).toContain('-webkit-line-clamp: 3');
  });

  it('spans the world map across the full container above filters and results', () => {
    const styles = (ParkListViewComponent as unknown as { ɵcmp: { styles: string[] } }).ɵcmp.styles.join('\n');
    expect(styles).toContain('"map map"');
    expect(styles).not.toContain('"filters map"');
  });

  it('composes filters, map and results side by side on ultra-wide screens', () => {
    const styles = (ParkListViewComponent as unknown as { ɵcmp: { styles: string[] } }).ɵcmp.styles.join('\n');
    expect(styles).toContain('@media (min-width: 2560px)');
    expect(styles).toContain('grid-template-columns: 19rem minmax(0, 5fr) minmax(0, 7fr)');
    expect(styles).toContain('"filters map results"');
  });
});
