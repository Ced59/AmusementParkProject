import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import test from 'node:test';

test('public navigation uses opaque Playground surfaces without backdrop filtering', () => {
  const source = readFileSync(resolve(import.meta.dirname, '../../src/styles/_navigation.scss'), 'utf8');
  const mobile = source.slice(source.lastIndexOf('@media (max-width: 680px)'));
  assert.match(mobile, /\.app-public-nav,\s*\.app-public-park-trail,\s*\.app-mobile-bottom-nav\s*\{/);
  assert.match(mobile, /background: var\(--v2-bg\);/);
  assert.doesNotMatch(mobile, /(?:display|visibility|content-visibility|opacity|position|height|top|bottom):/);

  assert.match(source, /\.app-public-nav\s*\{[\s\S]*?position: sticky;/);
  assert.match(source, /\.app-mobile-bottom-nav\s*\{[\s\S]*?position: fixed;/);
  assert.match(source, /\.app-public-park-trail\s*\{[\s\S]*?position: sticky;/);
  assert.doesNotMatch(source, /backdrop-filter\s*:/);
  assert.doesNotMatch(source, /(?:linear|radial|conic)-gradient\(/);
  assert.doesNotMatch(mobile, /admin|account/);

  // The navigation background token resolves to an opaque hex in
  // both themes (values live in the v2 foundations since 7.4.0).
  const designV2 = readFileSync(resolve(import.meta.dirname, '../../src/styles/_design-v2.scss'), 'utf8');
  const darkBlock = designV2.slice(
    designV2.indexOf('body.design-v2 {'),
    designV2.indexOf('body.design-v2.light-mode {'),
  );
  const lightBlock = designV2.slice(
    designV2.indexOf('body.design-v2.light-mode {'),
    designV2.indexOf('// --- Primitives'),
  );
  assert.match(darkBlock, /--v2-bg:\s*#0e1a33;/);
  assert.match(lightBlock, /--v2-bg:\s*#fdf6e9;/);
});
