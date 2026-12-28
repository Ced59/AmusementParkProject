#!/usr/bin/env node
// Official Linux client for the bounded PARK_DATA_EDITOR API workflow.
//
// This is the Node counterpart of tools/codex/park-data-editor.ps1 for
// operators working on Linux (Codex Cloud, Muse). It intentionally supports
// only the encrypted cloud handoff: the token is read from an owner-only
// regular file directly inside /dev/shm, produced by
// park-data-editor-cloud-handoff.mjs. Credential/token management actions
// from the PowerShell client (SaveAccountCredential, ClearAccountCredential,
// RegisterAccount, CreateToken, SaveToken, ClearToken) are deliberately not
// ported: on Linux the token is created by the account holder in their own
// profile and handed over encrypted, never typed, stored or renewed here.
//
// The token value is never printed, logged or included in an error message.

import { createHash, randomUUID } from 'node:crypto';
import {
  appendFileSync,
  existsSync,
  lstatSync,
  mkdirSync,
  readFileSync,
  renameSync,
  rmSync,
  statSync,
  writeFileSync
} from 'node:fs';
import { basename, dirname, extname, join, resolve } from 'node:path';
import { pathToFileURL } from 'node:url';

export const DEFAULT_API_BASE_URL = 'https://amusement-parks.fun/api/';
export const EPHEMERAL_TOKEN_DIRECTORY = '/dev/shm';
export const MAXIMUM_IMAGE_BYTES = 10 * 1024 * 1024;
export const MAXIMUM_PRODUCTION_IMAGE_UPLOAD_BYTES = 960 * 1024;
export const MAXIMUM_OFFICIAL_MAP_BYTES = 25 * 1024 * 1024;
export const EXPECTED_IMAGE_LANGUAGES = ['de', 'en', 'es', 'fr', 'it', 'nl', 'pl', 'pt'];
export const EXPORT_SECTIONS = [
  'ParkBasics', 'ParkAudience', 'ParkLocation', 'ParkAdministration',
  'ParkDescriptions', 'ParkHomeFeature', 'OfficialMaps', 'References',
  'Zones', 'Items', 'Images', 'OpeningHours', 'Pricing', 'History', 'Videos'
];
export const EXCLUDED_ACTIONS = [
  'SaveAccountCredential', 'ClearAccountCredential', 'RegisterAccount',
  'CreateToken', 'SaveToken', 'ClearToken'
];
export const SUPPORTED_ACTIONS = [
  'Status', 'SearchParks', 'SearchStandaloneAttractions', 'ExportPark',
  'ExportStandaloneAttraction', 'Preview', 'Apply', 'PreviewDeletion',
  'ApplyDeletion', 'Completeness', 'HistoryDiagnostics', 'ImportPhoto',
  'ImportOfficialMap', 'UpdatePhotoMetadata', 'ResolveFacebookPublication',
  'PublishFacebook', 'DeleteOwnFacebookPublication', 'RetryFacebookPublication',
  'RetryOwnFacebookPublication', 'RevokeCurrent',
  'PreviewNewsArticle', 'ApplyNewsArticle', 'PublishNewsArticle', 'RetractNewsArticle'
];

const IMAGE_CATEGORIES = ['LOGO', 'PARK', 'PARK_ITEM', 'STANDALONE_ATTRACTION', 'NEWS_ARTICLE'];
const IMAGE_OWNER_TYPES = ['PARK', 'PARK_ITEM', 'STANDALONE_ATTRACTION', 'NEWS_ARTICLE'];

export class ParkDataEditorError extends Error {}

function fail(message) {
  throw new ParkDataEditorError(message);
}

function isBlank(value) {
  return value === undefined || value === null || String(value).trim() === '';
}

function requireValue(value, name) {
  if (isBlank(value)) fail(`${name} is required.`);
  return String(value).trim();
}

function requireIntegerInRange(value, name, minimum, maximum) {
  const number = Number(value);
  if (!Number.isInteger(number) || number < minimum || number > maximum) {
    fail(`${name} must be an integer between ${minimum} and ${maximum}.`);
  }
  return number;
}

export function normalizeApiBaseUrl(value = DEFAULT_API_BASE_URL) {
  let uri;
  try {
    uri = new URL(value);
  } catch {
    fail('The API base URL must be a valid absolute URL.');
  }
  if (uri.protocol !== 'https:' && uri.hostname !== 'localhost') {
    fail('The API base URL must use HTTPS, except for localhost.');
  }
  if (uri.protocol !== 'https:' && uri.protocol !== 'http:') {
    fail('The API base URL must use HTTPS, except for localhost.');
  }
  if (uri.username || uri.password) {
    fail('The API base URL must not contain embedded credentials.');
  }
  return value.replace(/\/+$/, '') + '/';
}

// Reads the ephemeral token exactly like the PowerShell client does in
// -EphemeralTokenPath mode: regular file (never a symlink) directly inside
// /dev/shm, accessible only to its owner, carrying the apf_pde_ prefix.
export function readEphemeralToken(tokenPath, directory = EPHEMERAL_TOKEN_DIRECTORY) {
  if (isBlank(tokenPath)) {
    fail('EphemeralTokenPath is required: on Linux the token only comes from the encrypted cloud handoff into /dev/shm.');
  }
  const fullPath = resolve(String(tokenPath));
  if (dirname(fullPath) !== directory) {
    fail('The ephemeral token must be a file directly inside /dev/shm.');
  }
  const details = lstatSync(fullPath);
  if (!details.isFile() || details.isSymbolicLink()) {
    fail('The ephemeral token must be a regular file, not a symbolic link.');
  }
  if ((details.mode & 0o077) !== 0) {
    fail('The ephemeral token file must be accessible only to its owner (mode 0600).');
  }
  if (typeof process.getuid === 'function' && details.uid !== process.getuid()) {
    fail('The ephemeral token file must belong to the current user.');
  }
  const token = readFileSync(fullPath, 'utf8').trim();
  if (!token.startsWith('apf_pde_')) {
    fail('The ephemeral token file does not contain a park data editor token.');
  }
  return token;
}

function parseRetryAfterSeconds(headers, nowMs) {
  const raw = headers?.get?.('retry-after');
  if (isBlank(raw)) return null;
  const delta = Number(raw);
  if (Number.isFinite(delta)) return Math.max(1, Math.ceil(delta));
  const dateMs = Date.parse(raw);
  if (Number.isFinite(dateMs)) return Math.max(1, Math.ceil((dateMs - nowMs) / 1000));
  return null;
}

const defaultSleep = (seconds) => new Promise((done) => setTimeout(done, seconds * 1000));

export class ParkDataEditorClient {
  constructor({
    apiBaseUrl = DEFAULT_API_BASE_URL,
    ephemeralTokenPath,
    tokenDirectory = EPHEMERAL_TOKEN_DIRECTORY,
    fetchImpl = globalThis.fetch,
    sleep = defaultSleep,
    now = () => Date.now(),
    warn = (message) => process.stderr.write(`${message}\n`)
  } = {}) {
    this.apiBaseUrl = normalizeApiBaseUrl(apiBaseUrl);
    this.ephemeralTokenPath = ephemeralTokenPath;
    this.tokenDirectory = tokenDirectory;
    this.fetchImpl = fetchImpl;
    this.sleep = sleep;
    this.now = now;
    this.warn = warn;
    this.token = null;
    this.queue = Promise.resolve();
  }

  // Every API call from this process runs strictly one at a time, in order.
  runExclusive(operation) {
    const result = this.queue.then(operation, operation);
    this.queue = result.then(() => undefined, () => undefined);
    return result;
  }

  getToken() {
    if (this.token === null) {
      this.token = readEphemeralToken(this.ephemeralTokenPath, this.tokenDirectory);
    }
    return this.token;
  }

  redact(text) {
    const value = String(text ?? '');
    return this.token ? value.split(this.token).join('[redacted]') : value;
  }

  async requestJson(method, relativePath, body = null) {
    return this.runExclusive(() => this.requestJsonUnlocked(method, relativePath, body));
  }

  async requestJsonUnlocked(method, relativePath, body = null) {
    const token = this.getToken();
    const uri = this.apiBaseUrl + String(relativePath).replace(/^\/+/, '');
    const deadlineMs = this.now() + 10 * 60 * 1000;
    while (true) {
      let response;
      try {
        response = await this.fetchImpl(uri, {
          method,
          headers: {
            Authorization: `Bearer ${token}`,
            ...(body === null ? {} : { 'Content-Type': 'application/json; charset=utf-8' })
          },
          body: body === null ? undefined : JSON.stringify(body),
          redirect: 'manual',
          signal: AbortSignal.timeout(300_000)
        });
      } catch (error) {
        // A lost response is never retried automatically: for a mutation the
        // outcome is unknown and must be reconciled first (status, preview,
        // export or integration history), exactly as the workflow requires.
        fail(`Park data editor request outcome is unknown (${method} ${relativePath}): ${this.redact(error?.message ?? error)}. Do not retry blindly; check the global status and reconcile first.`);
      }
      const responseBody = await response.text();
      if (response.status === 429 && this.now() < deadlineMs) {
        // 429 proves the server refused the work before executing it, so a
        // sequential retry after Retry-After is the documented behaviour.
        const retryAfterSeconds = parseRetryAfterSeconds(response.headers, this.now()) ?? 5;
        await this.sleep(retryAfterSeconds);
        continue;
      }
      if (!response.ok) {
        fail(`Park data editor request failed with HTTP ${response.status}: ${this.redact(responseBody)}`);
      }
      if (responseBody.trim() === '') return null;
      try {
        return JSON.parse(responseBody);
      } catch {
        fail(`Park data editor response was not valid JSON (HTTP ${response.status}).`);
      }
    }
  }

  async waitForAvailability(timeoutSeconds = 600) {
    const deadlineMs = this.now() + timeoutSeconds * 1000;
    while (true) {
      const status = await this.requestJson('GET', 'park-data-editor/operations/status');
      if (!status?.isBusy && status?.canStartResourceIntensiveOperation) {
        return status;
      }
      if (this.now() >= deadlineMs) {
        fail(`The park data editor remained busy for ${timeoutSeconds} seconds.`);
      }
      const pollIntervalSeconds = Math.max(
        5,
        Number(status?.recommendedPollIntervalSeconds) || 0,
        Number(status?.retryAfterSeconds) || 0
      );
      await this.sleep(pollIntervalSeconds);
    }
  }

  status() {
    return this.requestJson('GET', 'park-data-editor/operations/status');
  }

  searchParks({ query, page = 1, pageSize = 50 } = {}) {
    const checkedPage = requireIntegerInRange(page, 'Page', 1, 1_000_000);
    const checkedSize = requireIntegerInRange(pageSize, 'PageSize', 1, 50);
    let relativePath = `park-data-editor/parks?page=${checkedPage}&size=${checkedSize}`;
    if (!isBlank(query)) relativePath += `&query=${encodeURIComponent(query)}`;
    return this.requestJson('GET', relativePath);
  }

  searchStandaloneAttractions({ query, countryCode, page = 1, pageSize = 50 } = {}) {
    const checkedPage = requireIntegerInRange(page, 'Page', 1, 1_000_000);
    const checkedSize = requireIntegerInRange(pageSize, 'PageSize', 1, 50);
    let relativePath = `park-data-editor/standalone-attractions?page=${checkedPage}&size=${checkedSize}`;
    if (!isBlank(query)) relativePath += `&query=${encodeURIComponent(query)}`;
    if (!isBlank(countryCode)) {
      relativePath += `&countryCode=${encodeURIComponent(String(countryCode).trim().toUpperCase())}`;
    }
    return this.requestJson('GET', relativePath);
  }

  completeness({ parkId, standaloneAttractionId, projectForPublication = false } = {}) {
    const hasPark = !isBlank(parkId);
    const hasStandalone = !isBlank(standaloneAttractionId);
    if (hasPark === hasStandalone) {
      fail('Exactly one of ParkId or StandaloneAttractionId is required for Completeness.');
    }
    const targetPath = hasPark
      ? `parks/${encodeURIComponent(String(parkId).trim())}`
      : `standalone-attractions/${encodeURIComponent(String(standaloneAttractionId).trim())}`;
    const projection = projectForPublication ? '?projectForPublication=true' : '';
    return this.requestJson('GET', `park-data-editor/${targetPath}/data-completeness${projection}`);
  }

  historyDiagnostics({ parkId } = {}) {
    const id = requireValue(parkId, 'ParkId');
    return this.requestJson('GET', `park-data-editor/parks/${encodeURIComponent(id)}/history-diagnostics`);
  }

  // News articles are autonomous (no owning park): they use their own
  // Preview/Apply family under park-data-editor/news, never the park
  // graph. Publication is a separate explicit action. Facebook
  // publication goes through the generic ResolveFacebookPublication /
  // PublishFacebook actions on the public article URL, as its own
  // explicit step, never automatically.
  previewNewsArticle({ inputPath } = {}) {
    const document = readJsonFile(resolveRequiredFile(inputPath, 'InputPath'));
    return this.requestJson('POST', 'park-data-editor/news/preview', document);
  }

  applyNewsArticle({ inputPath } = {}) {
    const document = readJsonFile(resolveRequiredFile(inputPath, 'InputPath'));
    return this.requestJson('POST', 'park-data-editor/news/apply', document);
  }

  publishNewsArticle({ articleId } = {}) {
    const id = requireValue(articleId, 'ArticleId');
    return this.requestJson('POST', `park-data-editor/news/${encodeURIComponent(id)}/publish`);
  }

  retractNewsArticle({ articleId } = {}) {
    const id = requireValue(articleId, 'ArticleId');
    return this.requestJson('POST', `park-data-editor/news/${encodeURIComponent(id)}/retract`);
  }

  async revokeCurrent() {
    await this.requestJson('DELETE', 'park-data-editor/tokens/current');
    this.token = null;
    if (!isBlank(this.ephemeralTokenPath)) {
      rmSync(resolve(String(this.ephemeralTokenPath)), { force: true });
    }
    return { revoked: true, localTokenRemoved: true };
  }
}

// ---------------------------------------------------------------------------
// File helpers
// ---------------------------------------------------------------------------

export function resolveRequiredFile(path, parameterName) {
  if (isBlank(path)) fail(`${parameterName} is required.`);
  const resolved = resolve(String(path));
  if (!existsSync(resolved) || !statSync(resolved).isFile()) {
    fail(`${parameterName} file was not found: ${resolved}`);
  }
  return resolved;
}

function writeJsonFile(value, path) {
  writeFileSync(path, JSON.stringify(value, null, 2), 'utf8');
}

function readJsonFile(path) {
  try {
    return JSON.parse(readFileSync(path, 'utf8'));
  } catch (error) {
    fail(`Could not parse JSON file ${path}: ${error.message}`);
  }
}

function defaultOutputPath(inputPath, suffix) {
  const directory = dirname(inputPath);
  const name = basename(inputPath, extname(inputPath));
  return join(directory, `${name}.${suffix}.json`);
}

function sha256Hex(bytes) {
  return createHash('sha256').update(bytes).digest('hex').toUpperCase();
}

// One immutable snapshot per lot: the parsed body and the receipt hash always
// come from the exact same bytes, even if the file is edited while waiting
// for server availability.
function readJsonSnapshot(path) {
  const bytes = readFileSync(path);
  let body;
  try {
    body = JSON.parse(bytes.toString('utf8'));
  } catch (error) {
    fail(`Could not parse JSON file ${path}: ${error.message}`);
  }
  return { body, sha256: sha256Hex(bytes) };
}

// ---------------------------------------------------------------------------
// Exports
// ---------------------------------------------------------------------------

export function buildParkGraphExportRequest(targetParkId, requestedSections = []) {
  const sections = requestedSections?.length ? [...requestedSections] : [...EXPORT_SECTIONS];
  for (const section of sections) {
    if (!EXPORT_SECTIONS.includes(section)) {
      fail(`Unsupported export section '${section}'.`);
    }
  }
  return { selectionMode: 'explicit', parkIds: [targetParkId], sections };
}

async function waitForExportJob(client, initialSnapshot, timeoutSeconds) {
  let snapshot = initialSnapshot;
  const deadlineMs = client.now() + timeoutSeconds * 1000;
  // The start response omits download credentials, even if already completed.
  let refreshCompleted = snapshot?.status === 'Completed' &&
    (isBlank(snapshot?.downloadUrl) || !(Number(snapshot?.contentLength) > 0));
  while (['Queued', 'Running'].includes(snapshot?.status) || refreshCompleted) {
    if (client.now() >= deadlineMs) {
      fail(`The park export job timed out after ${timeoutSeconds} seconds.`);
    }
    await client.sleep(5);
    refreshCompleted = false;
    snapshot = await client.requestJson(
      'GET',
      `admin/park-graph-upserts/bulk/export-jobs/${encodeURIComponent(String(snapshot.jobId))}`
    );
  }
  if (snapshot?.status !== 'Completed') {
    const reason = isBlank(snapshot?.error) ? snapshot?.message : snapshot.error;
    fail(`The park export job ended with status '${snapshot?.status}': ${reason ?? ''}`);
  }
  if (isBlank(snapshot?.downloadUrl) || !(Number(snapshot?.contentLength) > 0)) {
    fail('The completed park export job did not provide a valid download URL and content length.');
  }
  return snapshot;
}

// Resumable range download mirroring the PowerShell/curl contract: 64 KiB
// ranges, exact chunk length checks, at most 5 attempts per range, partial
// and chunk files always cleaned up by the caller. The download URL is used
// as returned, without the bearer token, exactly like the curl invocation.
export async function downloadResumable(client, url, destinationPath, expectedLength) {
  const partialPath = `${destinationPath}.partial`;
  const chunkPath = `${partialPath}.chunk`;
  rmSync(partialPath, { force: true });
  rmSync(chunkPath, { force: true });
  const chunkSize = 64 * 1024;
  while (true) {
    const beforeLength = existsSync(partialPath) ? statSync(partialPath).size : 0;
    if (beforeLength === expectedLength) break;
    if (beforeLength > expectedLength) {
      fail(`The resumed park export is larger than expected (${beforeLength} bytes instead of ${expectedLength}).`);
    }
    const rangeEnd = Math.min(beforeLength + chunkSize - 1, expectedLength - 1);
    const expectedChunkLength = rangeEnd - beforeLength + 1;
    const range = `${beforeLength}-${rangeEnd}`;
    let chunkComplete = false;
    for (let attempt = 1; attempt <= 5; attempt += 1) {
      rmSync(chunkPath, { force: true });
      let chunk = Buffer.alloc(0);
      try {
        const response = await client.runExclusive(() => client.fetchImpl(url, {
          method: 'GET',
          headers: { Range: `bytes=${range}`, 'Accept-Encoding': 'identity' },
          redirect: 'follow',
          signal: AbortSignal.timeout(120_000)
        }));
        if (response.ok || response.status === 206) {
          chunk = Buffer.from(await response.arrayBuffer());
        }
      } catch {
        chunk = Buffer.alloc(0);
      }
      if (chunk.length === expectedChunkLength) {
        writeFileSync(chunkPath, chunk);
        chunkComplete = true;
        break;
      }
      if (chunk.length > expectedChunkLength) {
        fail(`The park export range ${range} returned ${chunk.length} bytes instead of ${expectedChunkLength}.`);
      }
      if (attempt < 5) await client.sleep(Math.min(attempt * 2, 8));
    }
    if (!chunkComplete) {
      fail(`The park export range ${range} could not be downloaded completely after 5 attempts.`);
    }
    appendFileSync(partialPath, readFileSync(chunkPath));
    rmSync(chunkPath, { force: true });
  }
  return partialPath;
}

export async function exportPark(client, { parkId, outputPath, sections = [], exportTimeoutSeconds = 600 } = {}) {
  const targetParkId = requireValue(parkId, 'ParkId');
  if (isBlank(outputPath)) fail('ParkId and OutputPath are required for ExportPark.');
  const timeout = requireIntegerInRange(exportTimeoutSeconds, 'ExportTimeoutSeconds', 30, 900);
  const resolvedOutputPath = resolve(String(outputPath));
  mkdirSync(dirname(resolvedOutputPath), { recursive: true });
  const partialPath = `${resolvedOutputPath}.partial`;
  try {
    await client.waitForAvailability(timeout);
    const job = await client.requestJson(
      'POST',
      'admin/park-graph-upserts/bulk/export-jobs',
      buildParkGraphExportRequest(targetParkId, sections)
    );
    const completedJob = await waitForExportJob(client, job, timeout);
    await downloadResumable(client, String(completedJob.downloadUrl), resolvedOutputPath, Number(completedJob.contentLength));
    const bulkDocument = readJsonFile(partialPath);
    const parkDocuments = Array.isArray(bulkDocument?.parks) ? bulkDocument.parks : [];
    if (parkDocuments.length !== 1) {
      fail(`The park export returned ${parkDocuments.length} park documents instead of one.`);
    }
    const exportedParkId = String(parkDocuments[0]?.identity?.parkId ?? '');
    if (exportedParkId.toLowerCase() !== targetParkId.toLowerCase()) {
      fail(`The park export returned '${exportedParkId}' instead of '${targetParkId}'.`);
    }
    const temporaryPath = `${resolvedOutputPath}.tmp-${randomUUID()}`;
    writeJsonFile(parkDocuments[0], temporaryPath);
    renameSync(temporaryPath, resolvedOutputPath);
  } finally {
    rmSync(partialPath, { force: true });
    rmSync(`${partialPath}.chunk`, { force: true });
  }
  return resolvedOutputPath;
}

export async function exportStandaloneAttraction(client, { standaloneAttractionId, outputPath, exportTimeoutSeconds = 600 } = {}) {
  const targetId = requireValue(standaloneAttractionId, 'StandaloneAttractionId');
  if (isBlank(outputPath)) fail('StandaloneAttractionId and OutputPath are required for ExportStandaloneAttraction.');
  const timeout = requireIntegerInRange(exportTimeoutSeconds, 'ExportTimeoutSeconds', 30, 900);
  const resolvedOutputPath = resolve(String(outputPath));
  mkdirSync(dirname(resolvedOutputPath), { recursive: true });
  const partialPath = `${resolvedOutputPath}.partial`;
  try {
    await client.waitForAvailability(timeout);
    const document = await client.requestJson(
      'GET',
      `admin/park-graph-upserts/standalone-attractions/${encodeURIComponent(targetId)}/export`
    );
    const exportedId = String(document?.identity?.standaloneAttractionId ?? '');
    if (document?.documentType !== 'standaloneAttractionGraph' ||
        exportedId.toLowerCase() !== targetId.toLowerCase()) {
      fail(`The standalone attraction export did not return the expected document for '${targetId}'.`);
    }
    writeJsonFile(document, partialPath);
    renameSync(partialPath, resolvedOutputPath);
  } finally {
    rmSync(partialPath, { force: true });
  }
  return resolvedOutputPath;
}

// ---------------------------------------------------------------------------
// Preview / Apply and controlled deletion
// ---------------------------------------------------------------------------

function countOf(value) {
  return Array.isArray(value) ? value.length : 0;
}

export async function preview(client, { jsonPath, outputPath, receiptPath, allowWarnings = false } = {}) {
  const resolvedJsonPath = resolveRequiredFile(jsonPath, 'JsonPath');
  const snapshot = readJsonSnapshot(resolvedJsonPath);
  await client.waitForAvailability();
  const result = await client.requestJson('POST', 'admin/park-graph-upserts/preview', snapshot.body);
  const previewOutputPath = isBlank(outputPath) ? defaultOutputPath(resolvedJsonPath, 'preview') : resolve(String(outputPath));
  writeJsonFile(result, previewOutputPath);
  const effectiveReceiptPath = isBlank(receiptPath)
    ? defaultOutputPath(resolvedJsonPath, 'preview-receipt')
    : resolve(String(receiptPath));
  const receipt = {
    schemaVersion: 1,
    apiBaseUrl: client.apiBaseUrl,
    jsonPath: resolvedJsonPath,
    jsonSha256: snapshot.sha256,
    createdAtUtc: new Date(client.now()).toISOString(),
    operationId: result?.operationId ?? null,
    canApply: Boolean(result?.canApply),
    errorCount: countOf(result?.errors),
    warningCount: countOf(result?.warnings),
    warningsApproved: Boolean(allowWarnings)
  };
  writeJsonFile(receipt, effectiveReceiptPath);
  if (!receipt.canApply || receipt.errorCount > 0) {
    fail(`Preview is not applicable. Inspect ${previewOutputPath}.`);
  }
  if (receipt.warningCount > 0 && !receipt.warningsApproved) {
    fail('Preview contains warnings. Inspect them, then rerun Preview with --allow-warnings only if every warning is non-blocking.');
  }
  return { previewPath: previewOutputPath, receiptPath: effectiveReceiptPath, result };
}

function assertReceiptFresh(client, receipt, snapshotSha256) {
  const ageMs = client.now() - Date.parse(receipt?.createdAtUtc);
  if (receipt?.schemaVersion !== 1 ||
      receipt?.apiBaseUrl !== client.apiBaseUrl ||
      receipt?.jsonSha256 !== snapshotSha256 ||
      !receipt?.canApply ||
      Number(receipt?.errorCount) > 0 ||
      !Number.isFinite(ageMs) || ageMs > 30 * 60 * 1000 || ageMs < 0) {
    return false;
  }
  return true;
}

export async function apply(client, { jsonPath, receiptPath, outputPath } = {}) {
  const resolvedJsonPath = resolveRequiredFile(jsonPath, 'JsonPath');
  const resolvedReceiptPath = resolveRequiredFile(receiptPath, 'ReceiptPath');
  const receipt = readJsonFile(resolvedReceiptPath);
  const snapshot = readJsonSnapshot(resolvedJsonPath);
  if (!assertReceiptFresh(client, receipt, snapshot.sha256) ||
      (Number(receipt.warningCount) > 0 && !receipt.warningsApproved)) {
    fail('The Preview receipt is invalid, stale, targets another API, or does not match the current JSON. Run Preview again.');
  }
  await client.waitForAvailability();
  const result = await client.requestJson('POST', 'admin/park-graph-upserts/apply', snapshot.body);
  const applyOutputPath = isBlank(outputPath) ? defaultOutputPath(resolvedJsonPath, 'apply') : resolve(String(outputPath));
  writeJsonFile(result, applyOutputPath);
  if (!result?.isApplied || countOf(result?.errors) > 0) {
    fail(`Apply did not complete successfully. Inspect ${applyOutputPath}.`);
  }
  return { applyPath: applyOutputPath, result };
}

export function assertDeletionRequest(request, targetParkId) {
  if (isBlank(targetParkId)) fail('ParkId is required for a controlled deletion.');
  const target = String(targetParkId).trim();
  const allowedRequest = new Set(['targetParkId', 'createIfMissing', 'replaceCollections', 'document']);
  for (const key of Object.keys(request ?? {})) {
    if (![...allowedRequest].some((allowed) => allowed.toLowerCase() === key.toLowerCase())) {
      fail(`A controlled deletion request cannot contain the '${key}' property.`);
    }
  }
  if (String(request?.targetParkId ?? '').trim() !== target ||
      request?.createIfMissing !== false ||
      request?.replaceCollections !== false ||
      !request?.document) {
    fail('A controlled deletion must target ParkId explicitly, disable createIfMissing and replaceCollections, and contain a document.');
  }
  const document = request.document;
  if (document.mode !== 'merge' || !('suppr' in document)) {
    fail("A controlled deletion document must use mode 'merge' and contain suppr.");
  }
  const allowedDocument = new Set(['documentType', 'schemaVersion', 'mode', 'metadata', 'identity', 'suppr']);
  for (const key of Object.keys(document)) {
    if (![...allowedDocument].some((allowed) => allowed.toLowerCase() === key.toLowerCase())) {
      fail(`A controlled deletion document cannot contain the '${key}' mutation section.`);
    }
  }
  if (document.identity != null &&
      String(document.identity.parkId ?? '').trim() !== target) {
    fail('The controlled deletion identity.parkId must match ParkId.');
  }
  if (!Array.isArray(document.suppr)) {
    fail('A controlled deletion suppr value must be an array.');
  }
  if (document.suppr.length !== 1) {
    fail('A controlled deletion must contain exactly one explicit suppr entry so a failure cannot partially apply a multi-target lot.');
  }
  const allowedTypes = new Set(['Image', 'Video', 'ParkItem', 'ParkZone', 'Park']);
  const entry = document.suppr[0];
  const keys = entry && typeof entry === 'object' ? Object.keys(entry) : [];
  if (keys.length !== 2 || !allowedTypes.has(entry.entityType) || isBlank(entry.id)) {
    fail('Every controlled deletion entry must contain only a supported entityType (Image, Video, ParkItem, ParkZone or Park) and a non-empty id.');
  }
  if (entry.entityType === 'Park' && String(entry.id).trim() !== target) {
    fail('A controlled Park deletion must target the exact ParkId announced to the client.');
  }
  return 1;
}

export function assertDeletionResult(result, request, expectedDeletionCount, requireApplied) {
  if (!result?.canApply || countOf(result?.errors) > 0 || countOf(result?.warnings) > 0) {
    fail('The controlled deletion contains an error or warning and cannot continue.');
  }
  if (requireApplied && !result?.isApplied) {
    fail('The controlled deletion was not applied.');
  }
  if (Number(result?.counts?.deleted) !== expectedDeletionCount) {
    fail(`The controlled deletion expected ${expectedDeletionCount} deletions but the API reported ${result?.counts?.deleted}.`);
  }
  const expected = new Set(request.document.suppr.map(
    (entry) => `${entry.entityType}:${String(entry.id).trim()}`.toLowerCase()
  ));
  const actual = new Set();
  for (const change of result?.changes ?? []) {
    if (change.changeType === 'Unchanged') continue;
    if (change.changeType !== 'Deleted' || isBlank(change.entityType) || isBlank(change.entityId)) {
      fail('The controlled deletion preview contains an unexpected mutation.');
    }
    actual.add(`${change.entityType}:${String(change.entityId).trim()}`.toLowerCase());
  }
  if (actual.size !== expected.size || [...expected].some((target) => !actual.has(target))) {
    fail('The controlled deletion result does not contain exactly the requested targets.');
  }
}

export async function previewDeletion(client, { parkId, jsonPath, outputPath, receiptPath } = {}) {
  const resolvedJsonPath = resolveRequiredFile(jsonPath, 'JsonPath');
  const snapshot = readJsonSnapshot(resolvedJsonPath);
  const jsonBody = snapshot.body;
  const expectedDeletionCount = assertDeletionRequest(jsonBody, parkId);
  await client.waitForAvailability();
  const result = await client.requestJson('POST', 'admin/park-graph-upserts/preview', jsonBody);
  const previewOutputPath = isBlank(outputPath) ? defaultOutputPath(resolvedJsonPath, 'deletion-preview') : resolve(String(outputPath));
  writeJsonFile(result, previewOutputPath);
  try {
    assertDeletionResult(result, jsonBody, expectedDeletionCount, false);
  } catch (error) {
    fail(`${error.message} Inspect ${previewOutputPath}.`);
  }
  const effectiveReceiptPath = isBlank(receiptPath)
    ? defaultOutputPath(resolvedJsonPath, 'deletion-preview-receipt')
    : resolve(String(receiptPath));
  writeJsonFile({
    schemaVersion: 1,
    workflow: 'controlled-deletion',
    apiBaseUrl: client.apiBaseUrl,
    targetParkId: String(parkId).trim(),
    jsonPath: resolvedJsonPath,
    jsonSha256: snapshot.sha256,
    createdAtUtc: new Date(client.now()).toISOString(),
    operationId: result?.operationId ?? null,
    canApply: Boolean(result?.canApply),
    errorCount: countOf(result?.errors),
    warningCount: countOf(result?.warnings),
    expectedDeletionCount
  }, effectiveReceiptPath);
  return { previewPath: previewOutputPath, receiptPath: effectiveReceiptPath, result };
}

export async function applyDeletion(client, { parkId, jsonPath, receiptPath, outputPath } = {}) {
  const resolvedJsonPath = resolveRequiredFile(jsonPath, 'JsonPath');
  const resolvedReceiptPath = resolveRequiredFile(receiptPath, 'ReceiptPath');
  const snapshot = readJsonSnapshot(resolvedJsonPath);
  const jsonBody = snapshot.body;
  const expectedDeletionCount = assertDeletionRequest(jsonBody, parkId);
  const receipt = readJsonFile(resolvedReceiptPath);
  if (!assertReceiptFresh(client, receipt, snapshot.sha256) ||
      receipt.workflow !== 'controlled-deletion' ||
      receipt.targetParkId !== String(parkId).trim() ||
      Number(receipt.warningCount) > 0 ||
      Number(receipt.expectedDeletionCount) !== expectedDeletionCount) {
    fail('The controlled deletion Preview receipt is invalid, stale, targets another park or API, or does not match the current JSON. Run PreviewDeletion again.');
  }
  await client.waitForAvailability();
  const result = await client.requestJson('POST', 'admin/park-graph-upserts/apply', jsonBody);
  const applyOutputPath = isBlank(outputPath) ? defaultOutputPath(resolvedJsonPath, 'deletion-apply') : resolve(String(outputPath));
  writeJsonFile(result, applyOutputPath);
  try {
    assertDeletionResult(result, jsonBody, expectedDeletionCount, true);
  } catch (error) {
    fail(`${error.message} Inspect ${applyOutputPath}.`);
  }
  return { applyPath: applyOutputPath, result };
}

// ---------------------------------------------------------------------------
// Images
// ---------------------------------------------------------------------------

const CATEGORY_DTO = {
  Avatar: 'AVATAR', AVATAR: 'AVATAR', Logo: 'LOGO', LOGO: 'LOGO',
  Park: 'PARK', PARK: 'PARK', Attraction: 'PARK_ITEM', ParkItem: 'PARK_ITEM',
  PARK_ITEM: 'PARK_ITEM', Operator: 'OPERATOR', OPERATOR: 'OPERATOR',
  Manufacturer: 'MANUFACTURER', MANUFACTURER: 'MANUFACTURER',
  Founder: 'FOUNDER', FOUNDER: 'FOUNDER', VideoThumbnail: 'VIDEO_THUMBNAIL',
  VIDEO_THUMBNAIL: 'VIDEO_THUMBNAIL', StandaloneAttraction: 'STANDALONE_ATTRACTION',
  STANDALONE_ATTRACTION: 'STANDALONE_ATTRACTION', Comment: 'COMMENT', COMMENT: 'COMMENT',
  NewsArticle: 'NEWS_ARTICLE', NEWS_ARTICLE: 'NEWS_ARTICLE'
};
const OWNER_TYPE_DTO = {
  None: 'NONE', NONE: 'NONE', Park: 'PARK', PARK: 'PARK', User: 'USER', USER: 'USER',
  Attraction: 'PARK_ITEM', ParkItem: 'PARK_ITEM', PARK_ITEM: 'PARK_ITEM',
  ParkOperator: 'PARK_OPERATOR', PARK_OPERATOR: 'PARK_OPERATOR',
  AttractionManufacturer: 'ATTRACTION_MANUFACTURER',
  ATTRACTION_MANUFACTURER: 'ATTRACTION_MANUFACTURER',
  ParkFounder: 'PARK_FOUNDER', PARK_FOUNDER: 'PARK_FOUNDER',
  Video: 'VIDEO', VIDEO: 'VIDEO', StandaloneAttraction: 'STANDALONE_ATTRACTION',
  STANDALONE_ATTRACTION: 'STANDALONE_ATTRACTION', CommentDraft: 'COMMENT_DRAFT',
  COMMENT_DRAFT: 'COMMENT_DRAFT', Comment: 'COMMENT', COMMENT: 'COMMENT',
  NewsArticle: 'NEWS_ARTICLE', NEWS_ARTICLE: 'NEWS_ARTICLE'
};

export function toImageCategoryDto(value) {
  const converted = CATEGORY_DTO[String(value ?? '').trim()];
  if (!converted) fail(`Unsupported image category '${value}'.`);
  return converted;
}

export function toImageOwnerTypeDto(value) {
  const converted = OWNER_TYPE_DTO[String(value ?? '').trim()];
  if (!converted) fail(`Unsupported image owner type '${value}'.`);
  return converted;
}

export function assertCompleteImageMetadata(metadata) {
  const required = [
    'category', 'ownerType', 'ownerId', 'isCurrent', 'description',
    'geoLocation', 'altTexts', 'captions', 'credits', 'tagIds',
    'isPublished', 'sourceUrl'
  ];
  for (const property of required) {
    if (!(property in (metadata ?? {}))) {
      fail(`MetadataJsonPath must contain the complete '${property}' field so existing image metadata is not cleared accidentally.`);
    }
  }
  for (const property of ['category', 'ownerType', 'ownerId', 'description', 'sourceUrl']) {
    if (isBlank(metadata[property])) {
      fail(`MetadataJsonPath field '${property}' cannot be empty.`);
    }
  }
  for (const property of ['altTexts', 'captions', 'credits']) {
    const values = Array.isArray(metadata[property]) ? metadata[property] : [];
    const languages = values.map((entry) => String(entry?.languageCode ?? ''));
    const unique = [...new Set(languages)].sort();
    const hasEmpty = values.some((entry) => isBlank(entry?.value));
    if (values.length !== 8 || hasEmpty ||
        JSON.stringify(unique) !== JSON.stringify([...EXPECTED_IMAGE_LANGUAGES].sort())) {
      fail(`MetadataJsonPath field '${property}' must contain one non-empty value for each of de, en, es, fr, it, nl, pl and pt.`);
    }
  }
}

function assertImageMetadataIdentity(metadata, targetImageId) {
  const identities = ['imageId', 'id']
    .map((property) => metadata?.[property])
    .filter((value) => !isBlank(value))
    .map(String);
  if (identities.length === 0) {
    fail('MetadataJsonPath must contain imageId or id from the exported image so the target identity can be verified.');
  }
  for (const identity of identities) {
    if (identity.toLowerCase() !== String(targetImageId).toLowerCase()) {
      fail(`MetadataJsonPath targets image '${identity}', not route image '${targetImageId}'.`);
    }
  }
}

export function sniffImageContentType(header) {
  if (header.length >= 3 && header[0] === 0xff && header[1] === 0xd8 && header[2] === 0xff) {
    return 'image/jpeg';
  }
  if (header.length >= 8 && header[0] === 0x89 && header[1] === 0x50 &&
      header[2] === 0x4e && header[3] === 0x47) {
    return 'image/png';
  }
  if (header.length >= 12 &&
      header.subarray(0, 4).toString('ascii') === 'RIFF' &&
      header.subarray(8, 12).toString('ascii') === 'WEBP') {
    return 'image/webp';
  }
  fail('The downloaded file is not a supported JPEG, PNG or WebP image.');
}

function assertPublicSourceUrl(sourceUrl) {
  let uri;
  try {
    uri = new URL(sourceUrl);
  } catch {
    fail('SourceUrl must be an absolute public HTTP(S) URL without embedded credentials.');
  }
  if ((uri.protocol !== 'http:' && uri.protocol !== 'https:') || uri.username || uri.password) {
    fail('SourceUrl must be an absolute public HTTP(S) URL without embedded credentials.');
  }
  return uri;
}

// Bounded public download: at most 5 redirects, HTTP(S) only at every hop,
// hard byte cap enforced while streaming into memory (caps are 10/25 MiB).
export async function downloadPublicFile(client, sourceUrl, { maximumBytes, timeoutSeconds }) {
  let current = assertPublicSourceUrl(sourceUrl).toString();
  for (let redirect = 0; redirect <= 5; redirect += 1) {
    const response = await client.runExclusive(() => client.fetchImpl(current, {
      method: 'GET',
      redirect: 'manual',
      signal: AbortSignal.timeout(timeoutSeconds * 1000)
    }));
    if ([301, 302, 303, 307, 308].includes(response.status)) {
      const location = response.headers.get('location');
      if (isBlank(location) || redirect === 5) {
        fail(`Download failed: too many redirects or missing Location for ${sourceUrl}.`);
      }
      current = assertPublicSourceUrl(new URL(location, current).toString()).toString();
      continue;
    }
    if (!response.ok) {
      fail(`Download failed with HTTP ${response.status} for ${sourceUrl}.`);
    }
    const declared = Number(response.headers.get('content-length'));
    if (Number.isFinite(declared) && declared > maximumBytes) {
      fail(`Download exceeds the ${maximumBytes} byte limit for ${sourceUrl}.`);
    }
    const chunks = [];
    let total = 0;
    for await (const chunk of response.body) {
      total += chunk.length;
      if (total > maximumBytes) {
        fail(`Download exceeds the ${maximumBytes} byte limit for ${sourceUrl}.`);
      }
      chunks.push(Buffer.from(chunk));
    }
    return Buffer.concat(chunks);
  }
  fail(`Download failed for ${sourceUrl}.`);
}

async function multipartUpload(client, relativePath, fields, fileField, {
  retryAfterFromHeader = false,
  failureLabel = 'Upload'
} = {}) {
  const token = client.getToken();
  const uri = client.apiBaseUrl + relativePath;
  const deadlineMs = client.now() + 10 * 60 * 1000;
  while (true) {
    await client.waitForAvailability();
    const form = new FormData();
    form.append(fileField.name, new Blob([fileField.bytes], { type: fileField.contentType }), fileField.fileName);
    for (const [name, value] of fields) form.append(name, String(value));
    let response;
    try {
      response = await client.runExclusive(() => client.fetchImpl(uri, {
        method: 'POST',
        headers: { Authorization: `Bearer ${token}` },
        body: form,
        redirect: 'manual',
        signal: AbortSignal.timeout(300_000)
      }));
    } catch (error) {
      fail(`${failureLabel} outcome is unknown: ${client.redact(error?.message ?? error)}. Do not retry blindly; check the global status and reconcile first.`);
    }
    const responseBody = await response.text();
    if (response.ok) {
      try {
        return JSON.parse(responseBody);
      } catch {
        fail(`${failureLabel} response was not valid JSON (HTTP ${response.status}).`);
      }
    }
    if (response.status !== 429 || client.now() >= deadlineMs) {
      fail(`${failureLabel} failed with HTTP ${response.status}: ${client.redact(responseBody)}`);
    }
    const retryAfterSeconds = retryAfterFromHeader
      ? Math.max(5, parseRetryAfterSeconds(response.headers, client.now()) ?? 5)
      : 5;
    await client.sleep(retryAfterSeconds);
  }
}

export async function importPhoto(client, {
  sourceUrl, category, ownerType, ownerId, filePath, description,
  metadataJsonPath, withWatermark = false, setAsCurrent, isPublished
} = {}) {
  if (isBlank(sourceUrl) || isBlank(category) || isBlank(ownerType) || isBlank(ownerId)) {
    fail('SourceUrl, Category, OwnerType and OwnerId are required for ImportPhoto.');
  }
  // Stricter than the PowerShell defaults on purpose: the workflow requires
  // both choices to be made consciously for every import.
  if (typeof setAsCurrent !== 'boolean' || typeof isPublished !== 'boolean') {
    fail('ImportPhoto requires explicit boolean SetAsCurrent and IsPublished choices.');
  }
  if (isBlank(metadataJsonPath)) {
    fail('ImportPhoto requires MetadataJsonPath with complete 8-language altTexts, captions and credits.');
  }
  assertPublicSourceUrl(sourceUrl);
  if (!IMAGE_CATEGORIES.includes(category)) fail(`Unsupported image category '${category}'.`);
  if (!IMAGE_OWNER_TYPES.includes(ownerType)) fail(`Unsupported image owner type '${ownerType}'.`);
  const allowed = (category === 'LOGO' && ownerType === 'PARK') ||
    (category === 'PARK' && ownerType === 'PARK') ||
    (category === 'PARK_ITEM' && ownerType === 'PARK_ITEM') ||
    (category === 'STANDALONE_ATTRACTION' && ownerType === 'STANDALONE_ATTRACTION') ||
    (category === 'NEWS_ARTICLE' && ownerType === 'NEWS_ARTICLE');
  if (!allowed) fail(`Category ${category} cannot be linked to owner type ${ownerType}.`);

  // Validate the complete metadata before uploading anything, so a bad
  // metadata file can never leave an orphan image behind.
  const metadata = readJsonFile(resolveRequiredFile(metadataJsonPath, 'MetadataJsonPath'));
  metadata.category = category;
  metadata.ownerType = ownerType;
  metadata.ownerId = String(ownerId);
  metadata.isCurrent = setAsCurrent;
  metadata.isPublished = isPublished;
  metadata.sourceUrl = String(sourceUrl);
  delete metadata.imageId;
  delete metadata.id;
  assertCompleteImageMetadata(metadata);

  let bytes;
  if (isBlank(filePath)) {
    bytes = await downloadPublicFile(client, String(sourceUrl), {
      maximumBytes: MAXIMUM_IMAGE_BYTES,
      timeoutSeconds: 90
    });
  } else {
    bytes = readFileSync(resolveRequiredFile(filePath, 'FilePath'));
  }
  if (bytes.length <= 0 || bytes.length > MAXIMUM_IMAGE_BYTES) {
    fail('The image file must be between 1 byte and 10 MB.');
  }
  const apiHost = new URL(client.apiBaseUrl).hostname.toLowerCase();
  const isProductionHost = apiHost === 'amusement-parks.fun' || apiHost === 'www.amusement-parks.fun';
  if (isProductionHost && bytes.length > MAXIMUM_PRODUCTION_IMAGE_UPLOAD_BYTES) {
    fail(`The image file is ${bytes.length} bytes. The production ingress accepts source images up to ${MAXIMUM_PRODUCTION_IMAGE_UPLOAD_BYTES} bytes once the multipart envelope is included. Select an official optimized JPEG, PNG or WebP source instead.`);
  }
  const contentType = sniffImageContentType(bytes.subarray(0, 12));
  const uploadFileName = {
    'image/jpeg': 'codex-import.jpg',
    'image/png': 'codex-import.png',
    'image/webp': 'codex-import.webp'
  }[contentType];

  let uploadedImageId = null;
  try {
    const fields = [
      ['Category', category],
      ['WithWatermark', String(Boolean(withWatermark)).toLowerCase()],
      ['IsPublished', String(isPublished).toLowerCase()]
    ];
    if (!isBlank(description)) fields.push(['Description', String(description)]);
    const upload = await multipartUpload(
      client,
      'park-data-editor/images',
      fields,
      { name: 'File', bytes, contentType, fileName: uploadFileName },
      { failureLabel: 'Image upload' }
    );
    uploadedImageId = isBlank(upload?.id) ? null : String(upload.id);
    if (!uploadedImageId) fail('The upload response did not contain an image id.');

    await client.requestJson('POST', 'park-data-editor/images/links', {
      imageId: uploadedImageId,
      ownerType,
      ownerId: String(ownerId),
      description: isBlank(description) ? null : String(description),
      setAsCurrent
    });
    return await client.requestJson(
      'PUT',
      `park-data-editor/images/${encodeURIComponent(uploadedImageId)}/metadata`,
      metadata
    );
  } catch (error) {
    if (uploadedImageId) {
      client.warn(`The image was uploaded as ${uploadedImageId} but a later step failed. Inspect the orphan and request explicit authorization before using the controlled deletion workflow.`);
    }
    throw error;
  }
}

export async function updatePhotoMetadata(client, { imageId, metadataJsonPath } = {}) {
  if (isBlank(imageId) || isBlank(metadataJsonPath)) {
    fail('ImageId and MetadataJsonPath are required for UpdatePhotoMetadata.');
  }
  const metadata = readJsonFile(resolveRequiredFile(metadataJsonPath, 'MetadataJsonPath'));
  assertImageMetadataIdentity(metadata, imageId);
  assertCompleteImageMetadata(metadata);
  delete metadata.imageId;
  delete metadata.id;
  metadata.category = toImageCategoryDto(metadata.category);
  metadata.ownerType = toImageOwnerTypeDto(metadata.ownerType);
  await client.waitForAvailability();
  return client.requestJson(
    'PUT',
    `park-data-editor/images/${encodeURIComponent(String(imageId))}/metadata`,
    metadata
  );
}

// ---------------------------------------------------------------------------
// Official maps
// ---------------------------------------------------------------------------

export function sniffOfficialMapType(header, fileName = '') {
  if (header.length >= 5 && header.subarray(0, 5).toString('ascii') === '%PDF-') {
    return { extension: 'pdf', contentType: 'application/pdf', suggestedFormat: 'Pdf' };
  }
  if (header.length >= 3 && header[0] === 0xff && header[1] === 0xd8 && header[2] === 0xff) {
    return { extension: 'jpg', contentType: 'image/jpeg', suggestedFormat: 'Image' };
  }
  if (header.length >= 8 && header[0] === 0x89 && header[1] === 0x50 &&
      header[2] === 0x4e && header[3] === 0x47) {
    return { extension: 'png', contentType: 'image/png', suggestedFormat: 'Image' };
  }
  if (header.length >= 12 && header.subarray(0, 4).toString('ascii') === 'RIFF' &&
      header.subarray(8, 12).toString('ascii') === 'WEBP') {
    return { extension: 'webp', contentType: 'image/webp', suggestedFormat: 'Image' };
  }
  if (header.length >= 6 && ['GIF87a', 'GIF89a'].includes(header.subarray(0, 6).toString('ascii'))) {
    return { extension: 'gif', contentType: 'image/gif', suggestedFormat: 'Image' };
  }
  const extension = extname(fileName).slice(1).toLowerCase();
  if (['zip', 'kmz'].includes(extension) && header.length >= 4 && header[0] === 0x50 && header[1] === 0x4b) {
    return {
      extension,
      contentType: extension === 'kmz' ? 'application/vnd.google-earth.kmz' : 'application/zip',
      suggestedFormat: 'Other'
    };
  }
  if (extension === 'kml' && header.length > 0 &&
      header.toString('utf8').toLowerCase().includes('<kml')) {
    return { extension: 'kml', contentType: 'application/vnd.google-earth.kml+xml', suggestedFormat: 'Other' };
  }
  fail('The official map must be a PDF, JPEG, PNG, WebP, GIF, KML, KMZ or ZIP file.');
}

export async function importOfficialMap(client, {
  parkId, officialMapId, officialMapYear, sourceUrl, filePath, languageCode
} = {}) {
  const year = Number(officialMapYear);
  if (isBlank(parkId) || isBlank(officialMapId) || !(year >= 1800 && year <= 2100) || isBlank(sourceUrl)) {
    fail('ParkId, OfficialMapId, OfficialMapYear and SourceUrl are required for ImportOfficialMap.');
  }
  const sourceUri = assertPublicSourceUrl(sourceUrl);
  let bytes;
  let preferredFileName = null;
  if (isBlank(filePath)) {
    const sourceExtension = extname(sourceUri.pathname).toLowerCase();
    if (['.pdf', '.jpg', '.jpeg', '.png', '.webp', '.gif', '.kml', '.kmz', '.zip'].includes(sourceExtension)) {
      preferredFileName = decodeURIComponent(basename(sourceUri.pathname));
    }
    bytes = await downloadPublicFile(client, String(sourceUrl), {
      maximumBytes: MAXIMUM_OFFICIAL_MAP_BYTES,
      timeoutSeconds: 120
    });
  } else {
    const resolved = resolveRequiredFile(filePath, 'FilePath');
    preferredFileName = basename(resolved);
    bytes = readFileSync(resolved);
  }
  if (bytes.length <= 0 || bytes.length > MAXIMUM_OFFICIAL_MAP_BYTES) {
    fail('The official map file must be between 1 byte and 25 MB.');
  }
  const fileType = sniffOfficialMapType(bytes.subarray(0, 4096), preferredFileName ?? '');
  let fileNameStem;
  if (isBlank(preferredFileName)) {
    const languageSuffix = isBlank(languageCode) ? '' : `-${String(languageCode).trim().toLowerCase()}`;
    fileNameStem = `official-map-${year}${languageSuffix}`;
  } else {
    fileNameStem = basename(preferredFileName, extname(preferredFileName));
  }
  fileNameStem = fileNameStem.replace(/[^\p{L}\p{Nd}._-]+/gu, '-').replace(/^-+|-+$/g, '').replace(/^\.+|\.+$/g, '');
  if (isBlank(fileNameStem)) fileNameStem = `official-map-${year}`;
  const upload = await multipartUpload(
    client,
    'park-data-editor/official-map-files',
    [['ParkId', String(parkId).trim()], ['OfficialMapId', String(officialMapId).trim()]],
    { name: 'File', bytes, contentType: fileType.contentType, fileName: `${fileNameStem}.${fileType.extension}` },
    { retryAfterFromHeader: true, failureLabel: 'Official map upload' }
  );
  return {
    ParkId: String(parkId).trim(),
    OfficialMap: {
      Key: String(officialMapId).trim(),
      Id: String(officialMapId).trim(),
      Year: year,
      Format: String(upload?.suggestedFormat ?? ''),
      StorageKey: String(upload?.storageKey ?? ''),
      OriginalFileName: String(upload?.originalFileName ?? ''),
      ContentType: String(upload?.contentType ?? ''),
      SizeInBytes: Number(upload?.sizeInBytes ?? 0),
      SourcePageUrl: String(sourceUrl).trim(),
      LanguageCode: isBlank(languageCode) ? null : String(languageCode).trim().toLowerCase(),
      IsVisible: false
    }
  };
}

// ---------------------------------------------------------------------------
// Facebook publication
// ---------------------------------------------------------------------------

export async function resolveFacebookPublication(client, { url, imagePage = 1, imagePageSize = 6 } = {}) {
  if (isBlank(url)) fail('Url is required for ResolveFacebookPublication.');
  const page = requireIntegerInRange(imagePage, 'ImagePage', 1, 1_000_000);
  const size = requireIntegerInRange(imagePageSize, 'ImagePageSize', 1, 24);
  return client.requestJson(
    'GET',
    `park-data-editor/social-publications/facebook/draft?url=${encodeURIComponent(String(url).trim())}&page=${page}&size=${size}`
  );
}

// SocialPublicationDraftDto.Images is a
// PagedResponseDto<SocialPublicationImageOptionDto>: the eligible choices
// live in draft.images.data (each with an id) and pagination in
// draft.images.pagination.totalPages. Anything else is refused fail-closed
// instead of guessed.
export function draftImageIds(draft) {
  if (!Array.isArray(draft?.images?.data)) return null;
  return draft.images.data
    .map((entry) => entry?.id)
    .filter((value) => !isBlank(value))
    .map(String);
}

export async function publishFacebook(client, { url, message, imageId, imagePageSize = 6 } = {}) {
  if (isBlank(url)) fail('Url is required for PublishFacebook.');
  const targetUrl = String(url).trim();
  const previewImageId = isBlank(imageId) ? null : String(imageId).trim();
  // Mandatory prior resolution of the exact public target. When an image is
  // requested it must come from this target's own draft pages.
  let page = 1;
  while (true) {
    const draft = await resolveFacebookPublication(client, { url: targetUrl, imagePage: page, imagePageSize });
    if (!previewImageId) break;
    const ids = draftImageIds(draft);
    if (ids === null) {
      fail('The Facebook draft did not expose an image collection the client can verify; refusing to publish with an unverified ImageId.');
    }
    if (ids.includes(previewImageId)) break;
    const totalPages = Number(draft?.images?.pagination?.totalPages);
    const hasNext = Number.isFinite(totalPages) && page < totalPages;
    if (!hasNext || page >= 100) {
      fail(`ImageId '${previewImageId}' was not returned by the Facebook draft for this target; refusing to publish.`);
    }
    page += 1;
  }
  await client.waitForAvailability();
  return client.requestJson('POST', 'park-data-editor/social-publications/facebook', {
    network: 'Facebook',
    url: targetUrl,
    message: isBlank(message) ? null : String(message).trim(),
    previewImageId
  });
}

export async function deleteOwnFacebookPublication(client, { publicationId } = {}) {
  const id = requireValue(publicationId, 'PublicationId');
  await client.waitForAvailability();
  return client.requestJson(
    'DELETE',
    `park-data-editor/social-publications/facebook/${encodeURIComponent(id)}`
  );
}

export async function retryFacebookPublication(client, { parkId, publicationId } = {}) {
  const park = requireValue(parkId, 'ParkId');
  const publication = requireValue(publicationId, 'PublicationId');
  await client.waitForAvailability();
  return client.requestJson(
    'POST',
    `park-data-editor/parks/${encodeURIComponent(park)}/social-preview/publications/${encodeURIComponent(publication)}/retry`,
    {}
  );
}

export async function retryOwnFacebookPublication(client, { publicationId } = {}) {
  const id = requireValue(publicationId, 'PublicationId');
  await client.waitForAvailability();
  return client.requestJson(
    'POST',
    `park-data-editor/social-publications/facebook/${encodeURIComponent(id)}/retry`,
    {}
  );
}

// ---------------------------------------------------------------------------
// CLI
// ---------------------------------------------------------------------------

const VALUE_OPTIONS = new Map([
  ['--api-base-url', 'apiBaseUrl'],
  ['--ephemeral-token-path', 'ephemeralTokenPath'],
  ['--park-id', 'parkId'],
  ['--standalone-attraction-id', 'standaloneAttractionId'],
  ['--query', 'query'],
  ['--country-code', 'countryCode'],
  ['--page', 'page'],
  ['--page-size', 'pageSize'],
  ['--json-path', 'jsonPath'],
  ['--input-path', 'inputPath'],
  ['--article-id', 'articleId'],
  ['--receipt-path', 'receiptPath'],
  ['--output-path', 'outputPath'],
  ['--sections', 'sections'],
  ['--export-timeout-seconds', 'exportTimeoutSeconds'],
  ['--source-url', 'sourceUrl'],
  ['--category', 'category'],
  ['--owner-type', 'ownerType'],
  ['--owner-id', 'ownerId'],
  ['--image-id', 'imageId'],
  ['--official-map-id', 'officialMapId'],
  ['--official-map-year', 'officialMapYear'],
  ['--language-code', 'languageCode'],
  ['--file-path', 'filePath'],
  ['--publication-id', 'publicationId'],
  ['--url', 'url'],
  ['--message', 'message'],
  ['--image-page', 'imagePage'],
  ['--image-page-size', 'imagePageSize'],
  ['--description', 'description'],
  ['--metadata-json-path', 'metadataJsonPath'],
  ['--with-watermark', 'withWatermark'],
  ['--set-as-current', 'setAsCurrent'],
  ['--is-published', 'isPublished']
]);
const SWITCH_OPTIONS = new Map([
  ['--allow-warnings', 'allowWarnings'],
  ['--project-for-publication', 'projectForPublication']
]);
const BOOLEAN_OPTIONS = new Set(['withWatermark', 'setAsCurrent', 'isPublished']);

export function parseArguments(argv) {
  const options = {};
  let action = null;
  for (let index = 0; index < argv.length; index += 1) {
    const argument = argv[index];
    if (argument === '--action') {
      action = argv[index + 1];
      index += 1;
      continue;
    }
    if (argument.startsWith('--action=')) {
      action = argument.slice('--action='.length);
      continue;
    }
    const [flag, inlineValue] = argument.includes('=')
      ? [argument.slice(0, argument.indexOf('=')), argument.slice(argument.indexOf('=') + 1)]
      : [argument, undefined];
    if (SWITCH_OPTIONS.has(flag)) {
      options[SWITCH_OPTIONS.get(flag)] = true;
      continue;
    }
    if (!VALUE_OPTIONS.has(flag)) {
      fail(`Unknown option '${flag}'.`);
    }
    const value = inlineValue ?? argv[index + 1];
    if (value === undefined) fail(`Option '${flag}' requires a value.`);
    if (inlineValue === undefined) index += 1;
    const key = VALUE_OPTIONS.get(flag);
    if (BOOLEAN_OPTIONS.has(key)) {
      if (value !== 'true' && value !== 'false') {
        fail(`Option '${flag}' requires an explicit true or false value.`);
      }
      options[key] = value === 'true';
    } else if (key === 'sections') {
      options.sections = value.split(',').map((section) => section.trim()).filter(Boolean);
    } else {
      options[key] = value;
    }
  }
  if (isBlank(action)) fail('--action is required.');
  return { action, options };
}

export async function runAction(action, options, clientFactory = (opts) => new ParkDataEditorClient(opts)) {
  if (EXCLUDED_ACTIONS.includes(action)) {
    fail(`Action '${action}' is not available in the Linux client: the token only comes from the encrypted cloud handoff (park-data-editor-cloud-handoff.mjs) into /dev/shm, and is never created, stored or renewed here.`);
  }
  if (!SUPPORTED_ACTIONS.includes(action)) {
    fail(`Unsupported action '${action}'. Supported: ${SUPPORTED_ACTIONS.join(', ')}.`);
  }
  const client = clientFactory({
    apiBaseUrl: options.apiBaseUrl ?? DEFAULT_API_BASE_URL,
    ephemeralTokenPath: options.ephemeralTokenPath
  });
  switch (action) {
    case 'Status': return client.status();
    case 'SearchParks': return client.searchParks(options);
    case 'SearchStandaloneAttractions': return client.searchStandaloneAttractions(options);
    case 'ExportPark': return { outputPath: await exportPark(client, options) };
    case 'ExportStandaloneAttraction': return { outputPath: await exportStandaloneAttraction(client, options) };
    case 'Preview': return preview(client, options);
    case 'Apply': return apply(client, options);
    case 'PreviewDeletion': return previewDeletion(client, options);
    case 'ApplyDeletion': return applyDeletion(client, options);
    case 'Completeness': return client.completeness(options);
    case 'HistoryDiagnostics': return client.historyDiagnostics(options);
    case 'ImportPhoto': return importPhoto(client, options);
    case 'ImportOfficialMap': return importOfficialMap(client, options);
    case 'UpdatePhotoMetadata': return updatePhotoMetadata(client, options);
    case 'ResolveFacebookPublication': return resolveFacebookPublication(client, options);
    case 'PublishFacebook': return publishFacebook(client, options);
    case 'DeleteOwnFacebookPublication': return deleteOwnFacebookPublication(client, options);
    case 'RetryFacebookPublication': return retryFacebookPublication(client, options);
    case 'RetryOwnFacebookPublication': return retryOwnFacebookPublication(client, options);
    case 'RevokeCurrent': return client.revokeCurrent();
    case 'PreviewNewsArticle': return client.previewNewsArticle(options);
    case 'ApplyNewsArticle': return client.applyNewsArticle(options);
    case 'PublishNewsArticle': return client.publishNewsArticle(options);
    case 'RetractNewsArticle': return client.retractNewsArticle(options);
    default: fail(`Unsupported action '${action}'.`);
  }
}

async function main() {
  const { action, options } = parseArguments(process.argv.slice(2));
  const result = await runAction(action, options);
  process.stdout.write(`${JSON.stringify(result ?? null, null, 2)}\n`);
}

const invokedAsScript = process.argv[1] &&
  import.meta.url === pathToFileURL(resolve(process.argv[1])).href;
if (invokedAsScript) {
  main().catch((error) => {
    process.stderr.write(`${error instanceof Error ? error.message : 'Park data editor client failed.'}\n`);
    process.exitCode = 1;
  });
}
