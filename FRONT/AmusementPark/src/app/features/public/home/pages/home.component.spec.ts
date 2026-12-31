import { ComponentFixture, TestBed } from '@angular/core/testing';

import { HomeComponent } from './home.component';
import { HomeViewComponent } from './home-view.component';
import { COMMON_TEST_IMPORTS, provideCommonTestDependencies } from '@app/testing/common-test-providers';
import { HomeStateFacade } from '../state/home-state.facade';

describe('HomeComponent', () => {
  let component: HomeComponent;
  let fixture: ComponentFixture<HomeComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [...COMMON_TEST_IMPORTS, HomeComponent],
      providers: provideCommonTestDependencies(),
    }).compileComponents();

    fixture = TestBed.createComponent(HomeComponent);
    component = fixture.componentInstance;
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('exposes standalone attraction search options', () => {
    const filters = (component as unknown as {
      searchFilters: () => Array<{ options: Array<{ value: string | null }> }>;
    }).searchFilters();
    const values: Array<string | null> = filters[0].options.map((option: { value: string | null }) => option.value);

    expect(values).toContain('attractionsWithStandalone');
    expect(values).toContain('standaloneAttractions');
  });

  it('keeps the Playground editorial split and responsive content rails', () => {
    const styles: string = (
      HomeViewComponent as unknown as { ɵcmp: { styles: string[] } }
    ).ɵcmp.styles.join('\n');

    expect(styles).toContain('max-width: var(--content-max-width, 1160px)');
    expect(styles).toMatch(/\.home-hero__inner[\s\S]*grid-template-columns: minmax\(0, 1\.08fr\) minmax\(0, 0\.92fr\)[\s\S]*align-items: start/);
    expect(styles).toMatch(/\.home-hero__title[\s\S]*width: 100%[\s\S]*max-width: none[\s\S]*font-size: clamp\(39px, 5\.3vw, 74px\)/);
    expect(styles).toMatch(/\.home-hero__title-line[\s\S]*text-wrap: balance/);
    expect(styles).toMatch(/\.home-hero__spotlight[\s\S]*border-left: 3px solid var\(--v2-text\)/);
    expect(styles).toMatch(/\.home-hero-card--1[\s\S]*border-top: 5px solid var\(--v2-cat-orange\)/);
    expect(styles).toMatch(/@media \(max-width: 960px\)[\s\S]*\.home-hero__inner[\s\S]*grid-template-columns: 1fr/);
    expect(styles).toMatch(/@media \(max-width: 960px\)[\s\S]*\.home-hero__spotlight[\s\S]*border-left: 0/);
    expect(styles).toMatch(/@media \(max-width: 680px\)[\s\S]*\.home-hero__title[\s\S]*font-size: clamp\(38px, 9vw, 53px\)/);
    expect(styles).toMatch(/\.home-hero-card--1[^}]*\.home-hero-card__media[^}]*height: 205px/);
    expect(styles).toMatch(/@media \(max-width: 680px\)[\s\S]*\.home-featured__grid[\s\S]*display: flex[\s\S]*overflow-x: auto/);
    expect(styles).toMatch(/\.home-featured[^{]*>\s*app-page-state[^{]*\{[^}]*min-width: 0;[^}]*width: 100%/);
    expect(styles).toContain('scroll-snap-type: x mandatory');
    expect(styles.match(/linear-gradient\(/g)?.length).toBe(4); // + préfixe -webkit- du masque compilé
    expect(styles).not.toMatch(/(?:radial|conic)-gradient\(/);
    expect(styles).not.toMatch(/animation\s*:/);
  });

  it('keeps the compact mobile hero search composition without overflow', () => {
    const styles: string = (
      HomeViewComponent as unknown as { ɵcmp: { styles: string[] } }
    ).ɵcmp.styles.join('\n');
    const compactBlock: string = styles.slice(styles.lastIndexOf('@media (max-width: 680px)'));

    // Mobile ≤ 680 px : titre resserré, en-tête du panneau masqué, catégorie
    // et bouton compacts, marges réduites pour le premier écran.
    expect(compactBlock).toMatch(/\.home-hero__title[^{]*\{[^}]*font-size: clamp\(31px, 8\.4vw, 40px\)/);
    expect(compactBlock).toMatch(/\.app-search-panel__header[^{]*\{[^}]*display: none/);
    expect(compactBlock).toMatch(/\.app-search-panel__select-field[^{]*\{[^}]*display: flex[^}]*align-items: center/);
    expect(compactBlock).toMatch(/\.app-search-panel__submit \.app-button[^{]*\{[^}]*min-height: 44px/);
    expect(compactBlock).toMatch(/\.home-hero__search[^{]*\{[^}]*margin-top: 16px/);
    expect(compactBlock).toMatch(/\.home-hero__actions[^{]*\{[^}]*margin: 16px 0 0/);
    expect(compactBlock).toMatch(/\.home-hero__stats[^{]*\{[^}]*margin-top: 16px/);
    // Libellés longs : les colonnes peuvent rétrécir et le texte se replie.
    expect(styles).toMatch(/\.home-hero__stats[^{]*\{[^}]*grid-template-columns: repeat\(3, minmax\(0, 1fr\)\)/);
    // Recadrage mobile : photo bornée au premier écran avec fondu bas,
    // marges internes du hero desktop et mobile, photo spotlight pleine.
    expect(styles).toContain('88svh');
    expect(styles).toContain('mask-image');
    expect(styles).toMatch(/padding-inline: clamp\(22px,\s*3vw,\s*40px\)/);
    expect(styles).toContain('padding-inline: 20px');
    expect(styles).toMatch(/home-hero-card__image[\s\S]*?object-fit: cover/);
    expect(styles).toMatch(/home-hero-card__logo[\s\S]*?object-fit: contain/);
    expect(compactBlock).toMatch(/\.home-hero-stat[^{]*span[^{]*\{[^}]*overflow-wrap: anywhere/);
    // Tablette et desktop : composition deux colonnes puis une colonne à 960 px.
    expect(styles).toMatch(/@media \(max-width: 960px\)[\s\S]*\.home-hero__inner[\s\S]*grid-template-columns: 1fr/);
    expect(styles).toMatch(/\.home-hero__inner[^{]*\{[^}]*grid-template-columns: minmax\(0, 1\.08fr\) minmax\(0, 0\.92fr\)/);
    // Desktop : recherche étendue à la largeur utile des deux colonnes
    // (colonne de gauche = 54 % hors gouttière), à hauteur inchangée.
    expect(styles).toMatch(/@media \(min-width: 1101px\)[\s\S]*?\.home-hero__search[^{]*\{[^}]*width: calc\(\(100% \+ 0\.54 \* var\(--home-hero-column-gap\)\) \/ 0\.54\)/);
    // Mobile : libellé catégorie en lecture d'écran seulement, select
    // élargi pour un libellé complet dans les 8 langues.
    expect(compactBlock).toMatch(/\.app-search-panel__select-field \.app-field__label[^{]*\{[^}]*clip-path: inset\(50%\)/);
    expect(compactBlock).toMatch(/\.app-search-panel__select-field \.app-select[^{]*\{[^}]*min-width: min\(9rem, 100%\)/);
  });

  it('runs an explicit search immediately without keeping the pending live search', () => {
    vi.useFakeTimers();

    try {
      fixture.detectChanges();
      const stateFacade: HomeStateFacade = fixture.debugElement.injector.get(HomeStateFacade);
      const searchSpy = vi.spyOn(stateFacade, 'search').mockImplementation(() => undefined);

      component.onSearchInput('  Europa-Park  ');
      component.onSearchSubmit();

      expect(searchSpy).toHaveBeenCalledTimes(1);
      expect(searchSpy).toHaveBeenCalledWith('Europa-Park', '', 1, stateFacade.pageSize());

      vi.advanceTimersByTime(300);

      expect(searchSpy).toHaveBeenCalledTimes(1);
    } finally {
      fixture.destroy();
      vi.useRealTimers();
    }
  });
});
