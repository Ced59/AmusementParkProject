import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { of, Subject, throwError } from 'rxjs';
import { mapNearbyDestinationResponse } from '@data-access/parks/nearby-destination-response.mapper';
import { NearbyDestination } from '@app/models/parks/nearby-destination';
import { MeasurementPreferenceService } from '@app/services/measurements/measurement-preference.service';
import { SKIP_AUTHORIZATION_HEADER } from '@core/http/auth/auth-request-policy';
import { MeasurementSystem } from '@shared/models/measurements/measurement-system.model';
import { CountryDisplayService } from '@shared/services/countries/country-display.service';
import { NearbyDestinationsFacade } from './nearby-destinations.facade';
import { mixedNearbyDestinations } from './nearby-destinations.fixture';
import { NEARBY_DESTINATIONS_PORT } from './nearby-destinations.ports';

describe('NearbyDestinationsFacade', () => {
  const preference = signal<MeasurementSystem>('Metric');
  const getNearby = vi.fn();
  let facade: NearbyDestinationsFacade;

  beforeEach(() => {
    preference.set('Metric');
    getNearby.mockReset().mockReturnValue(of(mixedNearbyDestinations()));
    TestBed.configureTestingModule({ providers: [
      NearbyDestinationsFacade,
      { provide: NEARBY_DESTINATIONS_PORT, useValue: { getNearby } },
      { provide: MeasurementPreferenceService, useValue: { preferredSystem: preference } },
      { provide: CountryDisplayService, useValue: { resolveLocalizedCountryName: () => 'France' } }
    ] });
    facade = TestBed.inject(NearbyDestinationsFacade);
    facade.setLanguage('fr');
  });

  it('shows parks by default and toggles locally with correct empty states', () => {
    facade.load('Park', 'source');
    expect(facade.includeStandalone()).toBe(false);
    expect(facade.cards().map(target => target.card.id)).toEqual(['park']);
    facade.setIncludeStandalone(true);
    expect(facade.cards().map(target => target.card.id)).toEqual(['alpine', 'park']);
    facade.setIncludeStandalone(false);
    expect(facade.cards().map(target => target.card.id)).toEqual(['park']);
    expect(getNearby).toHaveBeenCalledTimes(1);

    getNearby.mockReturnValue(of(mixedNearbyDestinations().slice(0, 1)));
    facade.load('Park', 'without-parks');
    expect(facade.state().kind).toBe('empty');
    expect(facade.cards()).toEqual([]);
    facade.setIncludeStandalone(true);
    expect(facade.state().kind).toBe('ready');
    expect(facade.cards()).toHaveLength(1);
    facade.setIncludeStandalone(false);
    expect(facade.state().kind).toBe('empty');
    expect(getNearby).toHaveBeenCalledTimes(2);
  });

  it('keeps four parks available even when the four closest places are standalone attractions', () => {
    const [attraction, park] = mixedNearbyDestinations();
    const targets: NearbyDestination[] = [
      ...Array.from({ length: 4 }, (_, index) => ({ ...attraction, standaloneAttraction: { ...attraction.standaloneAttraction!, id: `a${index}` } } as NearbyDestination)),
      ...Array.from({ length: 4 }, (_, index) => ({ ...park, park: { ...park.park!, id: `p${index}` } } as NearbyDestination))
    ];
    getNearby.mockReturnValue(of(targets));
    facade.load('StandaloneAttraction', 'source');
    expect(facade.cards().map(target => target.card.id)).toEqual(['p0', 'p1', 'p2', 'p3']);
    facade.setIncludeStandalone(true);
    expect(facade.cards().map(target => target.card.id)).toEqual(['a0', 'a1', 'a2', 'a3']);
    facade.setLanguage('en');
    preference.set('Imperial');
    facade.setIncludeStandalone(false);
    expect(facade.cards().map(target => target.card.id)).toEqual(['p0', 'p1', 'p2', 'p3']);
    expect(getNearby).toHaveBeenCalledTimes(1);
  });

  it.each(['Park', 'StandaloneAttraction'] as const)('keeps mixed ranking and localized links for a %s source', kind => {
    facade.setIncludeStandalone(true);
    facade.load(kind, 'source');
    expect(facade.state().kind).toBe('ready');
    expect(facade.cards().map(destination => destination.card.id)).toEqual(['alpine', 'park']);
    expect(facade.cards()[0].detailLink).toEqual(['/', 'fr', 'attraction', 'alpine', 'luge-alpine']);
    expect(facade.cards()[1].detailLink).toEqual(['/', 'fr', 'park', 'park', 'parc-voisin']);
    expect(facade.cards()[0].card.shortDescription!.length).toBeLessThanOrEqual(140);
    expect(getNearby.mock.calls[0].slice(0, 3)).toEqual([kind, 'source', 4]);
    expect(getNearby.mock.calls[0][3].context.get(SKIP_AUTHORIZATION_HEADER)).toBe(true);
  });

  it('preserves the exact cards after compact transport for all languages and both measurement systems', () => {
    facade.setIncludeStandalone(true);
    const raw = mixedNearbyDestinations();
    raw[0].standaloneAttraction!.descriptions = [{ languageCode: 'fr', value: '<p>1 <<b>2> 3</p>' }, { languageCode: 'en', value: '<p>An English card</p>' }];
    getNearby.mockReturnValue(of(raw));
    facade.load('Park', 'source');
    const expected = new Map<string, ReturnType<typeof facade.cards>>();
    const languages = ['en', 'fr', 'de', 'nl', 'it', 'es', 'pl', 'pt'];
    const summaries = raw.map(() => [] as { languageCode: string; value: string }[]);
    for (const language of languages) {
      facade.setLanguage(language);
      for (const system of ['Metric', 'Imperial'] as const) {
        preference.set(system);
        expected.set(`${language}:${system}`, facade.cards());
      }
      facade.cards().forEach((target, index) => summaries[index].push({ languageCode: language, value: target.card.shortDescription! }));
    }
    const compact = raw.map((target, index) => {
      const entity = target.park ?? target.standaloneAttraction!;
      return mapNearbyDestinationResponse({
        kind: target.kind, id: entity.id!, name: entity.name!, countryCode: entity.countryCode ?? null,
        city: entity.city ?? null, street: entity.street ?? null, postalCode: entity.postalCode ?? null,
        latitude: entity.latitude ?? null, longitude: entity.longitude ?? null,
        websiteUrl: target.park?.webSiteUrl ?? target.standaloneAttraction?.websiteUrl ?? null,
        logoImageId: target.park?.currentLogoImageId ?? null, photoImageId: target.photoImageId ?? null,
        parkStatus: target.park?.status ?? null, attractionStatus: target.standaloneAttraction?.attractionDetails?.status ?? null,
        shortDescriptions: summaries[index], distanceKilometers: target.distanceKilometers,
        estimatedTravelDurationMinutes: target.estimatedTravelDurationMinutes, proximityRank: target.proximityRank
      });
    });
    getNearby.mockReturnValue(of(compact));
    facade.load('Park', 'source');
    for (const language of languages) {
      facade.setLanguage(language);
      for (const system of ['Metric', 'Imperial'] as const) {
        preference.set(system);
        expect(facade.cards()).toEqual(expected.get(`${language}:${system}`));
      }
    }
    expect(getNearby).toHaveBeenCalledTimes(2);
  });

  it('updates distances and links without another request when units or language change', () => {
    facade.setIncludeStandalone(true);
    facade.load('Park', 'source');
    expect(facade.cards()[0].card.distanceLine).toBe('1,6 km');
    preference.set('Imperial');
    facade.setLanguage('en');
    expect(facade.cards()[0].card.distanceLine).toBe('1 mi');
    expect(facade.cards()[1].card.distanceLine).toBe('2 mi');
    expect(facade.cards()[0].detailLink?.[1]).toBe('en');
    expect(getNearby).toHaveBeenCalledTimes(1);
  });

  it('uses the published photo for standalone attractions and parks, with logo fallback', () => {
    facade.setIncludeStandalone(true);
    const targets = mixedNearbyDestinations();
    targets[0].photoImageId = 'published-photo';
    targets[1].photoImageId = 'park-photo';
    targets[1].park!.currentLogoImageId = 'park-logo';
    getNearby.mockReturnValue(of(targets));
    facade.load('Park', 'source');
    expect(facade.cards()[0].card.photoImageId).toBe('published-photo');
    expect(facade.cards()[1].card.photoImageId).toBe('park-photo');
    expect(facade.cards()[1].card.logoImageId).toBe('park-logo');

    getNearby.mockReturnValue(of(mixedNearbyDestinations()));
    facade.load('StandaloneAttraction', 'other');
    expect(facade.cards()[0].card.photoImageId).toBeNull();
  });

  it('cancels stale requests and clears cards when navigating to another source', () => {
    const first = new Subject<NearbyDestination[]>();
    const second = new Subject<NearbyDestination[]>();
    getNearby.mockReturnValueOnce(first).mockReturnValueOnce(second);
    facade.load('Park', 'source');
    first.next(mixedNearbyDestinations());
    facade.load('StandaloneAttraction', 'other');
    expect(facade.state().kind).toBe('loading');
    expect(facade.cards()).toEqual([]);
    first.next(mixedNearbyDestinations());
    expect(facade.cards()).toEqual([]);
    second.next(mixedNearbyDestinations().slice(1));
    expect(facade.cards().map(destination => destination.card.id)).toEqual(['park']);
  });

  it('excludes the current destination without excluding the other kind with the same id', () => {
    const targets = mixedNearbyDestinations();
    targets[1].park!.id = 'alpine';
    getNearby.mockReturnValue(of(targets));
    facade.load('StandaloneAttraction', 'alpine');
    expect(facade.cards()).toHaveLength(1);
    expect(facade.cards()[0].detailLink?.[2]).toBe('park');
  });

  it('handles missing coordinates, empty results and errors without stale cards', () => {
    facade.load('Park', null);
    expect(getNearby).not.toHaveBeenCalled();
    expect(facade.state().kind).toBe('empty');
    getNearby.mockReturnValue(of([]));
    facade.load('Park', 'source');
    expect(facade.state().kind).toBe('empty');
    getNearby.mockReturnValue(throwError(() => new Error('unavailable')));
    facade.load('Park', 'source');
    expect(facade.state().kind).toBe('error');
    expect(facade.cards()).toEqual([]);
  });
});
