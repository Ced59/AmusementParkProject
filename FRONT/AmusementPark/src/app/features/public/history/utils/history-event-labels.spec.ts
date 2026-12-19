import {
  HISTORY_EVENT_LABEL_LANGUAGES,
  HISTORY_EVENT_TYPE_KEYS,
  HISTORY_EVENT_TYPE_LABELS,
  isHistoryEventTypeOther,
  resolveHistoryEventTypeLabel,
} from './history-event-labels';

describe('history event labels', () => {
  it('covers every supported language with the same event types', () => {
    for (const language of HISTORY_EVENT_LABEL_LANGUAGES) {
      const languageKeys: string[] = Object.keys(
        HISTORY_EVENT_TYPE_LABELS[language] ?? {},
      ).sort();

      expect(languageKeys, language).toEqual([...HISTORY_EVENT_TYPE_KEYS]);
    }
  });

  it('resolves labels without falling back to raw PascalCase for supported languages', () => {
    for (const language of HISTORY_EVENT_LABEL_LANGUAGES) {
      expect(
        resolveHistoryEventTypeLabel('OperatorChange', language),
        language,
      ).not.toBe('Operator Change');
      expect(
        resolveHistoryEventTypeLabel('Retrack', language),
        language,
      ).toBeTruthy();
    }
  });

  it('localizes canonical historical fact aliases used by the public explorer', () => {
    expect(resolveHistoryEventTypeLabel('Renaming', 'fr')).toBe('Changement de nom');
    expect(resolveHistoryEventTypeLabel('OwnerChange', 'de')).toBe('Eigentümerwechsel');
    expect(resolveHistoryEventTypeLabel('Retheming', 'pt')).toBe('Alteração de tema');
  });

  it('localizes legacy upper-case and snake-case event types instead of leaking them raw', () => {
    for (const language of HISTORY_EVENT_LABEL_LANGUAGES) {
      expect(resolveHistoryEventTypeLabel('OTHER', language), language)
        .toBe(HISTORY_EVENT_TYPE_LABELS[language]['Other']);
      expect(resolveHistoryEventTypeLabel('ATTRACTION_OPENING', language), language)
        .toBe(HISTORY_EVENT_TYPE_LABELS[language]['AttractionOpening']);
    }
    expect(resolveHistoryEventTypeLabel('OTHER', 'fr')).toBe('Autre événement');
    expect(resolveHistoryEventTypeLabel('other', 'en')).toBe('Other event');
    expect(isHistoryEventTypeOther('OTHER')).toBe(true);
    expect(isHistoryEventTypeOther('Other')).toBe(true);
    expect(isHistoryEventTypeOther('Opening')).toBe(false);
    expect(isHistoryEventTypeOther(null)).toBe(false);
  });

  it('does not disguise distinct canonical facts as legacy event types', () => {
    expect(resolveHistoryEventTypeLabel('Reduction', 'en')).toBe('Reduction');
    expect(resolveHistoryEventTypeLabel('ZoneRemoval', 'fr')).toBe('Suppression de zone');
    expect(resolveHistoryEventTypeLabel('MajorEvent', 'de')).toBe('Bedeutendes Ereignis');
    expect(resolveHistoryEventTypeLabel('PositioningChange', 'es')).toBe('Cambio de posicionamiento');
    expect(resolveHistoryEventTypeLabel('ZoneMove', 'pl')).toBe('Przeniesienie strefy');
  });
});
