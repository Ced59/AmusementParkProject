import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import { dirname, resolve } from 'node:path';
import { test } from 'node:test';
import { fileURLToPath } from 'node:url';

const toolsDirectory = dirname(fileURLToPath(import.meta.url));
const backendPolicyPath = resolve(
  toolsDirectory,
  '../../../../API/AmusementPark.Application/Features/Seo/Services/SeoPageValuePolicy.cs'
);
const frontendPolicyPath = resolve(
  toolsDirectory,
  '../../src/app/core/seo/seo-page-value-policy.ts'
);

function extractRequired(source, pattern, label) {
  const match = source.match(pattern);
  assert.ok(match, `Motif de parité absent (${label}) : ${pattern}`);
  return match;
}

function extractConstant(source, pattern, label) {
  return Number(extractRequired(source, pattern, label)[1]);
}

function extractList(source, blockPattern, itemPattern, label) {
  const block = extractRequired(source, blockPattern, label)[1];
  const items = [...block.matchAll(itemPattern)].map((match) => match[1]);
  assert.ok(items.length > 0, `Liste de parité vide (${label})`);
  return items;
}

test('the SEO page value policy stays identical between the API and the frontend', async () => {
  const backend = await readFile(backendPolicyPath, 'utf8');
  const frontend = await readFile(frontendPolicyPath, 'utf8');

  const backendConstants = [
    extractConstant(backend, /MinimumImageGalleryEntries\s*=\s*(\d+)\s*;/, 'constante galerie API'),
    extractConstant(backend, /MinimumCollectionEntries\s*=\s*(\d+)\s*;/, 'constante collection API'),
    extractConstant(backend, /MinimumParkItemDescriptionLength\s*=\s*(\d+)\s*;/, 'constante description API'),
    extractConstant(backend, /MinimumWeatherForecastDays\s*=\s*(\d+)\s*;/, 'constante météo API'),
    extractConstant(backend, /MinimumParkZoneItemCount\s*=\s*(\d+)\s*;/, 'constante éléments de zone API'),
    extractConstant(backend, /MinimumParkZoneDescriptionLength\s*=\s*(\d+)\s*;/, 'constante description de zone API'),
    extractConstant(backend, /MinimumReferenceLinkCount\s*=\s*(\d+)\s*;/, 'constante liens de référence API'),
    extractConstant(backend, /MinimumReferenceDescriptionLength\s*=\s*(\d+)\s*;/, 'constante description de référence API'),
    extractConstant(backend, /MinimumCommentCount\s*=\s*(\d+)\s*;/, 'constante commentaires API'),
    extractConstant(backend, /MinimumHistoryTimelineSummaryLength\s*=\s*(\d+)\s*;/, 'constante substance history API')
  ];
  const frontendConstants = [
    extractConstant(frontend, /MINIMUM_INDEXABLE_IMAGE_GALLERY_ENTRIES(?::\s*number)?\s*=\s*(\d+)\s*;/, 'constante galerie front'),
    extractConstant(frontend, /MINIMUM_INDEXABLE_COLLECTION_ENTRIES(?::\s*number)?\s*=\s*(\d+)\s*;/, 'constante collection front'),
    extractConstant(frontend, /MINIMUM_INDEXABLE_PARK_ITEM_DESCRIPTION_LENGTH(?::\s*number)?\s*=\s*(\d+)\s*;/, 'constante description front'),
    extractConstant(frontend, /MINIMUM_WEATHER_FORECAST_DAYS(?::\s*number)?\s*=\s*(\d+)\s*;/, 'constante météo front'),
    extractConstant(frontend, /MINIMUM_PARK_ZONE_ITEM_COUNT(?::\s*number)?\s*=\s*(\d+)\s*;/, 'constante éléments de zone front'),
    extractConstant(frontend, /MINIMUM_PARK_ZONE_DESCRIPTION_LENGTH(?::\s*number)?\s*=\s*(\d+)\s*;/, 'constante description de zone front'),
    extractConstant(frontend, /MINIMUM_REFERENCE_LINK_COUNT(?::\s*number)?\s*=\s*(\d+)\s*;/, 'constante liens de référence front'),
    extractConstant(frontend, /MINIMUM_REFERENCE_DESCRIPTION_LENGTH(?::\s*number)?\s*=\s*(\d+)\s*;/, 'constante description de référence front'),
    extractConstant(frontend, /MINIMUM_COMMENT_COUNT(?::\s*number)?\s*=\s*(\d+)\s*;/, 'constante commentaires front'),
    extractConstant(frontend, /MINIMUM_HISTORY_TIMELINE_SUMMARY_LENGTH(?::\s*number)?\s*=\s*(\d+)\s*;/, 'constante substance history front')
  ];
  assert.deepEqual(frontendConstants, backendConstants);
  assert.deepEqual(backendConstants, [3, 2, 300, 1, 5, 300, 3, 300, 3, 300]);

  const familyPredicates = [
    ['IsParkImageGalleryPageIndexable', 'isParkImageGalleryPageIndexable'],
    ['IsParkItemImageGalleryPageIndexable', 'isParkItemImageGalleryPageIndexable'],
    ['IsParkMapPageIndexable', 'isParkMapPageIndexable'],
    ['IsParkItemListPageIndexable', 'isParkItemListPageIndexable'],
    ['IsWeatherForecastIndexable', 'isWeatherForecastIndexable'],
    ['IsParkOpeningHoursIndexable', 'isParkOpeningHoursIndexable'],
    ['IsParkZoneIndexable', 'isParkZoneIndexable'],
    ['IsParkZoneListIndexable', 'isParkZoneListIndexable'],
    ['IsReferenceIndexable', 'isReferenceIndexable'],
    ['IsCommentThreadIndexable', 'isCommentThreadIndexable'],
    ['IsHistoryTimelineIndexable', 'isHistoryTimelineIndexable']
  ];
  for (const [backendName, frontendName] of familyPredicates) {
    extractRequired(backend, new RegExp(`public static bool ${backendName}\\(`), `prédicat ${backendName} API`);
    extractRequired(frontend, new RegExp(`export function ${frontendName}\\(`), `prédicat ${frontendName} front`);
  }

  const backendCategories = extractList(
    backend,
    /IndexableParkItemCategories\s*=\s*new\[\]\s*\{([^}]*)\}/,
    /ParkItemCategory\.(\w+)/g,
    'catégories indexables API'
  );
  const frontendCategories = extractList(
    frontend,
    /INDEXABLE_PARK_ITEM_CATEGORIES[^=]*=\s*\[([^\]]*)\]/,
    /'(\w+)'/g,
    'catégories indexables front'
  );
  assert.deepEqual(frontendCategories, backendCategories);
  assert.deepEqual(backendCategories, ['Attraction', 'Show', 'Animal']);

  const backendTechnicalFields = extractList(
    backend,
    /ParkItemTechnicalCharacteristicFields\s*=\s*new\[\]\s*\{([^}]*)\}/,
    /"(\w+)"/g,
    'champs techniques API'
  );
  const frontendTechnicalFields = extractList(
    frontend,
    /PARK_ITEM_TECHNICAL_CHARACTERISTIC_FIELDS[^=]*=\s*\[([^\]]*)\]/,
    /'(\w+)'/g,
    'champs techniques front'
  );
  assert.deepEqual(frontendTechnicalFields, backendTechnicalFields);

  const backendEntities = extractRequired(
    backend,
    /HtmlEntityCodePoints\s*=\s*"([^"]+)"/,
    'table des entités HTML API'
  )[1];
  const frontendEntities = extractRequired(
    frontend,
    /HTML_ENTITY_CODE_POINTS(?::\s*string)?\s*=\s*'([^']+)'/,
    'table des entités HTML front'
  )[1];
  assert.equal(frontendEntities, backendEntities);

  const backendWhitespace = extractRequired(
    backend,
    /WhitespaceRegex\s*=\s*new Regex\(\s*@"(\[[^\]]*\]\+)"/,
    'motif espaces API'
  )[1];
  const frontendWhitespace = extractRequired(
    frontend,
    /withoutTags\.replace\(\s*\/(\[[^\]]*\]\+)\/g/,
    'motif espaces front'
  )[1];
  assert.equal(frontendWhitespace, backendWhitespace);
});
