import assert from 'node:assert/strict';
import { randomUUID } from 'node:crypto';
import {
  chmodSync, mkdtempSync, readFileSync, rmSync, symlinkSync, writeFileSync
} from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { test } from 'node:test';

import {
  ParkDataEditorClient,
  apply,
  applyDeletion,
  assertCompleteImageMetadata,
  exportPark,
  exportStandaloneAttraction,
  importOfficialMap,
  importPhoto,
  normalizeApiBaseUrl,
  preview,
  previewDeletion,
  publishFacebook,
  readEphemeralToken,
  retryOwnFacebookPublication,
  runAction,
  updatePhotoMetadata
} from './park-data-editor.mjs';

const TOKEN = `apf_pde_${'a'.repeat(32)}.${'b'.repeat(43)}`;

function tokenFile(mode = 0o600) {
  const path = join('/dev/shm', `apf-pde-test-${randomUUID()}.token`);
  writeFileSync(path, TOKEN, { mode });
  chmodSync(path, mode);
  return path;
}

function jsonResponse(body, { status = 200, headers = {} } = {}) {
  return new Response(body === null ? '' : JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json', ...headers }
  });
}

function makeClient(handler, { now = () => 1_700_000_000_000 } = {}) {
  const calls = [];
  const sleeps = [];
  const path = tokenFile();
  const client = new ParkDataEditorClient({
    ephemeralTokenPath: path,
    now,
    sleep: async (seconds) => { sleeps.push(seconds); },
    warn: () => {},
    fetchImpl: async (url, init = {}) => {
      const call = { url: String(url), method: init.method ?? 'GET', init };
      calls.push(call);
      return handler(call, calls.length);
    }
  });
  return { client, calls, sleeps, cleanup: () => rmSync(path, { force: true }) };
}

const idleStatus = { isBusy: false, canStartResourceIntensiveOperation: true };

function completeMetadata(overrides = {}) {
  const localized = (value) => ['de', 'en', 'es', 'fr', 'it', 'nl', 'pl', 'pt']
    .map((languageCode) => ({ languageCode, value: `${value} ${languageCode}` }));
  return {
    category: 'PARK_ITEM',
    ownerType: 'PARK_ITEM',
    ownerId: 'item-1',
    isCurrent: false,
    description: 'Description',
    geoLocation: null,
    altTexts: localized('Alt'),
    captions: localized('Caption'),
    credits: localized('Credit'),
    tagIds: [],
    isPublished: false,
    sourceUrl: 'https://example.test/photo.jpg',
    ...overrides
  };
}

test('token is only read from an owner-only regular file directly in /dev/shm', () => {
  const good = tokenFile();
  try {
    assert.equal(readEphemeralToken(good), TOKEN);
    chmodSync(good, 0o644);
    assert.throws(() => readEphemeralToken(good), /mode 0600/);
    chmodSync(good, 0o600);
    const link = join('/dev/shm', `apf-pde-test-link-${randomUUID()}`);
    symlinkSync(good, link);
    try {
      assert.throws(() => readEphemeralToken(link), /regular file/);
    } finally {
      rmSync(link, { force: true });
    }
  } finally {
    rmSync(good, { force: true });
  }
  assert.throws(() => readEphemeralToken('/tmp/token'), /directly inside \/dev\/shm/);
  assert.throws(() => readEphemeralToken(''), /encrypted cloud handoff/);
});

test('base URL defaults to production and requires HTTPS except localhost', () => {
  assert.equal(normalizeApiBaseUrl(), 'https://amusement-parks.fun/api/');
  assert.equal(normalizeApiBaseUrl('http://localhost:5000/api'), 'http://localhost:5000/api/');
  assert.throws(() => normalizeApiBaseUrl('http://example.test/api/'), /HTTPS/);
});

test('status and search use the exact routes and bearer header', async () => {
  const { client, calls, cleanup } = makeClient(() => jsonResponse({ ok: true }));
  try {
    await client.status();
    await client.searchParks({ query: 'Le Fleury', page: 2, pageSize: 10 });
    await client.searchStandaloneAttractions({ query: 'DreamFly', countryCode: 'pt' });
    assert.equal(calls[0].url, 'https://amusement-parks.fun/api/park-data-editor/operations/status');
    assert.equal(calls[1].url, 'https://amusement-parks.fun/api/park-data-editor/parks?page=2&size=10&query=Le%20Fleury');
    assert.equal(calls[2].url, 'https://amusement-parks.fun/api/park-data-editor/standalone-attractions?page=1&size=50&query=DreamFly&countryCode=PT');
    assert.equal(calls[0].init.headers.Authorization, `Bearer ${TOKEN}`);
  } finally { cleanup(); }
});

test('errors never contain the token value', async () => {
  const { client, cleanup } = makeClient(() => jsonResponse({ detail: TOKEN }, { status: 500 }));
  try {
    await assert.rejects(client.status(), (error) => {
      assert.match(error.message, /HTTP 500/);
      assert.equal(error.message.includes(TOKEN), false);
      return true;
    });
  } finally { cleanup(); }
});

test('availability wait polls at least every 5 seconds honouring recommendations', async () => {
  const statuses = [
    { isBusy: true, canStartResourceIntensiveOperation: false, recommendedPollIntervalSeconds: 2, retryAfterSeconds: 9 },
    { isBusy: true, canStartResourceIntensiveOperation: false, recommendedPollIntervalSeconds: 3 },
    idleStatus
  ];
  const { client, sleeps, cleanup } = makeClient(() => jsonResponse(statuses.shift()));
  try {
    await client.waitForAvailability(600);
    assert.deepEqual(sleeps, [9, 5]);
  } finally { cleanup(); }
});

test('429 is retried sequentially after Retry-After', async () => {
  let attempt = 0;
  const { client, calls, sleeps, cleanup } = makeClient(() => {
    attempt += 1;
    return attempt === 1
      ? jsonResponse({ code: 'park-data-editor.operation-busy' }, { status: 429, headers: { 'Retry-After': '7' } })
      : jsonResponse(idleStatus);
  });
  try {
    await client.status();
    assert.equal(calls.length, 2);
    assert.deepEqual(sleeps, [7]);
  } finally { cleanup(); }
});

test('a lost mutation response is never retried blindly', async () => {
  const { client, calls, cleanup } = makeClient(() => { throw new Error('socket reset'); });
  try {
    await assert.rejects(
      client.requestJson('POST', 'admin/park-graph-upserts/apply', {}),
      /outcome is unknown.*Do not retry blindly/
    );
    assert.equal(calls.length, 1);
  } finally { cleanup(); }
});

test('calls from one client never run concurrently', async () => {
  let active = 0;
  let maximum = 0;
  const { client, cleanup } = makeClient(async () => {
    active += 1;
    maximum = Math.max(maximum, active);
    await new Promise((done) => setTimeout(done, 10));
    active -= 1;
    return jsonResponse(idleStatus);
  });
  try {
    await Promise.all([client.status(), client.status(), client.status()]);
    assert.equal(maximum, 1);
  } finally { cleanup(); }
});

test('preview writes a receipt, blocks warnings, apply verifies hash and age', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'pde-test-'));
  const jsonPath = join(directory, 'lot.json');
  writeFileSync(jsonPath, JSON.stringify({ targetParkId: 'park-1' }));
  let previewBody = { operationId: 'op-1', canApply: true, errors: [], warnings: [{ code: 'w' }] };
  const { client, calls, cleanup } = makeClient((call) => {
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    if (call.url.endsWith('/preview')) return jsonResponse(previewBody);
    if (call.url.endsWith('/apply')) return jsonResponse({ isApplied: true, errors: [] });
    throw new Error(`unexpected ${call.url}`);
  });
  try {
    await assert.rejects(preview(client, { jsonPath }), /contains warnings/);
    const receipt = JSON.parse(readFileSync(join(directory, 'lot.preview-receipt.json'), 'utf8'));
    assert.equal(receipt.warningCount, 1);
    assert.equal(receipt.warningsApproved, false);
    assert.match(receipt.jsonSha256, /^[0-9A-F]{64}$/);
    await assert.rejects(
      apply(client, { jsonPath, receiptPath: join(directory, 'lot.preview-receipt.json') }),
      /receipt is invalid/
    );

    previewBody = { operationId: 'op-2', canApply: true, errors: [], warnings: [] };
    const previewed = await preview(client, { jsonPath });
    writeFileSync(jsonPath, JSON.stringify({ targetParkId: 'park-2' }));
    await assert.rejects(
      apply(client, { jsonPath, receiptPath: previewed.receiptPath }),
      /receipt is invalid/
    );
    writeFileSync(jsonPath, JSON.stringify({ targetParkId: 'park-1' }));
    const applied = await apply(client, { jsonPath, receiptPath: previewed.receiptPath });
    assert.equal(applied.result.isApplied, true);
    assert.ok(calls.some((call) => call.url.endsWith('/admin/park-graph-upserts/apply')));
  } finally {
    cleanup();
    rmSync(directory, { recursive: true, force: true });
  }
});

test('preview and apply bind the receipt to the snapshot actually sent', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'pde-test-'));
  const jsonPath = join(directory, 'lot.json');
  const original = JSON.stringify({ targetParkId: 'park-1' });
  writeFileSync(jsonPath, original);
  const { client, calls, cleanup } = makeClient((call) => {
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    if (call.url.endsWith('/preview')) {
      return jsonResponse({ operationId: 'op-1', canApply: true, errors: [], warnings: [] });
    }
    if (call.url.endsWith('/apply')) return jsonResponse({ isApplied: true, errors: [] });
    throw new Error(`unexpected ${call.url}`);
  });
  try {
    // Editing the file while waiting for availability must not change the
    // payload sent nor the hash recorded in the receipt.
    client.waitForAvailability = async () => {
      writeFileSync(jsonPath, JSON.stringify({ targetParkId: 'park-edited' }));
    };
    const previewed = await preview(client, { jsonPath });
    const previewCall = calls.find((call) => call.url.endsWith('/preview'));
    assert.deepEqual(JSON.parse(previewCall.init.body), { targetParkId: 'park-1' });
    writeFileSync(jsonPath, original);
    const applied = await apply(client, { jsonPath, receiptPath: previewed.receiptPath });
    assert.equal(applied.result.isApplied, true);
    const applyCall = calls.find((call) => call.url.endsWith('/apply'));
    assert.deepEqual(JSON.parse(applyCall.init.body), { targetParkId: 'park-1' });
  } finally {
    cleanup();
    rmSync(directory, { recursive: true, force: true });
  }
});

test('controlled deletion keeps full request and result parity', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'pde-test-'));
  const jsonPath = join(directory, 'deletion.json');
  const request = {
    targetParkId: 'park-1',
    createIfMissing: false,
    replaceCollections: false,
    document: {
      mode: 'merge',
      identity: { parkId: 'park-1' },
      suppr: [{ entityType: 'Image', id: 'image-1' }]
    }
  };
  writeFileSync(jsonPath, JSON.stringify(request));
  const result = (isApplied) => ({
    canApply: true, isApplied, errors: [], warnings: [],
    counts: { deleted: 1 },
    changes: [{ changeType: 'Deleted', entityType: 'Image', entityId: 'image-1' }]
  });
  let applied = false;
  const { client, cleanup } = makeClient((call) => {
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    if (call.url.endsWith('/preview')) return jsonResponse(result(false));
    if (call.url.endsWith('/apply')) { applied = true; return jsonResponse(result(true)); }
    throw new Error(`unexpected ${call.url}`);
  });
  try {
    const previewed = await previewDeletion(client, { parkId: 'park-1', jsonPath });
    const receipt = JSON.parse(readFileSync(previewed.receiptPath, 'utf8'));
    assert.equal(receipt.workflow, 'controlled-deletion');
    await applyDeletion(client, { parkId: 'park-1', jsonPath, receiptPath: previewed.receiptPath });
    assert.equal(applied, true);

    writeFileSync(jsonPath, JSON.stringify({
      ...request,
      document: { ...request.document, suppr: [...request.document.suppr, { entityType: 'Image', id: 'image-2' }] }
    }));
    await assert.rejects(previewDeletion(client, { parkId: 'park-1', jsonPath }), /exactly one/);
  } finally {
    cleanup();
    rmSync(directory, { recursive: true, force: true });
  }
});

test('controlled deletion accepts a video target', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'pde-test-'));
  const jsonPath = join(directory, 'deletion-video.json');
  const request = {
    targetParkId: 'park-1',
    createIfMissing: false,
    replaceCollections: false,
    document: {
      mode: 'merge',
      identity: { parkId: 'park-1' },
      suppr: [{ entityType: 'Video', id: 'video-1' }]
    }
  };
  writeFileSync(jsonPath, JSON.stringify(request));
  const result = (isApplied) => ({
    canApply: true, isApplied, errors: [], warnings: [],
    counts: { deleted: 1 },
    changes: [{ changeType: 'Deleted', entityType: 'Video', entityId: 'video-1' }]
  });
  let applied = false;
  const { client, cleanup } = makeClient((call) => {
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    if (call.url.endsWith('/preview')) return jsonResponse(result(false));
    if (call.url.endsWith('/apply')) { applied = true; return jsonResponse(result(true)); }
    throw new Error(`unexpected ${call.url}`);
  });
  try {
    const previewed = await previewDeletion(client, { parkId: 'park-1', jsonPath });
    await applyDeletion(client, { parkId: 'park-1', jsonPath, receiptPath: previewed.receiptPath });
    assert.equal(applied, true);
  } finally {
    cleanup();
    rmSync(directory, { recursive: true, force: true });
  }
});

test('park export follows the job, downloads ranges and verifies identity', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'pde-test-'));
  const outputPath = join(directory, 'export.json');
  const bulk = Buffer.from(JSON.stringify({
    parks: [{ identity: { parkId: 'park-1' }, documentType: 'parkGraph' }]
  }));
  const ranges = [];
  const { client, calls, cleanup } = makeClient((call) => {
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    if (call.url.endsWith('/bulk/export-jobs') && call.method === 'POST') {
      const body = JSON.parse(call.init.body);
      assert.equal(body.selectionMode, 'explicit');
      assert.deepEqual(body.parkIds, ['park-1']);
      assert.equal(body.sections.length, 15);
      return jsonResponse({ jobId: 'job-1', status: 'Queued' });
    }
    if (call.url.endsWith('/bulk/export-jobs/job-1')) {
      return jsonResponse({
        jobId: 'job-1', status: 'Completed',
        downloadUrl: 'https://storage.example.test/export.json',
        contentLength: bulk.length
      });
    }
    if (call.url === 'https://storage.example.test/export.json') {
      assert.equal(call.init.headers.Authorization, undefined);
      const match = /^bytes=(\d+)-(\d+)$/.exec(call.init.headers.Range);
      ranges.push(match[0]);
      const slice = bulk.subarray(Number(match[1]), Number(match[2]) + 1);
      return new Response(slice, { status: 206 });
    }
    throw new Error(`unexpected ${call.url}`);
  });
  try {
    const written = await exportPark(client, { parkId: 'park-1', outputPath });
    assert.equal(written, outputPath);
    assert.equal(JSON.parse(readFileSync(outputPath, 'utf8')).identity.parkId, 'park-1');
    assert.equal(ranges.length, 1);
    assert.ok(calls.length >= 4);
  } finally {
    cleanup();
    rmSync(directory, { recursive: true, force: true });
  }
});

test('standalone export verifies document type and identity', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'pde-test-'));
  const outputPath = join(directory, 'standalone.json');
  const { client, cleanup } = makeClient((call) => {
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    return jsonResponse({
      documentType: 'standaloneAttractionGraph',
      identity: { standaloneAttractionId: 'attr-1' }
    });
  });
  try {
    await exportStandaloneAttraction(client, { standaloneAttractionId: 'attr-1', outputPath });
    assert.equal(JSON.parse(readFileSync(outputPath, 'utf8')).identity.standaloneAttractionId, 'attr-1');
  } finally {
    cleanup();
    rmSync(directory, { recursive: true, force: true });
  }
});

test('image metadata requires exactly the 8 languages', () => {
  assert.doesNotThrow(() => assertCompleteImageMetadata(completeMetadata()));
  const broken = completeMetadata();
  broken.altTexts = broken.altTexts.slice(0, 7);
  assert.throws(() => assertCompleteImageMetadata(broken), /de, en, es, fr, it, nl, pl and pt/);
});

test('import photo validates metadata before any upload and sends explicit choices', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'pde-test-'));
  const metadataPath = join(directory, 'metadata.json');
  const imagePath = join(directory, 'photo.jpg');
  writeFileSync(imagePath, Buffer.from([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3]));
  writeFileSync(metadataPath, JSON.stringify(completeMetadata({ altTexts: [] })));
  const seen = [];
  const { client, calls, cleanup } = makeClient((call) => {
    seen.push(call);
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    if (call.url.endsWith('/park-data-editor/images')) return jsonResponse({ id: 'image-9' });
    if (call.url.endsWith('/park-data-editor/images/links')) return jsonResponse({ id: 'image-9' });
    if (call.url.endsWith('/park-data-editor/images/image-9/metadata')) return jsonResponse({ id: 'image-9' });
    throw new Error(`unexpected ${call.url}`);
  });
  const options = {
    sourceUrl: 'https://example.test/photo.jpg',
    category: 'PARK_ITEM', ownerType: 'PARK_ITEM', ownerId: 'item-1',
    filePath: imagePath, metadataJsonPath: metadataPath,
    setAsCurrent: false, isPublished: false
  };
  try {
    await assert.rejects(importPhoto(client, options), /altTexts/);
    assert.equal(calls.length, 0);
    await assert.rejects(
      importPhoto(client, { ...options, setAsCurrent: undefined }),
      /explicit boolean/
    );
    writeFileSync(metadataPath, JSON.stringify(completeMetadata()));
    const result = await importPhoto(client, options);
    assert.equal(result.id, 'image-9');
    const upload = seen.find((call) => call.url.endsWith('/park-data-editor/images'));
    assert.equal(upload.init.body.get('Category'), 'PARK_ITEM');
    assert.equal(upload.init.body.get('WithWatermark'), 'false');
    assert.equal(upload.init.body.get('IsPublished'), 'false');
    const link = seen.find((call) => call.url.endsWith('/images/links'));
    assert.deepEqual(JSON.parse(link.init.body), {
      imageId: 'image-9', ownerType: 'PARK_ITEM', ownerId: 'item-1',
      description: null, setAsCurrent: false
    });
    const metadataCall = seen.find((call) => call.url.endsWith('/metadata'));
    const sentMetadata = JSON.parse(metadataCall.init.body);
    assert.equal(sentMetadata.isCurrent, false);
    assert.equal(sentMetadata.isPublished, false);
    assert.equal(sentMetadata.altTexts.length, 8);
  } finally {
    cleanup();
    rmSync(directory, { recursive: true, force: true });
  }
});

test('import photo accepts a news article owner and rejects cross pairings', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'pde-test-'));
  const metadataPath = join(directory, 'metadata.json');
  const imagePath = join(directory, 'photo.jpg');
  writeFileSync(imagePath, Buffer.from([0xff, 0xd8, 0xff, 0xe0, 1, 2, 3]));
  writeFileSync(metadataPath, JSON.stringify(completeMetadata()));
  const seen = [];
  const { client, cleanup } = makeClient((call) => {
    seen.push(call);
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    if (call.url.endsWith('/park-data-editor/images')) return jsonResponse({ id: 'image-10' });
    if (call.url.endsWith('/park-data-editor/images/links')) return jsonResponse({ id: 'image-10' });
    if (call.url.endsWith('/park-data-editor/images/image-10/metadata')) return jsonResponse({ id: 'image-10' });
    throw new Error(`unexpected ${call.url}`);
  });
  const options = {
    sourceUrl: 'https://example.test/photo.jpg',
    category: 'NEWS_ARTICLE', ownerType: 'NEWS_ARTICLE', ownerId: 'article-1',
    filePath: imagePath, metadataJsonPath: metadataPath,
    setAsCurrent: true, isPublished: true
  };
  try {
    await assert.rejects(
      importPhoto(client, { ...options, ownerType: 'PARK' }),
      /cannot be linked/
    );
    const result = await importPhoto(client, options);
    assert.equal(result.id, 'image-10');
    const upload = seen.find((call) => call.url.endsWith('/park-data-editor/images'));
    assert.equal(upload.init.body.get('Category'), 'NEWS_ARTICLE');
    const link = seen.find((call) => call.url.endsWith('/images/links'));
    assert.equal(JSON.parse(link.init.body).ownerType, 'NEWS_ARTICLE');
    assert.equal(JSON.parse(link.init.body).ownerId, 'article-1');
  } finally {
    cleanup();
    rmSync(directory, { recursive: true, force: true });
  }
});

test('update photo metadata verifies identity and converts enums', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'pde-test-'));
  const metadataPath = join(directory, 'metadata.json');
  writeFileSync(metadataPath, JSON.stringify(completeMetadata({
    imageId: 'image-1', category: 'Attraction', ownerType: 'ParkItem'
  })));
  const { client, calls, cleanup } = makeClient((call) => {
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    return jsonResponse({ id: 'image-1' });
  });
  try {
    await updatePhotoMetadata(client, { imageId: 'image-1', metadataJsonPath: metadataPath });
    const put = calls.find((call) => call.method === 'PUT');
    const body = JSON.parse(put.init.body);
    assert.equal(body.category, 'PARK_ITEM');
    assert.equal(body.ownerType, 'PARK_ITEM');
    assert.equal('imageId' in body, false);
    await assert.rejects(
      updatePhotoMetadata(client, { imageId: 'image-2', metadataJsonPath: metadataPath }),
      /not route image/
    );
  } finally {
    cleanup();
    rmSync(directory, { recursive: true, force: true });
  }
});

test('official map import sniffs the file and returns the hidden map record', async () => {
  const directory = mkdtempSync(join(tmpdir(), 'pde-test-'));
  const mapPath = join(directory, 'plan-2026.pdf');
  writeFileSync(mapPath, Buffer.from('%PDF-1.7 fake'));
  const { client, calls, cleanup } = makeClient((call) => {
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    if (call.url.endsWith('/official-map-files')) {
      return jsonResponse({
        suggestedFormat: 'Pdf', storageKey: 'maps/key',
        originalFileName: 'plan-2026.pdf', contentType: 'application/pdf', sizeInBytes: 13
      });
    }
    throw new Error(`unexpected ${call.url}`);
  });
  try {
    const result = await importOfficialMap(client, {
      parkId: 'park-1', officialMapId: 'map-2026', officialMapYear: 2026,
      sourceUrl: 'https://example.test/plan-2026.pdf', filePath: mapPath, languageCode: 'FR'
    });
    assert.equal(result.OfficialMap.IsVisible, false);
    assert.equal(result.OfficialMap.LanguageCode, 'fr');
    const upload = calls.find((call) => call.url.endsWith('/official-map-files'));
    assert.equal(upload.init.body.get('ParkId'), 'park-1');
    assert.equal(upload.init.body.get('OfficialMapId'), 'map-2026');
  } finally {
    cleanup();
    rmSync(directory, { recursive: true, force: true });
  }
});

test('facebook publish resolves first and only accepts draft images', async () => {
  const { client, calls, cleanup } = makeClient((call) => {
    if (call.url.includes('/social-publications/facebook/draft')) {
      // Real SocialPublicationDraftDto shape: PagedResponseDto under images.
      const page = Number(new URL(call.url).searchParams.get('page'));
      return jsonResponse({
        images: {
          data: [{ id: `image-${page}` }],
          pagination: { totalItems: 2, totalPages: 2, currentPage: page }
        }
      });
    }
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    if (call.url.endsWith('/social-publications/facebook')) return jsonResponse({ id: 'pub-1' });
    throw new Error(`unexpected ${call.url}`);
  });
  try {
    await assert.rejects(
      publishFacebook(client, { url: 'https://amusement-parks.fun/fr/article', imageId: 'image-3' }),
      /not returned by the Facebook draft/
    );
    assert.equal(calls.some((call) => call.method === 'POST'), false);
    const published = await publishFacebook(client, {
      url: 'https://amusement-parks.fun/fr/article',
      message: 'Accroche sur mesure',
      imageId: 'image-2'
    });
    assert.equal(published.id, 'pub-1');
    const post = calls.find((call) => call.method === 'POST');
    assert.deepEqual(JSON.parse(post.init.body), {
      network: 'Facebook',
      url: 'https://amusement-parks.fun/fr/article',
      message: 'Accroche sur mesure',
      previewImageId: 'image-2'
    });
  } finally { cleanup(); }
});

test('facebook retry reuses the same publication record', async () => {
  const { client, calls, cleanup } = makeClient((call) => {
    if (call.url.endsWith('/operations/status')) return jsonResponse(idleStatus);
    return jsonResponse({ id: 'pub-1', status: 'Published' });
  });
  try {
    await retryOwnFacebookPublication(client, { publicationId: 'pub-1' });
    const post = calls.find((call) => call.method === 'POST');
    assert.equal(
      post.url,
      'https://amusement-parks.fun/api/park-data-editor/social-publications/facebook/pub-1/retry'
    );
    assert.equal(post.init.body, '{}');
  } finally { cleanup(); }
});

test('completeness requires exactly one target', async () => {
  const { client, cleanup } = makeClient(() => jsonResponse({}));
  try {
    assert.throws(() => client.completeness({}), /Exactly one/);
    assert.throws(
      () => client.completeness({ parkId: 'p', standaloneAttractionId: 'a' }),
      /Exactly one/
    );
  } finally { cleanup(); }
});

test('credential and token management actions are explicitly excluded', async () => {
  for (const action of ['SaveAccountCredential', 'RegisterAccount', 'CreateToken', 'SaveToken', 'ClearToken']) {
    await assert.rejects(runAction(action, {}), /encrypted cloud handoff/);
  }
});
