import {
  buildHistoryDecadeAnchors,
  historyDecadeAnchorId,
  historyDecadeOfYear,
  isFirstEventOfDecade
} from './history-decade-navigation';

describe('history decade navigation', () => {
  it('maps years to their decade start', () => {
    expect(historyDecadeOfYear(1994)).toBe(1990);
    expect(historyDecadeOfYear(2000)).toBe(2000);
    expect(historyDecadeOfYear(2029)).toBe(2020);
  });

  it('builds sorted unique decade anchors and ignores invalid years', () => {
    expect(buildHistoryDecadeAnchors([2021, 1994, 1999, 2003, 0, -5, 2024])).toEqual([
      { decade: 1990, anchorId: 'history-decade-1990' },
      { decade: 2000, anchorId: 'history-decade-2000' },
      { decade: 2020, anchorId: 'history-decade-2020' }
    ]);
    expect(historyDecadeAnchorId(1980)).toBe('history-decade-1980');
  });

  it('flags only the first event of each decade', () => {
    const events: { year: number }[] = [
      { year: 1994 },
      { year: 1999 },
      { year: 2003 },
      { year: 2021 },
      { year: 2024 }
    ];

    expect(isFirstEventOfDecade(events, 0)).toBe(true);
    expect(isFirstEventOfDecade(events, 1)).toBe(false);
    expect(isFirstEventOfDecade(events, 2)).toBe(true);
    expect(isFirstEventOfDecade(events, 3)).toBe(true);
    expect(isFirstEventOfDecade(events, 4)).toBe(false);
  });
});
