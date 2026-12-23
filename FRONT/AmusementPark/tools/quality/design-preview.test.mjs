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
