import assert from 'node:assert/strict';
import { readFileSync, readdirSync } from 'node:fs';
import { resolve } from 'node:path';
import { runInNewContext } from 'node:vm';
import test from 'node:test';

// The design resolution chain of the "fun" design migration. During
// the preview phase (lots 0-8) these checks pinned that the mechanism
// was provably inert for the public; the lot 9 global switch (7.0.0)
// inverted the resolution (v2 by default, explicit cookies isolated
// in their own SSR cache entries, preview tooling cookie-gated). The
// lot 10 cleanup removed the preview mechanism entirely: no design
// cookie, no activation links, no SSR cache design variant, no
// preview marker, no showcase page. Lot 11 closed the migration: the
// admin exception is gone, the class is unconditional, the last
// isDesignV2 branches of the public components were unwound and the
// v1-only home spotlight chain was removed. What these checks pin
// now: the mechanism stays gone, the design applies everywhere
// including the admin, and every v2 style rule stays scoped under
// .design-v2 — plus the per-lot skin guards accumulated below.

const frontRoot = resolve(import.meta.dirname, '../..');
const serverSource = readFileSync(resolve(frontRoot, 'server.ts'), 'utf8');
const indexHtml = readFileSync(resolve(frontRoot, 'src/index.html'), 'utf8');
const designStyles = readFileSync(resolve(frontRoot, 'src/styles/_design-v2.scss'), 'utf8');
const stylesEntry = readFileSync(resolve(frontRoot, 'src/styles.scss'), 'utf8');
const weatherTemplate = readFileSync(resolve(frontRoot, 'src/app/features/public/parks/pages/park-weather-page.component.html'), 'utf8');
const parkItemsListTemplate = readFileSync(resolve(frontRoot, 'src/app/features/public/park-items/ui/park-items-list-view.component.html'), 'utf8');
const parkItemsMapSectionTemplate = readFileSync(resolve(frontRoot, 'src/app/features/public/parks/ui/park-items-map-section.component.html'), 'utf8');
const parkZoneTemplate = readFileSync(resolve(frontRoot, 'src/app/features/public/parks/ui/park-zone-view.component.html'), 'utf8');
const parkHistoryTimelineTemplate = readFileSync(resolve(frontRoot, 'src/app/features/public/history/pages/park-history-timeline-page.component.html'), 'utf8');
const parkHistoryTimelineStyles = readFileSync(resolve(frontRoot, 'src/app/features/public/history/pages/park-history-timeline-page.component.scss'), 'utf8');

test('lot 10: page cache key carries no design variant any more, consent and theme variants stay', () => {
  assert.doesNotMatch(serverSource, /readStoredDesign/);
  assert.doesNotMatch(serverSource, /design=\$\{storedDesign\}/);
  assert.doesNotMatch(serverSource, /amusementpark_design/);

  const cacheKeyStart = serverSource.indexOf('function buildPageCacheKey');
  const cacheKeyEnd = serverSource.indexOf('const consentCookiePrefix');
  assert.ok(cacheKeyStart >= 0 && cacheKeyEnd > cacheKeyStart);
  const cacheKeyBody = serverSource.slice(cacheKeyStart, cacheKeyEnd);
  assert.match(cacheKeyBody, /variants\.push\('consent=decided'\)/);
  assert.match(cacheKeyBody, /variants\.push\(`theme=\$\{storedTheme\}`\)/);
  assert.doesNotMatch(cacheKeyBody, /design=|storedDesign|readStoredDesign/);
});

test('lot 10: targeted refresh replays no design cookie, consent and theme replays stay', () => {
  const refreshStart = serverSource.indexOf('function refreshTargetedCacheKey');
  assert.ok(refreshStart >= 0);
  const refreshBody = serverSource.slice(refreshStart, refreshStart + 3000);
  assert.match(refreshBody, /refreshCookies\.push\('amusementpark_theme=light'\)/);
  assert.match(refreshBody, /refreshCookies\.push\('amusementpark_cookie_consent=accepted'\)/);
  assert.doesNotMatch(refreshBody, /design=v1|design=v2|amusementpark_design/);
});

test('lot 10: the activation links and their environment token are gone from the server', () => {
  assert.doesNotMatch(serverSource, /SSR_DESIGN_PREVIEW_TOKEN/);
  assert.doesNotMatch(serverSource, /design-preview\/activate/);
  assert.doesNotMatch(serverSource, /design-preview\/deactivate/);
  assert.doesNotMatch(serverSource, /handleDesignPreviewToggle/);
});

test('lot 11 first-paint design script: the class everywhere, admin routes included, no cookie read', () => {
  const script = indexHtml.match(/<script data-app-design-init>([\s\S]*?)<\/script>/)?.[1];
  assert.ok(script, 'index.html must carry the data-app-design-init script');
  assert.doesNotMatch(script, /amusementpark_design|document\.cookie/);

  const createElement = () => {
    const classes = new Set();
    return {
      classes,
      classList: {
        toggle(name, enabled) {
          if (enabled) { classes.add(name); } else { classes.delete(name); }
        }
      }
    };
  };

  for (const [pathname, expected] of [
    ['/fr', true],
    ['/fr/parks', true],
    ['/en', true],
    ['/fr/admin', true],
    ['/fr/admin/parks', true],
    ['/en/admin', true]
  ]) {
    const documentElement = createElement();
    const body = createElement();
    runInNewContext(script, {
      document: { documentElement, body, cookie: '' },
      window: { location: { pathname } }
    });
    assert.equal(documentElement.classes.has('design-v2'), expected, `pathname: ${pathname}`);
    assert.equal(body.classes.has('design-v2'), expected, `pathname: ${pathname}`);
  }

  assert.ok(indexHtml.indexOf('data-app-design-init') < indexHtml.indexOf('<app-root '));
});

test('lot 11 (7.1.0): the cleanup — unconditional resolution, preview tooling gone', () => {
  const designService = readFileSync(resolve(frontRoot, 'src/app/services/design/design.service.ts'), 'utf8');
  const appComponent = readFileSync(resolve(frontRoot, 'src/app/app.component.ts'), 'utf8');
  const appTemplate = readFileSync(resolve(frontRoot, 'src/app/app.component.html'), 'utf8');

  // The service applies the class unconditionally since lot 11: no
  // cookie is read anywhere, no route family is resolved any more,
  // and the preview tooling API no longer exists.
  assert.doesNotMatch(designService, /amusementpark_design|document\.cookie|get\('cookie'\)/);
  assert.doesNotMatch(designService, /hasExplicitV2DesignCookie|PreviewMarker/);
  assert.match(designService, /syncDesignWithRoute\(_url: string\)/);
  assert.doesNotMatch(designService, /isAdminRoute|segments\[1\]/);

  // AppComponent still re-syncs the class on every navigation start,
  // and the preview marker is gone from both the class and the shell.
  assert.match(appComponent, /event instanceof NavigationStart/);
  assert.match(appComponent, /this\.designService\.syncDesignWithRoute\(event\.url\)/);
  assert.doesNotMatch(appComponent, /DesignPreview|PreviewMarker|hasExplicitV2DesignCookie/);
  assert.doesNotMatch(appTemplate, /apf-design-preview-marker/);
  assert.doesNotMatch(designStyles, /apf-design-preview-marker/);
});

test('lot 1 skins the public shells and completes the primitives in the v2 scope', () => {
  // Shells (G0): the existing shell classes are restyled, templates untouched.
  for (const shellSelector of [
    '.app-public-nav',
    '.app-public-park-tree',
    '.app-public-park-trail__item',
    '.app-mobile-bottom-nav',
    '.app-public-footer',
    '.app-cookie-consent'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${shellSelector}`), `missing v2 shell rule: ${shellSelector}`);
  }

  // Completed primitives for the following lots.
  for (const primitiveSelector of [
    '.apf-ticket-button--coral',
    '.apf-ticket-button--outline',
    '.apf-chip',
    '.apf-chip--active',
    '.apf-ticket-card__stub',
    '.apf-media-card',
    '.apf-section-heading',
    '.apf-section-kicker',
    '.apf-input',
    '.apf-search',
    '.apf-pagination__item--active',
    '.apf-theme-panel--dark',
    '.apf-theme-panel--light'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${primitiveSelector}`), `missing v2 primitive rule: ${primitiveSelector}`);
  }
});

test('lot 2 skins the home page and the public lists in the v2 scope', () => {
  // Home: poster hero over the unchanged photograph, hero stats and
  // floating cards, search suggestions.
  for (const homeSelector of [
    '.home-hero__title',
    '.home-hero--has-photo .home-hero__title-line--accent',
    '.home-hero-stat',
    '.home-hero-card',
    '.home-search-suggestion'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${homeSelector}`), `missing v2 home rule: ${homeSelector}`);
  }

  // Lists: shared cards and toolbar surfaces, scoped to the lot 2 page
  // roots so the later lots keep the v1 look until their turn.
  for (const listSelector of [
    '.parks-page .ui-park-card',
    '.home-page .ui-featured-park-card',
    '.home-page .ui-search-result-card',
    '.parks-page .app-search-panel',
    '.parks-page .app-pagination .p-paginator',
    '.parks-page .app-page-state .app-empty-state',
    '.manufacturer-card',
    '.rating-ranking-list__item'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${listSelector}`), `missing v2 list rule: ${listSelector}`);
  }

  // World map: shell, filters, clusters and popups are repainted; the
  // dark theme tints the tile pane while the light theme keeps the
  // natural tiles.
  for (const mapSelector of [
    '.parks-map .app-map-shell',
    '.parks-map__filter--active',
    '.parks-map .app-leaflet-marker-cluster',
    '.parks-map .leaflet-popup-content-wrapper'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${mapSelector}`), `missing v2 map rule: ${mapSelector}`);
  }
  assert.ok(designStyles.includes('body.design-v2:not(.light-mode) .parks-map .leaflet-tile-pane'));
  assert.ok(designStyles.includes('body.design-v2.light-mode .parks-map .leaflet-tile-pane'));
});

test('lot 3 skins the park detail page in the v2 scope', () => {
  // Banner hero: poster name over the unchanged photograph, rounded
  // logo frame, night-glass meta chips, glance tiles and the action
  // row closed by the perforated line.
  for (const bannerSelector of [
    '.park-detail .park-banner',
    '.park-detail .park-banner__hero::after',
    '.park-detail .park-banner__name',
    '.park-detail .park-logo-frame',
    '.park-detail .park-banner__meta .app-chip--gold',
    '.park-detail .park-banner__actions',
    '.park-detail .park-glance__tile',
    '.park-detail .park-glance__icon',
    '.park-detail .rating-stars__star-filled',
    '.park-detail .comment-summary-link'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${bannerSelector}`), `missing v2 banner rule: ${bannerSelector}`);
  }

  // Main column: stat stubs, main photo ticket, description card and
  // the content summary cards (attractions, official zones, media).
  for (const mainSelector of [
    '.park-detail .app-stat-card',
    '.park-detail .park-main-photo__link',
    '.park-detail .park-main-photo__caption',
    '.park-detail .park-desc',
    '.park-detail .park-desc__title',
    '.park-detail .summary-card',
    '.park-detail .summary-card__count'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${mainSelector}`), `missing v2 main rule: ${mainSelector}`);
  }

  // Sidebar: ticket side cards, practical rows, location map slot,
  // sun pricing ticket, opening hours and weather cards.
  for (const sideSelector of [
    '.park-detail .park-side-card',
    '.park-detail .info-card__header',
    '.park-detail .park-info-row__link',
    '.park-detail .park-location-card .app-map-slot',
    '.park-detail .park-pricing-cta',
    '.park-detail .park-pricing-cta__icon',
    '.park-detail .park-opening-hours-card__status--open',
    '.park-detail .park-weather-card__icon'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${sideSelector}`), `missing v2 sidebar rule: ${sideSelector}`);
  }

  // Location map tiles follow the lot 2 treatment per theme.
  assert.ok(designStyles.includes('body.design-v2:not(.light-mode) .park-detail .park-location-card .leaflet-tile-pane'));
  assert.ok(designStyles.includes('body.design-v2.light-mode .park-detail .park-location-card .leaflet-tile-pane'));

  // Lifecycle notice, live panel, share panel and nearby parks.
  for (const closingSelector of [
    '.park-detail .park-lifecycle-notice',
    '.park-detail .live-panel',
    '.park-detail .public-share-panel',
    '.park-detail .public-share-button--primary',
    '.park-detail .park-nearby__switch--checked .park-nearby__switch-track',
    '.park-detail .app-distance-panel',
    '.park-detail .ui-park-card'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${closingSelector}`), `missing v2 closing rule: ${closingSelector}`);
  }

  // The detail page state lives outside the .park-detail root: it is
  // scoped by the page component element, which only this page uses.
  assert.ok(designStyles.includes('body.design-v2 app-park-detail-page .app-page-state .app-empty-state'));

  // Later lots keep the v1 look in the preview: no v2 rule may target
  // the shared components of the park detail family without the
  // .park-detail page root (the standalone attraction page reuses the
  // nearby section, the item detail the share panel).
  const unscoped = designStyles
    .split('\n')
    .filter((line) => /^\S.*\{\s*$/.test(line))
    .map((line) => line.trim())
    .filter((selector) => selector.includes('.park-nearby') || selector.includes('.public-share-panel'))
    .filter((selector) => !selector.includes('.park-detail'));
  assert.deepEqual(unscoped, []);
});

test('audit fix lot: forced-theme panels apply their own theme to every text element', () => {
  // The v1 base stylesheet colors h1-h4, p and strong from the ambient
  // theme variables; the panels must re-assert their token ink or the
  // primitives inside keep the site theme's colors.
  for (const panelTextSelector of [
    '.apf-theme-panel h1',
    '.apf-theme-panel h2',
    '.apf-theme-panel h3',
    '.apf-theme-panel h4',
    '.apf-theme-panel strong',
    '.apf-theme-panel p'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${panelTextSelector}`), `missing panel text rule: ${panelTextSelector}`);
  }
});

test('audit fix lot: the constant night footer and the disabled ticket button keep readable ink', () => {
  // The slogan base and the legal line take the footer ink, not the
  // ambient theme variables the v1 footer uses.
  assert.ok(designStyles.includes('body.design-v2 .app-public-footer__slogan-base'));
  assert.ok(designStyles.includes('body.design-v2 .app-public-footer__copy'));

  // The disabled ticket button uses explicit muted colors; a global
  // opacity washed its label below contrast in both themes.
  const disabledRule = designStyles.match(/body\.design-v2 \.apf-ticket-button:disabled,\s*body\.design-v2 \.apf-ticket-button--disabled \{([\s\S]*?)\}/)?.[1];
  assert.ok(disabledRule, 'disabled ticket button rule must exist');
  assert.doesNotMatch(disabledRule, /opacity/);
  assert.match(disabledRule, /background: var\(--v2-surface-2\)/);
  assert.match(disabledRule, /color: var\(--v2-text-muted\)/);
});

test('lot 2 corrective: photo-hero ink is re-asserted over the compiled v1 photo rules', () => {
  // The v1 home component paints the photo-hero texts in cream ink
  // from an encapsulated stylesheet whose [_ngcontent] selectors
  // outrank the lot 2 global rules, while the v2 surface backgrounds
  // apply: in the light theme the stats and the inactive featured
  // entries kept cream ink on the white surface. The corrective rules
  // must exist, scoped to the photo context, with the doubled-class
  // selectors that outrank the compiled component ones.
  for (const inkSelector of [
    '.home-page .home-hero--has-photo .home-hero-stat.home-hero-stat strong',
    '.home-page .home-hero--has-photo .home-hero-stat.home-hero-stat span',
    '.home-page .home-hero--has-photo .home-hero-card.home-hero-card',
    '.home-page .home-hero--has-photo .home-hero-card__content.home-hero-card__content strong',
    '.home-page .home-hero--has-photo .home-hero-card__content.home-hero-card__content span',
    '.home-page .home-hero--has-photo .home-hero-card__tag',
    '.home-page .home-hero--has-photo .home-hero__kicker'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${inkSelector}`), `missing photo-hero ink rule: ${inkSelector}`);
  }

  // The first entry drops its v1 translucent dark backdrop and the
  // hover keeps a v2 surface, so the re-asserted ink stays readable.
  assert.ok(designStyles.includes('.home-page .home-hero--has-photo .home-hero-card--1.home-hero-card--1'));
  assert.ok(designStyles.includes('.home-page .home-hero--has-photo .home-hero-card.home-hero-card:hover'));

  // The ghost "how it works" action takes the night-glass treatment
  // on a photo hero instead of the theme ink straight on the photo.
  const ghostRule = designStyles.match(/body\.design-v2 \.home-page \.home-hero--has-photo \.app-button--ghost \{([\s\S]*?)\}/)?.[1];
  assert.ok(ghostRule, 'photo-hero ghost rule must exist');
  assert.match(ghostRule, /background: rgba\(14, 26, 51, 0\.88\)/);
  assert.match(ghostRule, /color: #f7f3e8/);
});

test('lot 2 corrective: home search panel geometry, map clusters and controls, parks hero and toolbar', () => {
  // Home search panel, desktop only: real padding inside the v2 card
  // (tightened by the 6.1.24 compaction, with the panel gap), no
  // duplicate pill paint on the submit wrapper, natural button
  // height — the compact mobile panel is untouched.
  assert.match(designStyles, /@media \(min-width: 681px\) \{\s*\.home-page \.home-command-center \.app-search-panel \{\s*gap: 0\.8rem;\s*padding: 0\.85rem 1rem 0\.95rem;/);
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel__submit \{\s*background: transparent;\s*box-shadow: none;/);
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel__submit \.app-button \{\s*height: auto;/);

  // Large clusters step their count down so three digits stay inside
  // the circle; the zoom bar takes the constant cream control surface.
  assert.ok(designStyles.includes('body.design-v2 .parks-map .app-leaflet-marker-cluster--large .app-leaflet-marker-cluster__count'));
  const zoomRule = designStyles.match(/body\.design-v2 \.parks-map \.leaflet-bar a \{[^}]*background: #f7f3e8;[^}]*\}/)?.[0];
  assert.ok(zoomRule, 'zoom controls must take the cream control surface');

  // Parks hero: tightened padding on desktop widths only.
  assert.match(designStyles, /@media \(min-width: 961px\) \{\s*\.parks-hero\.app-surface \{\s*padding: 2rem 2\.25rem 1\.75rem;/);

  // Parks toolbar: the filter row cannot push a field out of the
  // panel — grid children may shrink and fields stay inside.
  assert.ok(designStyles.includes('body.design-v2 .parks-page .app-search-panel__grid > *'));
  assert.ok(designStyles.includes('body.design-v2 .parks-page .app-search-panel .app-select'));
});

test('recette corrective: shell controls, badges and card geometry breathe in the v2 scope', () => {
  // Menu pills no longer touch the v1 separator bars.
  assert.match(designStyles, /body\.design-v2 \.app-public-nav__links \{\s*gap: 0\.5rem;/);
  assert.ok(designStyles.includes('body.design-v2 .app-public-nav__links > li > a'));

  // Footer version badge and the page jump button take explicit v2
  // surfaces instead of the v1 white soft chip / white pill.
  const footerBadgeRule = designStyles.match(/body\.design-v2 \.app-public-footer__badges \.chip \{[^}]*background: #1a2c4d;[^}]*\}/)?.[0];
  assert.ok(footerBadgeRule, 'footer version badge must carry the night surface');
  assert.ok(designStyles.includes('body.design-v2 .page-jump-button'));

  // Theme switcher: full v2 pill control, larger icon.
  const themeButtonRule = designStyles.match(/body\.design-v2 \.theme-icon-button \{[^}]*border-radius: var\(--v2-radius-pill\);[^}]*\}/)?.[0];
  assert.ok(themeButtonRule, 'theme switcher must take the v2 pill treatment');

  // Primary hover keeps night ink on sun in every migrated scope.
  assert.ok(designStyles.includes('body.design-v2 .home-page .app-button--primary.app-button--primary:hover'));
  assert.ok(designStyles.includes('body.design-v2 .park-detail .app-button--primary.app-button--primary:hover'));

  // Card chip rows (type and counts) take explicit v2 pairs, and the
  // park card description clamps with an ellipsis instead of a hard cut.
  assert.ok(designStyles.includes('body.design-v2 .home-page .ui-featured-park-card__chips .app-chip--rose'));
  assert.match(designStyles, /body\.design-v2 \.home-page \.ui-park-card__description,\s*body\.design-v2 \.parks-page \.ui-park-card__description,\s*body\.design-v2 \.park-detail \.ui-park-card__description \{\s*display: -webkit-box;\s*-webkit-box-orient: vertical;\s*-webkit-line-clamp: 3;/);

  // Card footers breathe below the perforated line.
  assert.ok(designStyles.includes('body.design-v2 .home-page .ui-featured-park-card__footer'));
});

test('recette corrective: home hero, search panels and list heroes geometry', () => {
  // Stats: real card row (gap, no strip separators, breathing
  // padding, centred content) extended to the search width on
  // desktop, exactly like the v1 search width computation.
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-hero__stats \{\s*gap: 1rem;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-hero-stat \{\s*align-content: center;\s*gap: 0\.35rem;\s*padding: 1\.1rem 1\.25rem;/);
  assert.match(designStyles, /@media \(min-width: 1101px\) \{\s*\.home-page \.home-hero__stats \{\s*width: calc\(\(100% \+ 0\.54 \* var\(--home-hero-column-gap\)\) \/ 0\.54\);/);

  // Hero title lines get room and the outlined line a night shadow.
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-hero__title-line \{\s*max-width: 20ch;/);
  assert.ok(designStyles.includes('drop-shadow(0 2px 10px rgba(14, 26, 51, 0.55))'));

  // Home search panel: v2-owned grid (four tracks since 6.1.24,
  // the clear action rides on the bar row), field wrappers as the
  // visible fields, borderless inner inputs, comfortable submit
  // padding.
  assert.match(designStyles, /grid-template-columns: minmax\(0, 1fr\) minmax\(11rem, 0\.42fr\) minmax\(10rem, auto\) auto;/);
  assert.ok(designStyles.includes('.home-page .home-command-center .app-search-panel__search-field'));
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel__submit \.app-button \{\s*padding: 0\.8rem 1\.75rem;/);

  // Parks toolbar: zeroed grid floors in both layouts.
  assert.match(designStyles, /@media \(min-width: 1180px\) \{\s*\.parks-page \.parks-toolbar \.app-search-panel__grid \{\s*grid-template-columns: minmax\(0, 1fr\);/);
  assert.match(designStyles, /grid-template-columns: minmax\(0, 1\.45fr\) repeat\(5, minmax\(0, 1fr\)\) auto;/);

  // The v1 panel top rule is gone and the selects draw a v2 chevron.
  assert.ok(designStyles.includes('body.design-v2 .parks-page .app-search-panel::before'));
  assert.match(designStyles, /body\.design-v2 \.home-page \.app-search-panel \.app-select,\s*body\.design-v2 \.parks-page \.app-search-panel \.app-select \{\s*appearance: none;/);

  // List heroes: stretched parks stats, wider lead, painted and
  // capped manufacturers hero.
  assert.match(designStyles, /body\.design-v2 \.parks-hero__top \{\s*align-items: stretch;/);
  assert.match(designStyles, /body\.design-v2 \.parks-hero__lead \{\s*max-width: 68ch;/);
  assert.match(designStyles, /body\.design-v2 \.manufacturers-hero \{\s*max-width: 72rem;/);
});

test('recette corrective: maps, park detail, forced panels and share panel', () => {
  // Attribution shifted clear of the page jump button; the location
  // marker head becomes round like the world map one.
  assert.match(designStyles, /body\.design-v2 \.parks-map \.leaflet-control-attribution,\s*body\.design-v2 \.park-detail \.park-location-card \.leaflet-control-attribution \{\s*margin-right: 4\.25rem;/);
  assert.ok(designStyles.includes('body.design-v2 .park-detail .park-location-card .app-leaflet-marker__head'));

  // Sidebar values wrap balanced.
  assert.match(designStyles, /body\.design-v2 \.park-detail \.park-info-row dd \{\s*text-wrap: balance;/);

  // Forced panels: explicit hex pairs for badges and the disabled
  // button, in the dark panel and the light panel alike.
  assert.match(designStyles, /body\.design-v2 \.apf-theme-panel--dark \.apf-category-badge \{\s*background: #22355a;/);
  assert.match(designStyles, /body\.design-v2 \.apf-theme-panel--light \.apf-category-badge \{\s*background: #fff3d6;/);
  assert.ok(designStyles.includes('body.design-v2 .apf-theme-panel--dark .apf-ticket-button:disabled'));
  assert.ok(designStyles.includes('body.design-v2 .apf-theme-panel--light .apf-ticket-button:disabled'));

  // Share panel: complete v2 treatment in the home and parks list
  // scopes too (lot 3 only painted it inside park detail), hover
  // states and QR block included.
  assert.ok(designStyles.includes('body.design-v2 .home-page .public-share-panel,'));
  assert.ok(designStyles.includes('body.design-v2 .parks-page .public-share-panel,'));
  assert.ok(designStyles.includes('body.design-v2 .home-page .public-share-button:hover'));
  assert.ok(designStyles.includes('body.design-v2 .parks-page .public-share-panel__qr'));
});

test('hero/search refonte: the template emits each block once, in the v2 order', () => {
  const homeTemplate = readFileSync(
    resolve(frontRoot, 'src/app/features/public/home/pages/home-view.component.html'),
    'utf8',
  );
  const homeComponent = readFileSync(
    resolve(frontRoot, 'src/app/features/public/home/pages/home-view.component.ts'),
    'utf8',
  );

  // Since lot 11 the variant is unconditional: the view no longer
  // consults the DesignService and carries no design branch at all.
  assert.doesNotMatch(homeComponent, /DesignService|isDesignV2/);
  assert.doesNotMatch(homeTemplate, /isDesignV2|heroSpotlightBlock|heroFeaturedParks/);

  // Each reordered block has exactly one template definition and is
  // emitted through exactly one outlet, in the validated v2 order:
  // title, actions, stats, search, then results and suggestions.
  for (const blockName of ['heroActionsBlock', 'heroStatsBlock', 'suggestionsShellBlock', 'searchResultsBlock']) {
    assert.equal(homeTemplate.split(`<ng-template #${blockName}>`).length - 1, 1, `single definition for ${blockName}`);
    assert.equal(homeTemplate.split(`[ngTemplateOutlet]="${blockName}"`).length - 1, 1, `single outlet for ${blockName}`);
  }
});

test('hero/search refonte: order geometry, one search block and breathing pills in the v2 scope', () => {
  // The stats band folds its v1 strip margin in the new position,
  // and the results and shell lose the v1 rules that closed the
  // empty band between the search and its results.
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-hero__stats \{\s*margin-top: 0;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-results \{\s*border-top: 0;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-command-center-shell \{\s*padding-block: 0;\s*border-bottom: 0;/);

  // The spotlight stack at page level: hero furniture removed, the
  // stack sizes to its own rows (no min-height coupling, no overlap
  // with the widened search panel).
  assert.match(designStyles, /body\.design-v2 \.home-page > \.home-hero__spotlight \{\s*padding-top: 0;\s*padding-left: 0;\s*border-top: 0;\s*border-left: 0;/);
  assert.match(designStyles, /body\.design-v2 \.home-page > \.home-hero__spotlight \.home-floating-stack \{\s*min-height: 0;\s*gap: 0\.85rem;/);

  // The mockup pill geometry on every painted label of the zone.
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-hero-card__tag \{\s*display: inline-flex;\s*align-items: center;\s*justify-content: center;\s*max-width: 100%;\s*min-height: 2\.375rem;\s*padding: 0\.625rem 1\.125rem;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.ui-search-result-card__category \{\s*min-height: 2\.375rem;\s*padding: 0\.625rem 1\.125rem;/);
  assert.ok(designStyles.includes('body.design-v2 .home-page .ui-search-result-card .app-chip'));
  assert.ok(designStyles.includes('body.design-v2 .home-page .home-search-suggestion__category'));

  // On small screens the hero tag takes its own line under the card
  // text instead of being squeezed against the right edge.
  assert.match(designStyles, /@media \(max-width: 680px\) \{\s*\.home-page \.home-hero-card__tag \{\s*grid-column: 2 \/ 4;\s*grid-row: 2;/);

  // The outlined title word pairs its cream fill with a night
  // stroke so it survives a bright photograph.
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-hero--has-photo \.home-hero__title-line--outline \{\s*color: #f7f3e8;\s*-webkit-text-stroke: 2px var\(--v2-night\);/);

  // One search block on desktop: the grid is the bar (one framed
  // surface), the fields are borderless with a single divider, the
  // submit pill is inset at the right end and (since 6.1.24) the
  // clear action is a real pill button on the same row.
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel__grid \{\s*gap: 0;\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel__select-field \{\s*border: 0;\s*border-inline-start: 1px solid var\(--v2-line\);\s*background: transparent;/);
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel__clear \.app-button \{\s*flex: 1 1 auto;\s*height: auto;\s*min-height: 0;\s*padding: 0\.6rem 1\.1rem;\s*border: 2px solid var\(--v2-line\);/);
});

test('search panel 6.1.24: clear on the bar row, compact panel, floating autocomplete, icon clears the text', () => {
  // Four tracks on desktop: field, filter, submit, clear — the
  // clear action no longer wraps to its own footer row, and the
  // field wrappers and the panel itself shed their surplus padding.
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel__grid \{\s*grid-template-columns: minmax\(0, 1fr\) minmax\(11rem, 0\.42fr\) minmax\(10rem, auto\) auto;/);
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel__search-field,\s*\.home-page \.home-command-center \.app-search-panel__select-field \{\s*padding: 0\.55rem 0\.9rem;/);
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel \{\s*gap: 0\.8rem;\s*padding: 0\.85rem 1rem 0\.95rem;/);

  // The dropdown can only float if its two v1 clipping ancestors
  // let it paint outside, and the hero stacking context must stay
  // above the sections that follow it on the page.
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-hero \{\s*overflow: visible;\s*z-index: 3;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-command-center \.app-search-panel \{\s*overflow: visible;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-command-center \.app-search-panel__search-field \{\s*position: relative;/);

  // The suggestions are a floating v2 card under the field, never
  // in the flow, and the empty state stays hidden even though the
  // container now carries its own paint.
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-search-autocomplete-list \{\s*position: absolute;\s*top: calc\(100% \+ 0\.4rem\);\s*inset-inline: 0;\s*z-index: 6;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-search-autocomplete-list\[hidden\] \{\s*display: none;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-search-autocomplete__label \{\s*color: var\(--v2-coral\);/);

  // The typed text starts after the field icon instead of sliding
  // under the magnifier.
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-command-center \.app-search-panel \.ui-field-input--with-icon \.app-input \{\s*padding-inline-start: 1\.6rem;/);
});

test('search panel 6.1.25: clear really on the bar row, full-size submit, dismissible dropdown, v2 mobile interior', () => {
  const homeTemplate = readFileSync(
    resolve(frontRoot, 'src/app/features/public/home/pages/home-view.component.html'),
    'utf8',
  );
  const homeView = readFileSync(
    resolve(frontRoot, 'src/app/features/public/home/pages/home-view.component.ts'),
    'utf8',
  );

  // Desktop: the v1 command-centre placement of the clear action
  // (grid-column: 1 / -1 — its own full row under the bar) is
  // explicitly reset into the grid's fourth track, and the submit
  // button leaves the v1 compact size for its real v2 size.
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel__clear \{\s*grid-column: auto;\s*justify-self: stretch;/);
  assert.match(designStyles, /\.home-page \.home-command-center \.app-search-panel__submit \.app-button \{\s*flex: 1 1 auto;\s*height: auto;\s*font-size: 0\.95rem;/);

  // The floating dropdown carries a close cross, rendered only in
  // v2; the hidden state honours the dismissal, and the next
  // keystroke reopens the dropdown.
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-search-autocomplete-list__close \{\s*position: absolute;\s*top: 0\.35rem;\s*inset-inline-end: 0\.35rem;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-search-autocomplete \{\s*min-height: 2\.5rem;\s*padding: 0\.45rem 0\.7rem;\s*padding-inline-end: 2\.25rem;/);
  assert.ok(homeTemplate.includes('class="home-search-autocomplete-list__close"'));
  assert.ok(homeTemplate.includes('[hidden]="parkAutocompleteSuggestions.length === 0 || autocompleteDismissed()"'));
  assert.ok(homeView.includes('protected readonly autocompleteDismissed = signal<boolean>(false);'));
  assert.ok(homeView.includes('this.autocompleteDismissed.set(false);\n    this.searchInputChanged.emit(value);'));

  // Mobile: the v2 language covers the panel interior too — airy
  // panel, full-size sun submit, and the clear action as a real
  // pill button with no underline left.
  const mobileStart = designStyles.indexOf('@media (max-width: 680px) {\n    .home-page .home-command-center .app-search-panel {');
  assert.ok(mobileStart >= 0);
  const mobileBlock = designStyles.slice(mobileStart, mobileStart + 4000);
  assert.match(mobileBlock, /\.home-page \.home-command-center \.app-search-panel \{\s*gap: 0\.9rem;\s*padding: 1rem;/);
  assert.match(mobileBlock, /\.home-page \.home-command-center \.app-search-panel__submit \.app-button \{\s*min-height: 2\.75rem;\s*padding: 0\.7rem 1\.4rem;\s*font-size: 0\.95rem;/);
  assert.match(mobileBlock, /\.home-page \.home-command-center \.app-search-panel__clear \.app-button \{\s*width: 100%;\s*min-height: 2\.75rem;\s*padding: 0\.6rem 1\.1rem;\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-pill\);\s*background: transparent;\s*color: var\(--v2-text\);\s*font-size: 0\.85rem;\s*font-weight: 600;\s*text-decoration: none;/);
});

test('home 6.1.24 extensions (lot 11: spotlight chain removed): no spotlight anywhere, mobile rails advertise swipe', () => {
  const homeTemplate = readFileSync(
    resolve(frontRoot, 'src/app/features/public/home/pages/home-view.component.html'),
    'utf8',
  );
  const homeParent = readFileSync(
    resolve(frontRoot, 'src/app/features/public/home/pages/home.component.ts'),
    'utf8',
  );
  const homeFacade = readFileSync(
    resolve(frontRoot, 'src/app/features/public/home/state/home-state.facade.ts'),
    'utf8',
  );
  const latestTemplate = readFileSync(
    resolve(frontRoot, 'src/app/features/public/home/pages/home-latest-content.component.html'),
    'utf8',
  );

  // The spotlight (« Aperçu des parcs mis en avant ») is gone since
  // lot 11: the v2 switch made its dedicated chain unreachable (the
  // block was only ever emitted by the v1 hero), so the template
  // block, the dedicated facade call and the random-parks port were
  // removed. The featured-parks call stays (it also feeds the hero
  // photo), with no exclusion parameter left.
  assert.doesNotMatch(homeTemplate, /heroSpotlightBlock|heroFeaturedParks/);
  assert.doesNotMatch(homeParent, /DesignService|isDesignV2|heroFeaturedParks/);
  assert.equal(homeParent.split('loadFeaturedParks(language)').length - 1, 1);
  assert.equal(homeParent.split('loadFeaturedParks(this.currentLang())').length - 1, 1);
  assert.ok(homeFacade.includes('loadFeaturedParks(currentLanguage: string): void'));
  assert.doesNotMatch(homeFacade, /loadHeroParks|heroParks|getRandomVisibleParks|includeHeroSpotlight/);
  assert.ok(homeFacade.includes('this.homeApiService.getFeaturedParks([], 3'));

  // Swipe affordance: every home rail renders v2 progress dots and
  // reports its native scroll position; the v2 mobile geometry leaves
  // the next card peeking at the edge and shows the dots only there.
  assert.ok(homeTemplate.includes('(scroll)="onFeaturedCarouselScroll($event)"'));
  assert.ok(homeTemplate.includes('home-carousel-dots'));
  assert.ok(latestTemplate.includes('(scroll)="onLatestParksCarouselScroll($event)"'));
  assert.ok(latestTemplate.includes('(scroll)="onLatestArticlesCarouselScroll($event)"'));
  assert.equal(latestTemplate.split('home-carousel-dots').length - 1, 6);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-carousel-dots \{\s*display: none;/);
  assert.ok(designStyles.includes('.home-page .home-featured__grid > app-ui-featured-park-card,'));
  assert.ok(designStyles.includes('.home-page .home-latest__grid > app-ui-article-card'));
  assert.match(designStyles, /flex: 0 0 min\(78%, 20rem\);/);
  assert.match(designStyles, /\.home-page \.home-carousel-dots \{\s*display: flex;\s*justify-content: center;/);
  assert.match(designStyles, /\.home-page \.home-carousel-dots__dot--active \{\s*background: var\(--v2-coral\);/);
});

test('lot 4 skins the eleven park subpages in the v2 scope', () => {
  // Shared building blocks first: buttons, kickers and the subpage
  // hero on every subpage scope of this lot.
  for (const scope of [
    '.park-zones-page',
    '.park-zone-page',
    '.park-items-page',
    '.park-images-page',
    '.park-map-page',
    '.park-weather-page',
    '.park-opening-hours-page',
    '.park-pricing-page',
    'app-park-videos-page',
    'app-park-video-page',
    '.comments-page--park'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${scope} .app-button--primary`), `missing v2 primary button rule: ${scope}`);
    assert.ok(designStyles.includes(`body.design-v2 ${scope} .app-kicker`), `missing v2 kicker rule: ${scope}`);
  }

  // The shared subpage hero is skinned through the page roots of this
  // lot only, never globally: the history heroes (lot 6) and the item
  // images hero (lot 5) reuse the component and keep the v1 skin.
  for (const heroScope of [
    '.park-zones-page',
    '.park-items-page',
    '.park-images-page',
    '.park-map-page',
    '.park-weather-page',
    '.park-opening-hours-page',
    '.park-pricing-page',
    'app-park-videos-page',
    '.comments-page--park'
  ]) {
    assert.ok(
      designStyles.includes(`body.design-v2 ${heroScope} .park-subpage-hero-banner--has-photo .park-subpage-hero-banner__content h1`),
      `missing v2 subpage hero title rule: ${heroScope}`
    );
  }
  const globalHero = designStyles
    .split('\n')
    .filter((line) => /^\S.*\{\s*$/.test(line))
    .map((line) => line.trim())
    .filter((selector) => selector.startsWith('body.design-v2 .park-subpage-hero-banner'));
  assert.deepEqual(globalHero, []);

  // Zones and zone: ticket cards, the zone hero panel, stat stubs and
  // the Leaflet treatment.
  for (const zoneSelector of [
    '.park-zones-page .zone-card',
    '.park-zones-page .zones-search__field',
    '.park-zone-page .zone-hero',
    '.park-zone-page .app-stat-card',
    '.park-zone-page .zone-map'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${zoneSelector}`), `missing v2 zone rule: ${zoneSelector}`);
  }
  assert.ok(designStyles.includes('body.design-v2:not(.light-mode) .park-zone-page .leaflet-tile-pane'));
  assert.ok(designStyles.includes('body.design-v2.light-mode .park-map-page .leaflet-tile-pane'));

  // Items: workbench, shared search panel, item cards and pagination.
  for (const itemsSelector of [
    '.park-items-page .results-workbench',
    '.park-items-page .app-search-panel',
    '.park-items-page .ui-item-card',
    '.park-zone-page .ui-item-card',
    '.park-items-page .app-pagination .p-paginator'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${itemsSelector}`), `missing v2 items rule: ${itemsSelector}`);
  }

  // Images and map: segmented tabs, the photo carousel scoped to the
  // park images page, official map cards and the items map panel.
  for (const mediaSelector of [
    '.park-images-page .ui-segmented-tabs__tab.is-active',
    '.park-images-page .photo-carousel-panel',
    '.park-images-page .photo-carousel-axis--active',
    '.park-map-page .official-map-card',
    '.park-map-page .park-items-map'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${mediaSelector}`), `missing v2 media rule: ${mediaSelector}`);
  }

  // Weather and opening hours: board and chart inks, weekly card,
  // calendar tones and the day detail.
  for (const practicalSelector of [
    '.park-weather-page .park-weather-board',
    '.park-weather-page .park-weather-chart__line--max',
    '.park-opening-hours-page .park-opening-hours-card',
    '.park-opening-hours-page .park-opening-hours-cell--selected',
    '.park-opening-hours-page .park-opening-hours-day-detail'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${practicalSelector}`), `missing v2 practical rule: ${practicalSelector}`);
  }

  // Pricing: breadcrumb pills, price ticket cards and history chart.
  for (const pricingSelector of [
    '.park-pricing-page .park-pricing-breadcrumb a',
    '.park-pricing-page .park-price-card',
    '.park-pricing-page .park-pricing-history-chart__line--gate'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${pricingSelector}`), `missing v2 pricing rule: ${pricingSelector}`);
  }

  // Videos: the shared views are scoped by the park page hosts, so
  // the item video pages (lot 5) keep the v1 skin.
  for (const videoSelector of [
    'app-park-videos-page .public-video-list__tab.is-active',
    'app-park-videos-page .public-video-card',
    'app-park-video-page .public-video-watch__header',
    'app-park-video-page .public-video-watch__nav'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${videoSelector}`), `missing v2 video rule: ${videoSelector}`);
  }
  const itemVideoRules = designStyles
    .split('\n')
    .filter((line) => /^\S.*\{\s*$/.test(line))
    .map((line) => line.trim())
    .filter((selector) => selector.includes('app-park-item-video'));
  assert.deepEqual(itemVideoRules, []);

  // Comments: the shared page is isolated by the park-only marker
  // class, bound in the template from the thread target; no v2 rule
  // may target the bare comments page (item comments, lot 5).
  const commentsTemplate = readFileSync(
    resolve(frontRoot, 'src/app/features/public/comments/pages/comments-page.component.html'),
    'utf8'
  );
  assert.ok(commentsTemplate.includes(`[class.comments-page--park]="currentThread.targetType === 'Park'"`));
  for (const commentSelector of [
    '.comments-page--park .comment-editor',
    '.comments-page--park .comment-card',
    '.comments-page--park .comment-card--official'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${commentSelector}`), `missing v2 comment rule: ${commentSelector}`);
  }
  const bareComments = designStyles
    .split('\n')
    .filter((line) => /^\S.*\{\s*$/.test(line))
    .map((line) => line.trim())
    .filter((selector) => selector.includes('.comments-page') && !selector.includes('.comments-page--park'));
  assert.deepEqual(bareComments, []);

  // The share panel treatment reaches every subpage that renders it
  // (the pricing page renders none).
  for (const shareScope of [
    '.park-zones-page',
    '.park-zone-page',
    '.park-items-page',
    '.park-images-page',
    '.park-map-page',
    '.park-weather-page',
    '.park-opening-hours-page',
    'app-park-videos-page',
    'app-park-video-page',
    '.comments-page--park'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${shareScope} .public-share-panel,`), `missing v2 share panel rule: ${shareScope}`);
  }
});

test('lot 6.2.2: the parks list card shows its category counters only in v2', () => {
  const cardStyles = readFileSync(resolve(frontRoot, 'src/styles/_cards.scss'), 'utf8');
  const cardTemplate = readFileSync(
    resolve(frontRoot, 'src/app/ui/cards/park-card/ui-park-card.component.html'),
    'utf8'
  );
  const cardMapper = readFileSync(
    resolve(frontRoot, 'src/app/shared/utils/mapping/park-card.mapper.ts'),
    'utf8'
  );

  // The counters ride along in the card markup, but v1 never shows
  // them: its presentation stays exactly as it is until the global
  // switch, and only the v2 scope turns the row on, on the parks list.
  assert.match(cardStyles, /\.ui-park-card__metrics \{\s*display: none;\s*\}/);
  assert.match(designStyles, /body\.design-v2 \.parks-page \.ui-park-card__metrics \{\s*display: flex;/);
  assert.ok(designStyles.includes('body.design-v2 .parks-page .ui-park-card__metrics .app-chip'));
  assert.ok(designStyles.includes('border-radius: var(--v2-radius-pill);'));

  // Same presentation as the home featured card counts: one soft chip
  // per counter, count first, pluralized category label.
  assert.ok(cardTemplate.includes('class="ui-park-card__metrics"'));
  assert.ok(cardTemplate.includes('metric.labelKey | localizedPlural:metric.count'));

  // The display rule is the owner's: a counter exists only when the
  // park really has items in the category — absent or zero is omitted.
  assert.ok(cardMapper.includes('park.countsByCategory'));
  assert.ok(cardMapper.includes('entry.count > 0'));
});

test('lot 5 skins the park item detail page and its subpages in the v2 scope', () => {
  // Shared blocks first: the item detail scope joins the shared
  // selector lists (buttons, kicker, section headers, rating,
  // lifecycle, live panel, page states, related item cards).
  for (const sharedSelector of [
    '.park-item-detail .app-button--primary',
    '.park-item-detail .app-kicker',
    '.park-item-detail .app-section-header__title',
    '.park-item-detail .rating-stars__star-filled',
    '.park-item-detail .comment-summary-link',
    '.park-item-detail .park-lifecycle-notice',
    '.park-item-detail .live-panel',
    '.park-item-detail .ui-item-card',
    'app-park-item-detail-page .app-page-state .public-empty-state'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${sharedSelector}`), `missing v2 item detail rule: ${sharedSelector}`);
  }

  // The share panel treatment reaches the detail page and the item
  // subpages, like every migrated scope before them.
  for (const scope of ['.park-item-detail', '.park-item-subpage']) {
    assert.ok(designStyles.includes(`body.design-v2 ${scope} .public-share-panel,`), `missing v2 share panel rule: ${scope}`);
  }

  // Hero: one ticket surface whose top rule keeps the element's real
  // tone colour (--item-tone, already set by the v1 styles from the
  // item type) instead of a category colour invented by the skin.
  assert.match(
    designStyles,
    /\.park-item-detail \.item-detail-hero \{\s*background: var\(--v2-surface\);\s*border: 2px solid var\(--v2-line\);\s*border-top: 6px solid var\(--item-tone, var\(--v2-sun\)\);/
  );
  for (const heroSelector of [
    '.park-item-detail .item-detail-hero__photo',
    '.park-item-detail .item-detail-hero__sibling',
    '.park-item-detail .item-spec',
    '.park-item-detail .item-main-photo',
    '.park-item-detail .passport-ride'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${heroSelector}`), `missing v2 item hero rule: ${heroSelector}`);
  }

  // Access conditions keep their own real tone (--access-tone, set by
  // the v1 styles per condition type) as their side rule.
  assert.match(designStyles, /\.park-item-detail \.access-condition-card \{[^}]*border-left: 6px solid var\(--access-tone, var\(--v2-sky\)\);/);

  // Subpages: one shared scope, carried by a host class on the three
  // item subpage components and by a class binding on the comments
  // page when its thread targets a park item (the park thread keeps
  // its own lot 4 marker, asserted above).
  for (const pageFile of [
    'src/app/features/public/park-items/pages/park-item-images-page.component.ts',
    'src/app/features/public/park-items/pages/park-item-videos-page.component.ts',
    'src/app/features/public/park-items/pages/park-item-video-page.component.ts'
  ]) {
    const pageSource = readFileSync(resolve(frontRoot, pageFile), 'utf8');
    assert.ok(pageSource.includes(`host: { class: 'park-item-subpage' }`), `missing park-item-subpage host class: ${pageFile}`);
  }
  const commentsTemplate = readFileSync(
    resolve(frontRoot, 'src/app/features/public/comments/pages/comments-page.component.html'),
    'utf8'
  );
  assert.ok(commentsTemplate.includes(`[class.park-item-subpage]="currentThread.targetType === 'ParkItem'"`));

  // Subpage specifics: the photo carousel, the video list and watch
  // views, and the comments skin behind the item marker only.
  for (const subpageSelector of [
    '.park-item-subpage .photo-carousel__thumb--active',
    '.park-item-subpage .photo-carousel-lightbox',
    '.park-item-subpage .public-video-list__tab.is-active',
    '.park-item-subpage .public-video-card__play',
    '.park-item-subpage .public-video-watch__player',
    '.park-item-subpage .comment-editor',
    '.park-item-subpage .comment-card--official',
    '.park-item-subpage .leaflet-container'
  ]) {
    assert.ok(designStyles.includes(`body.design-v2 ${subpageSelector}`), `missing v2 item subpage rule: ${subpageSelector}`);
  }
});

test('every v2 style rule is scoped under the design-v2 class', () => {
  const topLevelSelectors = designStyles
    .split('\n')
    .filter((line) => /^\S.*\{\s*$/.test(line))
    .map((line) => line.trim());
  assert.ok(topLevelSelectors.length > 0);
  for (const selector of topLevelSelectors) {
    assert.ok(selector.startsWith('body.design-v2'), `unscoped v2 selector: ${selector}`);
  }
  assert.match(stylesEntry, /@use "styles\/design-v2";/);
});
test('lot 6.1.27 corrective: park card detail blocks repainted, coordinates leave the list card', () => {
  const parkCardTemplate = readFileSync(
    resolve(frontRoot, 'src/app/ui/cards/park-card/ui-park-card.component.html'),
    'utf8',
  );

  // The detail blocks (address, distance, travel time) kept the v1
  // block paint through lots 2 and 3: the v2 file repainted the card,
  // its labels and its footer, never the blocks themselves. They now
  // take the v2 surface, line and radius in the three card scopes,
  // and their value ink follows the v2 text color.
  assert.match(designStyles, /body\.design-v2 \.home-page \.ui-park-card__detail,\s*body\.design-v2 \.parks-page \.ui-park-card__detail,\s*body\.design-v2 \.park-detail \.ui-park-card__detail \{\s*padding: 0\.85rem 0\.95rem;\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.ui-park-card__detail strong,\s*body\.design-v2 \.parks-page \.ui-park-card__detail strong,\s*body\.design-v2 \.park-detail \.ui-park-card__detail strong \{\s*color: var\(--v2-text\);/);

  // Raw GPS coordinates leave the parks list card in v2 only: the
  // block carries its own modifier class (no v1 rule uses it, so v1
  // renders exactly as before) and the hide rule is scoped to the
  // parks page root alone — park detail keeps the block.
  assert.ok(parkCardTemplate.includes('ui-park-card__detail ui-park-card__detail--coordinates'));
  assert.match(designStyles, /body\.design-v2 \.parks-page \.ui-park-card__detail--coordinates \{\s*display: none;/);
  assert.ok(!designStyles.includes('.park-detail .ui-park-card__detail--coordinates'));
  assert.ok(!designStyles.includes('.home-page .ui-park-card__detail--coordinates'));

  // Same shared v1 block rule, adjacent surfaces: the distance panel
  // metrics inside the park detail nearby section and the fact pills
  // inside the manufacturer card are repainted with their hosts.
  assert.match(designStyles, /body\.design-v2 \.park-detail \.app-distance-panel__metric \{\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.manufacturers-page \.manufacturer-card__facts span \{\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-pill\);/);

  // Mobile bottom navigation (lot 1 shell): the v2 active rule only
  // repainted the ink and the icon pill, so the v1 active background
  // (old surface block) and orange top rule showed behind the pill.
  // The active item now sits on the bar surface; no v1 hover or
  // focus background exists on these items to migrate.
  assert.match(designStyles, /body\.design-v2 \.app-mobile-bottom-nav__item\.active \{\s*color: var\(--v2-text\);\s*font-weight: 700;\s*background: transparent;\s*border-top-color: transparent;/);
});

test('every v2 style rule is scoped under the design-v2 class', () => {
  const topLevelSelectors = designStyles
    .split('\n')
    .filter((line) => /^\S.*\{\s*$/.test(line))
    .map((line) => line.trim());
  assert.ok(topLevelSelectors.length > 0);
  for (const selector of topLevelSelectors) {
    assert.ok(selector.startsWith('body.design-v2'), `unscoped v2 selector: ${selector}`);
  }
  assert.match(stylesEntry, /@use "styles\/design-v2";/);
});

test('lot 6.1.29 corrective: trail band repainted, breadcrumb pills breathe, mobile footer gap, home stats on one line', () => {
  // Point 1 — the park trail band: lot 1 repainted the pills but
  // never the band, which kept the v1 topbar paint (the old
  // theme's near-black green in the dark theme). The band now
  // takes the v2 page background and the v2 line.
  assert.match(designStyles, /body\.design-v2 \.app-public-park-trail \{\s*background: var\(--v2-bg\);\s*border-bottom-color: var\(--v2-line\);/);

  // Point 2 — breadcrumb pills: the v1 trail items carry no
  // inline padding (0.35rem 0), so the v2 pill border hugged the
  // label. The trail pills and the in-page breadcrumb pills of
  // the pricing and comments pages take the badge padding.
  assert.match(designStyles, /body\.design-v2 \.app-public-park-trail__item \{\s*padding: 0\.45rem 1rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-pricing-page \.park-pricing-breadcrumb a,\s*body\.design-v2 \.park-pricing-page \.park-pricing-breadcrumb \[aria-current="page"\],\s*body\.design-v2 \.comments-page--park \.comments-breadcrumb a,\s*body\.design-v2 \.comments-page--park \.comments-breadcrumb span \{\s*padding: 0\.45rem 1rem;/);

  // Point 3 — mobile footer gap: the v1 mobile main margin (a
  // bottom-navigation clearance parked before the footer) no
  // longer stacks with the v2 main bottom padding; the real
  // end-of-page clearance stays on the v1 body bottom padding,
  // which this lot does not touch.
  assert.match(designStyles, /@media \(max-width: 680px\) \{\s*\.app-public-layout__main \{\s*margin-bottom: 0;\s*padding-block-end: 2rem;/);

  // Point 4 — home hero stats: the stats row is a size container
  // and the three cards share one fluid value size and one fluid
  // label size (container units), capped at the previous sizes
  // so the desktop rendering is unchanged; neither wraps.
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-hero__stats \{\s*container-type: inline-size;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-hero-stat strong \{\s*font-size: clamp\(1\.05rem, 6\.5cqw, 1\.6rem\);\s*white-space: nowrap;\s*overflow-wrap: normal;/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.home-hero-stat span \{\s*font-size: clamp\(0\.5rem, 2\.2cqw, 0\.625rem\);\s*white-space: nowrap;\s*overflow-wrap: normal;/);
  assert.match(designStyles, /@media \(max-width: 680px\) \{\s*\.home-page \.home-hero-stat \{\s*padding-inline: 0\.75rem;/);
});

test('lot 6.1.29 redesign: the calendar day button becomes the card, one heat scale, weather curves glow', () => {
  // Calendar: the tone and state classes sit on the table cell
  // while the button inside carried the lot 4 paint, so the
  // selected fill and the tone bars stayed hidden behind the
  // button and the tone dots kept their v1 colours. The cell is
  // now a transparent slot and every state is painted on the
  // button itself, with a hover lift and a press feedback.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-month__table td \{\s*border-color: transparent;\s*background: transparent;\s*outline: none;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell \{\s*border: 2px solid var\(--v2-line\);\s*border-bottom: 4px solid var\(--v2-cell-tone, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell:hover \{\s*transform: translateY\(-2px\);/);

  // One heat scale everywhere: short = sky, standard = sun,
  // long = coral, closed = hollow and quiet — legend dots, cell
  // tone dots and the cells' bottom bar all read the same way.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--short \{\s*--v2-cell-tone: var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--standard \{\s*--v2-cell-tone: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--long \{\s*--v2-cell-tone: var\(--v2-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-legend-dot--standard \{\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-legend-dot--long \{\s*background: var\(--v2-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--closed \.park-opening-hours-cell__tone \{\s*background: transparent;\s*border: 2px solid var\(--v2-line\);/);

  // Today takes a sun ring on the button and the selected day
  // takes the sun fill itself, its today pill flipped to night.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--today \.park-opening-hours-cell \{\s*border-color: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--selected \.park-opening-hours-cell \{\s*background: var\(--v2-sun\);\s*border-color: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--selected \.park-opening-hours-cell__today \{\s*background: var\(--v2-night\);/);

  // Month navigation and legend become surfaced pills and chips;
  // the day detail follows the selection with a sun top rule.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__nav \.app-button--ghost \{\s*background: var\(--v2-surface\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__legend span \{\s*padding: 0\.3rem 0\.75rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-day-detail \{\s*border-top: 4px solid var\(--v2-sun\);/);

  // Weather curves: thicker glowing lines, larger points that
  // grow on hover, larger values, a lighter grid; the matrix
  // values return to full ink with a zebra wash, and the board
  // legend and history take the same pill and zebra language.
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__line \{\s*stroke-width: 5;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__line--max \{\s*filter: drop-shadow\(0 4px 8px color-mix\(in srgb, var\(--v2-coral\) 40%, transparent\)\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__point \{\s*r: 6px;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__point:hover \{\s*r: 8px;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__grid line \{\s*stroke-opacity: 0\.38;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__cell \{\s*color: var\(--v2-text\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__row:nth-child\(even\) \{\s*background: color-mix\(in srgb, var\(--v2-surface-2\) 45%, transparent\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-board__legend-item \{\s*padding: 0\.32rem 0\.8rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-history__summary:hover \{\s*background: var\(--v2-surface-2\);/);
});

test('lot 6.1.30 weather redesign: sky featured panel, filled smooth curves, reading bubble, day cards, history cards', () => {
  // The board becomes a plain stack: the featured day is its own
  // sky-gradient panel and the chart is its own card.
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-board--v2 \{\s*padding: 0;\s*overflow: visible;\s*border: 0;\s*background: transparent;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-board__summary--panel \{\s*padding: 1\.4rem;\s*border: 2px solid var\(--v2-night\);\s*border-radius: var\(--v2-radius-lg\);\s*background: linear-gradient\(120deg, color-mix\(in srgb, var\(--v2-sky\) 45%, var\(--v2-night\)\), var\(--v2-sky\)\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-board__chip \{\s*padding: 0\.42rem 0\.8rem;\s*border: 1\.5px solid rgba\(255, 255, 255, 0\.45\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-board--v2 \.park-weather-chart-scroll \{\s*padding: 1rem 0\.85rem 0\.7rem;\s*border: 2px solid var\(--v2-line\);/);

  // Gradient fills under the smoothed curves: coral for the max
  // series, sky for the min series, fading to almost nothing.
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__area--max \{\s*fill: url\("#park-weather-fill-max"\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__area--min \{\s*fill: url\("#park-weather-fill-min"\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__fill-stop--max-start \{\s*stop-color: var\(--v2-coral\);\s*stop-opacity: 0\.38;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__fill-stop--min-start \{\s*stop-color: var\(--v2-sky\);\s*stop-opacity: 0\.34;/);

  // Interactive reading: dashed selection line, rings on the
  // selected points, sun bubble anchored on the curves.
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__selection-line \{\s*stroke: var\(--v2-text-muted\);\s*stroke-width: 2;\s*stroke-dasharray: 3 5;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__ring \{\s*fill: none;\s*stroke-width: 2\.5;\s*opacity: 0\.55;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__point--selected \{\s*r: 7px;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__bubble-box \{\s*fill: var\(--v2-sun\);\s*stroke: var\(--v2-night\);\s*stroke-width: 2;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-chart__day-label--selected \{\s*fill: var\(--v2-text\);\s*font-weight: 900;/);

  // The 7-day row is a row of cards aligned on the chart columns;
  // the selected day takes the full sun fill and today is tagged.
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-days \{\s*display: grid;\s*grid-template-columns: repeat\(var\(--weather-day-count, 7\), var\(--weather-day-width\)\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-day--selected \{\s*border-color: var\(--v2-night\);\s*background: var\(--v2-sun\);\s*color: var\(--v2-on-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-day__today \{\s*position: absolute;\s*top: -0\.55rem;/);

  // Historical comparisons become cards with a signed delta chip:
  // coral when the forecast day is warmer, sky when it is colder.
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-history-cards \{\s*display: grid;\s*grid-template-columns: repeat\(auto-fit, minmax\(13rem, 1fr\)\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-history-card__delta \{\s*position: absolute;\s*top: 0\.9rem;\s*right: 0\.9rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-history-card__delta--up \{\s*background: var\(--v2-coral\);\s*color: var\(--v2-on-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-history-card__delta--down \{\s*background: var\(--v2-sky\);\s*color: var\(--v2-night\);/);
});

test('lot 6.2.4 weather motif: the selected day condition replays as a giant watermark behind the featured panel content', () => {
  // The template reuses the very same icon mechanism as the small
  // day icon: the motif is an aria-hidden <i> bound to iconClass of
  // the selected day, inside the v2 panel header only.
  assert.match(weatherTemplate, /<i \[class\]="iconClass\(selected\) \+ ' park-weather-board__motif'" aria-hidden="true"><\/i>/);

  // The panel clips the motif at its rounded border and isolates
  // its stacking context so the negative z-index motif paints
  // above the panel gradient but below the panel content.
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-board__summary--panel \{[^}]*position: relative;\s*overflow: hidden;\s*isolation: isolate;/);

  // Giant white watermark, bottom-right, slightly cropped by the
  // panel edge, purely decorative (no pointer events).
  assert.match(designStyles, /body\.design-v2 \.park-weather-page \.park-weather-board__motif \{\s*position: absolute;\s*right: -3rem;\s*bottom: -4\.25rem;\s*z-index: -1;\s*font-size: 13rem;\s*line-height: 1;\s*color: #ffffff;\s*opacity: 0\.1;\s*pointer-events: none;/);
});

test('lot 6.1.30 weather regression: the temperature wrapper spans the summary grid from the 720px two-column switch', () => {
  // The component switches the board summary to two columns at
  // 720px; the temperature used to span that grid itself, but it is
  // now nested in the .park-weather-board__temps wrapper. The
  // wrapper must take the full-row placement at the same 720px
  // width, otherwise it is auto-placed in the first column, widens
  // it and squeezes the park name, condition and chips.
  const mediaStart = designStyles.indexOf('@media (max-width: 720px)');
  assert.ok(mediaStart >= 0, 'the v2 styles must carry a 720px block for the weather board summary');
  const mediaBody = designStyles.slice(mediaStart, mediaStart + 700);
  assert.match(mediaBody, /\.park-weather-page \.park-weather-board__temps \{\s*grid-column: 1 \/ -1;/);
});

test('lot 6.1.30 calendar redesign: summary pills, round month arrows, duration gauges, deployed detail', () => {
  // The selected day detail deploys under the grid, full width.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__content \{\s*grid-template-columns: minmax\(0, 1fr\);/);

  // Month summary as two pills: sun for open days, quiet ghost
  // for closed days.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-month__pill--open \{\s*background: var\(--v2-sun\);\s*color: var\(--v2-on-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-month__pill--closed \{\s*border-color: var\(--v2-line\);\s*background: var\(--v2-surface-2\);/);

  // Previous / next month become round icon buttons; their text
  // label is only visually hidden (screen readers keep it).
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__nav \.app-button--ghost:first-child,\s*body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__nav \.app-button--ghost:last-child \{\s*position: relative;\s*justify-content: center;\s*width: 2\.875rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__nav \.app-button--ghost:first-child > span,\s*body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__nav \.app-button--ghost:last-child > span \{\s*position: absolute;\s*width: 1px;\s*height: 1px;/);

  // Duration gauge at the bottom of each open tile, filled with
  // the day tone; on the selected (sun) tile the fill turns to ink.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell__gauge \{\s*position: absolute;\s*right: 0\.55rem;\s*bottom: 0\.5rem;\s*left: 0\.55rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell__gauge-fill \{\s*display: block;\s*height: 100%;\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-cell-tone, var\(--v2-sun\)\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--selected \.park-opening-hours-cell__gauge-fill \{\s*background: var\(--v2-on-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell__selected-tag \{\s*justify-self: start;\s*padding: 0\.12rem 0\.5rem;/);

  // Today: thick sun ring on the tile.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--today \.park-opening-hours-cell \{\s*border-width: 3px;/);

  // Detailed gauge in the deployed day panel, tone-coloured,
  // with its opening / duration / closing labels.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-day-detail__gauge-track \{\s*display: block;\s*height: 16px;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-day-detail__gauge-fill--short \{\s*background: var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-day-detail__gauge-fill--long \{\s*background: var\(--v2-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-day-detail__gauge-labels strong \{\s*color: var\(--v2-text\);\s*font-family: var\(--v2-font-display\);/);

  // The tone legend becomes the gauge legend: bar samples.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-legend-dot \{\s*width: 2\.125rem;\s*height: 9px;\s*border-radius: var\(--v2-radius-pill\);/);

  // Narrow mobile: the today pill shrinks to a sun dot next to
  // the day number and the selected tag disappears.
  assert.match(designStyles, /\.park-opening-hours-cell--today \.park-opening-hours-cell__date::after \{\s*display: inline-block;\s*width: 8px;\s*height: 8px;/);
  assert.match(designStyles, /\.park-opening-hours-cell__selected-tag \{\s*display: none;/);
});

test('lot 6.1.32 hours spotlight card, calendar overlap fixes and summary cards', () => {
  // The featured today / tomorrow card joins the weather panel
  // family: sky gradient, night border, one panel per day, and a
  // lone day spans the whole card.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-spotlight \{\s*display: grid;\s*grid-template-columns: repeat\(2, minmax\(0, 1fr\)\);\s*gap: 1rem;\s*padding: 1\.4rem;\s*border: 2px solid var\(--v2-night\);\s*border-radius: var\(--v2-radius-lg\);\s*background: linear-gradient\(120deg, color-mix\(in srgb, var\(--v2-sky\) 45%, var\(--v2-night\)\), var\(--v2-sky\)\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-spotlight__day \{\s*display: grid;\s*align-content: start;\s*gap: 0\.55rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-spotlight__day:only-child \{\s*grid-column: 1 \/ -1;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-spotlight__status--open \{\s*border-color: var\(--v2-night\);\s*background: var\(--v2-sun\);\s*color: var\(--v2-on-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-spotlight__gauge-fill \{\s*display: block;\s*height: 100%;\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-spotlight__gauge-fill--short \{\s*background: var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-spotlight__gauge-fill--long \{\s*background: var\(--v2-coral\);/);

  // Overlap fix 1: the lot 4 inset shadow on the table cells is
  // cleared, so no tone strip paints under the button-card anymore.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-month__table td \{\s*box-shadow: none;/);

  // Overlap fix 2: on days carrying an event icon, the tile gauge
  // stops before the icon instead of running underneath it.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell:has\(\.park-opening-hours-cell__event\) \.park-opening-hours-cell__gauge \{\s*right: 1\.85rem;/);

  // Overlap fix 3: the detailed gauge labels become a
  // 1fr / auto / 1fr grid and the centre label never wraps.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-day-detail__gauge-labels \{\s*display: grid;\s*grid-template-columns: minmax\(0, 1fr\) auto minmax\(0, 1fr\);\s*align-items: start;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-day-detail__gauge-labels strong \{\s*white-space: nowrap;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-day-detail__gauge-labels span:last-child \{\s*text-align: right;/);

  // Mobile air: taller tiles, wider row spacing, deeper gauge
  // reserve; the spotlight stacks its two days.
  assert.match(designStyles, /\.park-opening-hours-page \.park-opening-hours-month__table \{\s*border-spacing: 0\.28rem 0\.45rem;/);
  assert.match(designStyles, /\.park-opening-hours-page \.park-opening-hours-cell \{\s*min-height: 5\.4rem;/);
  assert.match(designStyles, /\.park-opening-hours-page \.park-opening-hours-spotlight \{\s*grid-template-columns: minmax\(0, 1fr\);\s*padding: 1rem;/);

  // The bottom information blocks become individual v2 cards; the
  // summary section itself is no longer a painted block.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-summary \{\s*border: 0;\s*background: transparent;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-summary > div \{\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface\);\s*box-shadow: var\(--v2-shadow-card\);/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-summary span \{\s*color: var\(--v2-text-muted\);\s*font-family: var\(--v2-font-display\);\s*font-weight: 600;/);
});

test('lot 6.1.33 hours: month navigation on one row, tile interior restructured, month title breathes, page paddings audited', () => {
  // The month navigation keeps the v1 mobile stacking (one
  // column, full-width buttons) no more: one row at every width —
  // round previous arrow, flexible current-month pill centred,
  // round next arrow.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__nav \{\s*grid-template-columns: auto minmax\(0, 1fr\) auto;\s*align-items: center;\s*gap: 0\.75rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__nav \.app-button--ghost:nth-child\(2\) \{\s*justify-content: center;\s*width: 100%;/);

  // The month title breathes: air above the month block, between
  // the title and its summary pills, and between the header and
  // the grid; its first letter is capitalised at display time in
  // every language (the Intl label itself is untouched).
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__content \{\s*margin-top: 0\.5rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-month \{\s*gap: 1\.2rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-month__header \{\s*gap: 0\.65rem 1rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-month__header h2::first-letter \{\s*text-transform: uppercase;/);

  // Tile interior restructured: the day button becomes a column
  // with one unified padding, the old absolute-gauge bottom
  // reserve is neutralised, and the gauge joins the flow, pinned
  // to the bottom of the tile interior and shortened in front of
  // the event icon when one is present — nothing is positioned
  // over the tile border anymore.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell \{\s*display: flex;\s*flex-direction: column;\s*padding: 0\.6rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--short \.park-opening-hours-cell,\s*body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--standard \.park-opening-hours-cell,\s*body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell--long \.park-opening-hours-cell \{\s*padding-bottom: 0\.6rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell__today,\s*body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell__selected-tag \{\s*align-self: flex-start;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell__gauge \{\s*position: static;\s*margin-top: auto;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell:has\(\.park-opening-hours-cell__event\) \.park-opening-hours-cell__gauge \{\s*margin-right: 1\.35rem;/);

  // The tone dot and the event icon move frankly inside the
  // tile (0.6rem from the corners): with the v2 radius (1rem)
  // and 2px border, the v1 offsets (0.28rem / 0.22rem on mobile)
  // dropped them on the corner curve, straddling the border.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell__tone \{\s*top: 0\.6rem;\s*right: 0\.6rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-cell__event \{\s*right: 0\.6rem;\s*bottom: 0\.6rem;\s*width: 1\.1rem;\s*height: 1\.1rem;/);

  // Padding audit across the page: disclaimer strip, weekly
  // rules card, legend chips, day detail panel and its status
  // pill, summary information cards.
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-disclaimer \{\s*padding: 1\.1rem 1\.25rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-card \{\s*padding: 1\.25rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-calendar__legend span \{\s*padding: 0\.45rem 0\.9rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-day-detail \{\s*padding: 1\.25rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-day-detail__status \{\s*padding: 0\.35rem 0\.75rem;/);
  assert.match(designStyles, /body\.design-v2 \.park-opening-hours-page \.park-opening-hours-summary > div \{\s*padding: 1\.15rem 1\.25rem;/);

  // Mobile tiles follow the same logic, narrower on the sides
  // only, and the old absolute-gauge reserve disappears there
  // too.
  assert.match(designStyles, /\.park-opening-hours-page \.park-opening-hours-cell \{\s*padding: 0\.55rem 0\.45rem;/);

  // Page bottom on mobile: the hours page was the only subpage
  // adding its own v1 padding-bottom (7rem, the old bottom-nav
  // clearance), stacked in v2 over the shared editorial padding
  // (48px) and the main padding while the v2 bottom-nav
  // clearance already lives on the body — a page-specific void
  // before the footer. Back to the shared value.
  assert.match(designStyles, /\.park-opening-hours-page \{\s*padding-bottom: 48px;/);
  assert.match(designStyles, /\.park-opening-hours-page \.park-opening-hours-cell--long \.park-opening-hours-cell \{\s*padding-bottom: 0\.55rem;/);
});

test('lot 6.2.5: page shell neutralized on items/zones pages, item card footer breathes, no-photo visual and chips repainted, access inner blocks swept', () => {
  // Point 2: the items list, zones list and zone detail pages still
  // wrapped their content in the v1 .page-shell frame (greenish dark
  // surface, border, padding) around the v2 panels. The shell paints
  // nothing in v2, so the three pages share the useful width and the
  // page background of the other migrated pages; v1 keeps its frame.
  assert.match(designStyles, /body\.design-v2 \.park-items-page\.page-shell,\s*body\.design-v2 \.park-zones-page\.page-shell,\s*body\.design-v2 \.park-zone-page\.page-shell \{\s*background: transparent;\s*border: 0;\s*box-shadow: none;\s*padding: 0;/);

  // Point 3: the shared item card action row touched the dashed
  // perforation line above it; the v2 footer rule now adds the top
  // padding on the three card usages (items list, related items of
  // the item detail, zone page).
  assert.match(designStyles, /body\.design-v2 \.park-items-page \.ui-item-card__footer,\s*body\.design-v2 \.park-item-detail \.ui-item-card__footer,\s*body\.design-v2 \.park-zone-page \.ui-item-card__footer \{\s*border-top: 2px dashed var\(--v2-line\);\s*padding-top: 1rem;/);

  // Point 5: the card visual band kept its v1 surface background;
  // only visible without a photo on the list (the photo covers it)
  // and in both variants on the detail and zone pages (no photo
  // geometry there). The band now paints the v2 inner surface in the
  // three usages.
  assert.match(designStyles, /body\.design-v2 \.park-items-page \.ui-item-card__visual,\s*body\.design-v2 \.park-item-detail \.ui-item-card__visual,\s*body\.design-v2 \.park-zone-page \.ui-item-card__visual \{\s*background: var\(--v2-surface-2\);\s*border-radius: var\(--v2-radius-md\);/);

  // Point 5, chips: the chips inside the item card kept their v1
  // tinted backgrounds (soft = plain v1 surface); they take the
  // night glass skin of the park card badges in the three usages.
  assert.match(designStyles, /body\.design-v2 \.park-items-page \.ui-item-card \.app-chip,\s*body\.design-v2 \.park-item-detail \.ui-item-card \.app-chip,\s*body\.design-v2 \.park-zone-page \.ui-item-card \.app-chip \{\s*border: 0;\s*border-radius: var\(--v2-radius-pill\);\s*background: rgba\(14, 26, 51, 0\.88\);/);

  // Point 4: inside the access conditions panel, the height
  // requirement items kept their encapsulated v1 skin (v1 surface
  // background, v1 border and radius) inside the repainted v2
  // cards; they now share the v2 inner card skin.
  assert.match(designStyles, /body\.design-v2 \.park-item-detail \.height-requirement-summary__item \{\s*background: var\(--v2-surface-2\);\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-md\);\s*color: var\(--v2-text\);/);

  // Point 4: the condition icons, height icons and data row icons of
  // the panel keep the real condition tone (--access-tone) as their
  // color and tint, with v2 radii; the panel top strip keeps the
  // item tone but falls back to the v2 sun instead of the v1 orange.
  assert.match(designStyles, /body\.design-v2 \.park-item-detail \.access-condition-card__icon,\s*body\.design-v2 \.park-item-detail \.height-requirement-summary__icon \{\s*background: color-mix\(in srgb, var\(--access-tone, var\(--v2-sky\)\) 14%, transparent\);\s*color: var\(--access-tone, var\(--v2-sky\)\);/);
  assert.match(designStyles, /body\.design-v2 \.park-item-detail \.access-panel \.detail-data-row__icon \{\s*background: color-mix\(in srgb, var\(--access-tone, var\(--v2-sky\)\) 14%, transparent\);\s*border-radius: var\(--v2-radius-sm\);/);
  assert.match(designStyles, /body\.design-v2 \.park-item-detail \.access-panel::before \{\s*background: var\(--item-tone, var\(--v2-sun\)\);/);
});

test('lot 6.2.5 sweep: no v1 surface background remains on the migrated surfaces chips, cards, panels and dialogs', () => {
  // Point 6: the search result status chip kept its v1 tinted
  // background on the home and parks results; it takes the night
  // glass skin, and stray chips on those pages take the shared
  // subpage chip skin (card-specific chip rules stay more specific).
  assert.match(designStyles, /body\.design-v2 \.home-page \.ui-search-result-card \.app-chip,\s*body\.design-v2 \.parks-page \.ui-search-result-card \.app-chip \{\s*border: 0;\s*border-radius: var\(--v2-radius-pill\);\s*background: rgba\(14, 26, 51, 0\.88\);/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.app-chip,\s*body\.design-v2 \.parks-page \.app-chip \{\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.ui-search-result-card__visual,\s*body\.design-v2 \.parks-page \.ui-search-result-card__visual \{\s*background: var\(--v2-surface-2\);/);

  // Park cards: the no-media placeholder band and the featured
  // media band leave the v1 map green (#243c34 family).
  assert.match(designStyles, /body\.design-v2 \.home-page \.ui-park-card__visual--placeholder,\s*body\.design-v2 \.parks-page \.ui-park-card__visual--placeholder \{\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.home-page \.ui-featured-park-card__visual,\s*body\.design-v2 \.parks-page \.ui-featured-park-card__visual \{\s*background: color-mix\(in srgb, var\(--featured-park-accent\) 12%, var\(--v2-surface-2\)\);/);

  // Park detail zones section and items page zone list: cards and
  // tabs repainted; the items zone cards are a distinct component
  // from the zones page ones and needed their own rule.
  assert.match(designStyles, /body\.design-v2 \.park-detail \.public-zone-card,\s*body\.design-v2 \.park-items-page \.public-zone-card \{\s*background: var\(--v2-surface\);/);
  assert.match(designStyles, /body\.design-v2 \.park-detail \.zone-tab \{\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.park-items-page \.zone-card \{\s*background: var\(--v2-surface-2\);\s*border-left: 6px solid var\(--v2-coral\);/);

  // Manufacturers media band, pricing inners, items map categories
  // and the official maps year select.
  assert.match(designStyles, /body\.design-v2 \.manufacturers-page \.manufacturer-card__media \{\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.park-pricing-page \.park-pricing-history-table__row--header \{\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.park-map-page \.park-items-map__categories,\s*body\.design-v2 \.park-detail \.park-items-map__categories \{\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.park-map-page \.official-maps__year select \{\s*background: var\(--v2-bg\);/);

  // The subpage hero photo frame was painted with the literal v1
  // page background; it now uses the v2 night in both themes.
  assert.match(designStyles, /body\.design-v2 \.park-zones-page \.park-subpage-hero-banner__photo,\s*body\.design-v2 \.park-items-page \.park-subpage-hero-banner__photo,/);
  assert.match(designStyles, /body\.design-v2 \.comments-page--park \.park-subpage-hero-banner__photo \{\s*background: var\(--v2-night\);/);
  assert.match(designStyles, /body\.design-v2 \.comments-page--park \.park-subpage-hero-banner__photo-placeholder \{\s*background: color-mix\(in srgb, var\(--v2-coral\) 18%, var\(--v2-night\)\);/);

  // Passport ride panel controls and the photo carousel / lightbox
  // inners rebased on the v2 palette, on both carousel scopes.
  assert.match(designStyles, /body\.design-v2 \.park-item-detail \.passport-ride__field input,\s*body\.design-v2 \.park-item-detail \.passport-ride__field select,\s*body\.design-v2 \.park-item-detail \.passport-ride__quantity button,\s*body\.design-v2 \.park-item-detail \.passport-ride__quantity input,\s*body\.design-v2 \.park-item-detail \.passport-ride__message > button \{\s*background: color-mix\(in srgb, var\(--v2-bg\) 76%, transparent\);/);
  assert.match(designStyles, /body\.design-v2 \.park-images-page \.photo-lightbox__dialog,\s*body\.design-v2 \.park-item-subpage \.photo-lightbox__dialog \{\s*background: var\(--v2-surface\);/);
  assert.match(designStyles, /body\.design-v2 \.park-images-page \.photo-carousel__caption,\s*body\.design-v2 \.park-item-subpage \.photo-carousel__caption \{\s*background: var\(--v2-surface-2\);/);

  // Rankings rating components, sharing dialogs and global chrome.
  assert.match(designStyles, /body\.design-v2 \.rankings-page \.rating-evidence__panel,\s*body\.design-v2 \.shared-user-rankings \.rating-evidence__panel \{\s*background: color-mix\(in srgb, var\(--evidence-tone\) 5%, var\(--v2-surface-2\)\);/);
  assert.match(designStyles, /body\.design-v2 \.public-share-report \{\s*background: color-mix\(in srgb, var\(--v2-surface\) 92%, transparent\);/);
  assert.match(designStyles, /body\.design-v2 \.app-cookie-consent__inner \{\s*background: transparent;/);
  assert.match(designStyles, /body\.design-v2 \.app-language-dialog__shell \{\s*background: var\(--v2-surface\);/);
});

test('lot 6.2.6: an empty park map is never a giant panel: hidden on the items and zone pages, sober note and short placeholder on the map page', () => {
  // Items page (the Vulcania screenshot): the zone focus map slot
  // only renders when the current selection has markers; the type
  // chips and the unlocated items panel carry the content otherwise.
  // The slot also takes the v2 slot skin instead of the v1 map green.
  assert.match(parkItemsListTemplate, /@if \(focus\.map\.hasMarkers\) \{\s*<app-ui-map-slot/);
  assert.match(designStyles, /body\.design-v2 \.park-items-page \.app-map-slot \{\s*border: 2px dashed var\(--v2-line\);/);

  // Park map page: with no geolocated point of interest at all, the
  // map body is replaced by a compact empty state with its own
  // message (no filter wording); when filters alone empty the map,
  // the placeholder keeps the filter message but shrinks to 12rem.
  assert.match(parkItemsMapSectionTemplate, /@if \(hasAnyMarkers\) \{/);
  assert.match(parkItemsMapSectionTemplate, /messageKey="parks\.detail\.itemsMap\.noGeolocatedMessage"/);
  assert.match(parkItemsMapSectionTemplate, /\[minHeight\]="hasFilteredMarkers \? '28rem' : '12rem'"/);

  // Zone page: the whole map section disappears when the zone has
  // no geolocated point of interest (no interactive filter there).
  assert.match(parkZoneTemplate, /<section class="zone-map"[^>]*\*ngIf="currentPage\.map\.hasMarkers"/);

  // Item detail: the location slot takes the v2 location card skin.
  assert.match(designStyles, /body\.design-v2 \.park-item-detail \.app-map-slot \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.park-item-detail \.app-map-slot__placeholder \{\s*border: 2px dashed var\(--v2-line\);/);
});

test('lot 6 (6.3.0): history, reference and standalone pages take the v2 skin, shared components first', () => {
  // Shared: the lot 2 button treatment reaches the lot 6 page roots,
  // and the share panel takes its complete treatment on the history
  // and reference pages.
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.app-button--primary,\s*body\.design-v2 \.history-page \.app-button--primary,/);
  assert.match(designStyles, /body\.design-v2 \.standalone-attraction-page \.app-button--ghost \{/);
  // The share panel groups of the earlier lots are extended to the
  // lot 6 scopes, with the .park-detail selector kept last in each
  // group (the lot 3 guard above pins that convention); the nearby
  // switch and distance panel groups are extended the same way for
  // the standalone page.
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.public-share-panel,\s*body\.design-v2 \.history-page \.public-share-panel,\s*body\.design-v2 \.history-article \.public-share-panel,\s*body\.design-v2 \.park-reference-detail \.public-share-panel,\s*body\.design-v2 \.park-detail \.public-share-panel \{/);
  assert.match(designStyles, /body\.design-v2 \.standalone-attraction-page \.park-nearby__switch,\s*body\.design-v2 \.park-detail \.park-nearby__switch \{/);
  assert.match(designStyles, /body\.design-v2 \.standalone-attraction-page \.app-distance-panel,\s*body\.design-v2 \.park-detail \.app-distance-panel \{/);

  // Shared hero: the lot 4 subpage hero groups now include the
  // history pages, whose heroes reuse the same component (the lot 4
  // comment had deferred them to this lot).
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.park-subpage-hero-banner \{\s*border-top: 4px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.park-subpage-hero-banner--has-photo \{\s*background: var\(--v2-night\);/);
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.park-history-kicker \{/);

  // Explorer: event cards, evidence badges, snapshot sections and
  // comparison summary stubs are repainted on the v2 tokens.
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.canonical-history-event > article \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.history-badge--verified,/);
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.snapshot-section \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.comparison-summary--opened \{\s*border-top: 4px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.comparison-summary--closed \{\s*border-top: 4px solid var\(--v2-coral\);/);

  // Classic timeline, article and lineage: heroes, cards and sources
  // repainted; the lineage arrow is the sun disc.
  assert.match(designStyles, /body\.design-v2 \.history-page \.history-event__body \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.history-article \.history-article__content \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.historical-lineage-page \.historical-lineage-arrow \{\s*background: var\(--v2-sun\);/);

  // Reference detail: the kind accent is remapped per kind (operator
  // sky, manufacturer sun — deepened in the light theme, founder
  // coral) and the attraction cards take the v2 card skin.
  assert.match(designStyles, /body\.design-v2 \.park-reference-detail\[data-reference-kind='operator'\] \{\s*--reference-accent: var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.park-reference-detail\[data-reference-kind='manufacturer'\] \{\s*--reference-accent: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2\.light-mode \.park-reference-detail\[data-reference-kind='manufacturer'\] \{\s*--reference-accent: #b97f06;/);
  assert.match(designStyles, /body\.design-v2 \.park-reference-detail\[data-reference-kind='founder'\] \{\s*--reference-accent: var\(--v2-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.park-reference-detail \.attraction-card \{\s*border: 2px solid var\(--v2-line\);/);

  // Standalone: panels, pricing card and the embedded shared cards
  // (opening hours, weather, access conditions, nearby park cards).
  assert.match(designStyles, /body\.design-v2 \.standalone-attraction-page \.standalone-panel \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.standalone-attraction-page \.standalone-pricing-card \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.standalone-attraction-page \.access-panel \{\s*background: var\(--v2-surface\);/);
  assert.match(designStyles, /body\.design-v2 \.standalone-attraction-page \.ui-park-card \{\s*background: var\(--v2-surface\);/);
});

test('lot 6 (6.3.0): the park timeline shows the photo of each entry again', () => {
  // The fact-based explorer had dropped the per-entry photo the
  // classic timeline shows for every event. The template renders the
  // entry photo (real image of the entry, photo placeholder kind —
  // never a logo) only when the entry carries one, in both designs:
  // the layout lives in the component styles, the v2 frame in the
  // design sheet.
  assert.match(parkHistoryTimelineTemplate, /\[class\.canonical-history-event--with-image\]="!!event\.mainImageId"/);
  assert.match(parkHistoryTimelineTemplate, /@if \(event\.mainImageId\) \{\s*<div class="canonical-history-event__image">\s*<app-image-display\s*\[imageId\]="event\.mainImageId"/);
  assert.match(parkHistoryTimelineTemplate, /imgClass="canonical-history-event__img"/);
  assert.match(parkHistoryTimelineTemplate, /placeholderKind="photo"/);
  assert.match(parkHistoryTimelineStyles, /\.canonical-history-event--with-image > article \{\s*display: grid;\s*grid-template-columns: minmax\(7\.5rem, 10rem\) minmax\(0, 1fr\);/);
  assert.match(designStyles, /body\.design-v2 \.park-history-page \.canonical-history-event__image \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
});

test('lot 7 (6.4.0): shared public pages and technical pages take the v2 skin, shared components first', () => {
  // Shared first: the lot 2 button treatment and the sun sticker
  // kicker reach every page root of this lot (shared passport pages,
  // shared rankings, technical pages, public sitemap).
  assert.match(designStyles, /body\.design-v2 \.shared-visit \.app-button--primary,\s*body\.design-v2 \.shared-year \.app-button--primary,/);
  assert.match(designStyles, /body\.design-v2 \.sitemap-page \.app-button--primary \{/);
  assert.match(designStyles, /body\.design-v2 \.shared-visit \.app-button--ghost,\s*body\.design-v2 \.shared-year \.app-button--ghost,/);
  assert.match(designStyles, /body\.design-v2 \.shared-visit__kicker,\s*body\.design-v2 \.shared-year__kicker,\s*body\.design-v2 \.shared-passport__kicker,\s*body\.design-v2 \.profile-comparison__kicker,\s*body\.design-v2 \.shared-user-rankings__kicker,\s*body\.design-v2 \.technical-index__kicker \{\s*border: 0;\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-sun\);/);

  // Heroes and page states of every scope take the v2 card grammar:
  // these shared pages are opened by visitors from a sent link, and
  // the not-found state is the only block a dead link ever shows.
  assert.match(designStyles, /body\.design-v2 \.shared-visit__hero,\s*body\.design-v2 \.shared-year__hero,\s*body\.design-v2 \.shared-passport__hero,\s*body\.design-v2 \.profile-comparison__hero,\s*body\.design-v2 \.shared-user-rankings__hero,\s*body\.design-v2 \.technical-index__hero,\s*body\.design-v2 \.technical-detail__hero,\s*body\.design-v2 \.sitemap-hero \{\s*border: 2px solid var\(--v2-line\);\s*border-top: 4px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.shared-visit__state,\s*body\.design-v2 \.shared-year__state,\s*body\.design-v2 \.shared-passport__state,\s*body\.design-v2 \.profile-comparison__state,\s*body\.design-v2 \.shared-user-rankings__state,\s*body\.design-v2 \.technical-index__state,\s*body\.design-v2 \.technical-detail__state,\s*body\.design-v2 \.sitemap-state \{/);

  // Shared passport family: story panels, scoreboards, stat cards,
  // list rows and rank discs rebased on the v2 surfaces.
  assert.match(designStyles, /body\.design-v2 \.shared-visit__story,\s*body\.design-v2 \.shared-year__story,\s*body\.design-v2 \.shared-passport__story,\s*body\.design-v2 \.profile-comparison__story \{/);
  assert.match(designStyles, /body\.design-v2 \.shared-visit__scoreboard article,\s*body\.design-v2 \.shared-year__scoreboard article \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.shared-passport__metrics article,\s*body\.design-v2 \.shared-passport__ratings article,\s*body\.design-v2 \.shared-passport__countries article,\s*body\.design-v2 \.shared-passport__timeline article,\s*body\.design-v2 \.shared-year__ratings article \{/);
  assert.match(designStyles, /body\.design-v2 \.shared-year__rank,\s*body\.design-v2 \.shared-passport__rank,\s*body\.design-v2 \.shared-passport__ranking li > span \{\s*border-radius: 50%;\s*background: color-mix\(in srgb, var\(--v2-sun\) 18%, var\(--v2-surface-2\)\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-comparison__rating-bars > span i \{\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-sun\);/);

  // Shared rankings frame: summary stubs, filter panel, search field
  // and call to action (the ranking rows were already rebased by the
  // earlier sweeps).
  assert.match(designStyles, /body\.design-v2 \.shared-user-rankings__summary article \{\s*border: 2px solid var\(--v2-line\);\s*border-left: 6px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.shared-user-rankings__filters-panel \{/);
  assert.match(designStyles, /body\.design-v2 \.shared-user-rankings__search input \{/);

  // Technical pages: category cards on the index; blocks, metrics,
  // table and diagram nodes on the detail (node accents: input sky,
  // system sun, train coral).
  assert.match(designStyles, /body\.design-v2 \.technical-card \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-block \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-diagram__node--input \{\s*border-top: 4px solid var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-diagram__node--system \{\s*border-top: 4px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-diagram__node--train \{\s*border-top: 4px solid var\(--v2-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-detail \.technical-table th \{/);

  // Public sitemap: the shell and the tree rows take the v2 surfaces.
  assert.match(designStyles, /body\.design-v2 \.sitemap-shell \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.sitemap-tree__link:hover \{\s*background: var\(--v2-surface-2\);/);

  // Negative control for this lot: no rule of the lot may exist
  // outside the design-v2 scope — without the preview cookie the
  // shared pages render exactly the v1 skin (pinned globally by the
  // scoping test above, re-asserted here on the lot 7 selectors).
  const lot7Selectors = designStyles
    .split('\n')
    .filter((line) => /shared-visit|shared-year|shared-passport|profile-comparison|shared-user-rankings|technical-index|technical-detail|technical-card|technical-block|sitemap-/.test(line) && /\{\s*$/.test(line));
  assert.ok(lot7Selectors.length > 40);
  for (const selector of lot7Selectors) {
    assert.ok(selector.startsWith('body.design-v2'), selector);
  }
});

test('correctif 6.4.1: technical pages coherence — sticker padding, last v1 backgrounds, index airiness', () => {
  // The lot 7 stickers are page-local labels whose v1 styles carry no
  // padding at all (they were plain text); the shared .app-kicker
  // base carries 0.38rem 0.9rem, which is why the earlier lots looked
  // right. The lot 7 sticker rules now carry that same padding: the
  // grouped kicker rule, the detail category sticker and the detail
  // back pill.
  assert.match(designStyles, /body\.design-v2 \.technical-index__kicker \{\s*border: 0;\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-sun\);\s*padding: 0\.38rem 0\.9rem;/);
  assert.match(designStyles, /body\.design-v2 \.technical-detail__category \{\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-sun\);\s*padding: 0\.38rem 0\.9rem;/);
  assert.match(designStyles, /body\.design-v2 \.technical-detail__back \{[^}]*padding: 0\.38rem 0\.9rem;/);

  // Last v1 backgrounds of the detail page: the columns cards, the
  // diagram container, the media image backdrop and the chain-lift
  // wheel disc take the v2 surfaces; the table and the link cards
  // needed the extra .technical-detail compound to outrank their
  // encapsulated v1 rules.
  assert.match(designStyles, /body\.design-v2 \.technical-column \{\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-diagram \{\s*border-color: var\(--v2-line\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-detail \.technical-block--media img \{\s*border-color: var\(--v2-line\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-detail \.technical-diagram\[data-diagram-key='chain-lift'\]::after \{\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-detail \.technical-table th \{\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-detail \.technical-link-list a \{\s*border: 2px solid var\(--v2-line\);/);

  // Technical index airiness: the category cards gain the inner
  // padding the v1 geometry never had, and the list rhythm opens up.
  assert.match(designStyles, /body\.design-v2 \.technical-category \{\s*gap: 1\.25rem;\s*padding: clamp\(1\.15rem, 3vw, 1\.6rem\);/);
  assert.match(designStyles, /body\.design-v2 \.technical-category-list \{\s*gap: 2rem;/);
  assert.match(designStyles, /body\.design-v2 \.technical-card-grid \{\s*gap: 1\.1rem;/);
  assert.match(designStyles, /body\.design-v2 \.technical-card \{\s*gap: 0\.85rem;\s*padding: 1\.35rem;/);
});

test('lot 8 (6.5.0): the account area takes the v2 skin, shared components first, watch components fenced to the notifications page', () => {
  // Shared first, scoped by the account shell (auth pages and the
  // whole profile module live inside it) and by the public page
  // roots of the lot (park-fit, trip invitation, local passport):
  // buttons in every tone used by the area — primary ticket, ghost
  // outline, soft pill, rose coral ticket, lime sun ticket.
  assert.match(designStyles, /body\.design-v2 \.app-account-layout \.app-button--primary,\s*body\.design-v2 \.park-fit-page \.app-button--primary,/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-button--primary \{\s*border: 0;\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-button--ghost \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-button--rose \{\s*border: 0;\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-button--lime \{\s*border: 0;\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-sun\);/);

  // Kicker stickers and chips follow the public grammar, tones
  // included (sky stays sky, the warm chip tones land on the sun).
  assert.match(designStyles, /body\.design-v2 \.app-account-layout \.app-kicker,\s*body\.design-v2 \.park-fit-page \.app-kicker,/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-kicker--sky \{\s*background: var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-chip--gold \{\s*border-color: transparent;\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-chip--rose,\s*body\.design-v2 \.app-account-layout \.app-chip--purple,/);

  // The surface family the whole area is built on (appUiSurface):
  // panels take the ticket card, soft and lift the inner surface,
  // heroes the sun top rule, filters their sun top bar.
  assert.match(designStyles, /body\.design-v2 \.app-account-layout \.app-surface,\s*body\.design-v2 \.park-fit-page \.app-surface,/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-surface \{\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-lg\);\s*background: var\(--v2-surface\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-surface--hero \{\s*border-top: 4px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-surface--filter::before \{\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-callout--danger \{\s*border-color: color-mix\(in srgb, var\(--v2-coral\) 42%, var\(--v2-line\)\);/);

  // Page states, pagination, fields and dialogs are shared too:
  // dashed ticket notices, the sun current page, the v2 field
  // treatment with the sky focus, sun-accented checkboxes.
  assert.match(designStyles, /body\.design-v2 \.app-account-layout \.app-page-state \.app-empty-state,\s*body\.design-v2 \.park-fit-page \.app-page-state \.app-empty-state,/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-page-state \.public-empty-state \{\s*border: 2px dashed var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-pagination \.p-paginator \.p-paginator-page\.p-highlight \{\s*border-color: transparent;\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.app-input,\s*body\.design-v2 \.app-account-layout \.app-select,/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor textarea:focus \{\s*border-color: var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor input\[type='radio'\] \{\s*accent-color: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.p-dialog \{\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-lg\);/);
  assert.match(designStyles, /body\.design-v2 \.app-account-layout \.public-share-panel,\s*body\.design-v2 \.park-fit-page \.public-share-panel,/);
  // (The group closes on the .park-detail selector, as in lots 4
  // and 6, which keeps the lot 3 fencing guard green.)
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.public-share-panel,\s*body\.design-v2 \.park-detail \.public-share-panel \{\s*background: var\(--v2-surface\);\s*border: 2px solid var\(--v2-line\);\s*border-top: 4px solid var\(--v2-sky\);/);

  // The account shell: gradient page, inner-surface aside with the
  // sun rule replacing the v1 orange, card content panel.
  assert.match(designStyles, /body\.design-v2 \.app-account-layout \{\s*background: linear-gradient\(180deg, var\(--v2-bg\) 0, var\(--v2-bg-2\) 480px, var\(--v2-bg\) 100%\);/);
  assert.match(designStyles, /body\.design-v2 \.app-account-layout__aside \{\s*border: 2px solid var\(--v2-line\);\s*border-top: 4px solid var\(--v2-sun\);\s*border-radius: var\(--v2-radius-lg\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.app-account-layout__content \{\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-lg\);\s*background: var\(--v2-surface\);/);

  // Authentication: the form card keeps its per-mode top rule
  // (sky sign-in, sun register), feedback keeps its meaning, and
  // the header modal carries its own scoped set.
  assert.match(designStyles, /body\.design-v2 \.auth-form-card--login \{\s*border-top: 4px solid var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.auth-form-card--register \{\s*border-top: 4px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.auth-feedback--error \{\s*border-color: color-mix\(in srgb, var\(--v2-coral\) 45%, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.auth-form__link \{\s*color: var\(--v2-sky\);/);
  // Light mode: the pure sky link on the white card is below 3:1,
  // so the link deepens toward the night ink (Codex finding on
  // #1595, fixed in the same lot).
  assert.match(designStyles, /body\.design-v2\.light-mode \.auth-form__link \{\s*color: color-mix\(in srgb, var\(--v2-sky\) 55%, var\(--v2-night\)\);/);
  assert.match(designStyles, /body\.design-v2 \.auth-modal-shell \.app-button--primary \{\s*border: 0;\s*border-radius: var\(--v2-radius-pill\);\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.auth-modal-shell \.app-input,/);

  // Profile page: hero, passport entries (gold to sun, collections
  // rose to coral), the tab rail's sun active state, the ratings
  // panel, the deletion warning and the token handoff field.
  assert.match(designStyles, /body\.design-v2 \.profile-page \.profile-hero \{\s*border-color: var\(--v2-line\);\s*border-top: 4px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-page \.profile-passport-entry \{\s*border: 2px solid color-mix\(in srgb, var\(--v2-sun\) 45%, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-page \.profile-passport-entry--collections \.profile-passport-entry__icon \{\s*background: var\(--v2-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-page \.profile-tabs__button--active \{\s*border-color: color-mix\(in srgb, var\(--v2-sun\) 55%, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-ratings \.profile-ratings__filter--active \{\s*border-color: color-mix\(in srgb, var\(--v2-sun\) 55%, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.account-deletion \.account-deletion__warning \{\s*border-radius: var\(--v2-radius-md\);\s*background: color-mix\(in srgb, var\(--v2-coral\) 12%, var\(--v2-surface-2\)\);/);
  assert.match(designStyles, /body\.design-v2 \.editor-handoff \.editor-handoff__textarea \{\s*border: 2px solid var\(--v2-line\);/);

  // Passport: heroes keep their hue (gold to sun, sky stays sky),
  // charts follow (primary bars sun, secondary sky), the editor's
  // selected attraction and deletion zone are sun and coral.
  assert.match(designStyles, /body\.design-v2 \.passport-overview \.passport-overview__hero \{\s*border-color: var\(--v2-line\);\s*border-top: 4px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.passport-global-statistics \.passport-global-statistics__hero \{\s*border-color: var\(--v2-line\);\s*border-top: 4px solid var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.passport-chart \.passport-chart__bar--primary \{\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.passport-chart \.passport-chart__bar--secondary \{\s*background: var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.rating-chart \.rating-chart__bar--park \{\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.visit-share,\s*body\.design-v2 \.year-share \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.passport-editor \.passport-attraction--selected \{\s*border-color: color-mix\(in srgb, var\(--v2-sun\) 55%, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.passport-editor \.passport-visit-deletion \{\s*border-radius: var\(--v2-radius-lg\);\s*background: color-mix\(in srgb, var\(--v2-coral\) 6%, var\(--v2-surface-2\)\);/);
  assert.match(designStyles, /body\.design-v2 \.passport-precision button\[aria-pressed='true'\] \{\s*background: color-mix\(in srgb, var\(--v2-sun\) 14%, var\(--v2-surface\)\);/);

  // Trips: sun step badges, the trip card the v1 geometry left
  // bare, preference choices tinted by meaning, the save bar.
  assert.match(designStyles, /body\.design-v2 \.trip-overview-page \.trip-section__step,\s*body\.design-v2 \.trip-export-page \.trip-export-section__step,/);
  assert.match(designStyles, /body\.design-v2 \.trip-list-page \.trip-card \{\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-lg\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.trip-preferences-page \.preference-choice--wanttodo\.preference-choice--active \{\s*background: color-mix\(in srgb, var\(--v2-coral\) 10%, var\(--v2-surface-2\)\);/);
  assert.match(designStyles, /body\.design-v2 \.trip-preferences-page \.preference-choice--optional\.preference-choice--active \{\s*background: color-mix\(in srgb, var\(--v2-sky\) 10%, var\(--v2-surface-2\)\);/);
  assert.match(designStyles, /body\.design-v2 \.trip-preferences-page \.preference-savebar \{\s*border-top: 2px solid var\(--v2-line\);/);

  // Collections and notifications; the watch components are fenced
  // by the notifications page root — they also render on the
  // public park and item pages, which keep their lots 3 and 5
  // treatment (negative control, on top of the global scoping
  // test that already covers every selector of this file).
  assert.match(designStyles, /body\.design-v2 \.collections-page \.collections-page__filter--active \{\s*border-color: color-mix\(in srgb, var\(--v2-coral\) 55%, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.notifications-page \.watch-action__group--selected \{\s*background: color-mix\(in srgb, var\(--v2-sky\) 12%, var\(--v2-surface-2\)\);/);
  assert.match(designStyles, /body\.design-v2 \.notifications-page \.live-alert__duration \.live-alert__duration--selected \{/);
  assert.doesNotMatch(designStyles, /body\.design-v2 \.watch-action/);
  assert.doesNotMatch(designStyles, /body\.design-v2 \.live-alert/);
  assert.doesNotMatch(designStyles, /body\.design-v2 \.live-inbox/);

  // Park-fit (account profiles and public wizard), the public
  // trip invitation and the local passport.
  assert.match(designStyles, /body\.design-v2 \.park-fit-profiles \.park-fit-profiles__avatar \{\s*background: var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.park-fit-page \.park-fit-preference--selected \{\s*border-color: color-mix\(in srgb, var\(--v2-sun\) 55%, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.park-fit-results \.park-fit-result-card__rank \{\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.park-fit-trust-notice \{\s*border: 2px solid color-mix\(in srgb, var\(--v2-sky\) 35%, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.invitation-page \.invitation-card-public \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-passport \.anonymous-draft-card \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.anonymous-editor \.anonymous-editor__ride-form \{\s*border-radius: var\(--v2-radius-md\);\s*background: color-mix\(in srgb, var\(--v2-sun\) 6%, var\(--v2-surface\)\);/);
});

test('correctif 6.5.1: account area sweep — the v1 backgrounds lot 8 left behind take the v2 skin', () => {
  // Profile settings: the field rows (mail, preferred language,
  // preferred units) were never repainted and kept the v1
  // inner-surface wash inside the v2 settings panel.
  assert.match(designStyles, /body\.design-v2 \.profile-page \.profile-row \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);

  // The personal ranking page: the filter rail, the search band
  // and the insights block take the v2 inner surface, the chart
  // card the full surface, its bar tracks the inner surface.
  assert.match(designStyles, /body\.design-v2 \.profile-ratings \.profile-ratings__navigation,\s*body\.design-v2 \.profile-ratings \.profile-ratings__insights \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-ratings \.profile-ratings__search \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-ratings \.profile-ratings__insights-icon \{\s*background: color-mix\(in srgb, var\(--v2-sky\) 14%, var\(--v2-surface\)\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-ratings \.profile-rating-chart \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-ratings \.profile-rating-bar__track \{\s*background: var\(--v2-surface-2\);/);

  // The rating tree and the ranking list inside the account:
  // lot 7 rebased their park cards and rank discs for the public
  // rankings pages only; framed by the ratings panel, the same
  // treatment reaches the personal page.
  assert.match(designStyles, /body\.design-v2 \.profile-ratings \.rating-tree__park \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-ratings \.rating-tree__rank,\s*body\.design-v2 \.profile-ratings \.rating-ranking-list__rank \{\s*background: color-mix\(in srgb, var\(--v2-sun\) 18%, var\(--v2-surface-2\)\);/);
  assert.match(designStyles, /body\.design-v2 \.profile-ratings \.rating-tree__toggle \{\s*border-color: color-mix\(in srgb, var\(--v2-sun\) 55%, var\(--v2-line\)\);/);

  // The rating suggestions above the ranking: the shell was
  // repainted in lot 8, the suggestion cards and their metric
  // tiles were not.
  assert.match(designStyles, /body\.design-v2 \.rating-suggestions \.rating-suggestion \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.rating-suggestions \.rating-suggestion__metrics > div \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);

  // The ranking share control ("Partage ton classement") was
  // never repainted at all: card with its sun top rule, icon,
  // sky-framed editor, choices with their sun checks, privacy
  // blocks and the sun-tinted preview.
  assert.match(designStyles, /body\.design-v2 \.ranking-share \{\s*border: 2px solid var\(--v2-line\);\s*border-top: 4px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.ranking-share \.ranking-share__icon \{\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.ranking-share \.ranking-share-editor \{\s*border: 2px solid color-mix\(in srgb, var\(--v2-sky\) 35%, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.ranking-share \.ranking-share-choice \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.ranking-share \.ranking-share-choice--required \.ranking-share-choice__check,\s*body\.design-v2 \.ranking-share \.ranking-share-choice input:checked \+ \.ranking-share-choice__check \{\s*border-color: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.ranking-share \.ranking-share-choice__badge \{\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.ranking-share \.ranking-share-privacy article \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.ranking-share \.ranking-share-preview \{\s*border: 2px solid color-mix\(in srgb, var\(--v2-sun\) 45%, var\(--v2-line\)\);/);
  assert.match(designStyles, /body\.design-v2 \.ranking-share \.ranking-share-preview__stats span \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);

  // Passport leftovers of the same sweep: the stat card itself
  // (lot 8 only repainted its icon), the quick-create form
  // sections, the share editors, the plain statistics hero with
  // its sky top rule, the visit editor's selection card and its
  // quantity/order buttons, and the year recap card's chips.
  assert.match(designStyles, /body\.design-v2 \.passport-stat-card \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.passport-form-section \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.visit-share \.visit-share-editor \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface\);/);
  assert.match(designStyles, /body\.design-v2 \.year-share \.year-share-editor \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.year-recap-card \.year-recap-card__facts span \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.year-recap-card \.year-recap-card__proof,/);
  assert.match(designStyles, /body\.design-v2 \.passport-statistics-page \.passport-statistics-page__hero \{\s*border-color: var\(--v2-line\);\s*border-top: 4px solid var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.passport-editor \.passport-selection-card \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.passport-editor \.passport-attraction__quantity button,\s*body\.design-v2 \.passport-editor \.passport-occurrence__order button \{\s*background: var\(--v2-surface-2\);/);

  // Trips leftovers: the invitation panel's preview and created
  // blocks, the export page's cards, day blocks and fact tiles
  // (screen only, so its print rules keep their white
  // backgrounds), the summary's plain signal — never its
  // conflict or priority variants, whose semantic backgrounds
  // lot 8 owns — official and editor blocks and its lime
  // decision family on the sun, and the coherence page's blocks.
  assert.match(designStyles, /body\.design-v2 \.invitation-panel \.invitation-preview,\s*body\.design-v2 \.invitation-panel \.invitation-created \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \{\s*@media screen \{\s*\.trip-export-page \.trip-export-card,\s*\.trip-export-page \.trip-export-day,\s*\.trip-export-page \.trip-export-facts > div \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.trip-summary-page \.trip-summary-signal:not\(\.trip-summary-signal--conflict\):not\(\.trip-summary-signal--priority\),\s*body\.design-v2 \.trip-summary-page \.trip-summary-official,\s*body\.design-v2 \.trip-summary-page \.trip-summary-editor \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.trip-summary-page \.trip-summary-decision \{\s*border-radius: var\(--v2-radius-md\);\s*background: color-mix\(in srgb, var\(--v2-sun\) 10%, var\(--v2-surface-2\)\);/);
  assert.match(designStyles, /body\.design-v2 \.trip-summary-page \.trip-summary-decision__icon \{\s*background: color-mix\(in srgb, var\(--v2-sun\) 18%, var\(--v2-surface\)\);/);
  assert.match(designStyles, /body\.design-v2 \.trip-summary-page \.trip-summary-decision-picker \.trip-summary-decision-choice--active \{\s*background: color-mix\(in srgb, var\(--v2-sun\) 12%, var\(--v2-surface-2\)\);/);
  assert.match(designStyles, /body\.design-v2 \.trip-coherence-page \.trip-coherence-issue,\s*body\.design-v2 \.trip-coherence-page \.trip-coherence-day,\s*body\.design-v2 \.trip-coherence-page \.trip-coherence-route \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-surface-2\);/);

  // Notifications: the live-alert type buttons join the fenced
  // watch family — the notifications page root frames them, so
  // the component keeps its lots 3 and 5 treatment on the
  // public park and item pages.
  assert.match(designStyles, /body\.design-v2 \.notifications-page \.live-alert__types button \{\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.notifications-page \.live-alert__types \.live-alert__type--selected \{\s*background: color-mix\(in srgb, var\(--v2-sky\) 13%, var\(--v2-surface-2\)\);/);

  // Negative controls for this corrective: the rating tree
  // stays fenced to the ratings panel (the public rankings
  // pages keep exactly their lot 7 rules, no unscoped v2 rule
  // may appear for it — the ranking list's own global rules
  // only carry its typography, never a background), and the
  // live-alert family stays fenced to the notifications page,
  // as lot 8 already pinned for the watch components.
  assert.doesNotMatch(designStyles, /body\.design-v2 \.rating-tree/);
  assert.match(designStyles, /body\.design-v2 \.rating-ranking-list__rank \{\s*font-family: var\(--v2-font-display\);/);
  assert.doesNotMatch(designStyles, /body\.design-v2 \.live-alert/);
});

test('lot 11 (7.1.0): the admin takes the v2 skin, its structural skin partials stay the base', () => {
  const adminLayoutStyles = readFileSync(
    resolve(frontRoot, 'src/app/ui/layouts/admin-app-layout/admin-app-layout.component.scss'),
    'utf8',
  );

  // The admin skin partials remain the structural base (density,
  // datatable behaviour, mobile editor layout): lot 11 re-skins on
  // top of them instead of deleting them.
  assert.match(adminLayoutStyles, /admin-skin/);
  assert.match(adminLayoutStyles, /admin-editor-mobile/);

  // The admin skin variables speak the v2 tokens directly in their
  // base definitions (_admin-skin.scss): the lot 11 variable bridge
  // that re-pointed them from _design-v2.scss is gone since the
  // 7.4.0 token migration removed the old token system underneath.
  const adminSkinStyles = readFileSync(resolve(frontRoot, 'src/styles/_admin-skin.scss'), 'utf8');
  assert.match(adminSkinStyles, /\.admin-shell \{\s*--admin-radius: var\(--v2-radius-md\);/);
  assert.match(adminSkinStyles, /--admin-panel-bg: var\(--v2-surface\);/);
  assert.match(adminSkinStyles, /--admin-panel-border: var\(--v2-line\);/);
  assert.match(adminSkinStyles, /--admin-control-bg: var\(--v2-surface-2\);/);
  assert.doesNotMatch(designStyles, /--admin-radius:/);

  // Shell chrome: sun brand tile, card sidebar, pill nav, sun active.
  assert.match(designStyles, /body\.design-v2 \.app-admin-layout \{\s*background: var\(--v2-bg\);/);
  assert.match(designStyles, /body\.design-v2 \.app-admin-layout__brand-icon \{\s*border-radius: var\(--v2-radius-sm\);/);
  assert.match(designStyles, /body\.design-v2 \.app-admin-layout__sidebar \{\s*border-color: var\(--v2-line\);\s*border-radius: var\(--v2-radius-lg\);/);
  assert.match(designStyles, /body\.design-v2 \.app-admin-layout__nav a \{\s*border-radius: var\(--v2-radius-pill\);/);
  assert.match(designStyles, /body\.design-v2 \.app-admin-layout__nav a\.active \{\s*background: var\(--v2-sun\);\s*color: var\(--v2-on-sun\);/);

  // Actions and states: sun pill primary, coral danger, sun tabs and
  // paginator, sun bulk bar (the lime accent is gone from the admin).
  assert.match(designStyles, /body\.design-v2 \.admin-shell \.p-button,\s*body\.design-v2 \.admin-button \{\s*border-color: var\(--v2-sun\);\s*border-radius: var\(--v2-radius-pill\);/);
  assert.match(designStyles, /body\.design-v2 \.admin-shell \.p-button-danger,\s*body\.design-v2 \.admin-button--danger \{\s*border-color: var\(--v2-coral\);\s*background: var\(--v2-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.admin-shell \.p-tab\.p-tab-active \{\s*border-color: var\(--v2-sun\);\s*background: var\(--v2-sun\);/);
  assert.ok(designStyles.includes('body.design-v2 .admin-shell .p-paginator .p-paginator-page.p-paginator-page-selected,'));
  assert.match(designStyles, /body\.design-v2 \.admin-bulk-bar \{[^}]*background: color-mix\(in srgb, var\(--v2-sun\) 12%, var\(--v2-surface\)\);/);

  // Tables and controls: v2 surfaces, sky focus, sun switch/progress.
  assert.match(designStyles, /body\.design-v2 \.admin-shell \.p-datatable-thead > tr > th \{\s*border-bottom-color: var\(--v2-line\);\s*background: var\(--v2-surface-2\);/);
  assert.match(designStyles, /body\.design-v2 \.admin-shell \.p-toggleswitch\.p-toggleswitch-checked \.p-toggleswitch-slider \{\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.admin-shell \.p-progressbar-value \{\s*background: var\(--v2-sun\);/);

  // The contextual editing overlay on public pages follows too.
  assert.match(designStyles, /body\.design-v2 \.admin-contextual-block__edit-button \{\s*border-color: var\(--v2-line\);\s*border-radius: var\(--v2-radius-pill\);/);

  // Negative controls: no admin rule escapes the v2 scope, and no
  // gradient or backdrop filter sneaks into the admin section (the
  // admin skin gate forbids them in the skin partials; the v2 admin
  // section keeps the same discipline).
  const lot11Section = designStyles.slice(designStyles.indexOf('// --- Lot 11: admin'));
  assert.ok(lot11Section.length > 1000);
  assert.doesNotMatch(lot11Section, /gradient|backdrop-filter/);
  for (const line of lot11Section.split('\n')) {
    const trimmed = line.trim();
    if (trimmed.startsWith('body.design-v2') || trimmed === '' || trimmed.startsWith('//') || trimmed.startsWith('}') || !trimmed.includes('{')) {
      continue;
    }
    assert.ok(!/^[.#\[]/.test(trimmed) || trimmed.startsWith('body.design-v2'), `unscoped selector in lot 11 section: ${trimmed}`);
  }
});

test('lot 11 (7.1.0): the last isDesignV2 branches of the public components are unwound', () => {
  for (const path of [
    'src/app/features/public/home/pages/home-view.component.ts',
    'src/app/features/public/home/pages/home-view.component.html',
    'src/app/features/public/home/pages/home.component.ts',
    'src/app/features/public/home/pages/home-latest-content.component.ts',
    'src/app/features/public/home/pages/home-latest-content.component.html',
    'src/app/features/public/parks/pages/park-weather-page.component.ts',
    'src/app/features/public/parks/pages/park-weather-page.component.html',
    'src/app/features/public/parks/pages/park-opening-hours-page.component.ts',
    'src/app/features/public/parks/pages/park-opening-hours-page.component.html',
  ]) {
    const source = readFileSync(resolve(frontRoot, path), 'utf8');
    assert.doesNotMatch(source, /isDesignV2/, path);
  }

  // The weather v1 board and the v1 history grid are gone; the v2
  // board and the history cards are the only renderings left.
  assert.doesNotMatch(weatherTemplate, /temperatureLinePoints/);
  assert.ok(weatherTemplate.includes('park-weather-board--v2'));
  assert.ok(weatherTemplate.includes('park-weather-history-cards'));
  assert.doesNotMatch(weatherTemplate, /park-weather-history-scroll/);

  // The hours page keeps the spotlight card, the month summary pills
  // and the day gauge unconditionally, with the v2 legend labels.
  const hoursTemplate = readFileSync(
    resolve(frontRoot, 'src/app/features/public/parks/pages/park-opening-hours-page.component.html'),
    'utf8',
  );
  assert.ok(hoursTemplate.includes('park-opening-hours-spotlight'));
  assert.ok(hoursTemplate.includes('park-opening-hours-month__summary'));
  assert.ok(hoursTemplate.includes('park-opening-hours-day-detail__gauge'));
  assert.ok(hoursTemplate.includes("'parkOpeningHours.page.gaugeShort'"));
  assert.doesNotMatch(hoursTemplate, /shortOpening|standardOpening|longOpening/);
});

test('news (7.2.4): the news wire takes the v2 skin, list and article pages', () => {
  // The news feature landed in 7.2.0, after the migration closed:
  // its pages were styled with the v1 tokens only and no v2 rule
  // covered them (zero news selectors before this fix). The hero and
  // the reading card take the v2 surface, the display face and the
  // token radii; the sun top rule replaces the v1 primary rule.
  assert.match(designStyles, /body\.design-v2 \.news-article \.news-article__hero \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /border-top: 4px solid var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.news-article \.news-article__hero \{[^}]*border-radius: var\(--v2-radius-lg\);/);
  assert.match(designStyles, /body\.design-v2 \.news-article \.news-article__hero h1 \{\s*color: var\(--v2-text\);\s*font-family: var\(--v2-font-display\);/);
  assert.match(designStyles, /body\.design-v2 \.news-article \.news-article__content \{\s*border: 2px solid var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.news-article \.news-article__content blockquote,\s*body\.design-v2 \.news-article \.news-article__factbox \{\s*border-color: var\(--v2-line\);/);

  // Hero context chips: sky stays sky, gold reads as the sun.
  assert.match(designStyles, /body\.design-v2 \.news-article \.news-article__context \.app-chip--sky \{\s*border-color: transparent;\s*background: var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.news-article \.news-article__context \.app-chip--gold \{\s*border-color: transparent;\s*background: var\(--v2-sun\);/);

  // List page: panel, kicker sticker, ghost filters with the sun
  // active filter, and the article cards as media tickets.
  assert.match(designStyles, /body\.design-v2 \.news-list-page \.public-panel \{\s*background: var\(--v2-surface\);/);
  assert.match(designStyles, /body\.design-v2 \.news-list-page \.app-kicker \{\s*border: 0;/);
  assert.match(designStyles, /body\.design-v2 \.news-list-page \.news-list__filter--active \{\s*border-color: transparent;\s*background: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.news-list-page \.ui-featured-park-card \{\s*background: var\(--v2-surface\);/);
  assert.match(designStyles, /body\.design-v2 \.news-list-page \.ui-featured-park-card__name \{\s*font-family: var\(--v2-font-display\);/);

  // Page states on both news pages: the dashed ticket notice (the
  // article page state is scoped by its host element, the article
  // root does not exist while the state shows).
  assert.match(designStyles, /body\.design-v2 app-news-article-page \.app-page-state \.app-empty-state,/);
  assert.match(designStyles, /body\.design-v2 \.news-list-page \.app-page-state \.app-empty-state,/);

  // Negative controls: the news section stays inside the v2 scope,
  // uses no gradient or backdrop filter, and every radius in it
  // comes from the --v2-radius-* tokens.
  const newsSection = designStyles.slice(designStyles.indexOf('// --- News (7.2.4)'));
  assert.ok(newsSection.length > 1000);
  assert.doesNotMatch(newsSection, /gradient|backdrop-filter/);
  for (const match of newsSection.matchAll(/border-radius: ([^;]+);/g)) {
    assert.match(match[1], /^var\(--v2-radius-(sm|md|lg|xl|pill)\)$/, `non-token radius in news section: ${match[1]}`);
  }
  for (const line of newsSection.split('\n')) {
    const trimmed = line.trim();
    if (trimmed.startsWith('body.design-v2') || trimmed === '' || trimmed.startsWith('//') || trimmed.startsWith('}') || !trimmed.includes('{')) {
      continue;
    }
    assert.ok(!/^[.#\[]/.test(trimmed) || trimmed.startsWith('body.design-v2'), `unscoped selector in news section: ${trimmed}`);
  }
});

test('static pages (7.3.1): the last v1 pages take the v2 skin', () => {
  // The version history, about, contact, privacy, methodology,
  // not-found and language entry pages were in no migration lot's
  // scope list: the shared pieces they are built on (surfaces,
  // kickers, chips, buttons) were only repainted under the other
  // lots' enumerated scopes, so these pages kept the v1 palette.
  // The shared grammar of lots 7 and 8 now covers their roots too.
  for (const root of ['version-history-page', 'about-page', 'contact-page', 'privacy-page']) {
    assert.match(designStyles, new RegExp(`body\\.design-v2 \\.${root} \\.app-surface\\s*[,{]`));
    assert.match(designStyles, new RegExp(`body\\.design-v2 \\.${root} \\.app-surface--hero\\s*[,{]`));
    assert.match(designStyles, new RegExp(`body\\.design-v2 \\.${root} \\.app-kicker\\s*[,{]`));
    assert.match(designStyles, new RegExp(`body\\.design-v2 \\.${root} \\.app-chip--rose,`));
    assert.match(designStyles, new RegExp(`body\\.design-v2 \\.${root} \\.app-button--primary,`));
  }
  assert.match(designStyles, /body\.design-v2 \.privacy-page \.app-surface \{\s*border: 2px solid var\(--v2-line\);\s*border-radius: var\(--v2-radius-lg\);\s*background: var\(--v2-surface\);/);
  assert.match(designStyles, /body\.design-v2 \.privacy-page \.app-surface--hero \{\s*border-top: 4px solid var\(--v2-sun\);/);

  // Version history: level hues follow the v2 palette and the
  // headings take the display face.
  assert.match(designStyles, /body\.design-v2 \.version-history-page \.version-entry--major \{\s*--version-level-color: var\(--v2-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.version-history-page \.version-entry--minor \{\s*--version-level-color: var\(--v2-sky\);/);
  assert.match(designStyles, /body\.design-v2 \.version-history-page \.version-entry--patch \{\s*--version-level-color: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.version-history-page \.version-history-hero h1 \{\s*color: var\(--v2-text\);\s*font-family: var\(--v2-font-display\);/);
  assert.match(designStyles, /body\.design-v2 \.version-history-page \.version-entry__marker \{\s*border-color: var\(--v2-bg\);/);

  // About: title in the display face, step hues remapped.
  assert.match(designStyles, /body\.design-v2 \.about-page \.about-hero__title \{\s*color: var\(--v2-text\);\s*font-family: var\(--v2-font-display\);/);
  assert.match(designStyles, /body\.design-v2 \.about-page \.about-step-card--lime \{\s*--about-step-color: var\(--v2-sun\);/);

  // Contact: the form keeps a coral rule, the field follows v2.
  assert.match(designStyles, /body\.design-v2 \.contact-page \.contact-form \{\s*border-color: var\(--v2-line\);\s*border-top: 4px solid var\(--v2-coral\);/);
  assert.match(designStyles, /body\.design-v2 \.contact-page \.contact-form textarea \{\s*border-color: var\(--v2-line\);/);

  // Privacy: card icons on sun discs.
  assert.match(designStyles, /body\.design-v2 \.privacy-page \.privacy-card__icon \{\s*border-radius: var\(--v2-radius-md\);\s*background: var\(--v2-sun\);/);

  // Methodology: cards on the v2 surface, sun top rule.
  assert.match(designStyles, /body\.design-v2 \.methodology-page \{\s*border-top-color: var\(--v2-sun\);/);
  assert.match(designStyles, /body\.design-v2 \.methodology-page \.methodology-card,\s*body\.design-v2 \.methodology-page \.methodology-section,/);

  // Not found: ticket card and sun primary action.
  assert.match(designStyles, /body\.design-v2 \.not-found-page__content \{\s*border-color: var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.not-found-page__primary \{\s*background: var\(--v2-sun\);/);

  // Language entry: night backdrop and ticket panel.
  assert.match(designStyles, /body\.design-v2 \.language-entry \{\s*background: var\(--v2-bg\);/);
  assert.match(designStyles, /body\.design-v2 \.language-entry__panel \{\s*border-color: var\(--v2-line\);/);
  assert.match(designStyles, /body\.design-v2 \.language-entry__playground-mark \{\s*border-color: transparent;/);

  // Negative controls: the section stays inside the v2 scope, uses
  // no gradient or backdrop filter, and every radius in it comes
  // from the --v2-radius-* tokens.
  const section = designStyles.slice(designStyles.indexOf('// --- Static pages (7.3.1)'));
  assert.ok(section.length > 1000);
  assert.doesNotMatch(section, /gradient|backdrop-filter/);
  for (const match of section.matchAll(/border-radius: ([^;]+);/g)) {
    assert.match(match[1], /^var\(--v2-radius-(sm|md|lg|xl|pill)\)$/, `non-token radius in static pages section: ${match[1]}`);
  }
  for (const line of section.split('\n')) {
    const trimmed = line.trim();
    if (trimmed.startsWith('body.design-v2') || trimmed === '' || trimmed.startsWith('//') || trimmed.startsWith('}') || !trimmed.includes('{')) {
      continue;
    }
    assert.ok(!/^[.#\[]/.test(trimmed) || trimmed.startsWith('body.design-v2'), `unscoped selector in static pages section: ${trimmed}`);
  }
});

test('design coverage inventory: every routed page root is pinned to a v2 coverage anchor', () => {
  // The 7.2.4 and 7.3.1 omissions shared one cause: a routed page
  // whose root class appears in no v2 scope renders the v1 palette,
  // and nothing failed. This inventory pins every routed page
  // component to the v2 rule that covers it. Adding a routed page
  // without adding its row here fails this test; a page may only
  // sit in the known-uncovered list with a named reason, never
  // silently.
  const routesSource = readFileSync(resolve(frontRoot, 'src/app/app.routes.ts'), 'utf8');
  const profileRoutesSource = readFileSync(resolve(frontRoot, 'src/app/features/profile/profile-routing.module.ts'), 'utf8');

  const covered = [
    // Public shells and account layout.
    ['public-app-layout.component', /body\.design-v2 \.app-public-layout/],
    ['account-layout.component', /body\.design-v2 \.app-account-layout/],
    ['admin-app-layout.component', /body\.design-v2 \.app-admin-layout/],
    // Auth pages (lot 8, painted through the shared form card).
    ['confirm-account-page.component', /body\.design-v2 \.auth-form-card/],
    ['forgot-password-page.component', /body\.design-v2 \.auth-form-card/],
    ['reset-password-page.component', /body\.design-v2 \.auth-form-card/],
    // Public pages, lots 1-8.
    ['language-entry-page.component', /body\.design-v2 \.language-entry \{/],
    ['home.component', /body\.design-v2 \.home-page/],
    ['park-list-page.component', /body\.design-v2 \.parks-page/],
    ['park-fit-start-page.component', /body\.design-v2 \.park-fit-page/],
    ['park-fit-results-page.component', /body\.design-v2 \.park-fit-results/],
    ['park-fit-comparison-page.component', /body\.design-v2 \.park-fit-comparison/],
    ['trip-invitation-preview-page.component', /body\.design-v2 \.invitation-page/],
    ['public-sitemap-page.component', /body\.design-v2 \.sitemap-page/],
    ['technical-pages-page.component', /body\.design-v2 \.technical-index/],
    ['technical-page-detail-page.component', /body\.design-v2 \.technical-detail/],
    ['manufacturers-page.component', /body\.design-v2 \.manufacturers-page/],
    ['shared-user-rankings-page.component', /body\.design-v2 \.shared-user-rankings/],
    ['rankings-page.component', /body\.design-v2 \.rankings-page/],
    ['shared-visit-recap-page.component', /body\.design-v2 \.shared-visit/],
    ['shared-year-recap-page.component', /body\.design-v2 \.shared-year/],
    ['shared-passport-profile-page.component', /body\.design-v2 \.shared-passport/],
    ['shared-profile-comparison-page.component', /body\.design-v2 \.profile-comparison/],
    ['passport-anonymous-drafts-page.component', /body\.design-v2 \.anonymous-passport/],
    ['passport-anonymous-draft-editor-page.component', /body\.design-v2 \.anonymous-editor/],
    ['historical-lineage-page.component', /body\.design-v2 \.historical-lineage-page/],
    ['park-reference-detail-page.component', /body\.design-v2 \.park-reference-detail/],
    ['history-timeline-page.component', /body\.design-v2 \.history-page/],
    ['history-article-page.component', /body\.design-v2 \.history-article/],
    ['standalone-attraction-detail-page.component', /body\.design-v2 \.standalone-attraction-page/],
    ['park-history-timeline-page.component', /body\.design-v2 \.park-history-page/],
    ['park-history-comparison-page.component', /body\.design-v2 \.park-history-page/],
    ['park-historical-snapshot-page.component', /body\.design-v2 \.park-history-page/],
    ['park-detail-page.component', /body\.design-v2 \.park-detail/],
    ['park-images-page.component', /body\.design-v2 \.park-images/],
    ['park-videos-page.component', /body\.design-v2 app-park-videos-page/],
    ['park-video-page.component', /body\.design-v2 app-park-video-page/],
    ['park-map-page.component', /body\.design-v2 \.park-map/],
    ['park-zones-page.component', /body\.design-v2 \.park-zones-page/],
    ['park-zone-page.component', /body\.design-v2 \.park-zone-page/],
    ['park-weather-page.component', /body\.design-v2 \.park-weather-page/],
    ['park-opening-hours-page.component', /body\.design-v2 \.park-opening-hours-page/],
    ['park-pricing-page.component', /body\.design-v2 \.park-pricing-page/],
    ['comments-page.component', /body\.design-v2 \.comments-page/],
    ['park-items-page.component', /body\.design-v2 \.park-items/],
    ['park-item-detail-page.component', /body\.design-v2 \.park-item-detail/],
    ['park-item-images-page.component', /body\.design-v2 \.park-item-subpage/],
    ['park-item-videos-page.component', /body\.design-v2 \.park-item-subpage/],
    ['park-item-video-page.component', /body\.design-v2 \.park-item-subpage/],
    // News (7.2.4).
    ['news-list-page.component', /body\.design-v2 \.news-list-page/],
    ['news-article-page.component', /body\.design-v2 \.news-article/],
    // Static pages (7.3.1).
    ['about.component', /body\.design-v2 \.about-page/],
    ['contact-page.component', /body\.design-v2 \.contact-page/],
    ['version-history-page.component', /body\.design-v2 \.version-history-page/],
    ['privacy-policy-page.component', /body\.design-v2 \.privacy-page/],
    ['rating-methodology-page.component', /body\.design-v2 \.methodology-page/],
    ['public-not-found-page.component', /body\.design-v2 \.not-found-page/],
    // Profile module pages (lot 8, painted through the account layout scopes).
    ['user-notifications-page.component', /body\.design-v2 \.app-account-layout/],
    ['user-collections-page.component', /body\.design-v2 \.app-account-layout/],
    ['park-fit-group-profiles-page.component', /body\.design-v2 \.app-account-layout/],
    ['trip-activity-page.component', /body\.design-v2 \.app-account-layout/],
    ['trip-export-page.component', /body\.design-v2 \.app-account-layout/],
    ['trip-passport-transition-page.component', /body\.design-v2 \.app-account-layout/],
    ['trip-program-coherence-page.component', /body\.design-v2 \.app-account-layout/],
    ['trip-preference-summary-page.component', /body\.design-v2 \.app-account-layout/],
    ['trip-preferences-page.component', /body\.design-v2 \.app-account-layout/],
    ['trip-overview-page.component', /body\.design-v2 \.app-account-layout/],
    ['trip-list-page.component', /body\.design-v2 \.app-account-layout/],
    ['profile-comparison-invitation-page.component', /body\.design-v2 \.app-account-layout/],
    ['passport-profile-share-page.component', /body\.design-v2 \.app-account-layout/],
    ['passport-historical-statistics-page.component', /body\.design-v2 \.app-account-layout/],
    ['passport-global-statistics-page.component', /body\.design-v2 \.app-account-layout/],
    ['passport-statistics-page.component', /body\.design-v2 \.app-account-layout/],
    ['passport-visits-overview-page.component', /body\.design-v2 \.app-account-layout/],
    ['passport-visit-editor-page.component', /body\.design-v2 \.app-account-layout/],
    ['profile-page.component', /body\.design-v2 \.app-account-layout/],
    // Admin pages (lot 11, painted through the admin shell and the
    // shared admin surfaces; the news and field-mode pages joined the
    // covered set with the 7.4.0 token migration, which removed the
    // v1 tokens they used to paint from).
    ['admin-dashboard.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-standalone-attractions.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-park-graph-upserts.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-bulk-park-graph-upserts.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-history-diagnostics.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-history-workbench.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-history.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-live-operations.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-live-target-mappings.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-audit-logs.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-seo-sitemaps.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-park-weather.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-contact-grievances.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-social-share-stats.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-product-quality.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-passport-beta.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-park-fit-data-quality.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-park-fit-pilot.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-social-publishing.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-rating-ranking.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-share-moderation.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-factual-events.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-watch-pilot.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-trip-pilot.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-technical-stats.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-videos.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-news.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-news-editor.component', /body\.design-v2 \.admin-shell \{/],
    ['admin-field-mode.component', /body\.design-v2 \.admin-shell \{/],
  ];

  // Known uncovered: none. A page may only (re)enter this list with
  // a named reason in this comment, never silently.
  const knownUncovered = [];

  for (const [component, anchor] of covered) {
    assert.match(designStyles, anchor, `${component}: its v2 coverage anchor is missing from _design-v2.scss`);
  }

  const routedComponents = new Set();
  for (const source of [routesSource, profileRoutesSource]) {
    for (const match of source.matchAll(/import\('([^']+)'\)/g)) {
      const base = match[1].split('/').pop();
      if (base.endsWith('.component')) {
        routedComponents.add(base);
      }
    }
  }
  const pinned = new Set([...covered.map(([component]) => component), ...knownUncovered]);
  for (const component of routedComponents) {
    assert.ok(pinned.has(component), `routed page ${component} is missing from the design coverage inventory`);
  }
});

test('token migration (7.4.0): no pre-v2 design token survives anywhere under src', () => {
  // The 7.4.0 lot migrated every live use of the former design system
  // to the v2 tokens and deleted the old definitions. This inventory
  // makes the regression impossible silently: any old token name, in a
  // definition, a var() use or a string, in any stylesheet, template
  // or script under src (specs included), fails the gate. Comments are
  // stripped first (historical lot notes may still name the old
  // system); the functional logo mattes keep their constant values on
  // their own definition lines only.
  const bannedToken = /(?<![\w-])--(?:app|ap)-[\w-]+|(?<![\w-])--c-(?:orange|lime|sky|rose|gold|purple)(?:-2)?(?![\w-])|(?<![\w-])--font-(?:display|heading|body)(?![\w-])|(?<![\w-])--radius-(?:xs|sm|md|lg|xl|2xl|pill)(?![\w-])|(?<![\w-])--shadow-(?:card|lift|focus|soft-(?:orange|lime|sky))(?![\w-])|(?<![\w-])--(?:bg|bg-2|bg-3|bg-card|bg-card-2|surface|field|map|text|text-muted|text-faint|heading|line|line-weak|border|border-2|border-3|nav-bg|page-bg|on-accent)(?![\w-])/;
  const bannedHex = /#(?:151a17|1c241e|252c26|243c34|19201d|eeefe8|e0e8de|f7f6f0)\b|rgb\(21 26 23|rgba\(21, 26, 23|rgb\(25 32 29|rgba\(25, 32, 29/;
  const offenders = [];
  const walk = (directory) => {
    for (const entry of readdirSync(directory, { withFileTypes: true })) {
      const path = resolve(directory, entry.name);
      if (entry.isDirectory()) {
        walk(path);
      } else if (/\.(?:scss|ts|html)$/.test(entry.name)) {
        const stripped = readFileSync(path, 'utf8')
          .replace(/\/\*[\s\S]*?\*\//g, match => match.replace(/[^\n]/g, ' '))
          .replace(/^\s*\/\/[^\n]*/gm, match => match.replace(/[^\n]/g, ' '));
        stripped.split('\n').forEach((line, index) => {
          if (bannedToken.test(line)) {
            offenders.push(`${path}:${index + 1} (old token) ${line.trim().slice(0, 80)}`);
          }
          if (/var\((?!--)/.test(line)) {
            offenders.push(`${path}:${index + 1} (var() without a custom property) ${line.trim().slice(0, 80)}`);
          }
          if (bannedHex.test(line) && !/--(?:logo-matte(?:-dark)?|v2-on-accent):/.test(line)) {
            offenders.push(`${path}:${index + 1} (v1 hex) ${line.trim().slice(0, 80)}`);
          }
        });
      }
    }
  };
  walk(resolve(frontRoot, 'src'));
  assert.deepEqual(offenders, []);
});
