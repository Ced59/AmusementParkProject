import { ParkItemsListViewComponent } from './park-items-list-view.component';

describe('ParkItemsListViewComponent', () => {
  it('keeps long park names inside the mobile results header', () => {
    const styles: string = (
      ParkItemsListViewComponent as unknown as { ɵcmp: { styles: string[] } }
    ).ɵcmp.styles.join('\n');

    expect(styles).toMatch(/\.results-workbench__header[\s\S]*>\s*div/);
    expect(styles).toMatch(/\.results-workbench__back[\s\S]*span/);
    expect(styles).toMatch(/\.results-workbench__header[\s\S]*app-ui-kicker/);
    expect(styles).toContain('min-width: 0');
    expect(styles).toContain('white-space: normal');
    expect(styles).toContain('overflow-wrap: anywhere');
  });

  it('places filters in a sticky sidebar on wide desktop', () => {
    const styles: string = (
      ParkItemsListViewComponent as unknown as { ɵcmp: { styles: string[] } }
    ).ɵcmp.styles.join('\n');

    expect(styles).toContain('@media (min-width: 1180px)');
    expect(styles).toContain('grid-template-columns: 19rem minmax(0, 1fr)');
    expect(styles).toContain('app-park-items-filters');
    expect(styles).toContain('position: sticky');
    expect(styles).toContain('overflow: visible');
  });
});
