import assert from 'node:assert/strict';
import { readdirSync, readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import test from 'node:test';
import { auditStyleTokenReferences } from '../design-v6/style-token-references.mjs';

const styles = resolve(import.meta.dirname, '../../src/styles');
const designTokens = readFileSync(resolve(styles, '_design-tokens.scss'), 'utf8');
const base = readFileSync(resolve(styles, '_base.scss'), 'utf8');
// Since the 7.4.0 token migration, the theme values live in the v2
// foundations (_design-v2.scss): the first body.design-v2 block
// carries the dark theme and the brand constants, the light-mode
// block overrides it for the light theme. The former theme files
// only select the color-scheme now.
const designV2 = readFileSync(resolve(styles, '_design-v2.scss'), 'utf8');
const v2DarkBlock = designV2.slice(
  designV2.indexOf('body.design-v2 {'),
  designV2.indexOf('body.design-v2.light-mode {'),
);
const v2LightBlock = designV2.slice(
  designV2.indexOf('body.design-v2.light-mode {'),
  designV2.indexOf('// --- Primitives'),
);
const dark = v2DarkBlock;
const light = `${v2DarkBlock}\n${v2LightBlock}`;
const adapters = readFileSync(resolve(styles, '_tokens.scss'), 'utf8');
const primitives = readFileSync(resolve(styles, '_ui-primitives.scss'), 'utf8');

test('style reference audit rejects unknown tokens even with a fallback, including inline bindings', () => {
  const documents = [{ path: 'fixture.scss', source: `
    /* --comment-only: red; */
    :root { --known: #fff; }
    .card { color: var(--unknown, var(--known)); border-color: var(--comment-only); }
    .map { color: var(--p-primary-color, blue); }
    .caption { color: var(--binding); background: var(--runtime); border-color: var(--quoted); }
  ` }, { path: 'fixture.ts', source: `
    element.style.setProperty('--runtime', '#fff');
    const styles = { '--quoted': 'blue' };
    const template = '<div [style.--binding]="color"></div>';
  ` }];
  const result = auditStyleTokenReferences(documents);
  assert.deepEqual(result.issues.map(issue => issue.name), ['--unknown', '--comment-only']);
  assert.deepEqual(result.external.map(issue => issue.name), ['--p-primary-color']);
  assert.equal(result.issues[0].uses[0].hasFallback, true);
  assert.equal(result.issues[0].uses[0].path, 'fixture.scss');
  assert.equal(result.issues[0].uses[0].line, 4);
  assert.deepEqual(auditStyleTokenReferences([{ path: 'missing.scss', source: '.x{color:var(--p-primary-color)}' }])
    .issues.map(issue => issue.name), ['--p-primary-color']);
});

test('all production styles, templates and inline styles use declared tokens or reviewed optional vendor offsets', () => {
  const documents = [];
  function collect(directory) {
    for (const entry of readdirSync(directory, { withFileTypes: true })) {
      const path = resolve(directory, entry.name);
      if (entry.isDirectory()) collect(path);
      else if (/\.(?:scss|ts|html)$/.test(entry.name) && !/\.spec\.ts$/.test(entry.name)) {
        documents.push({ path, source: readFileSync(path, 'utf8') });
      }
    }
  }
  collect(resolve(styles, '../app'));
  collect(styles);
  const result = auditStyleTokenReferences(documents);
  assert.ok(result.files > 1800, 'include all feature styles, not only the global theme');
  assert.deepEqual(result.issues, []);
  assert.deepEqual(result.external.map(issue => issue.name).sort(), ['--p-primary-color']);
});

test('compatible button severities separate AA text ink from filled accents in both themes', () => {
  const block = selector => primitives.match(new RegExp(`${selector}\\s*\\{([^}]+)\\}`))?.[1];
  const defaults = variables(block('\\.p-button'));
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(adapters), ...variables(source)]);
    for (const severity of ['', 'secondary', 'success', 'info', 'warning', 'danger', 'help']) {
      const local = new Map([...defaults, ...variables(severity ? block(`\\.p-button-${severity}`) : '')]);
      const color = name => {
        const token = /^var\((--[\w-]+)(?:,[^)]*)?\)$/.exec(local.get(name));
        assert.ok(token, `${severity}: ${name} must resolve to an existing theme token`);
        return resolveThemeColor(theme, token[1]);
      };
      assert.ok(contrast(color('--button-color'), color('--button-bg')) >= 4.5, `${severity}: filled label`);
      for (const surface of ['--v2-bg', '--v2-surface', '--v2-surface-2', '--v2-surface-2']) {
        assert.ok(contrast(color('--button-ink'), resolveThemeColor(theme, surface)) >= 4.5,
          `${severity}: outlined/text/link label on ${surface}`);
      }
    }
  }
  assert.match(primitives, /\.p-button-outlined,\s*\.p-button-text,\s*\.p-button-link\s*\{[^}]*color:\s*var\(--button-ink\)/);
  assert.match(primitives, /\.p-button-text,\s*\.p-button-link\s*\{\s*border-color:\s*transparent/);
});

test('incomplete-account email warnings retain AA on the exact card observed in Chromium', () => {
  const panel = readFileSync(resolve(styles, '../app/features/watchlists/ui/notification-email-preferences-panel.component.scss'), 'utf8');
  assert.match(panel, /\.email-preferences__feedback--warning\s*\{\s*color:\s*var\(--v2-coral-strong\)/);
  assert.match(panel, /\.email-preferences__feedback--error\s*\{\s*color:\s*var\(--v2-cat-rose-ink\)/);
  assert.ok(contrast('#e54b28', '#eeefe8') < 4.5, 'run 38968888897 measured the old warning at 3.38:1');
  for (const source of [light, dark]) {
    const theme = variables(source);
    for (const token of ['--v2-coral-strong', '--v2-cat-rose-ink']) {
      assert.ok(contrast(resolveThemeColor(theme, token), resolveThemeColor(theme, '--v2-surface')) >= 4.5);
    }
  }
});

test('the expired-session password recovery link stays AA on the login card at rest and on hover', () => {
  const forms = readFileSync(resolve(styles, '_forms.scss'), 'utf8');
  for (const selector of ['\\.auth-form__link', '\\.auth-form__link:hover']) {
    assert.match(forms, new RegExp(`${selector}\\s*\\{[^}]*color:\\s*var\\(--v2-coral-strong\\)`));
  }
  assert.ok(contrast('#e54b28', '#eeefe8') < 4.5, 'run 39128601880 measured the old recovery link at 3.38:1');
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(adapters), ...variables(source)]);
    for (const surface of ['--v2-bg', '--v2-surface', '--v2-surface-2', '--v2-surface-2']) {
      assert.ok(contrast(resolveThemeColor(theme, '--v2-coral-strong'), resolveThemeColor(theme, surface)) >= 4.5);
    }
  }
});

test('admin import and comparison small labels use AA semantic ink, not fixed pastel text', () => {
  const importer = readFileSync(resolve(styles, '../app/features/admin/data/ui/captain-coaster-import-tab.component.scss'), 'utf8');
  const comparison = readFileSync(resolve(styles, '../app/features/admin/data/ui/captain-coaster-comparison-analysis.component.scss'), 'utf8');
  assert.match(importer, /code\s*\{[^}]*color:\s*var\(--v2-cat-lime-ink\)/);
  for (const [selector, token] of [['local', '--v2-cat-rose-ink'], ['ext', '--v2-cat-lime-ink']]) {
    assert.match(comparison, new RegExp(`\\.change-item__${selector}\\s*\\{[^}]*color:\\s*var\\(${token}\\)`));
  }
  assert.match(comparison, /\.duplicate-variant-card__badge\s*\{[^}]*color:\s*var\(--v2-cat-sky-ink\)/);
  assert.doesNotMatch(comparison, /color:\s*#(?:fda4af|86efac|93c5fd)/i);
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(source)]);
    for (const [ink, fill, weight] of [
      ['--v2-cat-lime-ink', '--v2-cat-lime', 0.08],
      ['--v2-cat-lime-ink', '--v2-cat-lime', 0.16],
      ['--v2-cat-rose-ink', '--v2-cat-rose', 0.16],
      ['--v2-cat-sky-ink', '--v2-cat-sky', 0.18],
    ]) {
      for (const surface of ['--v2-bg', '--v2-surface', '--v2-surface-2']) {
        assert.ok(contrast(resolveThemeColor(theme, ink),
          mix(resolveThemeColor(theme, fill), resolveThemeColor(theme, surface), weight)) >= 4.5,
        `${ink} text on ${surface} at ${weight}`);
      }
    }
  }
});

test('the dense admin button skin does not override the primary label with unreadable fixed white', () => {
  const source = readFileSync(resolve(styles, '_admin-skin.scss'), 'utf8');
  assert.match(source, /\.admin-shell \.p-button,\s*\.admin-button\s*\{[^}]*background:\s*var\(--v2-coral\);\s*color:\s*var\(--v2-on-accent\)/);
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(adapters), ...variables(source)]);
    const background = resolveThemeColor(theme, '--v2-coral');
    assert.ok(contrast('#ffffff', background) < 4.5, 'the previous white override must remain a regression case');
    assert.ok(contrast(resolveThemeColor(theme, '--v2-on-accent'), background) >= 4.5);
  }
});

test('the conditional public admin toolbar uses AA text on its canonical orange-tinted surface', () => {
  const source = readFileSync(resolve(styles, '../app/features/admin/contextual-editing/ui/admin-public-view-toolbar/admin-public-view-toolbar.component.scss'), 'utf8');
  assert.match(source, /\.admin-public-view-toolbar__edition--active\s*\{[^}]*color:\s*var\(--v2-coral-strong\);\s*background:\s*color-mix\(in srgb, var\(--v2-cat-orange\) 12%, transparent\)/);
  for (const source of [light, dark]) {
    const theme = variables(source);
    assert.ok(contrast(resolveThemeColor(theme, '--v2-coral-strong'),
      mix(resolveThemeColor(theme, '--v2-cat-orange'), resolveThemeColor(theme, '--v2-surface'), 0.12)) >= 4.5);
  }
});

test('Park Fit result copy cannot override rank ink or button labels with muted text', () => {
  const source = readFileSync(resolve(styles, '../app/features/public/park-fit/pages/park-fit-results-page.component.scss'), 'utf8');
  const genericSpan = source.match(/\.park-fit-result-card span\s*\{([^}]+)\}/)?.[1];
  assert.ok(genericSpan);
  assert.doesNotMatch(genericSpan, /color:/);
  assert.doesNotMatch(source, /\.park-fit-result-card span,/);
  assert.match(source, /\.park-fit-result-card__rank\s*\{[^}]*color:\s*var\(--v2-coral-strong\)/);
  assert.match(source, /\.park-fit-result-card__footer > span,/);
  const measuredRankBackground = [0.925569, 0.795765, 0.744157];
  assert.ok(contrast('#57605a', measuredRankBackground) < 4.5, 'the measured 4.29:1 rank remains a regression case');
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(adapters), ...variables(source)]);
    assert.ok(contrast(resolveThemeColor(theme, '--v2-coral-strong'),
      mix(resolveThemeColor(theme, '--v2-cat-orange'), resolveThemeColor(theme, '--v2-surface'), 0.22)) >= 4.5);
    const buttonFill = resolveThemeColor(theme, '--v2-cat-orange');
    assert.ok(contrast(resolveThemeColor(theme, '--v2-text-muted'), buttonFill) < 4.5, 'the measured 1.49/1.66:1 button remains a regression case');
    assert.ok(contrast(resolveThemeColor(theme, '--v2-on-accent'), buttonFill) >= 4.5);
  }
});

test('the consent privacy link keeps AA in the expired-session overlay and both themes', () => {
  const source = readFileSync(resolve(styles, '../app/ui/layouts/cookie-consent-banner/cookie-consent-banner.component.scss'), 'utf8');
  assert.match(source, /\.app-cookie-consent__text a\s*\{\s*color:\s*var\(--v2-coral-strong\)/);
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(adapters), ...variables(source)]);
    assert.ok(contrast(resolveThemeColor(theme, '--v2-coral-strong'), resolveThemeColor(theme, '--v2-surface')) >= 4.5);
  }
  assert.ok(contrast('#e54b28', '#eeefe8') < 4.5, 'run 39121758606 observed the decorative orange link at 3.38:1');
});

test('Park Fit foregrounds use semantic ink while their decorative fills keep the V6 palette', () => {
  const root = '../app/features/public/park-fit/';
  for (const file of ['pages/park-fit-start-page.component.scss', 'pages/park-fit-results-page.component.scss',
    'pages/park-fit-comparison-page.component.scss', 'components/park-fit-source-report/park-fit-source-report.component.scss',
    'components/park-fit-trust-notice/park-fit-trust-notice.component.scss']) {
    const source = readFileSync(resolve(styles, root + file), 'utf8');
    assert.doesNotMatch(source, /^[ \t]*color:[ \t]*var\(--v2-cat-(?:orange|lime|lime-2|sky|sky-2|rose|gold|purple)\)/m, file);
    assert.match(source, /color:\s*var\(--v2-(?:coral-strong|cat-sky-ink|cat-lime-ink|cat-gold-ink|cat-rose-ink)\)/);
  }
  const start = readFileSync(resolve(styles, root + 'pages/park-fit-start-page.component.scss'), 'utf8');
  assert.match(start, /background:\s*color-mix\(in srgb, var\(--v2-cat-orange\) 20%, var\(--v2-surface\)\)/);
  assert.match(start, /background:\s*color-mix\(in srgb, var\(--v2-cat-sky\) 18%, var\(--v2-surface\)\)/);
});

test('Park Fit submit captions cannot override the nested action label with muted text', () => {
  const source = readFileSync(resolve(styles, '../app/features/public/park-fit/pages/park-fit-start-page.component.scss'), 'utf8');
  assert.match(source, /\.park-fit-submit > div > span,/);
  assert.doesNotMatch(source, /\.park-fit-submit span,/);
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(adapters), ...variables(source)]);
    const fill = resolveThemeColor(theme, '--v2-coral');
    assert.ok(contrast(resolveThemeColor(theme, '--v2-text-muted'), fill) < 4.5, 'run 38977656405 measured the muted override at 1.49/1.66:1');
    assert.ok(contrast(resolveThemeColor(theme, '--v2-on-accent'), fill) >= 4.5);
  }
});

test('Park Fit semantic numbers, links and status text meet AA on their existing tinted panels', () => {
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(adapters), ...variables(source)]);
    for (const [ink, fill, amount] of [['--v2-coral-strong', '--v2-cat-orange', 0.2],
      ['--v2-cat-sky-ink', '--v2-cat-sky', 0.18], ['--v2-cat-lime-ink', '--v2-cat-lime', 0.2],
      ['--v2-cat-gold-ink', '--v2-cat-gold', 0.14], ['--v2-cat-rose-ink', '--v2-cat-rose', 0.14]]) {
      for (const surface of ['--v2-bg', '--v2-surface', '--v2-surface-2', '--v2-surface-2']) {
        assert.ok(contrast(resolveThemeColor(theme, ink),
          mix(resolveThemeColor(theme, fill), resolveThemeColor(theme, surface), amount)) >= 4.5,
        `${ink}: Park Fit tinted ${surface}`);
      }
    }
  }
});

function variables(source) {
  return new Map([...source.matchAll(/(--[\w-]+):\s*([^;]+);/g)].map(([, name, value]) => [name, value.trim()]));
}

function rgb(hex) {
  return hex.match(/[\da-f]{2}/gi).map((channel) => Number.parseInt(channel, 16) / 255);
}

function luminance(color) {
  const channels = (Array.isArray(color) ? color : rgb(color))
    .map((value) => value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4);
  return channels[0] * 0.2126 + channels[1] * 0.7152 + channels[2] * 0.0722;
}

function mix(foreground, background, foregroundWeight) {
  const foregroundChannels = Array.isArray(foreground) ? foreground : rgb(foreground);
  const backgroundChannels = Array.isArray(background) ? background : rgb(background);
  return foregroundChannels.map(
    (channel, index) => channel * foregroundWeight + backgroundChannels[index] * (1 - foregroundWeight),
  );
}

function contrast(foreground, background) {
  const values = [luminance(foreground), luminance(background)].sort((a, b) => b - a);
  return (values[0] + 0.05) / (values[1] + 0.05);
}

function resolveThemeColor(theme, name) {
  const value = theme.get(name);
  const alias = /^var\((--[\w-]+)\)$/.exec(value);
  return alias ? resolveThemeColor(theme, alias[1]) : value;
}

test('rare passport sharing errors use the real theme danger token rather than an unmapped pastel fallback', () => {
  for (const file of [
    'pages/passport-profile-share-page/passport-profile-share-page.component.scss',
    'pages/profile-comparison-invitation-page/profile-comparison-invitation-page.component.scss',
    'components/profile-comparison-invitation-creator/profile-comparison-invitation-creator.component.scss',
    'components/profile-comparison-management/profile-comparison-management.component.scss',
  ]) {
    const source = readFileSync(resolve(styles, `../app/features/profile/passport/${file}`), 'utf8');
    assert.match(source, /color:\s*var\(--v2-cat-rose-ink\)/);
    assert.doesNotMatch(source, /color:\s*var\(--color-danger,/);
  }
  for (const source of [light, dark]) {
    const theme = variables(source);
    const text = resolveThemeColor(theme, '--v2-cat-rose-ink');
    assert.ok(contrast(text, resolveThemeColor(theme, '--v2-bg')) >= 4.5);
    assert.ok(contrast(text, mix('#ff4f87', resolveThemeColor(theme, '--v2-surface'), 0.08)) >= 4.5);
  }
});

test('account notification, passport and trip labels keep AA ink on CI-observed surfaces', () => {
  const cases = [
    [light, '--v2-cat-sky-ink', [0.8092548986666667, 0.8829020156862745, 0.8719216125490197]],
    [light, '--v2-text-muted', '#eeefe8'],
    [light, '--v2-cat-gold-ink', '#eeefe8'],
    [light, '--v2-cat-gold-ink', [0.931216, 0.898667, 0.864627]],
    [light, '--v2-cat-lime-ink', '#f7f6f0'],
    [light, '--v2-coral-strong', [0.928392, 0.847216, 0.804392]],
    [dark, '--v2-coral-strong', [0.264784, 0.212627, 0.172627]],
    [light, '--v2-coral-strong', [0.950784, 0.920784, 0.907255]],
    [light, '--v2-coral-strong', [0.931569, 0.905098, 0.872157]],
  ];
  for (const [source, token, background] of cases) {
    assert.ok(contrast(resolveThemeColor(variables(source), token), background) >= 4.5, `${token}: measured account surface`);
  }
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(adapters), ...variables(source)]);
    for (const fill of ['--v2-coral', '--v2-cat-sky']) {
      assert.ok(contrast(resolveThemeColor(theme, '--v2-on-accent'), resolveThemeColor(theme, fill)) >= 4.5);
    }
    assert.ok(contrast(resolveThemeColor(theme, '--v2-cat-lime-ink'), mix(resolveThemeColor(theme, '--v2-cat-lime'), resolveThemeColor(theme, '--v2-surface-2'), 0.09)) >= 4.5);
  }
  for (const [file, selector, token] of [
    ['watchlists/pages/user-notifications-page.component.scss', 'notifications-page__counter strong', '--v2-cat-sky-ink'],
    ['watchlists/pages/user-notifications-page.component.scss', 'notifications-filters__pill--active', '--v2-cat-sky-ink'],
    ['watchlists/ui/live-alert-inbox.component.scss', 'live-inbox__header p', '--v2-cat-sky-ink'],
    ['profile/trips/components/trip-participant-panel/trip-participant-panel.component.scss', 'participant-card__identity small', '--v2-text-muted'],
    ['profile/trips/components/trip-invitation-panel/trip-invitation-panel.component.scss', 'invitation-panel__step', '--v2-on-accent'],
    ['profile/passport/components/year-recap-share-control/year-recap-share-control.component.scss', 'year-recap-card > header span', '--v2-cat-gold-ink'],
    ['profile/passport/components/visit-recap-share-control/visit-recap-share-control.component.scss', 'visit-share__kicker', '--v2-cat-gold-ink'],
    ['profile/passport/components/visit-recap-share-control/visit-recap-share-control.component.scss', 'visit-share-editor__privacy', '--v2-cat-lime-ink'],
    ['profile/trips/components/trip-invitation-panel/trip-invitation-panel.component.scss', 'invitation-preview > p', '--v2-cat-lime-ink'],
    ['profile/passport/components/passport-historical-existence-report/passport-historical-existence-report.component.scss', 'history-report__kicker', '--v2-cat-gold-ink'],
    ['profile/passport/anonymous-drafts/pages/passport-anonymous-draft-editor-page/passport-anonymous-draft-editor-page.component.scss', 'anonymous-editor__check--warning', '--v2-cat-gold-ink'],
    ['public/history/pages/park-history-explorer.shared.scss', 'history-badge--partial', '--v2-coral-strong'],
    ['public/history/pages/park-historical-snapshot-page.component.scss', 'snapshot-today p', '--v2-coral-strong'],
    ['public/history/pages/park-history-comparison-page.component.scss', 'comparison-section > header > p', '--v2-coral-strong'],
    ['public/history/pages/park-history-comparison-page.component.scss', 'category-evolution__list header .is-negative', '--v2-coral-strong'],
    ['public/history/pages/historical-lineage-page.component.scss', 'historical-lineage-card__facts .historical-lineage-type', '--v2-coral-strong'],
    ['public/history/pages/historical-lineage-page.component.scss', 'historical-lineage-sources a', '--v2-coral-strong'],
    ['profile/passport/pages/passport-visits-overview-page/passport-visits-overview-page.component.scss', 'passport-overview__privacy', '--v2-cat-gold-ink'],
    ['profile/passport/pages/passport-visit-editor-page/passport-visit-editor-page.component.scss', 'passport-visit__eyebrow', '--v2-coral-strong'],
    ['profile/passport/pages/passport-visit-editor-page/passport-visit-editor-page.component.scss', 'passport-occurrence__index', '--v2-coral-strong'],
    ['profile/passport/pages/passport-visit-editor-page/passport-visit-editor-page.component.scss', 'passport-ride-assessment > summary strong', '--v2-coral-strong'],
  ]) {
    const source = readFileSync(resolve(styles, `../app/features/${file}`), 'utf8');
    const escaped = selector.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    assert.match(source, new RegExp(`\\.${escaped}\\s*\\{[^}]*color:\\s*var\\(${token}\\)`));
  }
  const transition = readFileSync(resolve(styles, '../app/features/profile/trips/pages/trip-passport-transition-page/trip-passport-transition-page.component.scss'), 'utf8');
  assert.match(transition, /\.trip-passport-day__confirm > span\s*\{/);
  assert.doesNotMatch(transition, /\.trip-passport-day__confirm span\s*\{/);
  const share = readFileSync(resolve(styles, '../app/features/profile/passport/pages/passport-profile-share-page/passport-profile-share-page.component.scss'), 'utf8');
  assert.match(share, /\.passport-share__section-heading > span\s*\{[^}]*background:\s*var\(--v2-coral\);\s*color:\s*var\(--v2-on-accent\)/);
});

test('active collection filter text meets AA on the exact CI-observed rose surface', () => {
  const source = readFileSync(resolve(styles, '../app/features/collections/pages/user-collections-page.component.scss'), 'utf8');
  assert.match(source, /\.collections-page__filter--active\s*\{[^}]*color:\s*var\(--v2-cat-rose-ink\)/);
  const measuredBackground = [0.90451, 0.82549, 0.828039];
  const theme = variables(light);
  assert.ok(contrast(resolveThemeColor(theme, '--v2-cat-rose-ink'), measuredBackground) >= 4.5);
  assert.ok(contrast('#bd315d', measuredBackground) < 4.5, 'the observed failing decorative rose remains a regression case');
});

test('small trip priority and date text uses AA semantic ink, not decorative orange', () => {
  for (const [page, selector] of [
    ['trip-preferences-page', 'preference-card__current--mustdo'],
    ['trip-export-page', 'trip-export-day__heading time'],
    ['trip-passport-transition-page', 'trip-passport-day__header time'],
  ]) {
    const source = readFileSync(resolve(styles, `../app/features/profile/trips/pages/${page}/${page}.component.scss`), 'utf8');
    const escaped = selector.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    assert.match(source, new RegExp(`\\.${escaped}\\s*\\{[^}]*color:\\s*var\\(--v2-coral-strong\\)`));
  }
  for (const source of [light, dark]) {
    const theme = variables(source);
    const text = resolveThemeColor(theme, '--v2-coral-strong');
    for (const surface of ['--v2-bg', '--v2-surface', '--v2-surface-2']) {
      assert.ok(contrast(text, resolveThemeColor(theme, surface)) >= 4.5, `${surface}: trip text must meet 4.5:1`);
    }
  }
});

test('editorial fonts match the current design reference without changing the protected wordmark', () => {
  const theme = new Map([...variables(dark), ...variables(light)]);
  assert.equal(theme.get('--v2-font-display'), '"Fredoka", "Bebas Neue", "Plus Jakarta Sans", Arial, sans-serif');
  assert.equal(theme.get('--v2-font-body'), '"Plus Jakarta Sans", system-ui, -apple-system, "Segoe UI", Arial, sans-serif');
  const wordmark = readFileSync(resolve(styles, '_brand-wordmark.scss'), 'utf8');
  assert.match(wordmark, /--wordmark-font:\s*"Bebas Neue", "Syne", "Plus Jakarta Sans", sans-serif;/);
});

test('transparent entity logos retain a light neutral matte in both themes without image inversion', () => {
  const matte = variables(designTokens).get('--logo-matte');
  assert.equal(matte, '#f7f6f0');
  assert.ok(contrast('#19201d', matte) >= 4.5);
  for (const source of [light, dark]) assert.doesNotMatch(source, /--logo-matte:/);
  const cards = readFileSync(resolve(styles, '_cards.scss'), 'utf8');
  const home = readFileSync(resolve(styles, '../app/features/public/home/pages/home.component.scss'), 'utf8');
  const park = readFileSync(resolve(styles, '../app/features/public/parks/ui/park-detail-view.component.scss'), 'utf8');
  assert.match(cards, /\.ui-park-card__visual\s*\{[^}]*background:\s*var\(--logo-matte\)/);
  assert.match(cards, /\.ui-search-result-card__logo\s*\{[^}]*background:\s*var\(--logo-matte\)/);
  assert.match(cards, /--featured-park-logo-bg:\s*var\(--logo-matte\)/);
  assert.match(home, /\.home-hero-card--1 \.home-hero-card__media\s*\{[^}]*background:\s*var\(--logo-matte\)/);
  assert.match(park, /\.park-logo-frame\s*\{[^}]*background:\s*var\(--logo-matte\)/);
  for (const source of [cards, home, park]) assert.doesNotMatch(source, /filter:\s*invert\(/);
});

test('light-ink transparent logos get a dark matte with readable contrast', () => {
  const darkMatte = variables(designTokens).get('--logo-matte-dark');
  assert.equal(darkMatte, '#151a17');
  assert.ok(contrast('#ffffff', darkMatte) >= 4.5);
  assert.ok(contrast('#fad200', darkMatte) >= 4.5);
  const park = readFileSync(resolve(styles, '../app/features/public/parks/ui/park-detail-view.component.scss'), 'utf8');
  assert.match(park, /\.park-logo-frame\.logo-matte--dark\s*\{[^}]*background:\s*var\(--logo-matte-dark\)/);
});

test('the current design keeps the canonical palette in both theme blocks', () => {
  const lightVariables = variables(light);
  const darkVariables = variables(dark);

  assert.match(designV2, /body\.design-v2\.light-mode \{/);
  assert.match(designV2, /body\.design-v2 \{/);
  assert.equal(lightVariables.get('--v2-bg'), '#fdf6e9');
  assert.equal(lightVariables.get('--v2-text'), '#0e1a33');
  assert.equal(lightVariables.get('--v2-surface'), '#ffffff');
  assert.equal(lightVariables.get('--v2-surface-2'), '#fff3d6');
  assert.equal(lightVariables.get('--v2-cat-orange'), '#e54b28');
  assert.equal(lightVariables.get('--v2-cat-lime'), '#d5ed60');
  assert.equal(lightVariables.get('--v2-cat-sky'), '#0c8ca3');
  assert.equal(darkVariables.get('--v2-bg'), '#0e1a33');
  assert.equal(darkVariables.get('--v2-text'), '#f7f3e8');
  assert.equal(darkVariables.get('--v2-surface'), '#1a2c4d');
  assert.equal(darkVariables.get('--v2-surface-2'), '#22355a');
  assert.equal(darkVariables.get('--v2-cat-orange'), '#ff7551');
  assert.equal(darkVariables.get('--v2-cat-lime'), '#d1ec70');
  assert.equal(darkVariables.get('--v2-cat-sky'), '#49c9df');
  assert.equal(darkVariables.get('--v2-cat-rose'), '#ff8fae');
  assert.equal(darkVariables.get('--v2-cat-gold'), '#f5c451');
  assert.equal(darkVariables.get('--v2-cat-purple'), '#c4a7ff');
});

test('Playground V6 text colors meet WCAG AA on the page background', () => {
  for (const source of [light, dark]) {
    const theme = variables(source);
    assert.ok(contrast(theme.get('--v2-text'), theme.get('--v2-bg')) >= 4.5);
    assert.ok(contrast(theme.get('--v2-text-muted'), theme.get('--v2-bg')) >= 4.5);
  }
});

test('Playground V6 semantic accents meet AA for small search labels on every supporting surface', () => {
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(source)]);
    const resolveColor = (name) => resolveThemeColor(theme, name);
    for (const foreground of ['--v2-coral-strong', '--v2-cat-sky-ink', '--v2-cat-lime-ink']) {
      for (const background of ['--v2-surface-2', '--v2-bg', '--v2-surface']) {
        assert.ok(contrast(resolveColor(foreground), resolveColor(background)) >= 4.5,
          `${foreground} must meet AA on ${background}`);
      }
    }
  }
});

test('Playground small primary chips and faint text meet AA on their actual surfaces', () => {
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(source)]);
    const primary = resolveThemeColor(theme, '--v2-coral-strong');
    const chipSurface = mix(theme.get('--v2-cat-orange'), theme.get('--v2-surface'), 0.14);
    assert.ok(contrast(primary, chipSurface) >= 4.5, 'primary chips must meet AA on the tinted surface');
    for (const background of ['--v2-surface-2', '--v2-bg', '--v2-surface', '--v2-surface-2']) {
      assert.ok(contrast(theme.get('--v2-text-muted'), theme.get(background)) >= 4.5,
        `faint text must meet AA on ${background}`);
    }
  }
});

test('practical offer links and weather legend text meet AA on card and secondary surfaces', () => {
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(source)]);
    for (const background of ['--v2-surface', '--v2-surface-2']) {
      assert.ok(contrast(resolveThemeColor(theme, '--v2-coral-strong'), theme.get(background)) >= 4.5);
    }
  }
});

test('light semantic chip tones meet AA on the composited soft backgrounds', () => {
  const theme = variables(light);
  // The soft backgrounds are the ink hue composited at low alpha over
  // the card surface (the components build them with color-mix on the
  // ink tokens, at the alphas the former soft tokens carried).
  for (const [tone, alpha] of [['lime', 0.12], ['sky', 0.12], ['gold', 0.14], ['rose', 0.12], ['purple', 0.12]]) {
    const foreground = resolveThemeColor(theme, `--v2-cat-${tone}-ink`);
    const surface = rgb(theme.get('--v2-surface'));
    const ink = rgb(foreground);
    const background = ink.map((channel, index) => channel * alpha + surface[index] * (1 - alpha));
    assert.ok(contrast(foreground, background) >= 4.5, `${tone} chips must meet AA in light mode`);
  }
});

test('small sky kickers remain AA on the actual nested profile surface found by Chromium', () => {
  const theme = variables(light);
  const foreground = resolveThemeColor(theme, '--v2-cat-sky-ink');
  // Run 38900388260: two 11.52px profile kickers measured 4.25:1.
  // Preserve the measured composite as a regression case, not a browser PASS.
  const observedBackground = [0.8037894588235295, 0.8525680329411766, 0.8132834823529411];
  assert.ok(contrast('#086b7c', observedBackground) < 4.5);
  assert.ok(contrast(foreground, observedBackground) >= 4.5);
  assert.equal(resolveThemeColor(theme, '--type-water'), foreground);
});

test('small gold kickers remain AA on the desktop nested profile surface found by Chromium', () => {
  const theme = variables(light);
  const foreground = resolveThemeColor(theme, '--v2-cat-gold-ink');
  const observedBackground = [0.855767505882353, 0.8121790090196078, 0.7198372];
  assert.ok(contrast('#8a4f00', observedBackground) < 4.5);
  assert.ok(contrast(foreground, observedBackground) >= 4.5);
  assert.equal(resolveThemeColor(theme, '--type-food'), foreground);
});

test('light semantic kickers retain AA when nested on existing tinted profile cards', () => {
  const theme = new Map([...variables(designTokens), ...variables(light)]);
  const failures = [];
  for (const [tone, alpha] of [['lime', 0.12], ['sky', 0.12], ['gold', 0.14], ['rose', 0.12], ['purple', 0.12]]) {
    const foreground = resolveThemeColor(theme, `--v2-cat-${tone}-ink`);
    for (const parentTone of ['orange', 'sky', 'gold', 'rose', 'purple']) {
      const parent = mix(resolveThemeColor(theme, `--v2-cat-${parentTone}`), theme.get('--v2-surface'), 0.08);
      const composite = mix(rgb(foreground), parent, alpha);
      const ratio = contrast(foreground, composite);
      if (ratio < 4.5) failures.push({ tone, parentTone, ratio });
    }
  }
  assert.deepEqual(failures, []);
});

test('category tones live in the v2 foundations with per-theme values', () => {
  assert.doesNotMatch(designTokens, /--type-(?:coaster|water|family|show|food|thrill):/);
  const darkVariables = variables(dark);
  const lightVariables = variables(light);
  for (const [category, darkValue, lightValue] of [
    ['coaster', '#ff7551', '#e54b28'],
    ['water', '#49c9df', '#075f6e'],
    ['family', '#d1ec70', '#495a00'],
    ['show', '#c4a7ff', '#6f36b8'],
    ['food', '#f5c451', '#794500'],
    ['thrill', '#ff8fae', '#9c1643'],
  ]) {
    assert.equal(darkVariables.get(`--type-${category}`), darkValue);
    assert.equal(lightVariables.get(`--type-${category}`), lightValue);
  }
});

test('calendar today labels and active gallery counts meet AA in both themes', () => {
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(source)]);
    assert.ok(contrast(resolveThemeColor(theme, '--v2-on-cat'), resolveThemeColor(theme, '--v2-cat-gold-ink')) >= 4.5);
    for (const accent of ['orange', 'sky', 'lime', 'gold', 'rose', 'purple']) {
      const axisSurface = mix(theme.get(`--v2-cat-${accent}`), theme.get('--v2-surface'), 0.1);
      const countSurface = mix(theme.get(`--v2-cat-${accent}`), axisSurface, 0.22);
      assert.ok(contrast(theme.get('--v2-text'), countSurface) >= 4.5, `${accent} gallery counts must meet AA`);
    }
  }
});

test('the active inventory map filter uses readable ink on its actual primary-tinted card', () => {
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(source)]);
    const surface = mix(theme.get('--v2-cat-orange'), theme.get('--v2-surface'), 0.16);
    assert.ok(contrast(theme.get('--v2-text'), surface) >= 4.5);
  }
});

test('Playground V6 secondary dark accents remain readable on their soft surfaces', () => {
  const theme = variables(dark);

  for (const accent of ['--v2-cat-rose', '--v2-cat-gold', '--v2-cat-purple']) {
    const foreground = theme.get(accent);
    const softSurface = mix(foreground, theme.get('--v2-surface'), 0.14);
    assert.ok(contrast(foreground, softSurface) >= 4.5, `${accent} must meet AA on its soft surface`);
  }

  assert.ok(contrast(theme.get('--v2-on-cat'), theme.get('--v2-cat-rose')) >= 4.5);
  assert.ok(contrast(theme.get('--v2-on-cat'), theme.get('--v2-cat-purple')) >= 4.5);
});

test('accent button labels meet AA at rest and on hover in both themes', () => {
  for (const source of [light, dark]) {
    const theme = new Map([...variables(designTokens), ...variables(source)]);
    // The pairs mirror the migrated rules of _buttons.scss and
    // _ui-primitives.scss (rest and hover, per accent family).
    const pairs = [
      ['--v2-on-accent', '--v2-coral'],
      ['--v2-on-cat', '--v2-coral-strong'],
      ['--v2-on-accent', '--v2-cat-sky'],
      ['--v2-on-cat', '--v2-cat-sky-2'],
      ['--v2-on-accent', '--v2-cat-lime-2'],
      ['--v2-on-cat', '--v2-cat-gold'],
      ['--v2-on-cat', '--v2-cat-rose'],
      ['--v2-on-cat', '--v2-cat-purple'],
    ];

    for (const [foreground, background] of pairs) {
      assert.ok(contrast(theme.get(foreground), theme.get(background)) >= 4.5,
        `${foreground} must meet AA on ${background}`);
    }

    for (const tone of ['gold', 'rose', 'purple']) {
      const background = mix(theme.get(`--v2-cat-${tone}`), theme.get('--v2-hover-shade'), 0.82);
      assert.ok(contrast(theme.get('--v2-on-cat'), background) >= 4.5,
        `${tone} button must meet AA on hover`);
    }
  }
});

test('the current design uses the editorial width, generous geometry and flat page surfaces', () => {
  assert.match(designTokens, /--content-max-width:\s*clamp\(1160px, calc\(100vw - 48px\), 1760px\)/);
  assert.match(designTokens, /@media \(min-width: 2560px\)/);
  assert.match(designTokens, /--content-max-width:\s*min\(92vw, 2400px\)/);
  const foundations = variables(dark);
  assert.equal(foundations.get('--v2-radius-sm'), '0.75rem');
  assert.equal(foundations.get('--v2-radius-md'), '1rem');
  assert.equal(foundations.get('--v2-radius-lg'), '1.5rem');
  assert.equal(foundations.get('--v2-radius-xl'), '2rem');
  assert.equal(foundations.get('--v2-radius-pill'), '999px');
  assert.doesNotMatch(`${light}\n${dark}\n${base}`, /(?:linear|radial|conic)-gradient\(/);
  assert.doesNotMatch(base, /fractalNoise|data:image\/svg\+xml/);
});
