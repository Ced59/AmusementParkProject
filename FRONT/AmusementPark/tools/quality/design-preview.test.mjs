import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { runInNewContext } from 'node:vm';
import test from 'node:test';

// Lot 0 of the "fun" design migration: the preview mechanism must be
// provably inert for the public. These checks pin the whole chain:
// activation routes + env token in server.ts, the design fragment in the
// SSR page cache key, the cookie replay on targeted refresh, the
// first-paint script in index.html, and the .design-v2 scoping of every
// v2 style rule.

const frontRoot = resolve(import.meta.dirname, '../..');
const serverSource = readFileSync(resolve(frontRoot, 'server.ts'), 'utf8');
const indexHtml = readFileSync(resolve(frontRoot, 'src/index.html'), 'utf8');
const designStyles = readFileSync(resolve(frontRoot, 'src/styles/_design-v2.scss'), 'utf8');
const stylesEntry = readFileSync(resolve(frontRoot, 'src/styles.scss'), 'utf8');

test('page cache key carries the design variant only from the preview cookie', () => {
  assert.match(serverSource, /function readStoredDesign\(req: Request\): string \| null/);
  assert.match(serverSource, /design === 'v2' \? design : null/);

  const cacheKeyStart = serverSource.indexOf('function buildPageCacheKey');
  const cacheKeyEnd = serverSource.indexOf('const consentCookiePrefix');
  assert.ok(cacheKeyStart >= 0 && cacheKeyEnd > cacheKeyStart);
  const cacheKeyBody = serverSource.slice(cacheKeyStart, cacheKeyEnd);
  assert.match(cacheKeyBody, /variants\.push\('design=v2'\)/);
});

test('targeted refresh replays the design cookie so a v2 entry never re-renders as v1', () => {
  const refreshStart = serverSource.indexOf('function refreshTargetedCacheKey');
  assert.ok(refreshStart >= 0);
  const refreshBody = serverSource.slice(refreshStart, refreshStart + 3000);
  assert.match(refreshBody, /originalUrl\.hash\.includes\('design=v2'\)/);
  assert.match(refreshBody, /refreshCookies\.push\('amusementpark_design=v2'\)/);
});

test('activation links are gated by a server-side environment token, never a committed value', () => {
  assert.match(serverSource, /const designPreviewToken = process\.env\['SSR_DESIGN_PREVIEW_TOKEN'\] \?\? '';/);
  assert.match(serverSource, /server\.get\('\/design-preview\/activate'/);
  assert.match(serverSource, /server\.get\('\/design-preview\/deactivate'/);
  // No literal token may be assigned anywhere in the server source.
  assert.doesNotMatch(serverSource, /SSR_DESIGN_PREVIEW_TOKEN'\] = '/);
  // The cookie written by the link is the 30-day preview cookie.
  assert.match(serverSource, /amusementpark_design=v2; Max-Age=\$\{designPreviewCookieMaxAgeSeconds\}/);
  assert.match(serverSource, /const designPreviewCookieMaxAgeSeconds = 30 \* 24 \* 60 \* 60;/);
});

test('first-paint design script sets the class only with the preview cookie', () => {
  const script = indexHtml.match(/<script data-app-design-init>([\s\S]*?)<\/script>/)?.[1];
  assert.ok(script, 'index.html must carry the data-app-design-init script');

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

  for (const [cookie, expected] of [
    ['amusementpark_theme=dark; amusementpark_design=v2', true],
    ['amusementpark_theme=dark', false],
    ['amusementpark_design=v1', false],
    ['', false]
  ]) {
    const documentElement = createElement();
    const body = createElement();
    runInNewContext(script, {
      document: { documentElement, body, cookie }
    });
    assert.equal(documentElement.classes.has('design-v2'), expected, `cookie: ${cookie}`);
    assert.equal(body.classes.has('design-v2'), expected, `cookie: ${cookie}`);
  }

  assert.ok(indexHtml.indexOf('data-app-design-init') < indexHtml.indexOf('<app-root '));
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

test('lot 1 showcase page is client-rendered, noindex and never linked', () => {
  const routesSource = readFileSync(resolve(frontRoot, 'src/app/app.routes.ts'), 'utf8');
  const serverRoutesSource = readFileSync(resolve(frontRoot, 'src/app/app.routes.server.ts'), 'utf8');
  const showcaseSource = readFileSync(
    resolve(frontRoot, 'src/app/features/public/design-preview/pages/design-preview-page.component.ts'),
    'utf8'
  );

  assert.match(routesSource, /path: 'design-preview'/);
  assert.match(serverRoutesSource, /\{ path: ':lang\/design-preview', renderMode: RenderMode\.Client \}/);
  assert.match(showcaseSource, /noindex,nofollow/);
  assert.match(showcaseSource, /isDesignV2Active\(\)/);

  // No menu, header or footer may link to the showcase.
  for (const shellTemplate of [
    'src/app/ui/layouts/public-header/public-header.component.html',
    'src/app/ui/layouts/public-footer/public-footer.component.html',
    'src/app/ui/layouts/public-mobile-bottom-nav/public-mobile-bottom-nav.component.html'
  ]) {
    const template = readFileSync(resolve(frontRoot, shellTemplate), 'utf8');
    assert.ok(!template.includes('design-preview'), `showcase linked from ${shellTemplate}`);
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

test('audit fix lot: the preview marker never covers the mobile bottom navigation and is dismissible', () => {
  const appTemplate = readFileSync(resolve(frontRoot, 'src/app/app.component.html'), 'utf8');
  const designService = readFileSync(resolve(frontRoot, 'src/app/services/design/design.service.ts'), 'utf8');

  // The marker is a real button wired to the session dismissal, not a
  // passive overlay: pointer-events must stay enabled on it.
  assert.match(appTemplate, /<button[^>]*class="apf-design-preview-marker"/);
  assert.match(appTemplate, /\(click\)="dismissDesignPreviewMarker\(\)"/);
  assert.match(appTemplate, /!isDesignPreviewMarkerDismissed/);
  assert.match(designService, /sessionStorage\.getItem\(this\.previewMarkerDismissedStorageKey\)/);
  assert.match(designService, /sessionStorage\.setItem\(this\.previewMarkerDismissedStorageKey, '1'\)/);

  const markerRule = designStyles.match(/body\.design-v2 \.apf-design-preview-marker \{([\s\S]*?)\}/)?.[1];
  assert.ok(markerRule, 'marker rule must exist');
  assert.doesNotMatch(markerRule, /pointer-events: none/);
  assert.match(markerRule, /cursor: pointer/);

  // On small screens the marker parks above the bottom navigation,
  // whose height is the shared --bottom-nav-height token.
  assert.match(designStyles, /@media \(max-width: 680px\) \{\s*\.apf-design-preview-marker \{\s*bottom: calc\(var\(--bottom-nav-height\)/);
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

test('audit fix lot: the showcase route carries its own noindex title instead of the not-found one', () => {
  const routePolicy = readFileSync(resolve(frontRoot, 'src/app/core/seo/seo-route-policy.service.ts'), 'utf8');
  const seoService = readFileSync(resolve(frontRoot, 'src/app/core/seo/seo.service.ts'), 'utf8');

  assert.match(routePolicy, /\['design-preview', 'designPreview'\]/);
  assert.match(seoService, /staticRouteKey === 'designPreview'/);
  assert.match(seoService, /title: 'Vitrine du nouveau design — Amusement Parks Fun'/);
  assert.match(seoService, /title: 'New design showcase — Amusement Parks Fun'/);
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
  // Home search panel, desktop only: real padding inside the v2 card,
  // no duplicate pill paint on the submit wrapper, natural button
  // height — the compact mobile panel is untouched.
  assert.match(designStyles, /@media \(min-width: 681px\) \{\s*\.home-page \.home-command-center \.app-search-panel \{\s*padding: 1\.1rem 1\.25rem 1\.25rem;/);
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
