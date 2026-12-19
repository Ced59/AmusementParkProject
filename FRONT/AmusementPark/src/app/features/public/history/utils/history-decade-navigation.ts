export interface HistoryDecadeAnchor {
  decade: number;
  anchorId: string;
}

export function historyDecadeOfYear(year: number): number {
  return Math.floor(year / 10) * 10;
}

export function historyDecadeAnchorId(decade: number): string {
  return `history-decade-${decade}`;
}

export function buildHistoryDecadeAnchors(years: readonly number[]): HistoryDecadeAnchor[] {
  const decades: number[] = [...new Set(
    years
      .filter((year: number): boolean => Number.isInteger(year) && year > 0)
      .map((year: number): number => historyDecadeOfYear(year))
  )].sort((left: number, right: number): number => left - right);

  return decades.map((decade: number): HistoryDecadeAnchor => ({
    decade,
    anchorId: historyDecadeAnchorId(decade)
  }));
}

export function isFirstEventOfDecade(
  events: readonly { year: number | null | undefined }[],
  index: number
): boolean {
  const year: number | null | undefined = events[index]?.year;
  if (year === null || year === undefined || !Number.isInteger(year) || year <= 0) {
    return false;
  }

  const decade: number = historyDecadeOfYear(year);
  return events
    .slice(0, index)
    .every((event: { year: number | null | undefined }): boolean => {
      const previousYear: number | null | undefined = event.year;
      return previousYear === null
        || previousYear === undefined
        || !Number.isInteger(previousYear)
        || previousYear <= 0
        || historyDecadeOfYear(previousYear) !== decade;
    });
}
