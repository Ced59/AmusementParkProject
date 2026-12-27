import { APP_BASE_HREF } from '@angular/common';
import { REQUEST } from '@angular/core';
import { CommonEngine } from '@angular/ssr/node';
import express, { NextFunction, Request, Response } from 'express';
import http from 'node:http';
import https from 'node:https';
import { dirname, join, resolve } from 'node:path';
import { Buffer } from 'node:buffer';
import { createHash } from 'node:crypto';
import { existsSync, mkdirSync, readdirSync, readFileSync, renameSync, statSync, unlinkSync, writeFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import AppServerModule from './src/main.server';
import { SSR_RESPONSE } from './src/app/core/ssr/ssr-response.token';
import { SSR_API_ORIGIN } from './src/app/core/ssr/ssr-api-origin.token';
import { installGracefulShutdown } from './server-graceful-shutdown';
import {
  isApiHeaderHiddenFromPublicProxy,
  isHopByHopHttpHeader,
} from './src/app/core/ssr/public-api-header-policy';
import {
  resolveSsrRouteStatusCode,
  resolveXRobotsTagHeader,
  shouldApplyNoindexFollowHeader,
} from './src/app/core/ssr/ssr-route-status.helpers';
import {
  inspectSeoReadyHtml,
  RobotHtmlPreparationResult,
  shouldRetrySeoReadyHtmlRender,
  shouldReturnBotSsrUnavailable
} from './src/app/core/ssr/robot-html-optimizer';
import type { SeoReadyHtmlCheckResult } from './src/app/core/ssr/robot-html-optimizer';
import { prepareSsrRobotsResponse } from './src/app/core/ssr/ssr-robots-response';
import { registerPublicAgentDiscoveryRoutes } from './src/server/agent-discovery/public-agent-discovery-routes';
import { registerPublicTextSitemapRoutes } from './src/server/seo/public-text-sitemap-routes';
import {
  detectRobotFamilyFromUserAgent,
  getRobotFamilyCategory,
  shouldAllowRobotCacheMissSsrRender,
  shouldServeRobotOptimizedNoJsHtml
} from './src/server/ssr/robot-ssr-policy';
import type { RobotFamily } from './src/server/ssr/robot-ssr-policy';
import { isPublicCommentSsrRoute } from './src/server/ssr/public-comment-ssr-route-policy';
import { isPublicStandaloneAttractionArticleRoute } from './src/app/core/ssr/public-standalone-article-route-policy';
import { isPublicSharedUserRankingSsrRoute } from './src/server/ssr/public-shared-user-rankings-ssr-route-policy';
import { isPublicSharedVisitRecapSsrRoute } from './src/server/ssr/public-shared-visit-recap-ssr-route-policy';
import { isPublicSharedYearRecapSsrRoute } from './src/server/ssr/public-shared-year-recap-ssr-route-policy';
import { isPublicSharedPassportProfileSsrRoute } from './src/server/ssr/public-shared-passport-profile-ssr-route-policy';
import { isPublicSharedProfileComparisonSsrRoute } from './src/server/ssr/public-shared-profile-comparison-ssr-route-policy';
import {
  isPublicTripInvitationRoute,
  resolveTripInvitationCsrCacheControl,
  sanitizePublicTripInvitationUrl,
} from './src/app/core/ssr/public-trip-invitation-route-policy';
import { isPublicRatingMethodologySsrRoute } from './src/server/ssr/public-rating-methodology-ssr-route-policy';
import {
  isCriticalPublicPricingSsrRoute,
  isPublicPricingSsrRoute,
  resolvePricingAwarePageCacheExpiration,
} from './src/server/ssr/public-pricing-ssr-policy';
import { appendForwardedFor } from './src/server/proxy/forwarded-for';
import { RetainedBucketCache } from './src/server/technical-stats/retained-bucket-cache';
import { buildCanonicalVideoRouteRedirectPath } from './src/app/core/seo/legacy-video-route.helpers';
import { writeSsrHtmlResponse } from './src/app/core/ssr/ssr-html-response-writer';
import { disablePublicProxyResponseBuffering } from './src/app/core/ssr/public-response-transport-policy';
import { shouldCacheSsrRenderedHtml } from './src/app/core/ssr/ssr-page-cache-policy';
import { siteVersion } from './src/environments/version.generated';
import { buildContentSecurityPolicy, CROSS_ORIGIN_OPENER_POLICY } from './src/app/core/security/content-security-policy';
import { prepareHtmlScriptNonceResponse } from './src/server/security/html-script-nonce';
import {
  hasOnlyFacebookImageOverrideQuery,
  normalizeFacebookImageOverrideCacheUrl,
  resolveFacebookOpenGraphAppId,
} from './src/server/ssr/facebook-open-graph-meta';
import { prepareFacebookHtmlResponse } from './src/server/ssr/facebook-html-response';
import {
  isRatingRankingDependentCacheKey,
  RATING_RANKING_PAGE_GROUP,
  SsrPageCacheGenerationTracker,
} from './src/server/ssr/ssr-page-cache-generation-tracker';
import type { SsrPageCacheGenerationStamp } from './src/server/ssr/ssr-page-cache-generation-tracker';
import { SsrRenderQueueFullError } from './src/server/ssr/ssr-render-queue-full-error';
import { readDiskPageCacheJson, readMatchingDiskPageCacheEntry } from './src/server/ssr/disk-page-cache-invalidation-reader';
import {
  buildPreferredLanguageHomeUrl,
  resolveLanguagePreferenceCookie,
} from './src/server/localization/language-preference-cookie';
import {
  SeoStaticDocumentResponse,
  SeoStaticSnapshotPublisher,
  SeoStaticSnapshotPublishResult,
} from './src/server/seo/seo-static-snapshot-publisher';

const defaultApiInternalOrigin = 'http://api:8080';
const apiInternalOrigin = normalizeOrigin(process.env['SSR_API_INTERNAL_URL'] ?? defaultApiInternalOrigin);
const currentBuildVersion = (process.env['APP_VERSION'] ?? siteVersion).trim() || siteVersion;
const facebookAppId = resolveFacebookOpenGraphAppId(
  process.env['FACEBOOK_APP_ID'],
  process.env['SOCIAL_PUBLISHING_FACEBOOK_ENABLED'],
);
const cspReportOnly = (process.env['SSR_CSP_REPORT_ONLY'] ?? 'false').toLowerCase() !== 'false';
const cspEnabled = (process.env['SSR_CSP_ENABLED'] ?? 'true').toLowerCase() !== 'false';
const ssrAllowedHosts = splitConfiguredValues(process.env['SSR_ALLOWED_HOSTS'] ?? 'localhost;127.0.0.1;amusement.localhost;front');
const forceHttps = (process.env['SSR_FORCE_HTTPS'] ?? 'false').toLowerCase() === 'true';
const ssrRenderEnabled = (process.env['SSR_RENDER_ENABLED'] ?? 'true').toLowerCase() !== 'false';
const renderOnCacheMiss = (process.env['SSR_RENDER_ON_CACHE_MISS'] ?? 'false').toLowerCase() === 'true';
const renderCriticalRoutesOnCacheMiss = (process.env['SSR_RENDER_CRITICAL_ROUTES_ON_CACHE_MISS'] ?? 'true').toLowerCase() !== 'false';
const robotNoJsHtmlEnabled = (process.env['SSR_ROBOT_NO_JS_HTML_ENABLED'] ?? 'true').toLowerCase() !== 'false';
const allowLocalCspSources = (process.env['SSR_CSP_ALLOW_LOCAL_DEV_SOURCES'] ?? 'false').toLowerCase() === 'true';
const pageCacheTtlSeconds = normalizeInteger(process.env['SSR_PAGE_CACHE_SECONDS'], 86400, 0, 31_536_000);
const pageCacheMaxEntries = normalizeInteger(process.env['SSR_PAGE_CACHE_MAX_ENTRIES'], 2000, 0, Number.MAX_SAFE_INTEGER);
const pageCache = new Map<string, PageCacheEntry>();
const pageCacheGenerationTracker = new SsrPageCacheGenerationTracker();
const pageCacheAllowAuthenticatedPublicHtml = (process.env['SSR_PUBLIC_PAGE_CACHE_ALLOW_AUTH_COOKIES'] ?? 'true').toLowerCase() !== 'false';
const diskPageCacheEnabled = (process.env['SSR_DISK_PAGE_CACHE_ENABLED'] ?? 'true').toLowerCase() !== 'false';
const diskPageCacheDirectory = process.env['SSR_DISK_PAGE_CACHE_DIR'] ?? '/tmp/amusementpark-ssr-page-cache';
const diskPageCacheMaxBytes = normalizeInteger(process.env['SSR_DISK_PAGE_CACHE_MAX_BYTES'], 4 * 1024 * 1024 * 1024, 0, Number.MAX_SAFE_INTEGER);
const diskPageCacheBudgetCheckEveryWrites = normalizeInteger(process.env['SSR_DISK_PAGE_CACHE_BUDGET_CHECK_EVERY_WRITES'], 100, 1, Number.MAX_SAFE_INTEGER);
const pageCacheMaxHtmlBytes = normalizeInteger(process.env['SSR_PAGE_CACHE_MAX_HTML_BYTES'], 2 * 1024 * 1024, 0, Number.MAX_SAFE_INTEGER);
const publicHtmlSitemapPageCacheMaxHtmlBytes = normalizeInteger(process.env['SSR_PUBLIC_HTML_SITEMAP_PAGE_CACHE_MAX_HTML_BYTES'], 10 * 1024 * 1024, 0, Number.MAX_SAFE_INTEGER);
const seoDocumentCacheTtlSeconds = normalizeInteger(process.env['SSR_SEO_DOCUMENT_CACHE_SECONDS'], 0, 0, 31_536_000);
const seoDocumentCacheMaxEntries = normalizeInteger(process.env['SSR_SEO_DOCUMENT_CACHE_MAX_ENTRIES'], 128, 0, Number.MAX_SAFE_INTEGER);
const seoDocumentCache = new Map<string, SeoDocumentCacheEntry>();
const pendingSeoDocumentCacheRequests = new Map<string, Array<SeoDocumentCacheCallback>>();
const seoStaticSnapshotEnabled = (process.env['SSR_SEO_STATIC_SNAPSHOT_ENABLED'] ?? 'false').toLowerCase() === 'true';
const seoStaticSnapshotDirectory = process.env['SSR_SEO_STATIC_SNAPSHOT_DIR'] ?? '/tmp/amusementpark-seo-static';
const seoStaticSnapshotPublicOrigin = process.env['SSR_PUBLIC_ORIGIN'] ?? 'https://amusement-parks.fun';
const seoStaticSnapshotRefreshIntervalSeconds = normalizeInteger(
  process.env['SSR_SEO_STATIC_SNAPSHOT_REFRESH_INTERVAL_SECONDS'],
  21_600,
  300,
  86_400,
);
const seoStaticSnapshotRefreshDebounceMilliseconds = normalizeInteger(
  process.env['SSR_SEO_STATIC_SNAPSHOT_REFRESH_DEBOUNCE_MILLISECONDS'],
  30_000,
  0,
  300_000,
);
const seoStaticSnapshotFetchConcurrency = normalizeInteger(
  process.env['SSR_SEO_STATIC_SNAPSHOT_FETCH_CONCURRENCY'],
  2,
  1,
  8,
);
const seoStaticSnapshotFetchTimeoutSeconds = normalizeInteger(
  process.env['SSR_SEO_STATIC_SNAPSHOT_FETCH_TIMEOUT_SECONDS'],
  60,
  5,
  300,
);
const seoStaticSnapshotMaxDocumentBytes = normalizeInteger(
  process.env['SSR_SEO_STATIC_SNAPSHOT_MAX_DOCUMENT_BYTES'],
  32 * 1024 * 1024,
  1024,
  128 * 1024 * 1024,
);
const seoStaticSnapshotPublisher = new SeoStaticSnapshotPublisher({
  directory: seoStaticSnapshotDirectory,
  publicOrigin: seoStaticSnapshotPublicOrigin,
  fetchDocument: fetchSeoStaticDocumentFromApi,
  fetchConcurrency: seoStaticSnapshotFetchConcurrency,
});
const pendingSeoStaticSnapshotRefreshReasons = new Set<string>();
let seoStaticSnapshotRefreshTimer: ReturnType<typeof setTimeout> | null = null;
let seoStaticSnapshotRefreshInProgress: boolean = false;
let seoStaticSnapshotRefreshRequestedWhileRunning: boolean = false;
const internalSsrHeaderName = 'X-AmusementPark-Internal-SSR';
const renderMaxConcurrency = normalizeInteger(process.env['SSR_RENDER_MAX_CONCURRENCY'], 1, 1, Number.MAX_SAFE_INTEGER);
const renderQueueMaxEntries = normalizeInteger(process.env['SSR_RENDER_QUEUE_MAX_ENTRIES'], 8, 0, Number.MAX_SAFE_INTEGER);
const slowRenderThresholdMilliseconds = normalizeInteger(process.env['SSR_SLOW_RENDER_THRESHOLD_MILLISECONDS'], 3000, 0, Number.MAX_SAFE_INTEGER);
const renderQueueWarningThreshold = normalizeInteger(process.env['SSR_RENDER_QUEUE_WARNING_THRESHOLD'], Math.max(1, Math.floor(Math.max(1, renderQueueMaxEntries) * 0.75)), 1, Number.MAX_SAFE_INTEGER);
const seoReadyRenderRetryCount = normalizeInteger(process.env['SSR_RENDER_SEO_READY_RETRY_COUNT'], 3, 0, 3);
const seoReadyRenderRetryDelayMilliseconds = normalizeInteger(process.env['SSR_RENDER_SEO_READY_RETRY_DELAY_MILLISECONDS'], 500, 0, 5000);
const assetMissLogSampleRate = normalizeInteger(process.env['SSR_ASSET_MISS_LOG_SAMPLE_RATE'], 25, 0, Number.MAX_SAFE_INTEGER);
const csrFallbackLogSampleRate = normalizeInteger(process.env['SSR_CSR_FALLBACK_LOG_SAMPLE_RATE'], 100, 0, Number.MAX_SAFE_INTEGER);
const csrFallbackCacheControl = process.env['SSR_CSR_FALLBACK_CACHE_CONTROL'] ?? 'public, max-age=60, stale-while-revalidate=300';
const pageCacheBrowserCacheControl = process.env['SSR_PAGE_CACHE_BROWSER_CACHE_CONTROL'] ?? 'no-store, max-age=0';
const seoDocumentBrowserCacheControl = process.env['SSR_SEO_DOCUMENT_BROWSER_CACHE_CONTROL'] ?? 'no-cache, max-age=0, must-revalidate';
const immutableBuildAssetCacheControl = 'public, max-age=31536000, immutable';
const revalidatedStaticAssetCacheControl = 'no-cache, max-age=0, must-revalidate';
const cacheInvalidationToken = process.env['SSR_CACHE_INVALIDATION_TOKEN'] ?? '';
const designPreviewToken = process.env['SSR_DESIGN_PREVIEW_TOKEN'] ?? '';
const designPreviewCookieMaxAgeSeconds = 30 * 24 * 60 * 60;
const stalePageCacheSeconds = normalizeInteger(process.env['SSR_STALE_PAGE_CACHE_SECONDS'], 600, 0, 31_536_000);
const targetedRefreshEnabled = (process.env['SSR_TARGETED_REFRESH_ENABLED'] ?? 'true').toLowerCase() !== 'false';
const targetedRefreshMaxUrls = normalizeInteger(process.env['SSR_TARGETED_REFRESH_MAX_URLS'], 24, 0, Number.MAX_SAFE_INTEGER);
const targetedRefreshConcurrency = normalizeInteger(process.env['SSR_TARGETED_REFRESH_CONCURRENCY'], 1, 1, Number.MAX_SAFE_INTEGER);
const targetedRefreshDelayMilliseconds = normalizeInteger(process.env['SSR_TARGETED_REFRESH_DELAY_MILLISECONDS'], 1500, 0, Number.MAX_SAFE_INTEGER);
const targetedRefreshTimeoutSeconds = normalizeInteger(process.env['SSR_TARGETED_REFRESH_TIMEOUT_SECONDS'], 45, 1, Number.MAX_SAFE_INTEGER);
const targetedInvalidationDebounceMilliseconds = normalizeInteger(process.env['SSR_TARGETED_INVALIDATION_DEBOUNCE_MILLISECONDS'], 250, 0, Number.MAX_SAFE_INTEGER);
const targetedInvalidationDiskBatchSize = normalizeInteger(process.env['SSR_TARGETED_INVALIDATION_DISK_BATCH_SIZE'], 25, 1, 1000);
const targetedInvalidationDiskYieldMilliseconds = normalizeInteger(process.env['SSR_TARGETED_INVALIDATION_DISK_YIELD_MILLISECONDS'], 0, 0, 1000);
const technicalStatsPersistenceEnabled = (process.env['SSR_TECHNICAL_STATS_PERSISTENCE_ENABLED'] ?? 'true').toLowerCase() !== 'false';
const technicalStatsPersistenceDirectory = process.env['SSR_TECHNICAL_STATS_PERSISTENCE_DIR'] ?? join(diskPageCacheDirectory, 'technical-stats');
const technicalStatsSettingsFilePath = join(technicalStatsPersistenceDirectory, 'settings.json');
const technicalStatsMinRetentionDays = 1;
const technicalStatsMaxRetentionDays = 365;
const technicalStatsDefaultRetentionDays = normalizeInteger(process.env['SSR_TECHNICAL_STATS_RETENTION_DAYS'], 100, technicalStatsMinRetentionDays, technicalStatsMaxRetentionDays);
const technicalStatsPersistenceFlushIntervalSeconds = normalizeInteger(process.env['SSR_TECHNICAL_STATS_FLUSH_INTERVAL_SECONDS'], 60, 5, 3600);
const technicalStatsDistributionRowLimit = normalizeInteger(process.env['SSR_TECHNICAL_STATS_DISTRIBUTION_ROW_LIMIT'], 12, 1, 50);
const diskPageCacheStatsIntervalSeconds = normalizeInteger(process.env['SSR_DISK_PAGE_CACHE_STATS_INTERVAL_SECONDS'], 300, 30, 86400);
const diskPageCacheStatsBatchSize = normalizeInteger(process.env['SSR_DISK_PAGE_CACHE_STATS_BATCH_SIZE'], 100, 10, 5000);
const diskPageCacheStatsYieldMilliseconds = normalizeInteger(process.env['SSR_DISK_PAGE_CACHE_STATS_YIELD_MILLISECONDS'], 0, 0, 1000);
let technicalStatsStartedAtUtc = new Date();
let technicalStatsRetentionDays = technicalStatsDefaultRetentionDays;
let technicalStatsPersistenceLastFlushUtc: string | null = null;
let technicalStatsPersistenceLastCleanupUtc: string | null = null;
let technicalStatsPersistencePurgedBuckets = 0;
let technicalStatsPersistenceEntries = 0;
let technicalStatsPersistenceBytes = 0;
let technicalStatsPersistenceTimerStarted = false;
const retainedTechnicalStatsBucketsCache: RetainedBucketCache<TechnicalStatsPersistentBucket> =
  new RetainedBucketCache<TechnicalStatsPersistentBucket>();
let diskPageCacheMeasuredEntries = 0;
let diskPageCacheMeasuredBytes = 0;
let diskPageCacheStatsLastMeasuredAt = 0;
let diskPageCacheStatsMeasurementInProgress = false;
let activeRenderCount = 0;
let assetMissCount = 0;
let csrFallbackCount = 0;
let cachedCsrShellHtml: string | null = null;
let diskPageCacheWriteCount = 0;
const pendingRenderQueue: Array<() => void> = [];
const pendingTargetedRefreshQueue: string[] = [];
const queuedTargetedRefreshKeys = new Set<string>();
let activeTargetedRefreshCount = 0;
let pendingTargetedInvalidationRequest: NormalizedCacheInvalidationRequest | null = null;
let pendingTargetedInvalidationTimer: ReturnType<typeof setTimeout> | null = null;
let targetedInvalidationInProgress = false;
let activeTargetedInvalidationRequest: NormalizedCacheInvalidationRequest | null = null;
let immediateTargetedInvalidationRequests: NormalizedCacheInvalidationRequest[] = [];

type SsrPageResponseStatus =
  'HIT'
  | 'MISS'
  | 'WARMED'
  | 'WARMUP-HIT'
  | 'STALE'
  | 'WARMUP-STALE'
  | 'SSR-UNCACHED'
  | 'SSR-REDIRECT'
  | 'SSR-BOT-UNAVAILABLE'
  | 'SSR-BOT-CACHE-ONLY-MISS'
  | 'CSR-CACHE-MISS-FALLBACK'
  | 'CSR-OVERLOAD-FALLBACK'
  | 'CSR-WARMUP-SKIPPED';

type SsrHtmlResponseMode =
  'SSR_CACHE_HIT'
  | 'SSR_RENDERED'
  | 'SSR_STALE'
  | 'CSR_FALLBACK'
  | 'SSR-BOT-UNAVAILABLE';

interface HtmlResponsePreparationOptions {
  readonly allowRobotNoJsOptimization: boolean;
  readonly responseMode: SsrHtmlResponseMode;
}

interface CacheMissRenderDecision {
  readonly shouldRender: boolean;
  readonly fallbackStatus: SsrPageResponseStatus;
}

interface TechnicalStatsCounters {
  pageResponses: number;
  cacheablePageResponses: number;
  cacheHitResponses: number;
  robotPageResponses: number;
  robotCacheHitResponses: number;
  seoReadyHtmlResponses: number;
  seoNotReadyHtmlResponses: number;
  robotSeoReadyHtmlResponses: number;
  robotSeoNotReadyHtmlResponses: number;
  robotNoJsHtmlResponses: number;
  robotHtmlBlockedNotSeoReady: number;
  robotHtmlNotAllowed: number;
  robotSsrUnavailableResponses: number;
  robotCacheOnlyMissResponses: number;
  totalRenders: number;
  totalRenderMilliseconds: number;
  maxRenderMilliseconds: number;
  slowRenders: number;
  renderQueueFullRejections: number;
  targetedRefreshQueued: number;
  targetedRefreshSucceeded: number;
  targetedRefreshFailed: number;
  invalidationRequests: number;
  invalidationAllRequests: number;
  invalidationTargetedRequests: number;
  invalidationClearedEntries: number;
  invalidationStaleEntries: number;
  invalidationQueuedRefreshes: number;
  lastInvalidationUtc: string | null;
  seoDocumentRequests: number;
  seoDocumentHits: number;
  seoDocumentMisses: number;
}

interface TechnicalStatsCount {
  readonly key: string;
  readonly count: number;
  readonly percent: number;
}

interface TechnicalStatsRobotFamily {
  readonly key: string;
  readonly category: string;
  readonly count: number;
  readonly cacheHits: number;
  readonly hitRatePercent: number;
  readonly seoReadyResponses: number;
  readonly seoNotReadyResponses: number;
  readonly seoReadyRatePercent: number;
  readonly noJsResponses: number;
  readonly blockedNotSeoReadyResponses: number;
  readonly htmlNotAllowedResponses: number;
  readonly ssrUnavailableResponses: number;
}

interface TechnicalStatsDailySnapshot {
  readonly date: string;
  readonly pageResponses: number;
  readonly cacheHitResponses: number;
  readonly hitRatePercent: number;
  readonly robotPageResponses: number;
  readonly robotCacheHitResponses: number;
  readonly robotHitRatePercent: number;
  readonly totalRenders: number;
  readonly averageRenderMilliseconds: number;
  readonly seoReadyRatePercent: number;
  readonly robotSeoReadyRatePercent: number;
  readonly robotCacheOnlyMissResponses: number;
  readonly queueFullRejections: number;
  readonly robotFamilies: readonly TechnicalStatsRobotFamily[];
}

interface DiskPageCacheStats {
  readonly entries: number;
  readonly bytes: number;
}

interface TechnicalStatsPersistentBucket {
  readonly version: 1;
  readonly date: string;
  readonly startedAtUtc: string;
  readonly updatedAtUtc: string;
  readonly counters: TechnicalStatsCounters;
  readonly pageResponseStatusCounts: Record<string, number>;
  readonly robotFamilyCounts: Record<string, number>;
  readonly robotFamilyCacheHitCounts: Record<string, number>;
  readonly robotFamilySeoReadyCounts: Record<string, number>;
  readonly robotFamilySeoNotReadyCounts: Record<string, number>;
  readonly robotFamilyNoJsCounts: Record<string, number>;
  readonly robotFamilyBlockedNotSeoReadyCounts: Record<string, number>;
  readonly robotFamilyHtmlNotAllowedCounts: Record<string, number>;
  readonly robotFamilySsrUnavailableCounts: Record<string, number>;
}

interface TechnicalStatsPersistenceSettings {
  readonly retentionDays: number;
  readonly updatedAtUtc: string;
}

const technicalStatsCounters: TechnicalStatsCounters = {
  pageResponses: 0,
  cacheablePageResponses: 0,
  cacheHitResponses: 0,
  robotPageResponses: 0,
  robotCacheHitResponses: 0,
  seoReadyHtmlResponses: 0,
  seoNotReadyHtmlResponses: 0,
  robotSeoReadyHtmlResponses: 0,
  robotSeoNotReadyHtmlResponses: 0,
  robotNoJsHtmlResponses: 0,
  robotHtmlBlockedNotSeoReady: 0,
  robotHtmlNotAllowed: 0,
  robotSsrUnavailableResponses: 0,
  robotCacheOnlyMissResponses: 0,
  totalRenders: 0,
  totalRenderMilliseconds: 0,
  maxRenderMilliseconds: 0,
  slowRenders: 0,
  renderQueueFullRejections: 0,
  targetedRefreshQueued: 0,
  targetedRefreshSucceeded: 0,
  targetedRefreshFailed: 0,
  invalidationRequests: 0,
  invalidationAllRequests: 0,
  invalidationTargetedRequests: 0,
  invalidationClearedEntries: 0,
  invalidationStaleEntries: 0,
  invalidationQueuedRefreshes: 0,
  lastInvalidationUtc: null,
  seoDocumentRequests: 0,
  seoDocumentHits: 0,
  seoDocumentMisses: 0
};

const pageResponseStatusCounts = new Map<SsrPageResponseStatus, number>();
const robotFamilyCounts = new Map<string, number>();
const robotFamilyCacheHitCounts = new Map<string, number>();
const robotFamilySeoReadyCounts = new Map<string, number>();
const robotFamilySeoNotReadyCounts = new Map<string, number>();
const robotFamilyNoJsCounts = new Map<string, number>();
const robotFamilyBlockedNotSeoReadyCounts = new Map<string, number>();
const robotFamilyHtmlNotAllowedCounts = new Map<string, number>();
const robotFamilySsrUnavailableCounts = new Map<string, number>();
let lastPersistedTechnicalStatsCounters = cloneTechnicalStatsCounters(technicalStatsCounters);
let lastPersistedPageResponseStatusCounts = cloneNumberMap(pageResponseStatusCounts);
let lastPersistedRobotFamilyCounts = cloneNumberMap(robotFamilyCounts);
let lastPersistedRobotFamilyCacheHitCounts = cloneNumberMap(robotFamilyCacheHitCounts);
let lastPersistedRobotFamilySeoReadyCounts = cloneNumberMap(robotFamilySeoReadyCounts);
let lastPersistedRobotFamilySeoNotReadyCounts = cloneNumberMap(robotFamilySeoNotReadyCounts);
let lastPersistedRobotFamilyNoJsCounts = cloneNumberMap(robotFamilyNoJsCounts);
let lastPersistedRobotFamilyBlockedNotSeoReadyCounts = cloneNumberMap(robotFamilyBlockedNotSeoReadyCounts);
let lastPersistedRobotFamilyHtmlNotAllowedCounts = cloneNumberMap(robotFamilyHtmlNotAllowedCounts);
let lastPersistedRobotFamilySsrUnavailableCounts = cloneNumberMap(robotFamilySsrUnavailableCounts);

initializeTechnicalStatsPersistence();

interface PageCacheEntry {
  readonly buildVersion?: string;
  readonly cacheKey?: string;
  readonly statusCode: number;
  readonly html: string;
  readonly seoReady?: boolean;
  readonly expiresAt: number;
  readonly staleUntil?: number;
  readonly ratingRankingGeneration?: string;
}

interface CacheInvalidationRequest {
  readonly all?: boolean;
  readonly paths?: string[];
  readonly prefixes?: string[];
  readonly pageGroups?: string[];
  readonly includeSeoDocuments?: boolean;
  readonly allowStale?: boolean;
  readonly refresh?: boolean;
}

interface NormalizedCacheInvalidationRequest {
  readonly all: boolean;
  readonly paths: string[];
  readonly prefixes: string[];
  readonly pageGroups: string[];
  readonly includeSeoDocuments: boolean;
  readonly allowStale: boolean;
  readonly refresh: boolean;
}

interface CacheInvalidationResult {
  readonly cleared: number;
  readonly pageMemoryEntries: number;
  readonly pageDiskEntries: number;
  readonly seoDocumentEntries: number;
  readonly stalePageEntries: number;
  readonly queuedRefreshes: number;
  readonly all: boolean;
  readonly deferred?: boolean;
}

interface SeoDocumentCacheEntry {
  readonly statusCode: number;
  readonly headers: Record<string, string | string[]>;
  readonly body: Buffer;
  readonly expiresAt: number | null;
}

type SeoDocumentCacheStatus = 'HIT' | 'MISS' | 'BYPASS';

type SeoDocumentCacheCallback = (error: Error | null, entry: SeoDocumentCacheEntry | null) => void;

export function app(): express.Express {
  const server = express();
  const serverDistFolder = dirname(fileURLToPath(import.meta.url));
  const browserDistFolder = resolveBrowserDistFolder(serverDistFolder);
  const indexHtml = resolveIndexServerHtml(serverDistFolder, browserDistFolder);
  const csrIndexHtml = resolveCsrIndexHtml(serverDistFolder, browserDistFolder);

  const commonEngine = new CommonEngine({ allowedHosts: ssrAllowedHosts });

  server.disable('x-powered-by');
  server.set('trust proxy', true);
  server.set('view engine', 'html');
  server.set('views', browserDistFolder);

  // Must stay before HTTPS redirection and before Angular SSR.
  // Health checks should never trigger a render, an API call, or a redirect.
  server.get('/healthz', (_req: Request, res: Response) => {
    res.status(200).type('text/plain').send('ok\n');
  });

  // Endpoints internes appeles par l'API sur le reseau prive. Ils sont proteges
  // par le jeton partage et restent en HTTP Docker, avant la redirection HTTPS publique.
  server.get('/internal/technical-stats', (req: Request, res: Response) => {
    if (!authorizeInternalCacheRequest(req, res)) {
      return;
    }

    res.setHeader('Cache-Control', 'no-store');
    res.status(200).type('application/json').send(JSON.stringify(buildTechnicalStatsSnapshot()));
  });

  server.put('/internal/technical-stats/settings', express.json({ limit: '8kb', type: ['application/json', 'application/*+json'] }), (req: Request, res: Response) => {
    if (!authorizeInternalCacheRequest(req, res)) {
      return;
    }

    const updateResult = updateTechnicalStatsSettings(req.body);
    if (!updateResult.ok) {
      res.status(400).type('application/json').send(JSON.stringify({ error: updateResult.error }));
      return;
    }

    res.setHeader('Cache-Control', 'no-store');
    res.status(200).type('application/json').send(JSON.stringify(updateResult.settings));
  });

  server.post('/internal/cache/invalidate', express.json({ limit: '64kb', type: ['application/json', 'application/*+json'] }), (req: Request, res: Response) => {
    void handleInternalCacheInvalidationRequest(req, res);
  });

  // Design switch links (redesign lot 0, inverted by the lot 9 global
  // switch): the links exist only when SSR_DESIGN_PREVIEW_TOKEN is
  // configured on the server. The token never appears in the repository;
  // the links are the owner's private switch. Since lot 9 the "fun"
  // design is the default for everyone, so activation (explicit v2
  // cookie) is only a way back from the fallback, while deactivation
  // now seeds the explicit legacy fallback cookie (v1) that the owner
  // keeps as his observation-window escape hatch.
  server.get('/design-preview/activate', (req: Request, res: Response) => {
    handleDesignPreviewToggle(req, res, true);
  });

  server.get('/design-preview/deactivate', (req: Request, res: Response) => {
    handleDesignPreviewToggle(req, res, false);
  });

  server.use(redirectHttpToHttps);
  server.use(applySecurityHeaders);

  server.get('/', redirectRootToPreferredLanguage);

  server.head('/robots.txt', (req: Request, res: Response, next: NextFunction) => {
    proxySeoDocumentToApi(req, res, next, req.originalUrl);
  });

  server.get('/robots.txt', (req: Request, res: Response, next: NextFunction) => {
    proxySeoDocumentToApi(req, res, next, req.originalUrl);
  });

  server.head('/sitemap.xml', (req: Request, res: Response, next: NextFunction) => {
    proxySeoDocumentToApi(req, res, next, req.originalUrl);
  });

  server.get('/sitemap.xml', (req: Request, res: Response, next: NextFunction) => {
    proxySeoDocumentToApi(req, res, next, req.originalUrl);
  });

  server.head('/:fileName([A-Za-z0-9_-]+\\.xml)', proxyRootSitemapSectionToApi);

  server.get('/:fileName([A-Za-z0-9_-]+\\.xml)', proxyRootSitemapSectionToApi);

  server.head('/sitemaps/:fileName([A-Za-z0-9_-]+\\.xml)', redirectLegacySitemapSectionRoute);

  server.get('/sitemaps/:fileName([A-Za-z0-9_-]+\\.xml)', redirectLegacySitemapSectionRoute);

  registerPublicAgentDiscoveryRoutes(server, browserDistFolder);
  registerPublicTextSitemapRoutes(server, browserDistFolder);

  server.head('/:fileName([A-Za-z0-9_-]+\\.txt)', (req: Request, res: Response, next: NextFunction) => {
    proxySeoDocumentToApi(req, res, next, req.originalUrl);
  });

  server.get('/:fileName([A-Za-z0-9_-]+\\.txt)', (req: Request, res: Response, next: NextFunction) => {
    proxySeoDocumentToApi(req, res, next, req.originalUrl);
  });

  server.use('/api', (req: Request, res: Response, next: NextFunction) => {
    const apiPath = req.originalUrl.replace(/^\/api(?=\/|$)/i, '') || '/';
    proxyToApi(req, res, next, apiPath);
  });

  server.get('/version.json', (_req: Request, res: Response) => {
    res.setHeader('Cache-Control', revalidatedStaticAssetCacheControl);
    res.type('application/json').send(JSON.stringify({ version: currentBuildVersion }));
  });

  const legacyVideoShareRoutes: string[] = [
    '/:lang/park/:id/:slug/video/s/:videoId/:videoSlug',
    '/:lang/park/:id/:slug/video/:videoId/:videoSlug',
    '/:lang/park/:id/:slug/item/:itemId/:itemSlug/video/s/:videoId/:videoSlug',
    '/:lang/park/:id/:slug/item/:itemId/:itemSlug/video/:videoId/:videoSlug'
  ];

  server.head(legacyVideoShareRoutes, redirectLegacyVideoShareRoute);
  server.get(legacyVideoShareRoutes, redirectLegacyVideoShareRoute);

  server.use(express.static(browserDistFolder, {
    index: false,
    setHeaders: setStaticAssetResponseHeaders
  }));

  server.get('*', (req: Request, res: Response, next: NextFunction) => {
    if (isAssetLikeRequest(req.originalUrl)) {
      logSampledAssetMiss(req.originalUrl);
      res.status(404).type('text/plain').send('Not found');
      return;
    }

    if (!acceptsHtml(req)) {
      res.status(406).type('text/plain').send('Not acceptable');
      return;
    }

    applySearchRobotsHeaders(req, res);

    const cacheKey = buildPageCacheKey(req);
    const cacheGenerationAtRenderStart = cacheKey === null
      ? null
      : pageCacheGenerationTracker.capture(cacheKey);
    const warmupRequest = isSsrWarmupRequest(req);
    const forceWarmupRefresh = warmupRequest && isSsrWarmupRefreshRequest(req);
    const cachedEntry = cacheKey === null || forceWarmupRefresh ? null : getCachedPage(cacheKey);

    if (cachedEntry !== null) {
      res.status(cachedEntry.statusCode);
      const staleEntry = isStalePageCacheEntry(cachedEntry);
      const cacheStatus: SsrPageResponseStatus = staleEntry ? (warmupRequest ? 'WARMUP-STALE' : 'STALE') : (warmupRequest ? 'WARMUP-HIT' : 'HIT');
      setPageCacheResponseHeaders(res, cacheStatus);
      recordPageResponse(req, cacheStatus, cacheKey);
      if (staleEntry && cacheKey !== null && !warmupRequest) {
        enqueueTargetedRefreshes([cacheKey]);
      }
      sendPreparedHtmlResponse(req, res, cachedEntry.html, {
        allowRobotNoJsOptimization: true,
        responseMode: staleEntry ? 'SSR_STALE' : 'SSR_CACHE_HIT'
      });
      return;
    }

    const renderDecision: CacheMissRenderDecision = resolveCacheMissRenderDecision(req, warmupRequest);
    if (!ssrRenderEnabled || !renderDecision.shouldRender) {
      serveCsrFallbackPage(req, res, csrIndexHtml, renderDecision.fallbackStatus);
      return;
    }

    const statusCode: number = resolveSsrRouteStatusCode(req.originalUrl);
    if (statusCode !== 200) {
      res.status(statusCode);
    }

    const publicUrl: string = normalizeFacebookImageOverrideCacheUrl(getPublicRequestUrl(req));
    const renderHtml = (): Promise<string> => commonEngine.render({
      bootstrap: AppServerModule,
      documentFilePath: indexHtml,
      url: publicUrl,
      publicPath: browserDistFolder,
      providers: [
        { provide: APP_BASE_HREF, useValue: req.baseUrl },
        { provide: SSR_RESPONSE, useValue: res },
        { provide: SSR_API_ORIGIN, useValue: apiInternalOrigin },
        { provide: REQUEST, useValue: buildSsrFetchRequest(req, publicUrl) }
      ],
    });

    scheduleSsrRender(() => renderSsrHtmlWithSeoReadyRetries(renderHtml, res, statusCode, req.originalUrl), req.originalUrl)
      .then((html: string) => {
        // The application signals a permanent redirect by setting a 301
        // status and a Location header during rendering (wrong entity slug
        // on an otherwise valid page). Answer the redirect itself: the
        // rendered HTML is discarded and never cached under the wrong URL.
        const redirectLocation: string | number | string[] | undefined = res.getHeader('Location');
        if (res.statusCode === 301 && typeof redirectLocation === 'string' && redirectLocation.length > 0) {
          recordPageResponse(req, 'SSR-REDIRECT', cacheKey);
          res.redirect(301, redirectLocation);
          return;
        }

        if (cacheKey !== null
          && cacheGenerationAtRenderStart !== null
          && res.statusCode >= 200
          && res.statusCode < 300
          && setCachedPage(cacheKey, res.statusCode, html, cacheGenerationAtRenderStart)) {
          const cacheStatus: SsrPageResponseStatus = warmupRequest ? 'WARMED' : 'MISS';
          setPageCacheResponseHeaders(res, cacheStatus);
          recordPageResponse(req, cacheStatus, cacheKey);
        } else {
          recordPageResponse(req, 'SSR-UNCACHED', cacheKey);
        }

        sendPreparedHtmlResponse(req, res, html, {
          allowRobotNoJsOptimization: true,
          responseMode: 'SSR_RENDERED'
        });
      })
      .catch((err: unknown) => {
        if (err instanceof SsrRenderQueueFullError) {
          console.warn(`SSR overload fallback to CSR: active=${activeRenderCount}, queued=${pendingRenderQueue.length}, url=${sanitizePublicTripInvitationUrl(req.originalUrl)}`);
          serveCsrFallbackPage(req, res, csrIndexHtml, 'CSR-OVERLOAD-FALLBACK');
          return;
        }

        next(err);
      });
  });

  return server;
}

async function handleInternalCacheInvalidationRequest(req: Request, res: Response): Promise<void> {
  if (!authorizeInternalCacheRequest(req, res)) {
    return;
  }

  try {
    const invalidationRequest = normalizeCacheInvalidationRequest(req.body);
    const result = await executeCacheInvalidationRequest(invalidationRequest);
    recordCacheInvalidation(invalidationRequest, result);

    if (invalidationRequest.includeSeoDocuments) {
      scheduleSeoStaticSnapshotRefresh('seo-cache-invalidation');
    }

    res.status(200).type('application/json').send(JSON.stringify(result));
  } catch (error: unknown) {
    console.warn('SSR cache invalidation request failed', error);
    res.status(500).type('application/json').send(JSON.stringify({ error: 'cache_invalidation_failed' }));
  }
}

async function executeCacheInvalidationRequest(invalidationRequest: NormalizedCacheInvalidationRequest): Promise<CacheInvalidationResult> {
  if (invalidationRequest.all) {
    clearPendingTargetedSsrCacheInvalidation();
    return clearAllSsrCaches();
  }

  if (isRatingRankingGenerationOnlyRequest(invalidationRequest)) {
    return clearRatingRankingSsrCaches(invalidationRequest);
  }

  if (!invalidationRequest.allowStale) {
    return await clearImmediateTargetedSsrCaches(invalidationRequest);
  }

  return enqueueTargetedSsrCacheInvalidation(invalidationRequest);
}

function redirectLegacyVideoShareRoute(req: Request, res: Response, next: NextFunction): void {
  const canonicalPath: string | null = buildCanonicalVideoRouteRedirectPath(req.originalUrl);

  if (canonicalPath === null) {
    next();
    return;
  }

  res.redirect(301, canonicalPath);
}

function authorizeInternalCacheRequest(req: Request, res: Response): boolean {
  if (!cacheInvalidationToken) {
    res.status(404).type('text/plain').send('Not found');
    return false;
  }

  const providedToken = req.headers['x-amusementpark-cache-token'];
  const token = Array.isArray(providedToken) ? providedToken[0] : providedToken;

  if (token !== cacheInvalidationToken) {
    res.status(403).type('text/plain').send('Forbidden');
    return false;
  }

  return true;
}

function handleDesignPreviewToggle(req: Request, res: Response, activate: boolean): void {
  if (!designPreviewToken) {
    res.status(404).type('text/plain').send('Not found');
    return;
  }

  const providedToken: unknown = req.query['token'];
  const token: string = typeof providedToken === 'string' ? providedToken : '';
  if (token !== designPreviewToken) {
    res.status(403).type('text/plain').send('Forbidden');
    return;
  }

  const next: string = resolveDesignPreviewRedirectTarget(req.query['next']);
  const domainAttribute: string = resolveDesignPreviewCookieDomain(req);
  const cookieValue: string = activate
    ? `amusementpark_design=v2; Max-Age=${designPreviewCookieMaxAgeSeconds}; Path=/; SameSite=Lax${domainAttribute}`
    : `amusementpark_design=v1; Max-Age=${designPreviewCookieMaxAgeSeconds}; Path=/; SameSite=Lax${domainAttribute}`;

  res.setHeader('Cache-Control', 'no-store');
  res.setHeader('Set-Cookie', cookieValue);
  res.redirect(302, next);
}

function resolveDesignPreviewRedirectTarget(next: unknown): string {
  // Only same-site paths are accepted, so the link can never become an
  // open redirect; anything else falls back to the home page.
  if (typeof next === 'string' && next.startsWith('/') && !next.startsWith('//')) {
    return next;
  }

  return '/';
}

function resolveDesignPreviewCookieDomain(req: Request): string {
  const hostname: string = (req.headers.host ?? '').split(':')[0]?.toLowerCase() ?? '';
  if (hostname === 'amusement-parks.fun' || hostname.endsWith('.amusement-parks.fun')) {
    return '; Domain=.amusement-parks.fun';
  }

  return '';
}

function buildTechnicalStatsSnapshot(): Record<string, unknown> {
  const generatedAtUtc = new Date();
  const uptimeSeconds = Math.max(0, Math.round((generatedAtUtc.getTime() - technicalStatsStartedAtUtc.getTime()) / 1000));
  const diskStats = getDiskPageCacheStatsSnapshot();
  const totalRenders = technicalStatsCounters.totalRenders;
  const htmlResponses = technicalStatsCounters.seoReadyHtmlResponses + technicalStatsCounters.seoNotReadyHtmlResponses;
  const robotHtmlResponses = technicalStatsCounters.robotSeoReadyHtmlResponses + technicalStatsCounters.robotSeoNotReadyHtmlResponses;

  return {
    isAvailable: true,
    unavailableReason: null,
    generatedAtUtc: generatedAtUtc.toISOString(),
    startedAtUtc: technicalStatsStartedAtUtc.toISOString(),
    uptimeSeconds,
    buildVersion: currentBuildVersion,
    daily: buildTechnicalStatsDailySnapshots(),
    cache: {
      pageResponses: technicalStatsCounters.pageResponses,
      cacheablePageResponses: technicalStatsCounters.cacheablePageResponses,
      cacheHitResponses: technicalStatsCounters.cacheHitResponses,
      hitRatePercent: toPercent(technicalStatsCounters.cacheHitResponses, technicalStatsCounters.pageResponses),
      robotPageResponses: technicalStatsCounters.robotPageResponses,
      robotCacheHitResponses: technicalStatsCounters.robotCacheHitResponses,
      robotHitRatePercent: toPercent(technicalStatsCounters.robotCacheHitResponses, technicalStatsCounters.robotPageResponses),
      statuses: buildCountRows(pageResponseStatusCounts, technicalStatsCounters.pageResponses),
      robotFamilies: buildRobotFamilyRows()
    },
    storage: {
      memoryEntries: pageCache.size,
      memoryMaxEntries: pageCacheMaxEntries,
      diskEnabled: diskPageCacheEnabled,
      diskEntries: diskStats.entries,
      diskBytes: diskStats.bytes,
      diskMaxBytes: diskPageCacheMaxBytes,
      diskWrites: diskPageCacheWriteCount,
      technicalStatsPersistenceEntries,
      technicalStatsPersistenceBytes,
      technicalStatsPersistencePurgedBuckets,
      seoDocumentEntries: seoDocumentCache.size,
      seoDocumentMaxEntries: seoDocumentCacheMaxEntries,
      seoDocumentRequests: technicalStatsCounters.seoDocumentRequests,
      seoDocumentHits: technicalStatsCounters.seoDocumentHits,
      seoDocumentMisses: technicalStatsCounters.seoDocumentMisses,
      assetMisses: assetMissCount
    },
    seo: {
      robotNoJsHtmlEnabled,
      htmlResponses,
      seoReadyHtmlResponses: technicalStatsCounters.seoReadyHtmlResponses,
      seoNotReadyHtmlResponses: technicalStatsCounters.seoNotReadyHtmlResponses,
      seoReadyRatePercent: toPercent(technicalStatsCounters.seoReadyHtmlResponses, htmlResponses),
      robotHtmlResponses,
      robotSeoReadyHtmlResponses: technicalStatsCounters.robotSeoReadyHtmlResponses,
      robotSeoNotReadyHtmlResponses: technicalStatsCounters.robotSeoNotReadyHtmlResponses,
      robotSeoReadyRatePercent: toPercent(technicalStatsCounters.robotSeoReadyHtmlResponses, robotHtmlResponses),
      robotNoJsHtmlResponses: technicalStatsCounters.robotNoJsHtmlResponses,
      robotHtmlBlockedNotSeoReady: technicalStatsCounters.robotHtmlBlockedNotSeoReady,
      robotHtmlNotAllowed: technicalStatsCounters.robotHtmlNotAllowed,
      robotSsrUnavailableResponses: technicalStatsCounters.robotSsrUnavailableResponses,
      robotCacheOnlyMissResponses: technicalStatsCounters.robotCacheOnlyMissResponses,
      robotPageResponses: technicalStatsCounters.robotPageResponses,
      robotCacheHitResponses: technicalStatsCounters.robotCacheHitResponses,
      robotHitRatePercent: toPercent(technicalStatsCounters.robotCacheHitResponses, technicalStatsCounters.robotPageResponses),
      seoDocumentRequests: technicalStatsCounters.seoDocumentRequests,
      seoDocumentHits: technicalStatsCounters.seoDocumentHits,
      seoDocumentMisses: technicalStatsCounters.seoDocumentMisses,
      seoDocumentHitRatePercent: toPercent(technicalStatsCounters.seoDocumentHits, technicalStatsCounters.seoDocumentRequests),
      queueFullRejections: technicalStatsCounters.renderQueueFullRejections
    },
    rendering: {
      ssrRenderEnabled,
      renderOnCacheMiss,
      renderCriticalRoutesOnCacheMiss,
      activeRenders: activeRenderCount,
      queuedRenders: pendingRenderQueue.length,
      maxConcurrency: renderMaxConcurrency,
      maxQueueEntries: renderQueueMaxEntries,
      totalRenders,
      averageRenderMilliseconds: totalRenders > 0 ? Math.round(technicalStatsCounters.totalRenderMilliseconds / totalRenders) : 0,
      maxRenderMilliseconds: technicalStatsCounters.maxRenderMilliseconds,
      slowRenders: technicalStatsCounters.slowRenders,
      slowRenderThresholdMilliseconds,
      queueFullRejections: technicalStatsCounters.renderQueueFullRejections
    },
    refresh: {
      enabled: targetedRefreshEnabled,
      pendingRefreshes: pendingTargetedRefreshQueue.length,
      activeRefreshes: activeTargetedRefreshCount,
      deduplicatedRefreshKeys: queuedTargetedRefreshKeys.size,
      queuedRefreshes: technicalStatsCounters.targetedRefreshQueued,
      succeededRefreshes: technicalStatsCounters.targetedRefreshSucceeded,
      failedRefreshes: technicalStatsCounters.targetedRefreshFailed,
      maxUrls: targetedRefreshMaxUrls,
      concurrency: targetedRefreshConcurrency,
      delayMilliseconds: targetedRefreshDelayMilliseconds,
      timeoutSeconds: targetedRefreshTimeoutSeconds
    },
    invalidation: {
      requests: technicalStatsCounters.invalidationRequests,
      allRequests: technicalStatsCounters.invalidationAllRequests,
      targetedRequests: technicalStatsCounters.invalidationTargetedRequests,
      clearedEntries: technicalStatsCounters.invalidationClearedEntries,
      staleEntries: technicalStatsCounters.invalidationStaleEntries,
      queuedRefreshes: technicalStatsCounters.invalidationQueuedRefreshes,
      lastInvalidationUtc: technicalStatsCounters.lastInvalidationUtc
    },
    config: {
      pageCacheTtlSeconds,
      stalePageCacheSeconds,
      pageCacheMaxHtmlBytes,
      pageCacheBrowserCacheControl,
      csrFallbackCacheControl,
      seoDocumentBrowserCacheControl,
      technicalStatsPersistenceEnabled,
      technicalStatsPersistenceRetentionDays: technicalStatsRetentionDays,
      technicalStatsPersistenceFlushIntervalSeconds,
      technicalStatsPersistenceLastFlushUtc,
      technicalStatsPersistenceLastCleanupUtc
    }
  };
}

function buildTechnicalStatsDailySnapshots(): TechnicalStatsDailySnapshot[] {
  return readRetainedTechnicalStatsBuckets().map((bucket: TechnicalStatsPersistentBucket): TechnicalStatsDailySnapshot => {
    const counters: TechnicalStatsCounters = bucket.counters;
    const htmlResponses: number = counters.seoReadyHtmlResponses + counters.seoNotReadyHtmlResponses;
    const robotHtmlResponses: number = counters.robotSeoReadyHtmlResponses + counters.robotSeoNotReadyHtmlResponses;

    return {
      date: bucket.date,
      pageResponses: counters.pageResponses,
      cacheHitResponses: counters.cacheHitResponses,
      hitRatePercent: toPercent(counters.cacheHitResponses, counters.pageResponses),
      robotPageResponses: counters.robotPageResponses,
      robotCacheHitResponses: counters.robotCacheHitResponses,
      robotHitRatePercent: toPercent(counters.robotCacheHitResponses, counters.robotPageResponses),
      totalRenders: counters.totalRenders,
      averageRenderMilliseconds: counters.totalRenders > 0
        ? Math.round(counters.totalRenderMilliseconds / counters.totalRenders)
        : 0,
      seoReadyRatePercent: toPercent(counters.seoReadyHtmlResponses, htmlResponses),
      robotSeoReadyRatePercent: toPercent(counters.robotSeoReadyHtmlResponses, robotHtmlResponses),
      robotCacheOnlyMissResponses: counters.robotCacheOnlyMissResponses,
      queueFullRejections: counters.renderQueueFullRejections,
      robotFamilies: buildTechnicalStatsDailyRobotFamilies(bucket)
    };
  });
}

function buildTechnicalStatsDailyRobotFamilies(bucket: TechnicalStatsPersistentBucket): TechnicalStatsRobotFamily[] {
  return Object.entries(bucket.robotFamilyCounts)
    .filter((entry: [string, number]): boolean => entry[1] > 0)
    .map(([key, count]: [string, number]): TechnicalStatsRobotFamily => {
      const cacheHits: number = bucket.robotFamilyCacheHitCounts[key] ?? 0;
      const seoReadyResponses: number = bucket.robotFamilySeoReadyCounts[key] ?? 0;
      const seoNotReadyResponses: number = bucket.robotFamilySeoNotReadyCounts[key] ?? 0;

      return {
        key,
        category: getRobotFamilyCategory(key),
        count,
        cacheHits,
        hitRatePercent: toPercent(cacheHits, count),
        seoReadyResponses,
        seoNotReadyResponses,
        seoReadyRatePercent: toPercent(seoReadyResponses, seoReadyResponses + seoNotReadyResponses),
        noJsResponses: bucket.robotFamilyNoJsCounts[key] ?? 0,
        blockedNotSeoReadyResponses: bucket.robotFamilyBlockedNotSeoReadyCounts[key] ?? 0,
        htmlNotAllowedResponses: bucket.robotFamilyHtmlNotAllowedCounts[key] ?? 0,
        ssrUnavailableResponses: bucket.robotFamilySsrUnavailableCounts[key] ?? 0
      };
    })
    .sort((left: TechnicalStatsRobotFamily, right: TechnicalStatsRobotFamily): number => right.count - left.count || left.key.localeCompare(right.key))
    .slice(0, technicalStatsDistributionRowLimit);
}

function buildCountRows<TKey>(map: Map<TKey, number>, total: number): TechnicalStatsCount[] {
  return Array.from(map.entries())
    .map(([key, count]: [TKey, number]): TechnicalStatsCount => ({
      key: String(key),
      count,
      percent: toPercent(count, total)
    }))
    .sort((left: TechnicalStatsCount, right: TechnicalStatsCount): number => right.count - left.count || left.key.localeCompare(right.key))
    .slice(0, technicalStatsDistributionRowLimit);
}

function buildRobotFamilyRows(): TechnicalStatsRobotFamily[] {
  return Array.from(robotFamilyCounts.entries())
    .map(([key, count]: [string, number]): TechnicalStatsRobotFamily => {
      const cacheHits = robotFamilyCacheHitCounts.get(key) ?? 0;
      const seoReadyResponses = robotFamilySeoReadyCounts.get(key) ?? 0;
      const seoNotReadyResponses = robotFamilySeoNotReadyCounts.get(key) ?? 0;
      const htmlResponses = seoReadyResponses + seoNotReadyResponses;
      return {
        key,
        category: getRobotFamilyCategory(key),
        count,
        cacheHits,
        hitRatePercent: toPercent(cacheHits, count),
        seoReadyResponses,
        seoNotReadyResponses,
        seoReadyRatePercent: toPercent(seoReadyResponses, htmlResponses),
        noJsResponses: robotFamilyNoJsCounts.get(key) ?? 0,
        blockedNotSeoReadyResponses: robotFamilyBlockedNotSeoReadyCounts.get(key) ?? 0,
        htmlNotAllowedResponses: robotFamilyHtmlNotAllowedCounts.get(key) ?? 0,
        ssrUnavailableResponses: robotFamilySsrUnavailableCounts.get(key) ?? 0
      };
    })
    .sort((left: TechnicalStatsRobotFamily, right: TechnicalStatsRobotFamily): number => right.count - left.count || left.key.localeCompare(right.key))
    .slice(0, technicalStatsDistributionRowLimit);
}

function toPercent(value: number, total: number): number {
  if (!Number.isFinite(value) || !Number.isFinite(total) || total <= 0) {
    return 0;
  }

  const percent = Math.round((value / total) * 1000) / 10;
  return Number.isFinite(percent) && percent >= 0 ? percent : 0;
}

function normalizeInteger(value: unknown, fallback: number, min: number, max: number): number {
  const parsed = typeof value === 'number' || typeof value === 'string'
    ? Number(value)
    : fallback;

  if (!Number.isFinite(parsed)) {
    return fallback;
  }

  return Math.min(max, Math.max(min, Math.round(parsed)));
}

function getDiskPageCacheStatsSnapshot(): DiskPageCacheStats {
  if (!diskPageCacheEnabled || !existsSync(diskPageCacheDirectory)) {
    diskPageCacheMeasuredEntries = 0;
    diskPageCacheMeasuredBytes = 0;
    return { entries: 0, bytes: 0 };
  }

  scheduleDiskPageCacheStatsMeasurement();

  return {
    entries: diskPageCacheMeasuredEntries,
    bytes: diskPageCacheMeasuredBytes
  };
}

function scheduleDiskPageCacheStatsMeasurement(): void {
  if (diskPageCacheStatsMeasurementInProgress) {
    return;
  }

  const now = Date.now();
  if (diskPageCacheStatsLastMeasuredAt > 0 && now - diskPageCacheStatsLastMeasuredAt < diskPageCacheStatsIntervalSeconds * 1000) {
    return;
  }

  diskPageCacheStatsMeasurementInProgress = true;
  const timer = setTimeout((): void => {
    measureDiskPageCacheInBatches();
  }, 0);
  timer.unref();
}

function measureDiskPageCacheInBatches(): void {
  if (!diskPageCacheEnabled || !existsSync(diskPageCacheDirectory)) {
    diskPageCacheMeasuredEntries = 0;
    diskPageCacheMeasuredBytes = 0;
    diskPageCacheStatsLastMeasuredAt = Date.now();
    diskPageCacheStatsMeasurementInProgress = false;
    return;
  }

  let fileNames: string[];

  try {
    fileNames = readdirSync(diskPageCacheDirectory).filter((fileName: string): boolean => fileName.endsWith('.json'));
  } catch (error: unknown) {
    console.warn('SSR disk page cache stats failed', error);
    diskPageCacheStatsMeasurementInProgress = false;
    return;
  }

  let index = 0;
  let entries = 0;
  let bytes = 0;

  const processBatch = (): void => {
    const end = Math.min(index + diskPageCacheStatsBatchSize, fileNames.length);

    for (; index < end; index += 1) {
      const fileName = fileNames[index];
      if (!fileName.endsWith('.json')) {
        continue;
      }

      try {
        const stats = statSync(join(diskPageCacheDirectory, fileName));
        if (!stats.isFile()) {
          continue;
        }

        entries += 1;
        bytes += stats.size;
      } catch {
        // Best effort technical snapshot only.
      }
    }

    if (index < fileNames.length) {
      const timer = setTimeout(processBatch, diskPageCacheStatsYieldMilliseconds);
      timer.unref();
      return;
    }

    diskPageCacheMeasuredEntries = entries;
    diskPageCacheMeasuredBytes = bytes;
    diskPageCacheStatsLastMeasuredAt = Date.now();
    diskPageCacheStatsMeasurementInProgress = false;
  };

  processBatch();
}

function rememberDiskPageCacheMeasurement(entries: number, bytes: number): void {
  diskPageCacheMeasuredEntries = Math.max(0, Math.round(entries));
  diskPageCacheMeasuredBytes = Math.max(0, Math.round(bytes));
  diskPageCacheStatsLastMeasuredAt = Date.now();
}

function addDiskPageCacheMeasurementDelta(entryDelta: number, byteDelta: number): void {
  rememberDiskPageCacheMeasurement(
    diskPageCacheMeasuredEntries + entryDelta,
    diskPageCacheMeasuredBytes + byteDelta);
}

function initializeTechnicalStatsPersistence(): void {
  if (!technicalStatsPersistenceEnabled) {
    return;
  }

  try {
    ensureTechnicalStatsPersistenceDirectory();
    loadTechnicalStatsPersistenceSettings();
    technicalStatsPersistencePurgedBuckets = purgeExpiredTechnicalStatsBuckets();
    loadPersistedTechnicalStatsBuckets();
    updateTechnicalStatsPersistenceMeasurements();
    rememberPersistedTechnicalStatsBaseline();
  } catch (error: unknown) {
    console.warn('SSR technical stats persistence initialization failed', error);
  }
}

function startTechnicalStatsPersistenceTimers(): void {
  if (!technicalStatsPersistenceEnabled || technicalStatsPersistenceTimerStarted) {
    return;
  }

  technicalStatsPersistenceTimerStarted = true;

  const flushTimer = setInterval((): void => {
    persistTechnicalStatsBucket();
  }, technicalStatsPersistenceFlushIntervalSeconds * 1000);
  flushTimer.unref();

  const cleanupTimer = setInterval((): void => {
    cleanupTechnicalStatsPersistence();
  }, 60 * 60 * 1000);
  cleanupTimer.unref();
}

function persistTechnicalStatsBucket(): void {
  if (!technicalStatsPersistenceEnabled) {
    return;
  }

  try {
    ensureTechnicalStatsPersistenceDirectory();

    const today = toUtcDateKey(new Date());
    const existingBucket = readTechnicalStatsBucket(today);
    const nowIso = new Date().toISOString();
    const deltaCounters = diffTechnicalStatsCounters(technicalStatsCounters, lastPersistedTechnicalStatsCounters);
    const deltaStatusCounts = diffNumberMaps(pageResponseStatusCounts, lastPersistedPageResponseStatusCounts);
    const deltaRobotCounts = diffNumberMaps(robotFamilyCounts, lastPersistedRobotFamilyCounts);
    const deltaRobotCacheHitCounts = diffNumberMaps(robotFamilyCacheHitCounts, lastPersistedRobotFamilyCacheHitCounts);
    const deltaRobotSeoReadyCounts = diffNumberMaps(robotFamilySeoReadyCounts, lastPersistedRobotFamilySeoReadyCounts);
    const deltaRobotSeoNotReadyCounts = diffNumberMaps(robotFamilySeoNotReadyCounts, lastPersistedRobotFamilySeoNotReadyCounts);
    const deltaRobotNoJsCounts = diffNumberMaps(robotFamilyNoJsCounts, lastPersistedRobotFamilyNoJsCounts);
    const deltaRobotBlockedNotSeoReadyCounts = diffNumberMaps(robotFamilyBlockedNotSeoReadyCounts, lastPersistedRobotFamilyBlockedNotSeoReadyCounts);
    const deltaRobotHtmlNotAllowedCounts = diffNumberMaps(robotFamilyHtmlNotAllowedCounts, lastPersistedRobotFamilyHtmlNotAllowedCounts);
    const deltaRobotSsrUnavailableCounts = diffNumberMaps(robotFamilySsrUnavailableCounts, lastPersistedRobotFamilySsrUnavailableCounts);
    const hasDelta = hasTechnicalStatsCountersDelta(deltaCounters)
      || deltaStatusCounts.size > 0
      || deltaRobotCounts.size > 0
      || deltaRobotCacheHitCounts.size > 0
      || deltaRobotSeoReadyCounts.size > 0
      || deltaRobotSeoNotReadyCounts.size > 0
      || deltaRobotNoJsCounts.size > 0
      || deltaRobotBlockedNotSeoReadyCounts.size > 0
      || deltaRobotHtmlNotAllowedCounts.size > 0
      || deltaRobotSsrUnavailableCounts.size > 0;

    if (!hasDelta) {
      return;
    }

    const bucket: TechnicalStatsPersistentBucket = {
      version: 1,
      date: today,
      startedAtUtc: existingBucket?.startedAtUtc ?? technicalStatsStartedAtUtc.toISOString(),
      updatedAtUtc: nowIso,
      counters: mergeTechnicalStatsCounters(existingBucket?.counters ?? createEmptyTechnicalStatsCounters(), deltaCounters),
      pageResponseStatusCounts: mergeRecordCounts(existingBucket?.pageResponseStatusCounts ?? {}, mapToRecord(deltaStatusCounts)),
      robotFamilyCounts: mergeRecordCounts(existingBucket?.robotFamilyCounts ?? {}, mapToRecord(deltaRobotCounts)),
      robotFamilyCacheHitCounts: mergeRecordCounts(existingBucket?.robotFamilyCacheHitCounts ?? {}, mapToRecord(deltaRobotCacheHitCounts)),
      robotFamilySeoReadyCounts: mergeRecordCounts(existingBucket?.robotFamilySeoReadyCounts ?? {}, mapToRecord(deltaRobotSeoReadyCounts)),
      robotFamilySeoNotReadyCounts: mergeRecordCounts(existingBucket?.robotFamilySeoNotReadyCounts ?? {}, mapToRecord(deltaRobotSeoNotReadyCounts)),
      robotFamilyNoJsCounts: mergeRecordCounts(existingBucket?.robotFamilyNoJsCounts ?? {}, mapToRecord(deltaRobotNoJsCounts)),
      robotFamilyBlockedNotSeoReadyCounts: mergeRecordCounts(existingBucket?.robotFamilyBlockedNotSeoReadyCounts ?? {}, mapToRecord(deltaRobotBlockedNotSeoReadyCounts)),
      robotFamilyHtmlNotAllowedCounts: mergeRecordCounts(existingBucket?.robotFamilyHtmlNotAllowedCounts ?? {}, mapToRecord(deltaRobotHtmlNotAllowedCounts)),
      robotFamilySsrUnavailableCounts: mergeRecordCounts(existingBucket?.robotFamilySsrUnavailableCounts ?? {}, mapToRecord(deltaRobotSsrUnavailableCounts))
    };

    writeTechnicalStatsBucket(bucket);
    technicalStatsPersistenceLastFlushUtc = nowIso;
    rememberPersistedTechnicalStatsBaseline();
    updateTechnicalStatsPersistenceMeasurements();
  } catch (error: unknown) {
    console.warn('SSR technical stats persistence flush failed', error);
  }
}

function cleanupTechnicalStatsPersistence(): void {
  if (!technicalStatsPersistenceEnabled) {
    return;
  }

  persistTechnicalStatsBucket();
  technicalStatsPersistencePurgedBuckets = purgeExpiredTechnicalStatsBuckets();
  technicalStatsPersistenceLastCleanupUtc = new Date().toISOString();
  loadPersistedTechnicalStatsBuckets();
  updateTechnicalStatsPersistenceMeasurements();
  rememberPersistedTechnicalStatsBaseline();
}

function loadTechnicalStatsPersistenceSettings(): void {
  if (!existsSync(technicalStatsSettingsFilePath)) {
    return;
  }

  try {
    const raw = readFileSync(technicalStatsSettingsFilePath, 'utf8');
    const parsed = JSON.parse(raw) as Partial<TechnicalStatsPersistenceSettings>;
    technicalStatsRetentionDays = normalizeInteger(
      parsed.retentionDays,
      technicalStatsDefaultRetentionDays,
      technicalStatsMinRetentionDays,
      technicalStatsMaxRetentionDays);
  } catch (error: unknown) {
    console.warn('SSR technical stats settings load failed', error);
  }
}

function updateTechnicalStatsSettings(body: unknown): { readonly ok: true; readonly settings: Record<string, number> } | { readonly ok: false; readonly error: string } {
  if (!isObject(body)) {
    return { ok: false, error: 'invalid-body' };
  }

  const requestedRetentionDays = Number(body['persistenceRetentionDays']);
  if (!Number.isFinite(requestedRetentionDays)) {
    return { ok: false, error: 'invalid-retention-days' };
  }

  technicalStatsRetentionDays = normalizeInteger(
    requestedRetentionDays,
    technicalStatsDefaultRetentionDays,
    technicalStatsMinRetentionDays,
    technicalStatsMaxRetentionDays);

  persistTechnicalStatsSettings();
  cleanupTechnicalStatsPersistence();

  return {
    ok: true,
    settings: buildTechnicalStatsSettingsSnapshot()
  };
}

function persistTechnicalStatsSettings(): void {
  if (!technicalStatsPersistenceEnabled) {
    return;
  }

  try {
    ensureTechnicalStatsPersistenceDirectory();
    const settings: TechnicalStatsPersistenceSettings = {
      retentionDays: technicalStatsRetentionDays,
      updatedAtUtc: new Date().toISOString()
    };
    writeJsonAtomically(technicalStatsSettingsFilePath, settings);
  } catch (error: unknown) {
    console.warn('SSR technical stats settings save failed', error);
  }
}

function buildTechnicalStatsSettingsSnapshot(): Record<string, number> {
  return {
    persistenceRetentionDays: technicalStatsRetentionDays
  };
}

function loadPersistedTechnicalStatsBuckets(): void {
  const buckets = readRetainedTechnicalStatsBuckets();

  resetTechnicalStatsCounters();
  pageResponseStatusCounts.clear();
  robotFamilyCounts.clear();
  robotFamilyCacheHitCounts.clear();
  robotFamilySeoReadyCounts.clear();
  robotFamilySeoNotReadyCounts.clear();
  robotFamilyNoJsCounts.clear();
  robotFamilyBlockedNotSeoReadyCounts.clear();
  robotFamilyHtmlNotAllowedCounts.clear();
  robotFamilySsrUnavailableCounts.clear();

  if (buckets.length === 0) {
    technicalStatsStartedAtUtc = new Date();
    return;
  }

  let earliestStartedAtUtc: string | null = null;

  for (const bucket of buckets) {
    mergeCountersIntoTechnicalStats(bucket.counters);
    mergeRecordIntoMap(bucket.pageResponseStatusCounts, pageResponseStatusCounts);
    mergeRecordIntoMap(bucket.robotFamilyCounts, robotFamilyCounts);
    mergeRecordIntoMap(bucket.robotFamilyCacheHitCounts, robotFamilyCacheHitCounts);
    mergeRecordIntoMap(bucket.robotFamilySeoReadyCounts, robotFamilySeoReadyCounts);
    mergeRecordIntoMap(bucket.robotFamilySeoNotReadyCounts, robotFamilySeoNotReadyCounts);
    mergeRecordIntoMap(bucket.robotFamilyNoJsCounts, robotFamilyNoJsCounts);
    mergeRecordIntoMap(bucket.robotFamilyBlockedNotSeoReadyCounts, robotFamilyBlockedNotSeoReadyCounts);
    mergeRecordIntoMap(bucket.robotFamilyHtmlNotAllowedCounts, robotFamilyHtmlNotAllowedCounts);
    mergeRecordIntoMap(bucket.robotFamilySsrUnavailableCounts, robotFamilySsrUnavailableCounts);

    if (earliestStartedAtUtc === null || bucket.startedAtUtc < earliestStartedAtUtc) {
      earliestStartedAtUtc = bucket.startedAtUtc;
    }
  }

  technicalStatsStartedAtUtc = earliestStartedAtUtc ? new Date(earliestStartedAtUtc) : new Date();
}

function readRetainedTechnicalStatsBuckets(): TechnicalStatsPersistentBucket[] {
  return [...retainedTechnicalStatsBucketsCache.getOrLoad((): TechnicalStatsPersistentBucket[] => {
    if (!existsSync(technicalStatsPersistenceDirectory)) {
      return [];
    }

    const cutoff = getTechnicalStatsRetentionCutoffDateKey();
    const buckets: TechnicalStatsPersistentBucket[] = [];

    for (const fileName of readdirSync(technicalStatsPersistenceDirectory)) {
      const bucketDate = parseTechnicalStatsBucketFileDate(fileName);
      if (bucketDate === null || bucketDate < cutoff) {
        continue;
      }

      const bucket = readTechnicalStatsBucket(bucketDate);
      if (bucket !== null) {
        buckets.push(bucket);
      }
    }

    return buckets;
  })];
}

function readTechnicalStatsBucket(dateKey: string): TechnicalStatsPersistentBucket | null {
  const filePath = getTechnicalStatsBucketPath(dateKey);

  if (!existsSync(filePath)) {
    return null;
  }

  try {
    const parsed = JSON.parse(readFileSync(filePath, 'utf8')) as Partial<TechnicalStatsPersistentBucket>;

    if (parsed.version !== 1 || parsed.date !== dateKey || typeof parsed.startedAtUtc !== 'string' || typeof parsed.updatedAtUtc !== 'string') {
      return null;
    }

    return {
      version: 1,
      date: dateKey,
      startedAtUtc: parsed.startedAtUtc,
      updatedAtUtc: parsed.updatedAtUtc,
      counters: normalizeTechnicalStatsCounters(parsed.counters),
      pageResponseStatusCounts: normalizeCountRecord(parsed.pageResponseStatusCounts),
      robotFamilyCounts: normalizeCountRecord(parsed.robotFamilyCounts),
      robotFamilyCacheHitCounts: normalizeCountRecord(parsed.robotFamilyCacheHitCounts),
      robotFamilySeoReadyCounts: normalizeCountRecord(parsed.robotFamilySeoReadyCounts),
      robotFamilySeoNotReadyCounts: normalizeCountRecord(parsed.robotFamilySeoNotReadyCounts),
      robotFamilyNoJsCounts: normalizeCountRecord(parsed.robotFamilyNoJsCounts),
      robotFamilyBlockedNotSeoReadyCounts: normalizeCountRecord(parsed.robotFamilyBlockedNotSeoReadyCounts),
      robotFamilyHtmlNotAllowedCounts: normalizeCountRecord(parsed.robotFamilyHtmlNotAllowedCounts),
      robotFamilySsrUnavailableCounts: normalizeCountRecord(parsed.robotFamilySsrUnavailableCounts)
    };
  } catch (error: unknown) {
    console.warn(`SSR technical stats bucket read failed: ${dateKey}`, error);
    return null;
  }
}

function writeTechnicalStatsBucket(bucket: TechnicalStatsPersistentBucket): void {
  writeJsonAtomically(getTechnicalStatsBucketPath(bucket.date), bucket);
  retainedTechnicalStatsBucketsCache.replace(bucket);
}

function purgeExpiredTechnicalStatsBuckets(): number {
  if (!existsSync(technicalStatsPersistenceDirectory)) {
    return 0;
  }

  const cutoff = getTechnicalStatsRetentionCutoffDateKey();
  let purged = 0;

  for (const fileName of readdirSync(technicalStatsPersistenceDirectory)) {
    const bucketDate = parseTechnicalStatsBucketFileDate(fileName);
    if (bucketDate === null || bucketDate >= cutoff) {
      continue;
    }

    try {
      unlinkSync(join(technicalStatsPersistenceDirectory, fileName));
      purged += 1;
    } catch {
      // Best effort cleanup only.
    }
  }

  if (purged > 0) {
    retainedTechnicalStatsBucketsCache.invalidate();
  }

  return purged;
}

function updateTechnicalStatsPersistenceMeasurements(): void {
  if (!technicalStatsPersistenceEnabled || !existsSync(technicalStatsPersistenceDirectory)) {
    technicalStatsPersistenceEntries = 0;
    technicalStatsPersistenceBytes = 0;
    return;
  }

  let entries = 0;
  let bytes = 0;

  for (const fileName of readdirSync(technicalStatsPersistenceDirectory)) {
    if (parseTechnicalStatsBucketFileDate(fileName) === null) {
      continue;
    }

    try {
      const fileStats = statSync(join(technicalStatsPersistenceDirectory, fileName));
      if (!fileStats.isFile()) {
        continue;
      }

      entries += 1;
      bytes += fileStats.size;
    } catch {
      // Best effort measurement only.
    }
  }

  technicalStatsPersistenceEntries = entries;
  technicalStatsPersistenceBytes = bytes;
}

function ensureTechnicalStatsPersistenceDirectory(): void {
  if (!existsSync(technicalStatsPersistenceDirectory)) {
    mkdirSync(technicalStatsPersistenceDirectory, { recursive: true });
  }
}

function getTechnicalStatsBucketPath(dateKey: string): string {
  return join(technicalStatsPersistenceDirectory, `bucket-${dateKey}.json`);
}

function parseTechnicalStatsBucketFileDate(fileName: string): string | null {
  const match = /^bucket-(\d{4}-\d{2}-\d{2})\.json$/.exec(fileName);
  return match ? match[1] : null;
}

function getTechnicalStatsRetentionCutoffDateKey(): string {
  const now = new Date();
  const todayUtc = Date.UTC(now.getUTCFullYear(), now.getUTCMonth(), now.getUTCDate());
  const cutoff = new Date(todayUtc - (technicalStatsRetentionDays - 1) * 86400000);
  return toUtcDateKey(cutoff);
}

function toUtcDateKey(date: Date): string {
  return date.toISOString().slice(0, 10);
}

function writeJsonAtomically(filePath: string, value: unknown): void {
  const temporaryPath = `${filePath}.${process.pid}.tmp`;
  writeFileSync(temporaryPath, JSON.stringify(value), 'utf8');
  renameSync(temporaryPath, filePath);
}

function rememberPersistedTechnicalStatsBaseline(): void {
  lastPersistedTechnicalStatsCounters = cloneTechnicalStatsCounters(technicalStatsCounters);
  lastPersistedPageResponseStatusCounts = cloneNumberMap(pageResponseStatusCounts);
  lastPersistedRobotFamilyCounts = cloneNumberMap(robotFamilyCounts);
  lastPersistedRobotFamilyCacheHitCounts = cloneNumberMap(robotFamilyCacheHitCounts);
  lastPersistedRobotFamilySeoReadyCounts = cloneNumberMap(robotFamilySeoReadyCounts);
  lastPersistedRobotFamilySeoNotReadyCounts = cloneNumberMap(robotFamilySeoNotReadyCounts);
  lastPersistedRobotFamilyNoJsCounts = cloneNumberMap(robotFamilyNoJsCounts);
  lastPersistedRobotFamilyBlockedNotSeoReadyCounts = cloneNumberMap(robotFamilyBlockedNotSeoReadyCounts);
  lastPersistedRobotFamilyHtmlNotAllowedCounts = cloneNumberMap(robotFamilyHtmlNotAllowedCounts);
  lastPersistedRobotFamilySsrUnavailableCounts = cloneNumberMap(robotFamilySsrUnavailableCounts);
}

function createEmptyTechnicalStatsCounters(): TechnicalStatsCounters {
  return {
    pageResponses: 0,
    cacheablePageResponses: 0,
    cacheHitResponses: 0,
    robotPageResponses: 0,
    robotCacheHitResponses: 0,
    seoReadyHtmlResponses: 0,
    seoNotReadyHtmlResponses: 0,
    robotSeoReadyHtmlResponses: 0,
    robotSeoNotReadyHtmlResponses: 0,
    robotNoJsHtmlResponses: 0,
    robotHtmlBlockedNotSeoReady: 0,
    robotHtmlNotAllowed: 0,
    robotSsrUnavailableResponses: 0,
    robotCacheOnlyMissResponses: 0,
    totalRenders: 0,
    totalRenderMilliseconds: 0,
    maxRenderMilliseconds: 0,
    slowRenders: 0,
    renderQueueFullRejections: 0,
    targetedRefreshQueued: 0,
    targetedRefreshSucceeded: 0,
    targetedRefreshFailed: 0,
    invalidationRequests: 0,
    invalidationAllRequests: 0,
    invalidationTargetedRequests: 0,
    invalidationClearedEntries: 0,
    invalidationStaleEntries: 0,
    invalidationQueuedRefreshes: 0,
    lastInvalidationUtc: null,
    seoDocumentRequests: 0,
    seoDocumentHits: 0,
    seoDocumentMisses: 0
  };
}

function cloneTechnicalStatsCounters(source: TechnicalStatsCounters): TechnicalStatsCounters {
  return { ...source };
}

function normalizeTechnicalStatsCounters(source: unknown): TechnicalStatsCounters {
  if (!isObject(source)) {
    return createEmptyTechnicalStatsCounters();
  }

  const counters = createEmptyTechnicalStatsCounters();
  for (const key of Object.keys(counters) as Array<keyof TechnicalStatsCounters>) {
    if (key === 'lastInvalidationUtc') {
      counters.lastInvalidationUtc = typeof source[key] === 'string' ? source[key] : null;
      continue;
    }

    counters[key] = normalizeInteger(source[key], 0, 0, Number.MAX_SAFE_INTEGER) as never;
  }

  return counters;
}

function resetTechnicalStatsCounters(): void {
  Object.assign(technicalStatsCounters, createEmptyTechnicalStatsCounters());
}

function diffTechnicalStatsCounters(current: TechnicalStatsCounters, baseline: TechnicalStatsCounters): TechnicalStatsCounters {
  return {
    pageResponses: Math.max(0, current.pageResponses - baseline.pageResponses),
    cacheablePageResponses: Math.max(0, current.cacheablePageResponses - baseline.cacheablePageResponses),
    cacheHitResponses: Math.max(0, current.cacheHitResponses - baseline.cacheHitResponses),
    robotPageResponses: Math.max(0, current.robotPageResponses - baseline.robotPageResponses),
    robotCacheHitResponses: Math.max(0, current.robotCacheHitResponses - baseline.robotCacheHitResponses),
    seoReadyHtmlResponses: Math.max(0, current.seoReadyHtmlResponses - baseline.seoReadyHtmlResponses),
    seoNotReadyHtmlResponses: Math.max(0, current.seoNotReadyHtmlResponses - baseline.seoNotReadyHtmlResponses),
    robotSeoReadyHtmlResponses: Math.max(0, current.robotSeoReadyHtmlResponses - baseline.robotSeoReadyHtmlResponses),
    robotSeoNotReadyHtmlResponses: Math.max(0, current.robotSeoNotReadyHtmlResponses - baseline.robotSeoNotReadyHtmlResponses),
    robotNoJsHtmlResponses: Math.max(0, current.robotNoJsHtmlResponses - baseline.robotNoJsHtmlResponses),
    robotHtmlBlockedNotSeoReady: Math.max(0, current.robotHtmlBlockedNotSeoReady - baseline.robotHtmlBlockedNotSeoReady),
    robotHtmlNotAllowed: Math.max(0, current.robotHtmlNotAllowed - baseline.robotHtmlNotAllowed),
    robotSsrUnavailableResponses: Math.max(0, current.robotSsrUnavailableResponses - baseline.robotSsrUnavailableResponses),
    robotCacheOnlyMissResponses: Math.max(0, current.robotCacheOnlyMissResponses - baseline.robotCacheOnlyMissResponses),
    totalRenders: Math.max(0, current.totalRenders - baseline.totalRenders),
    totalRenderMilliseconds: Math.max(0, current.totalRenderMilliseconds - baseline.totalRenderMilliseconds),
    maxRenderMilliseconds: current.maxRenderMilliseconds > baseline.maxRenderMilliseconds ? current.maxRenderMilliseconds : 0,
    slowRenders: Math.max(0, current.slowRenders - baseline.slowRenders),
    renderQueueFullRejections: Math.max(0, current.renderQueueFullRejections - baseline.renderQueueFullRejections),
    targetedRefreshQueued: Math.max(0, current.targetedRefreshQueued - baseline.targetedRefreshQueued),
    targetedRefreshSucceeded: Math.max(0, current.targetedRefreshSucceeded - baseline.targetedRefreshSucceeded),
    targetedRefreshFailed: Math.max(0, current.targetedRefreshFailed - baseline.targetedRefreshFailed),
    invalidationRequests: Math.max(0, current.invalidationRequests - baseline.invalidationRequests),
    invalidationAllRequests: Math.max(0, current.invalidationAllRequests - baseline.invalidationAllRequests),
    invalidationTargetedRequests: Math.max(0, current.invalidationTargetedRequests - baseline.invalidationTargetedRequests),
    invalidationClearedEntries: Math.max(0, current.invalidationClearedEntries - baseline.invalidationClearedEntries),
    invalidationStaleEntries: Math.max(0, current.invalidationStaleEntries - baseline.invalidationStaleEntries),
    invalidationQueuedRefreshes: Math.max(0, current.invalidationQueuedRefreshes - baseline.invalidationQueuedRefreshes),
    lastInvalidationUtc: current.lastInvalidationUtc !== baseline.lastInvalidationUtc ? current.lastInvalidationUtc : null,
    seoDocumentRequests: Math.max(0, current.seoDocumentRequests - baseline.seoDocumentRequests),
    seoDocumentHits: Math.max(0, current.seoDocumentHits - baseline.seoDocumentHits),
    seoDocumentMisses: Math.max(0, current.seoDocumentMisses - baseline.seoDocumentMisses)
  };
}

function hasTechnicalStatsCountersDelta(counters: TechnicalStatsCounters): boolean {
  return counters.pageResponses > 0
    || counters.cacheablePageResponses > 0
    || counters.cacheHitResponses > 0
    || counters.robotPageResponses > 0
    || counters.robotCacheHitResponses > 0
    || counters.seoReadyHtmlResponses > 0
    || counters.seoNotReadyHtmlResponses > 0
    || counters.robotSeoReadyHtmlResponses > 0
    || counters.robotSeoNotReadyHtmlResponses > 0
    || counters.robotNoJsHtmlResponses > 0
    || counters.robotHtmlBlockedNotSeoReady > 0
    || counters.robotHtmlNotAllowed > 0
    || counters.robotSsrUnavailableResponses > 0
    || counters.robotCacheOnlyMissResponses > 0
    || counters.totalRenders > 0
    || counters.totalRenderMilliseconds > 0
    || counters.maxRenderMilliseconds > 0
    || counters.slowRenders > 0
    || counters.renderQueueFullRejections > 0
    || counters.targetedRefreshQueued > 0
    || counters.targetedRefreshSucceeded > 0
    || counters.targetedRefreshFailed > 0
    || counters.invalidationRequests > 0
    || counters.invalidationAllRequests > 0
    || counters.invalidationTargetedRequests > 0
    || counters.invalidationClearedEntries > 0
    || counters.invalidationStaleEntries > 0
    || counters.invalidationQueuedRefreshes > 0
    || counters.lastInvalidationUtc !== null
    || counters.seoDocumentRequests > 0
    || counters.seoDocumentHits > 0
    || counters.seoDocumentMisses > 0;
}

function mergeTechnicalStatsCounters(left: TechnicalStatsCounters, right: TechnicalStatsCounters): TechnicalStatsCounters {
  return {
    pageResponses: left.pageResponses + right.pageResponses,
    cacheablePageResponses: left.cacheablePageResponses + right.cacheablePageResponses,
    cacheHitResponses: left.cacheHitResponses + right.cacheHitResponses,
    robotPageResponses: left.robotPageResponses + right.robotPageResponses,
    robotCacheHitResponses: left.robotCacheHitResponses + right.robotCacheHitResponses,
    seoReadyHtmlResponses: left.seoReadyHtmlResponses + right.seoReadyHtmlResponses,
    seoNotReadyHtmlResponses: left.seoNotReadyHtmlResponses + right.seoNotReadyHtmlResponses,
    robotSeoReadyHtmlResponses: left.robotSeoReadyHtmlResponses + right.robotSeoReadyHtmlResponses,
    robotSeoNotReadyHtmlResponses: left.robotSeoNotReadyHtmlResponses + right.robotSeoNotReadyHtmlResponses,
    robotNoJsHtmlResponses: left.robotNoJsHtmlResponses + right.robotNoJsHtmlResponses,
    robotHtmlBlockedNotSeoReady: left.robotHtmlBlockedNotSeoReady + right.robotHtmlBlockedNotSeoReady,
    robotHtmlNotAllowed: left.robotHtmlNotAllowed + right.robotHtmlNotAllowed,
    robotSsrUnavailableResponses: left.robotSsrUnavailableResponses + right.robotSsrUnavailableResponses,
    robotCacheOnlyMissResponses: left.robotCacheOnlyMissResponses + right.robotCacheOnlyMissResponses,
    totalRenders: left.totalRenders + right.totalRenders,
    totalRenderMilliseconds: left.totalRenderMilliseconds + right.totalRenderMilliseconds,
    maxRenderMilliseconds: Math.max(left.maxRenderMilliseconds, right.maxRenderMilliseconds),
    slowRenders: left.slowRenders + right.slowRenders,
    renderQueueFullRejections: left.renderQueueFullRejections + right.renderQueueFullRejections,
    targetedRefreshQueued: left.targetedRefreshQueued + right.targetedRefreshQueued,
    targetedRefreshSucceeded: left.targetedRefreshSucceeded + right.targetedRefreshSucceeded,
    targetedRefreshFailed: left.targetedRefreshFailed + right.targetedRefreshFailed,
    invalidationRequests: left.invalidationRequests + right.invalidationRequests,
    invalidationAllRequests: left.invalidationAllRequests + right.invalidationAllRequests,
    invalidationTargetedRequests: left.invalidationTargetedRequests + right.invalidationTargetedRequests,
    invalidationClearedEntries: left.invalidationClearedEntries + right.invalidationClearedEntries,
    invalidationStaleEntries: left.invalidationStaleEntries + right.invalidationStaleEntries,
    invalidationQueuedRefreshes: left.invalidationQueuedRefreshes + right.invalidationQueuedRefreshes,
    lastInvalidationUtc: getLatestIsoDate(left.lastInvalidationUtc, right.lastInvalidationUtc),
    seoDocumentRequests: left.seoDocumentRequests + right.seoDocumentRequests,
    seoDocumentHits: left.seoDocumentHits + right.seoDocumentHits,
    seoDocumentMisses: left.seoDocumentMisses + right.seoDocumentMisses
  };
}

function mergeCountersIntoTechnicalStats(counters: TechnicalStatsCounters): void {
  const merged = mergeTechnicalStatsCounters(technicalStatsCounters, counters);
  Object.assign(technicalStatsCounters, merged);
}

function getLatestIsoDate(left: string | null, right: string | null): string | null {
  if (left === null) {
    return right;
  }

  if (right === null) {
    return left;
  }

  return left >= right ? left : right;
}

function cloneNumberMap<TKey>(source: Map<TKey, number>): Map<TKey, number> {
  return new Map<TKey, number>(source.entries());
}

function diffNumberMaps<TKey>(current: Map<TKey, number>, baseline: Map<TKey, number>): Map<TKey, number> {
  const delta = new Map<TKey, number>();

  for (const [key, value] of current.entries()) {
    const count = Math.max(0, value - (baseline.get(key) ?? 0));
    if (count > 0) {
      delta.set(key, count);
    }
  }

  return delta;
}

function mapToRecord<TKey>(source: Map<TKey, number>): Record<string, number> {
  const record: Record<string, number> = {};
  for (const [key, value] of source.entries()) {
    record[String(key)] = value;
  }

  return record;
}

function normalizeCountRecord(source: unknown): Record<string, number> {
  if (!isObject(source)) {
    return {};
  }

  const record: Record<string, number> = {};
  for (const [key, value] of Object.entries(source)) {
    const count = Number(value);
    if (Number.isFinite(count) && count > 0) {
      record[key] = Math.round(count);
    }
  }

  return record;
}

function mergeRecordCounts(left: Record<string, number>, right: Record<string, number>): Record<string, number> {
  const merged: Record<string, number> = { ...left };

  for (const [key, value] of Object.entries(right)) {
    merged[key] = (merged[key] ?? 0) + value;
  }

  return merged;
}

function mergeRecordIntoMap<TKey extends string>(source: Record<string, number>, target: Map<TKey, number>): void {
  for (const [key, value] of Object.entries(source)) {
    target.set(key as TKey, (target.get(key as TKey) ?? 0) + value);
  }
}

function run(): void {
  const port = normalizeInteger(process.env['PORT'], 4000, 1, 65535);
  const server = app();

  startTechnicalStatsPersistenceTimers();

  const httpServer = server.listen(port, () => {
    console.log(`Angular SSR server listening on http://0.0.0.0:${port}`);
    console.log(`Application build version: ${currentBuildVersion}`);
    console.log(`SSR API internal origin: ${apiInternalOrigin}`);
    console.log(`SSR public page cache: ${pageCacheTtlSeconds}s / ${pageCacheMaxEntries} entries`);
    console.log(`SSR disk page cache: ${diskPageCacheEnabled ? 'enabled' : 'disabled'} / ${diskPageCacheDirectory} / ${diskPageCacheMaxBytes} bytes`);
    console.log(`SSR disk page cache budget check: every ${diskPageCacheBudgetCheckEveryWrites} writes`);
    console.log(`SSR page cache max HTML bytes: ${pageCacheMaxHtmlBytes}`);
    console.log(`SSR public HTML sitemap page cache max HTML bytes: ${publicHtmlSitemapPageCacheMaxHtmlBytes}`);
    console.log(`SSR public page cache ignores analytics cookies: ${pageCacheAllowAuthenticatedPublicHtml}`);
    console.log(`SSR technical stats persistence: ${technicalStatsPersistenceEnabled ? 'enabled' : 'disabled'} / ${technicalStatsPersistenceDirectory} / retention=${technicalStatsRetentionDays}d / flush=${technicalStatsPersistenceFlushIntervalSeconds}s`);
    console.log(`SSR page browser Cache-Control: ${pageCacheBrowserCacheControl}`);
    console.log(`SSR SEO document cache: ${seoDocumentCacheTtlSeconds}s / ${seoDocumentCacheMaxEntries} entries`);
    console.log(`SSR SEO document browser Cache-Control: ${seoDocumentBrowserCacheControl}`);
    console.log(`SSR static SEO snapshot: ${seoStaticSnapshotEnabled ? 'enabled' : 'disabled'} / ${seoStaticSnapshotDirectory} / refresh=${seoStaticSnapshotRefreshIntervalSeconds}s`);
    console.log(`SSR stale page cache: ${stalePageCacheSeconds}s / targeted refresh=${targetedRefreshEnabled} / max=${targetedRefreshMaxUrls} / concurrency=${targetedRefreshConcurrency}`);
    console.log(`SSR targeted invalidation disk scan: batch=${targetedInvalidationDiskBatchSize} / yield=${targetedInvalidationDiskYieldMilliseconds}ms`);
    console.log(`SSR render enabled: ${ssrRenderEnabled}`);
    console.log(`SSR render on cache miss: ${renderOnCacheMiss}`);
    console.log(`SSR render critical routes on cache miss: ${renderCriticalRoutesOnCacheMiss}`);
    console.log(`SSR render concurrency: ${renderMaxConcurrency} active / ${renderQueueMaxEntries} queued`);
    console.log(`SSR SEO-ready render retry: count=${seoReadyRenderRetryCount} / delay=${seoReadyRenderRetryDelayMilliseconds}ms`);
    console.log(`SSR slow render threshold: ${slowRenderThresholdMilliseconds}ms`);

    startSeoStaticSnapshotPublishing();
  });
  installGracefulShutdown(httpServer, persistTechnicalStatsBucket);
}

function startSeoStaticSnapshotPublishing(): void {
  if (!seoStaticSnapshotEnabled) {
    return;
  }

  scheduleSeoStaticSnapshotRefresh('startup', 0);
  const refreshInterval: ReturnType<typeof setInterval> = setInterval((): void => {
    scheduleSeoStaticSnapshotRefresh('periodic-safety-refresh', 0);
  }, seoStaticSnapshotRefreshIntervalSeconds * 1000);
  refreshInterval.unref();
}

function scheduleSeoStaticSnapshotRefresh(
  reason: string,
  delayMilliseconds: number = seoStaticSnapshotRefreshDebounceMilliseconds,
): void {
  if (!seoStaticSnapshotEnabled) {
    return;
  }

  pendingSeoStaticSnapshotRefreshReasons.add(reason);
  if (seoStaticSnapshotRefreshInProgress) {
    seoStaticSnapshotRefreshRequestedWhileRunning = true;
    return;
  }

  if (seoStaticSnapshotRefreshTimer !== null) {
    clearTimeout(seoStaticSnapshotRefreshTimer);
  }

  seoStaticSnapshotRefreshTimer = setTimeout((): void => {
    seoStaticSnapshotRefreshTimer = null;
    void refreshSeoStaticSnapshot();
  }, delayMilliseconds);
  seoStaticSnapshotRefreshTimer.unref();
}

async function refreshSeoStaticSnapshot(): Promise<void> {
  if (!seoStaticSnapshotEnabled) {
    return;
  }

  if (seoStaticSnapshotRefreshInProgress) {
    seoStaticSnapshotRefreshRequestedWhileRunning = true;
    return;
  }

  const reasons: string = Array.from(pendingSeoStaticSnapshotRefreshReasons).join(', ') || 'unspecified';
  pendingSeoStaticSnapshotRefreshReasons.clear();
  seoStaticSnapshotRefreshInProgress = true;

  try {
    const result: SeoStaticSnapshotPublishResult = await seoStaticSnapshotPublisher.refresh();
    if (result.status === 'busy') {
      console.log(`SSR static SEO snapshot refresh deferred because another frontend instance is publishing (${reasons}).`);
      scheduleSeoStaticSnapshotRefresh('publisher-busy-retry', 30_000);
      return;
    }

    console.log(`SSR static SEO snapshot ${result.status}: ${result.documentCount} documents / ${result.totalBytes} bytes; fetch control=${result.fetchControlStatus} (${reasons}).`);
  } catch (error: unknown) {
    console.warn(`SSR static SEO snapshot refresh failed (${reasons}); the last valid snapshot remains active.`, error);
    scheduleSeoStaticSnapshotRefresh('failed-refresh-retry', 60_000);
  } finally {
    seoStaticSnapshotRefreshInProgress = false;
    if (seoStaticSnapshotRefreshRequestedWhileRunning) {
      seoStaticSnapshotRefreshRequestedWhileRunning = false;
      scheduleSeoStaticSnapshotRefresh('queued-refresh');
    }
  }
}

async function renderSsrHtmlWithSeoReadyRetries(
  render: () => Promise<string>,
  res: Response,
  expectedStatusCode: number,
  requestUrl: string
): Promise<string> {
  let html: string = await render();

  for (let retryIndex: number = 1; retryIndex <= seoReadyRenderRetryCount; retryIndex += 1) {
    const seoReady: SeoReadyHtmlCheckResult = inspectSeoReadyHtml(html);
    if (!shouldRetrySsrRender(expectedStatusCode, res.statusCode, seoReady) || res.headersSent) {
      return html;
    }

    console.warn(
      `SSR SEO-ready render retry: attempt=${retryIndex}/${seoReadyRenderRetryCount}, `
      + `status=${res.statusCode}, reason=${seoReady.reason}, bodyTextLength=${seoReady.bodyTextLength}, url=${sanitizePublicTripInvitationUrl(requestUrl)}`
    );

    if (seoReadyRenderRetryDelayMilliseconds > 0) {
      await sleep(seoReadyRenderRetryDelayMilliseconds);
    }

    res.status(expectedStatusCode);
    html = await render();
  }

  return html;
}

function shouldRetrySsrRender(expectedStatusCode: number, actualStatusCode: number, seoReady: SeoReadyHtmlCheckResult): boolean {
  if (expectedStatusCode !== 200) {
    return false;
  }

  return actualStatusCode >= 500 || shouldRetrySeoReadyHtmlRender(seoReady);
}

function sleep(milliseconds: number): Promise<void> {
  return new Promise<void>((resolveDelay: () => void): void => {
    setTimeout(resolveDelay, milliseconds);
  });
}

function scheduleSsrRender(render: () => Promise<string>, requestUrl?: string): Promise<string> {
  if (activeRenderCount < renderMaxConcurrency) {
    return runScheduledSsrRender(render, requestUrl);
  }

  if (pendingRenderQueue.length >= renderQueueMaxEntries) {
    technicalStatsCounters.renderQueueFullRejections += 1;
    console.warn(`SSR render queue full: active=${activeRenderCount}, queued=${pendingRenderQueue.length}, url=${sanitizePublicTripInvitationUrl(requestUrl ?? 'unknown')}`);
    return Promise.reject(new SsrRenderQueueFullError());
  }

  const queueLengthAfterPush = pendingRenderQueue.length + 1;
  if (queueLengthAfterPush >= renderQueueWarningThreshold) {
    console.warn(`SSR render queue high: active=${activeRenderCount}, queued=${queueLengthAfterPush}, url=${sanitizePublicTripInvitationUrl(requestUrl ?? 'unknown')}`);
  }

  return new Promise<string>((resolve: (value: string) => void, reject: (reason?: unknown) => void): void => {
    pendingRenderQueue.push((): void => {
      runScheduledSsrRender(render, requestUrl).then(resolve).catch(reject);
    });
  });
}

function runScheduledSsrRender(render: () => Promise<string>, requestUrl?: string): Promise<string> {
  activeRenderCount += 1;
  const startedAt = Date.now();

  return render().finally((): void => {
    const elapsedMilliseconds = Date.now() - startedAt;
    technicalStatsCounters.totalRenders += 1;
    technicalStatsCounters.totalRenderMilliseconds += elapsedMilliseconds;
    technicalStatsCounters.maxRenderMilliseconds = Math.max(technicalStatsCounters.maxRenderMilliseconds, elapsedMilliseconds);
    if (slowRenderThresholdMilliseconds > 0 && elapsedMilliseconds >= slowRenderThresholdMilliseconds) {
      technicalStatsCounters.slowRenders += 1;
      console.warn(`SSR slow render: ${elapsedMilliseconds}ms, active=${activeRenderCount}, queued=${pendingRenderQueue.length}, url=${sanitizePublicTripInvitationUrl(requestUrl ?? 'unknown')}`);
    }

    activeRenderCount = Math.max(0, activeRenderCount - 1);
    runNextQueuedSsrRender();
  });
}

function runNextQueuedSsrRender(): void {
  if (activeRenderCount >= renderMaxConcurrency) {
    return;
  }

  const nextRender: (() => void) | undefined = pendingRenderQueue.shift();

  if (nextRender === undefined) {
    return;
  }

  nextRender();
}

function applySearchRobotsHeaders(req: Request, res: Response): void {
  const directive: string | null = resolveXRobotsTagHeader(req.originalUrl);
  if (directive !== null) {
    res.setHeader('X-Robots-Tag', directive);
  }
}

function resolveCacheMissRenderDecision(req: Request, warmupRequest: boolean): CacheMissRenderDecision {
  if (
    (req.method === 'GET' || req.method === 'HEAD')
    && acceptsHtml(req)
    && (isPublicSharedUserRankingSsrRoute(getPathOnly(req.originalUrl))
      || isPublicSharedVisitRecapSsrRoute(getPathOnly(req.originalUrl))
      || isPublicSharedYearRecapSsrRoute(getPathOnly(req.originalUrl))
      || isPublicSharedPassportProfileSsrRoute(getPathOnly(req.originalUrl))
      || isPublicSharedProfileComparisonSsrRoute(getPathOnly(req.originalUrl)))
  ) {
    return {
      shouldRender: true,
      fallbackStatus: warmupRequest ? 'CSR-WARMUP-SKIPPED' : 'CSR-CACHE-MISS-FALLBACK'
    };
  }

  if (!isCacheablePageRequest(req)) {
    return {
      shouldRender: false,
      fallbackStatus: warmupRequest ? 'CSR-WARMUP-SKIPPED' : 'CSR-CACHE-MISS-FALLBACK'
    };
  }

  const robotFamily: RobotFamily | null = detectRobotFamily(req);
  if (!shouldAllowRobotCacheMissSsrRender(robotFamily)) {
    return {
      shouldRender: false,
      fallbackStatus: 'SSR-BOT-CACHE-ONLY-MISS'
    };
  }

  if (warmupRequest) {
    return {
      shouldRender: true,
      fallbackStatus: 'CSR-WARMUP-SKIPPED'
    };
  }

  if (renderOnCacheMiss) {
    return {
      shouldRender: true,
      fallbackStatus: 'CSR-CACHE-MISS-FALLBACK'
    };
  }

  return {
    shouldRender: renderCriticalRoutesOnCacheMiss && isCriticalPublicSsrRoute(req.originalUrl),
    fallbackStatus: 'CSR-CACHE-MISS-FALLBACK'
  };
}

function serveCsrFallbackPage(req: Request, res: Response, csrIndexHtmlPath: string | null, mode: SsrPageResponseStatus): void {
  const statusCode: number = resolveSsrRouteStatusCode(req.originalUrl);
  const robotFamily: RobotFamily | null = detectRobotFamily(req);
  if (shouldReturnBotSsrUnavailable(robotFamily !== null, statusCode, shouldApplyNoindexFollowHeader(req.originalUrl))) {
    const unavailableStatus: SsrPageResponseStatus = mode === 'SSR-BOT-CACHE-ONLY-MISS' ? mode : 'SSR-BOT-UNAVAILABLE';
    serveBotSsrUnavailable(req, res, robotFamily, unavailableStatus);
    return;
  }

  if (statusCode !== 200) {
    res.status(statusCode);
  }

  csrFallbackCount += 1;
  const fallbackStatus: SsrPageResponseStatus = mode === 'SSR-BOT-CACHE-ONLY-MISS' && statusCode !== 200 ? 'CSR-CACHE-MISS-FALLBACK' : mode;
  recordPageResponse(req, fallbackStatus, buildPageCacheKey(req));
  if (csrFallbackLogSampleRate > 0 && csrFallbackCount % csrFallbackLogSampleRate === 0) {
    console.warn(`SSR CSR fallback sample: count=${csrFallbackCount}, mode=${mode}, url=${sanitizePublicTripInvitationUrl(req.originalUrl)}`);
  }

  res.setHeader('X-AmusementPark-SSR-Fallback', mode);
  res.setHeader('X-AmusementPark-Build-Version', currentBuildVersion);
  res.setHeader(
    'Cache-Control',
    resolveTripInvitationCsrCacheControl(getPathOnly(req.originalUrl), csrFallbackCacheControl),
  );
  sendPreparedHtmlResponse(req, res, readCsrShellHtml(csrIndexHtmlPath), {
    allowRobotNoJsOptimization: false,
    responseMode: 'CSR_FALLBACK'
  });
}

function serveBotSsrUnavailable(req: Request, res: Response, robotFamily: string | null, status: SsrPageResponseStatus): void {
  recordPageResponse(req, status, buildPageCacheKey(req));
  technicalStatsCounters.robotSsrUnavailableResponses += 1;
  if (status === 'SSR-BOT-CACHE-ONLY-MISS') {
    technicalStatsCounters.robotCacheOnlyMissResponses += 1;
    res.setHeader('X-AmusementPark-Robot-Policy', 'cache-only');
  }

  res.setHeader('Retry-After', '60');
  res.setHeader('X-AmusementPark-SSR-Mode', status);
  res.setHeader('X-AmusementPark-Build-Version', currentBuildVersion);
  res.setHeader('X-AmusementPark-Seo-Ready', 'false');
  res.setHeader('X-AmusementPark-Seo-Ready-Reason', 'ssr-unavailable');
  res.setHeader('X-AmusementPark-Robot-Html', 'blocked-ssr-unavailable');
  res.setHeader('Cache-Control', 'no-store');
  if (robotFamily !== null) {
    incrementCount(robotFamilySsrUnavailableCounts, robotFamily);
    res.setHeader('X-AmusementPark-Robot-Family', robotFamily);
    appendVaryHeader(res, 'User-Agent');
  }

  res.status(503).type('text/plain').send('SSR temporarily unavailable');
}

function prepareHtmlForResponse(req: Request, res: Response, html: string, options: HtmlResponsePreparationOptions): string {
  const robotFamily: RobotFamily | null = detectRobotFamily(req);
  const preparationResult: RobotHtmlPreparationResult = prepareFacebookHtmlResponse(
    html,
    req.originalUrl,
    getPublicRequestUrl(req),
    facebookAppId,
    {
      allowRobotNoJsOptimization: options.allowRobotNoJsOptimization,
      robotNoJsHtmlEnabled,
      isRobotRequest: shouldServeRobotOptimizedNoJsHtml(robotFamily)
    },
  );

  res.setHeader('X-AmusementPark-SSR-Mode', options.responseMode);
  res.setHeader('X-AmusementPark-Build-Version', currentBuildVersion);
  res.setHeader('X-AmusementPark-Seo-Ready', preparationResult.seoReady.isReady ? 'true' : 'false');
  res.setHeader('X-AmusementPark-Seo-Ready-Reason', preparationResult.seoReady.reason);
  recordHtmlPreparationStats(robotFamily, preparationResult);

  if (robotFamily !== null) {
    res.setHeader('X-AmusementPark-Robot-Family', robotFamily);
    appendVaryHeader(res, 'User-Agent');

    if (preparationResult.robotHtmlStatus !== null) {
      res.setHeader('X-AmusementPark-Robot-Html', preparationResult.robotHtmlStatus);
    }
  }

  if (preparationResult.robotHtmlStatus === 'no-js') {
    res.setHeader('X-AmusementPark-Robot-Html-Scripts-Removed', preparationResult.removedScriptCount.toString());
    res.setHeader('X-AmusementPark-Robot-Html-Links-Removed', preparationResult.removedScriptLikeLinkCount.toString());
  }

  const robotsResponse = prepareSsrRobotsResponse(
    preparationResult.html, req.originalUrl, res.statusCode, options.responseMode === 'CSR_FALLBACK'
  );
  if (robotsResponse.directive !== null) {
    res.setHeader('X-Robots-Tag', robotsResponse.directive);
  }
  return robotsResponse.html;
}

function sendPreparedHtmlResponse(req: Request, res: Response, html: string, options: HtmlResponsePreparationOptions): void {
  const preparedHtml: string = prepareHtmlForResponse(req, res, html, options);
  const scriptNonceResponse = cspEnabled ? prepareHtmlScriptNonceResponse(preparedHtml) : null;
  if (scriptNonceResponse !== null) {
    const cspHeaderName: string = cspReportOnly ? 'Content-Security-Policy-Report-Only' : 'Content-Security-Policy';
    res.setHeader(cspHeaderName, buildContentSecurityPolicy({
      allowLocalSources: allowLocalCspSources,
      reportUri: process.env['SSR_CSP_REPORT_URI'] ?? '/api/security/csp-report',
      scriptNonce: scriptNonceResponse.nonce
    }));
    // The internal page cache keeps the placeholder; delivery nonces must never enter a shared HTTP cache.
    res.setHeader('Cache-Control', 'private, no-store, max-age=0');
    writeSsrHtmlResponse(req.method, res, scriptNonceResponse.html);
    return;
  }
  writeSsrHtmlResponse(req.method, res, preparedHtml);
}

function recordHtmlPreparationStats(robotFamily: string | null, preparationResult: RobotHtmlPreparationResult): void {
  if (preparationResult.seoReady.isReady) {
    technicalStatsCounters.seoReadyHtmlResponses += 1;
  } else {
    technicalStatsCounters.seoNotReadyHtmlResponses += 1;
  }

  if (robotFamily === null) {
    return;
  }

  if (preparationResult.seoReady.isReady) {
    technicalStatsCounters.robotSeoReadyHtmlResponses += 1;
    incrementCount(robotFamilySeoReadyCounts, robotFamily);
  } else {
    technicalStatsCounters.robotSeoNotReadyHtmlResponses += 1;
    incrementCount(robotFamilySeoNotReadyCounts, robotFamily);
  }

  switch (preparationResult.robotHtmlStatus) {
    case 'no-js':
      technicalStatsCounters.robotNoJsHtmlResponses += 1;
      incrementCount(robotFamilyNoJsCounts, robotFamily);
      break;
    case 'blocked-not-seo-ready':
      technicalStatsCounters.robotHtmlBlockedNotSeoReady += 1;
      incrementCount(robotFamilyBlockedNotSeoReadyCounts, robotFamily);
      break;
    case 'not-allowed':
      technicalStatsCounters.robotHtmlNotAllowed += 1;
      incrementCount(robotFamilyHtmlNotAllowedCounts, robotFamily);
      break;
    default:
      break;
  }
}

function appendVaryHeader(res: Response, value: string): void {
  const currentHeader = res.getHeader('Vary');
  const headerValues = Array.isArray(currentHeader)
    ? currentHeader
    : typeof currentHeader === 'string'
      ? [currentHeader]
      : [];
  const currentValues: string[] = [];
  for (const headerValue of headerValues) {
    currentValues.push(...headerValue.split(','));
  }

  const normalizedValues = currentValues
    .map((entry: string): string => entry.trim())
    .filter((entry: string): boolean => entry.length > 0);

  if (normalizedValues.some((entry: string): boolean => entry === '*' || entry.toLowerCase() === value.toLowerCase())) {
    return;
  }

  normalizedValues.push(value);
  res.setHeader('Vary', normalizedValues.join(', '));
}

function recordPageResponse(req: Request, status: SsrPageResponseStatus, cacheKey: string | null): void {
  technicalStatsCounters.pageResponses += 1;
  incrementCount(pageResponseStatusCounts, status);

  if (cacheKey !== null) {
    technicalStatsCounters.cacheablePageResponses += 1;
  }

  const isCacheHit = isCacheHitStatus(status);
  if (isCacheHit) {
    technicalStatsCounters.cacheHitResponses += 1;
  }

  const robotFamily = detectRobotFamily(req);
  if (robotFamily === null) {
    return;
  }

  technicalStatsCounters.robotPageResponses += 1;
  incrementCount(robotFamilyCounts, robotFamily);

  if (isCacheHit) {
    technicalStatsCounters.robotCacheHitResponses += 1;
    incrementCount(robotFamilyCacheHitCounts, robotFamily);
  }
}

function isCacheHitStatus(status: SsrPageResponseStatus): boolean {
  return status === 'HIT'
    || status === 'STALE'
    || status === 'WARMUP-HIT'
    || status === 'WARMUP-STALE';
}

function detectRobotFamily(req: Request): RobotFamily | null {
  return detectRobotFamilyFromUserAgent(getHeaderValue(req, 'user-agent'));
}

function getHeaderValue(req: Request, headerName: string): string {
  const headerValue = req.headers[headerName.toLowerCase()];
  if (Array.isArray(headerValue)) {
    return headerValue.join(' ');
  }

  return headerValue ?? '';
}

function incrementCount<TValue>(map: Map<TValue, number>, key: TValue, count = 1): void {
  map.set(key, (map.get(key) ?? 0) + count);
}

function setStaticAssetResponseHeaders(res: Response, filePath: string): void {
  res.setHeader('X-AmusementPark-Build-Version', currentBuildVersion);
  res.setHeader('Cache-Control', isImmutableStaticAsset(filePath) ? immutableBuildAssetCacheControl : revalidatedStaticAssetCacheControl);
}

function isImmutableStaticAsset(filePath: string): boolean {
  return isImmutableBuildAsset(filePath) || isLocalFontAsset(filePath);
}

function isImmutableBuildAsset(filePath: string): boolean {
  const normalizedPath: string = filePath.replace(/\\/g, '/');
  const fileName: string = normalizedPath.split('/').pop() ?? '';

  return /\.(?:js|mjs|css)$/i.test(fileName) && /-[a-z0-9]{8,}\.(?:js|mjs|css)$/i.test(fileName);
}

function isLocalFontAsset(filePath: string): boolean {
  const normalizedPath: string = filePath.replace(/\\/g, '/');

  return /\/assets\/fonts\/.+\.(?:ttf|woff2?)$/i.test(normalizedPath);
}

function readCsrShellHtml(csrIndexHtmlPath: string | null): string {
  if (cachedCsrShellHtml !== null) {
    return cachedCsrShellHtml;
  }

  if (csrIndexHtmlPath !== null && existsSync(csrIndexHtmlPath)) {
    cachedCsrShellHtml = readFileSync(csrIndexHtmlPath, 'utf8');
    return cachedCsrShellHtml;
  }

  cachedCsrShellHtml = '<!doctype html><html lang="en"><head><meta charset="utf-8"><title>Amusement Park</title><meta name="viewport" content="width=device-width, initial-scale=1"></head><body><app-root></app-root><script>location.reload()</script></body></html>';
  console.error('CSR shell index.html was not found. Served emergency minimal shell.');
  return cachedCsrShellHtml;
}

function resolveBrowserDistFolder(serverDistFolder: string): string {
  return resolveFirstExistingDirectory([
    process.env['SSR_BROWSER_DIST_FOLDER'] ?? '',
    resolve(serverDistFolder, '../browser'),
    resolve(serverDistFolder, '..'),
    resolve(process.cwd(), 'dist/amusement-park/browser'),
    resolve(process.cwd(), 'dist/amusement-park')
  ], 'browser dist folder');
}

function resolveIndexServerHtml(serverDistFolder: string, browserDistFolder: string): string {
  return resolveFirstExistingFile([
    process.env['SSR_INDEX_SERVER_HTML'] ?? '',
    join(serverDistFolder, 'index.server.html'),
    join(browserDistFolder, 'index.server.html'),
    join(browserDistFolder, 'index.html')
  ], 'SSR index document') ?? join(serverDistFolder, 'index.server.html');
}

function resolveCsrIndexHtml(serverDistFolder: string, browserDistFolder: string): string | null {
  return resolveFirstExistingFile([
    process.env['SSR_CSR_INDEX_HTML'] ?? '',
    join(browserDistFolder, 'index.html'),
    join(browserDistFolder, 'index.csr.html'),
    join(browserDistFolder, 'index.original.html'),
    join(serverDistFolder, '../browser/index.html'),
    join(serverDistFolder, '../index.html')
  ], 'CSR index document');
}

function resolveFirstExistingDirectory(candidates: string[], label: string): string {
  const existingPath: string | undefined = candidates.find((candidate: string): boolean => candidate.length > 0 && existsSync(candidate) && statSync(candidate).isDirectory());
  if (existingPath) {
    console.log(`Resolved ${label}: ${existingPath}`);
    return existingPath;
  }

  const fallbackPath: string = candidates.find((candidate: string): boolean => candidate.length > 0) ?? process.cwd();
  console.error(`Unable to resolve ${label}. Falling back to ${fallbackPath}. Candidates: ${candidates.filter((candidate: string): boolean => candidate.length > 0).join('; ')}`);
  return fallbackPath;
}

function resolveFirstExistingFile(candidates: string[], label: string): string | null {
  const existingPath: string | undefined = candidates.find((candidate: string): boolean => candidate.length > 0 && existsSync(candidate) && statSync(candidate).isFile());
  if (existingPath) {
    console.log(`Resolved ${label}: ${existingPath}`);
    return existingPath;
  }

  console.error(`Unable to resolve ${label}. Candidates: ${candidates.filter((candidate: string): boolean => candidate.length > 0).join('; ')}`);
  return null;
}

function buildPageCacheKey(req: Request): string | null {
  if (pageCacheTtlSeconds <= 0 || pageCacheMaxEntries <= 0) {
    return null;
  }

  if (!isCacheablePageRequest(req)) {
    return null;
  }

  const host = getForwardedValue(req, 'x-forwarded-host') ?? req.headers.host ?? 'localhost';
  const protocol = getForwardedValue(req, 'x-forwarded-proto') ?? req.protocol;
  const cacheUrl: string = normalizeFacebookImageOverrideCacheUrl(req.originalUrl);
  const baseKey = `${protocol}://${host}${cacheUrl}`;
  // The SSR HTML differs by cookie-consent state (the consent banner is
  // rendered only until the visitor has decided) and by stored theme (the
  // theme switcher is seeded from the theme cookie): both decisions are
  // seeded from cookies through the REQUEST provider below. Keep each
  // variant in its own cache entry; the fragment suffix keeps every
  // pathname/search based cache-key consumer unchanged.
  const variants: string[] = [];
  if (hasStoredConsentDecision(req)) {
    variants.push('consent=decided');
  }

  const storedTheme: string | null = readStoredTheme(req);
  if (storedTheme) {
    variants.push(`theme=${storedTheme}`);
  }

  // Since the global switch (lot 9 of the "fun" redesign), the new
  // design is the default: requests without a design cookie render it
  // and cache it under the plain key. Both explicit design cookies keep
  // their own suffixed entries:
  // - the owner's legacy fallback (amusementpark_design=v1, set only
  //   through the secret deactivation link below), so the fallback
  //   never reads or writes a public entry;
  // - the owner's explicit v2 cookie (set through the activation
  //   link): its rendering is identical to the default, but the
  //   owner-only preview marker is rendered server-side from that
  //   cookie, so an explicit session must never share an entry with
  //   the public — the marker would leak into public HTML, or be lost
  //   from the owner's own pages (Codex finding on the lot 9 PR).
  const storedDesign: string | null = readStoredDesign(req);
  if (storedDesign) {
    variants.push(`design=${storedDesign}`);
  }

  return variants.length > 0 ? `${baseKey}#${variants.join('&')}` : baseKey;
}

const consentCookiePrefix = 'amusementpark_cookie_consent=';
const themeCookiePrefix = 'amusementpark_theme=';
const designCookiePrefix = 'amusementpark_design=';

function readCookieValue(req: Request, prefix: string): string | null {
  const cookieHeader: string | undefined = req.headers.cookie;
  if (!cookieHeader) {
    return null;
  }

  const rawCookie: string | undefined = cookieHeader
    .split(';')
    .map((cookie: string): string => cookie.trim())
    .find((cookie: string): boolean => cookie.startsWith(prefix));
  if (!rawCookie) {
    return null;
  }

  try {
    return decodeURIComponent(rawCookie.slice(prefix.length)).trim().toLowerCase();
  } catch {
    return null;
  }
}

function hasStoredConsentDecision(req: Request): boolean {
  const decision: string | null = readCookieValue(req, consentCookiePrefix);
  return decision === 'accepted' || decision === 'refused';
}

function readStoredTheme(req: Request): string | null {
  const theme: string | null = readCookieValue(req, themeCookiePrefix);
  return theme === 'light' || theme === 'dark' ? theme : null;
}

function readStoredDesign(req: Request): string | null {
  const design: string | null = readCookieValue(req, designCookiePrefix);
  return design === 'v1' || design === 'v2' ? design : null;
}

function buildSsrFetchRequest(req: Request, url: string): globalThis.Request {
  const headers = new Headers();
  const cookieHeader: string | undefined = req.headers.cookie;
  if (cookieHeader) {
    headers.set('cookie', cookieHeader);
  }

  return new globalThis.Request(url, { headers });
}

function isCacheablePageRequest(req: Request): boolean {
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    return false;
  }

  if (req.headers.authorization) {
    return false;
  }

  if (!pageCacheAllowAuthenticatedPublicHtml && containsAuthenticationCookie(req)) {
    return false;
  }

  if (!isPublicSsrCacheRoute(req.originalUrl)) {
    return false;
  }

  return acceptsHtml(req);
}

function acceptsHtml(req: Request): boolean {
  const acceptHeader = req.headers.accept ?? '';
  if (Array.isArray(acceptHeader)) {
    return acceptHeader.some((value: string) => value.includes('text/html') || value.includes('*/*'));
  }

  return acceptHeader.length === 0 || acceptHeader.includes('text/html') || acceptHeader.includes('*/*');
}

function isPublicSsrCacheRoute(url: string): boolean {
  const path = getPathOnly(url);

  return isPublicStaticSsrRoute(path)
    || isPublicParkDetailRoute(path)
    || isPublicParkImagesRoute(path)
    || isPublicParkHistoryRoute(path)
    || isPublicParkHistoryArticleRoute(path)
    || isPublicParkVideosRoute(path)
    || isPublicParkVideoDetailRoute(path)
    || isPublicParkMapRoute(path)
    || isPublicParkWeatherRoute(path)
    || isPublicParkOpeningHoursRoute(path)
    || isPublicPricingSsrRoute(path)
    || isPublicParkZonesRoute(path)
    || isPublicParkZoneDetailRoute(path)
    || isPublicParkItemsRoute(path)
    || isPublicParkItemDetailRoute(path)
    || isPublicParkItemImagesRoute(path)
    || isPublicParkItemHistoryRoute(path)
    || isPublicParkItemHistoryArticleRoute(path)
    || isPublicParkItemVideosRoute(path)
    || isPublicParkItemVideoDetailRoute(path)
    || isPublicCommentSsrRoute(path)
    || isPublicStandaloneAttractionHistoryRoute(path)
    || isPublicStandaloneAttractionArticleRoute(path)
    || isPublicStandaloneAttractionRoute(path)
    || isPublicReferenceRoute(path);
}

function isCriticalPublicSsrRoute(url: string): boolean {
  const path = getPathOnly(url);
  const hasBlockingQuery: boolean = hasQueryString(url) && !hasOnlyFacebookImageOverrideQuery(url);

  return isPublicStaticSsrRoute(path)
    || isPublicParkDetailRoute(path)
    || (isPublicParkImagesRoute(path) && !hasBlockingQuery)
    || (isPublicParkHistoryRoute(path) && !hasBlockingQuery)
    || isPublicParkHistoryArticleRoute(path)
    || (isPublicParkVideosRoute(path) && !hasBlockingQuery)
    || isPublicParkVideoDetailRoute(path)
    || isPublicParkMapRoute(path)
    || (isPublicParkWeatherRoute(path) && !hasBlockingQuery)
    || (isPublicParkOpeningHoursRoute(path) && !hasBlockingQuery)
    || isCriticalPublicPricingSsrRoute(path, hasBlockingQuery)
    || isPublicParkZonesRoute(path)
    || isPublicParkZoneDetailRoute(path)
    || (isPublicParkItemsRoute(path) && !hasBlockingQuery)
    || isPublicParkItemDetailRoute(path)
    || (isPublicParkItemImagesRoute(path) && !hasBlockingQuery)
    || (isPublicParkItemHistoryRoute(path) && !hasBlockingQuery)
    || isPublicParkItemHistoryArticleRoute(path)
    || (isPublicParkItemVideosRoute(path) && !hasBlockingQuery)
    || isPublicParkItemVideoDetailRoute(path)
    || isPublicCommentSsrRoute(path)
    || (isPublicStandaloneAttractionHistoryRoute(path) && !hasBlockingQuery)
    || isPublicStandaloneAttractionArticleRoute(path)
    || isPublicStandaloneAttractionRoute(path)
    || isPublicReferenceRoute(path);
}

function isPublicStaticSsrRoute(path: string): boolean {
  return /^\/?$/i.test(path)
    || /^\/[a-z]{2}\/?$/i.test(path)
    || /^\/[a-z]{2}\/home\/?$/i.test(path)
    || /^\/[a-z]{2}\/parks\/?$/i.test(path)
    || /^\/[a-z]{2}\/sitemap\/?$/i.test(path)
    || /^\/[a-z]{2}\/rankings\/?$/i.test(path)
    || isPublicRatingMethodologySsrRoute(path)
    || /^\/[a-z]{2}\/manufacturers\/?$/i.test(path)
    || /^\/[a-z]{2}\/technical(?:\/[^/]+)?\/?$/i.test(path)
    || /^\/[a-z]{2}\/about\/?$/i.test(path)
    || /^\/[a-z]{2}\/contact\/?$/i.test(path)
    || /^\/[a-z]{2}\/versions\/?$/i.test(path)
    || /^\/[a-z]{2}\/privacy\/?$/i.test(path);
}

function isPublicParkDetailRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/?$/i.test(path);
}

function isPublicStandaloneAttractionRoute(path: string): boolean {
  return /^\/[a-z]{2}\/attraction\/[^/]+\/[^/]+\/?$/i.test(path);
}

function isPublicStandaloneAttractionHistoryRoute(path: string): boolean {
  return /^\/[a-z]{2}\/attraction\/[^/]+\/[^/]+\/history(?:\/page\/[^/]+)?\/?$/i.test(path);
}

function isPublicParkImagesRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/images\/?$/i.test(path);
}

function isPublicParkHistoryRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/history\/?$/i.test(path);
}

function isPublicParkHistoryArticleRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/history\/[^/]+\/[^/]+\/?$/i.test(path);
}

function isPublicParkVideosRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/videos\/?$/i.test(path);
}

function isPublicParkVideoDetailRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/(?:videos\/[^/]+\/[^/]+|video\/(?:s\/)?[^/]+\/[^/]+)\/?$/i.test(path);
}

function isPublicParkMapRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/map\/?$/i.test(path);
}

function isPublicParkWeatherRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/weather\/?$/i.test(path);
}

function isPublicParkOpeningHoursRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/opening-hours\/?$/i.test(path);
}

function isPublicParkZonesRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/zones\/?$/i.test(path);
}

function isPublicParkZoneDetailRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/zone\/[^/]+\/[^/]+\/?$/i.test(path);
}

function isPublicParkItemsRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/items\/?$/i.test(path);
}

function isPublicParkItemDetailRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/item\/[^/]+\/[^/]+\/?$/i.test(path);
}

function isPublicParkItemImagesRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/item\/[^/]+\/[^/]+\/images\/?$/i.test(path);
}

function isPublicParkItemHistoryRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/item\/[^/]+\/[^/]+\/history\/?$/i.test(path);
}

function isPublicParkItemHistoryArticleRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/item\/[^/]+\/[^/]+\/history\/[^/]+\/[^/]+\/?$/i.test(path);
}

function isPublicParkItemVideosRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/item\/[^/]+\/[^/]+\/videos\/?$/i.test(path);
}

function isPublicParkItemVideoDetailRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park\/[^/]+\/[^/]+\/item\/[^/]+\/[^/]+\/(?:videos\/[^/]+\/[^/]+|video\/(?:s\/)?[^/]+\/[^/]+)\/?$/i.test(path);
}

function isPublicReferenceRoute(path: string): boolean {
  return /^\/[a-z]{2}\/park-(?:operator|founder|manufacturer)\/[^/]+\/[^/]+\/?$/i.test(path);
}

function hasQueryString(url: string): boolean {
  return url.includes('?');
}

function isAssetLikeRequest(url: string): boolean {
  const path = getPathOnly(url);
  return /\.[a-z0-9][a-z0-9_-]*(?:\.[a-z0-9][a-z0-9_-]*)?$/i.test(path);
}

function getPathOnly(url: string): string {
  const queryIndex = url.indexOf('?');
  const hashIndex = url.indexOf('#');
  if (queryIndex < 0 && hashIndex < 0) {
    return url;
  }

  if (queryIndex < 0) {
    return url.slice(0, hashIndex);
  }

  if (hashIndex < 0) {
    return url.slice(0, queryIndex);
  }

  return url.slice(0, Math.min(queryIndex, hashIndex));
}

function logSampledAssetMiss(url: string): void {
  assetMissCount += 1;
  if (assetMissLogSampleRate > 0 && assetMissCount % assetMissLogSampleRate === 0) {
    console.warn(`Static asset miss bypassed SSR: count=${assetMissCount}, url=${url}`);
  }
}

function getCachedPage(cacheKey: string): PageCacheEntry | null {
  const memoryEntry = pageCache.get(cacheKey);

  if (memoryEntry) {
    if (!pageCacheGenerationTracker.isStoredEntryCurrent(cacheKey, memoryEntry.ratingRankingGeneration)) {
      pageCache.delete(cacheKey);
      removeDiskPageCacheFile(getDiskPageCacheFilePath(cacheKey));
      return null;
    }

    if (isUsablePageCacheEntry(memoryEntry)) {
      const activeInvalidationRequest = findActiveTargetedInvalidationRequest(cacheKey);
      return activeInvalidationRequest === null
        ? memoryEntry
        : applyActiveTargetedInvalidationToPageCacheEntry(cacheKey, memoryEntry, activeInvalidationRequest);
    }

    pageCache.delete(cacheKey);
  }

  return getDiskCachedPage(cacheKey);
}

function setCachedPage(
  cacheKey: string,
  statusCode: number,
  html: string,
  generationAtRenderStart: SsrPageCacheGenerationStamp
): boolean {
  if (!pageCacheGenerationTracker.canStore(cacheKey, generationAtRenderStart)) {
    return false;
  }

  const htmlCacheDecision = shouldCacheSsrRenderedHtml(html);
  if (!htmlCacheDecision.canCache) {
    console.warn(`SSR page cache skipped: seoReady=${htmlCacheDecision.reason}, bodyTextLength=${htmlCacheDecision.bodyTextLength}, key=${cacheKey}`);
    return false;
  }

  const htmlByteLength: number = Buffer.byteLength(html, 'utf8');
  const maxHtmlBytes: number = resolvePageCacheMaxHtmlBytes(cacheKey);
  if (maxHtmlBytes > 0 && htmlByteLength > maxHtmlBytes) {
    console.warn(`SSR page cache skipped: htmlSize=${htmlByteLength}, max=${maxHtmlBytes}, key=${cacheKey}`);
    return false;
  }

  const nowMs: number = Date.now();
  const entry: PageCacheEntry = {
    buildVersion: currentBuildVersion,
    cacheKey,
    statusCode,
    html,
    seoReady: true,
    ratingRankingGeneration: generationAtRenderStart.ratingRankingPages ?? undefined,
    expiresAt: resolvePricingAwarePageCacheExpiration(
      cacheKey,
      nowMs,
      pageCacheTtlSeconds * 1000,
    )
  };

  pageCache.set(cacheKey, entry);
  setDiskCachedPage(cacheKey, entry);

  while (pageCache.size > pageCacheMaxEntries) {
    const oldestKey = pageCache.keys().next().value as string | undefined;
    if (!oldestKey) {
      break;
    }

    pageCache.delete(oldestKey);
  }

  return true;
}

function resolvePageCacheMaxHtmlBytes(cacheKey: string): number {
  if (pageCacheMaxHtmlBytes <= 0) {
    return 0;
  }

  if (isPublicHtmlSitemapPageCacheKey(cacheKey)) {
    return publicHtmlSitemapPageCacheMaxHtmlBytes;
  }

  return pageCacheMaxHtmlBytes;
}

function isPublicHtmlSitemapPageCacheKey(cacheKey: string): boolean {
  try {
    const cacheUrl = new URL(cacheKey);
    return /^\/[a-z]{2}\/sitemap\/?$/i.test(cacheUrl.pathname);
  } catch {
    return /^https?:\/\/[^/]+\/[a-z]{2}\/sitemap\/?$/i.test(cacheKey);
  }
}

function isUsablePageCacheEntry(entry: PageCacheEntry): boolean {
  const now = Date.now();
  return entry.buildVersion === currentBuildVersion
    && entry.seoReady === true
    && (entry.expiresAt > now || (entry.staleUntil ?? 0) > now);
}

function isStalePageCacheEntry(entry: PageCacheEntry): boolean {
  return entry.expiresAt <= Date.now() && (entry.staleUntil ?? 0) > Date.now();
}

function setPageCacheResponseHeaders(res: Response, cacheStatus: SsrPageResponseStatus): void {
  res.setHeader('X-AmusementPark-SSR-Cache', cacheStatus);
  res.setHeader('X-AmusementPark-Build-Version', currentBuildVersion);
  res.setHeader('Cache-Control', pageCacheBrowserCacheControl);
}

function getDiskCachedPage(cacheKey: string): PageCacheEntry | null {
  if (!diskPageCacheEnabled || pageCacheTtlSeconds <= 0 || diskPageCacheMaxBytes <= 0) {
    return null;
  }

  const cacheFilePath = getDiskPageCacheFilePath(cacheKey);

  try {
    if (!existsSync(cacheFilePath)) {
      return null;
    }

    const parsedEntry = readDiskPageCacheJson(cacheFilePath, (): void => {
      removeDiskPageCacheFile(cacheFilePath);
    }) as PageCacheEntry;

    if (!isUsablePageCacheEntry(parsedEntry)
      || typeof parsedEntry.html !== 'string'
      || !pageCacheGenerationTracker.isStoredEntryCurrent(cacheKey, parsedEntry.ratingRankingGeneration)) {
      removeDiskPageCacheFile(cacheFilePath);
      return null;
    }

    const activeInvalidationRequest = findActiveTargetedInvalidationRequest(cacheKey);
    if (activeInvalidationRequest !== null) {
      return applyActiveTargetedInvalidationToPageCacheEntry(cacheKey, parsedEntry, activeInvalidationRequest);
    }

    pageCache.set(cacheKey, parsedEntry);
    return parsedEntry;
  } catch (error: unknown) {
    console.warn(`SSR disk cache read failed for ${cacheFilePath}`, error);
    return null;
  }
}

function setDiskCachedPage(cacheKey: string, entry: PageCacheEntry): void {
  if (!diskPageCacheEnabled || diskPageCacheMaxBytes <= 0) {
    return;
  }

  try {
    mkdirSync(diskPageCacheDirectory, { recursive: true });
    const cacheFilePath = getDiskPageCacheFilePath(cacheKey);
    const previousSize = existsSync(cacheFilePath) ? statSync(cacheFilePath).size : null;
    const serializedEntry = JSON.stringify(entry);
    writeFileSync(cacheFilePath, serializedEntry, 'utf8');
    const nextSize = Buffer.byteLength(serializedEntry, 'utf8');
    addDiskPageCacheMeasurementDelta(previousSize === null ? 1 : 0, nextSize - (previousSize ?? 0));
    diskPageCacheWriteCount += 1;
    if (diskPageCacheWriteCount % diskPageCacheBudgetCheckEveryWrites === 0) {
      enforceDiskPageCacheBudget();
    }
  } catch (error: unknown) {
    console.warn('SSR disk cache write failed', error);
  }
}

function getDiskPageCacheFilePath(cacheKey: string): string {
  const hash: string = createHash('sha256').update(cacheKey).digest('hex');
  return join(diskPageCacheDirectory, `${hash}.json`);
}

function enforceDiskPageCacheBudget(): void {
  if (!diskPageCacheEnabled || diskPageCacheMaxBytes <= 0 || !existsSync(diskPageCacheDirectory)) {
    return;
  }

  const files = readdirSync(diskPageCacheDirectory)
    .filter((fileName: string) => fileName.endsWith('.json'))
    .map((fileName: string) => {
      const filePath: string = join(diskPageCacheDirectory, fileName);
      const stats = statSync(filePath);
      return { filePath, size: stats.size, mtimeMs: stats.mtimeMs };
    })
    .sort((left, right) => left.mtimeMs - right.mtimeMs);

  let totalBytes: number = files.reduce((sum: number, file) => sum + file.size, 0);
  let totalEntries: number = files.length;

  for (const file of files) {
    if (totalBytes <= diskPageCacheMaxBytes) {
      break;
    }

    try {
      unlinkSync(file.filePath);
      totalBytes -= file.size;
      totalEntries = Math.max(0, totalEntries - 1);
    } catch {
      // Best effort cleanup only.
    }
  }

  rememberDiskPageCacheMeasurement(totalEntries, totalBytes);
}

function clearAllSsrCaches(): CacheInvalidationResult {
  pageCacheGenerationTracker.invalidateAll();

  const pageMemoryEntries: number = pageCache.size;
  const seoDocumentEntries: number = seoDocumentCache.size;

  pageCache.clear();
  seoDocumentCache.clear();
  const pageDiskEntries = clearDiskPageCache();

  return {
    cleared: pageMemoryEntries + seoDocumentEntries + pageDiskEntries,
    pageMemoryEntries,
    pageDiskEntries,
    seoDocumentEntries,
    stalePageEntries: 0,
    queuedRefreshes: 0,
    all: true
  };
}

async function clearTargetedSsrCaches(request: NormalizedCacheInvalidationRequest): Promise<CacheInvalidationResult> {
  invalidatePageGroupGenerations(request);

  const matchedCacheKeys = new Set<string>();
  const pageMemoryEntries = clearMatchingMemoryPageCache(request, matchedCacheKeys);
  const seoDocumentEntries = request.includeSeoDocuments ? seoDocumentCache.size : 0;

  if (request.includeSeoDocuments) {
    seoDocumentCache.clear();
  }

  const pageDiskEntries = await clearMatchingDiskPageCache(request, matchedCacheKeys);

  const stalePageEntries = request.allowStale && stalePageCacheSeconds > 0 ? pageMemoryEntries + pageDiskEntries : 0;
  const queuedRefreshes = request.allowStale && request.refresh
    ? enqueueTargetedRefreshes(Array.from(matchedCacheKeys))
    : 0;

  return {
    cleared: pageMemoryEntries + pageDiskEntries + seoDocumentEntries,
    pageMemoryEntries,
    pageDiskEntries,
    seoDocumentEntries,
    stalePageEntries,
    queuedRefreshes,
    all: false
  };
}

function clearRatingRankingSsrCaches(request: NormalizedCacheInvalidationRequest): CacheInvalidationResult {
  pageCacheGenerationTracker.invalidateRatingRankingPages();
  const matchedCacheKeys = new Set<string>();
  const pageMemoryEntries = clearMatchingMemoryPageCache(request, matchedCacheKeys);

  return {
    cleared: pageMemoryEntries,
    pageMemoryEntries,
    pageDiskEntries: 0,
    seoDocumentEntries: 0,
    stalePageEntries: 0,
    queuedRefreshes: 0,
    all: false
  };
}

function isRatingRankingGenerationOnlyRequest(request: NormalizedCacheInvalidationRequest): boolean {
  return request.pageGroups.length === 1
    && request.pageGroups[0] === RATING_RANKING_PAGE_GROUP
    && request.paths.length === 0
    && request.prefixes.length === 0
    && !request.includeSeoDocuments
    && !request.allowStale
    && !request.refresh;
}

function invalidatePageGroupGenerations(request: NormalizedCacheInvalidationRequest): void {
  if (request.pageGroups.includes(RATING_RANKING_PAGE_GROUP)) {
    pageCacheGenerationTracker.invalidateRatingRankingPages();
  }
}

async function clearImmediateTargetedSsrCaches(request: NormalizedCacheInvalidationRequest): Promise<CacheInvalidationResult> {
  immediateTargetedInvalidationRequests.push(request);

  try {
    return await clearTargetedSsrCaches(request);
  } finally {
    immediateTargetedInvalidationRequests = immediateTargetedInvalidationRequests.filter(
      (candidate: NormalizedCacheInvalidationRequest): boolean => candidate !== request
    );
  }
}

function enqueueTargetedSsrCacheInvalidation(request: NormalizedCacheInvalidationRequest): CacheInvalidationResult {
  pendingTargetedInvalidationRequest = pendingTargetedInvalidationRequest === null
    ? request
    : mergeTargetedInvalidationRequests(pendingTargetedInvalidationRequest, request);

  scheduleTargetedSsrCacheInvalidation();

  return {
    cleared: 0,
    pageMemoryEntries: 0,
    pageDiskEntries: 0,
    seoDocumentEntries: 0,
    stalePageEntries: 0,
    queuedRefreshes: 0,
    all: false,
    deferred: true
  };
}

function scheduleTargetedSsrCacheInvalidation(): void {
  if (pendingTargetedInvalidationTimer !== null || targetedInvalidationInProgress) {
    return;
  }

  pendingTargetedInvalidationTimer = setTimeout(processPendingTargetedSsrCacheInvalidation, targetedInvalidationDebounceMilliseconds);
}

function processPendingTargetedSsrCacheInvalidation(): void {
  pendingTargetedInvalidationTimer = null;

  if (targetedInvalidationInProgress || pendingTargetedInvalidationRequest === null) {
    return;
  }

  const request = pendingTargetedInvalidationRequest;
  pendingTargetedInvalidationRequest = null;
  targetedInvalidationInProgress = true;
  activeTargetedInvalidationRequest = request;

  void clearTargetedSsrCaches(request)
    .then((result: CacheInvalidationResult): void => {
      recordCacheInvalidationResult(result);
    })
    .catch((error: unknown): void => {
      console.warn('SSR targeted cache invalidation failed', error);
    })
    .finally((): void => {
      targetedInvalidationInProgress = false;
      activeTargetedInvalidationRequest = null;

      if (pendingTargetedInvalidationRequest !== null) {
        scheduleTargetedSsrCacheInvalidation();
      }
    });
}

function clearPendingTargetedSsrCacheInvalidation(): void {
  if (pendingTargetedInvalidationTimer !== null) {
    clearTimeout(pendingTargetedInvalidationTimer);
    pendingTargetedInvalidationTimer = null;
  }

  pendingTargetedInvalidationRequest = null;
}

function mergeTargetedInvalidationRequests(
  current: NormalizedCacheInvalidationRequest,
  next: NormalizedCacheInvalidationRequest
): NormalizedCacheInvalidationRequest {
  const allowStale = current.allowStale && next.allowStale;

  return {
    all: false,
    paths: mergeNormalizedStrings(current.paths, next.paths),
    prefixes: mergeNormalizedStrings(current.prefixes, next.prefixes),
    pageGroups: mergeNormalizedStrings(current.pageGroups, next.pageGroups),
    includeSeoDocuments: current.includeSeoDocuments || next.includeSeoDocuments,
    allowStale,
    refresh: allowStale && (current.refresh || next.refresh)
  };
}

function mergeNormalizedStrings(current: string[], next: string[]): string[] {
  return Array.from(new Set([...current, ...next]));
}

function recordCacheInvalidation(request: NormalizedCacheInvalidationRequest, result: CacheInvalidationResult): void {
  technicalStatsCounters.invalidationRequests += 1;
  recordCacheInvalidationResult(result);

  if (request.all) {
    technicalStatsCounters.invalidationAllRequests += 1;
  } else {
    technicalStatsCounters.invalidationTargetedRequests += 1;
  }
}

function recordCacheInvalidationResult(result: CacheInvalidationResult): void {
  technicalStatsCounters.invalidationClearedEntries += result.cleared;
  technicalStatsCounters.invalidationStaleEntries += result.stalePageEntries;
  technicalStatsCounters.invalidationQueuedRefreshes += result.queuedRefreshes;
  technicalStatsCounters.lastInvalidationUtc = new Date().toISOString();
}

function clearMatchingMemoryPageCache(request: NormalizedCacheInvalidationRequest, matchedCacheKeys: Set<string>): number {
  let affected = 0;

  for (const cacheKey of Array.from(pageCache.keys())) {
    if (!isPageCacheKeyMatched(cacheKey, request)) {
      continue;
    }

    const entry = pageCache.get(cacheKey);
    if (entry && request.allowStale && stalePageCacheSeconds > 0) {
      const staleEntry = markPageCacheEntryStale(cacheKey, entry);
      pageCache.set(cacheKey, staleEntry);
      setDiskCachedPage(cacheKey, staleEntry);
      matchedCacheKeys.add(cacheKey);
    } else {
      pageCache.delete(cacheKey);
    }

    affected += 1;
  }

  return affected;
}

function applyActiveTargetedInvalidationToPageCacheEntry(
  cacheKey: string,
  entry: PageCacheEntry,
  request: NormalizedCacheInvalidationRequest
): PageCacheEntry | null {
  if (request.allowStale && stalePageCacheSeconds > 0) {
    const staleEntry = markPageCacheEntryStale(cacheKey, entry);
    pageCache.set(cacheKey, staleEntry);
    setDiskCachedPage(cacheKey, staleEntry);
    return staleEntry;
  }

  pageCache.delete(cacheKey);
  removeDiskPageCacheFile(getDiskPageCacheFilePath(cacheKey));
  return null;
}

async function clearMatchingDiskPageCache(request: NormalizedCacheInvalidationRequest, matchedCacheKeys: Set<string>): Promise<number> {
  if (!diskPageCacheEnabled || !existsSync(diskPageCacheDirectory)) {
    return 0;
  }

  let affected = 0;
  let processed = 0;
  let fileNames: string[] = [];

  try {
    fileNames = readdirSync(diskPageCacheDirectory);
  } catch (error: unknown) {
    console.warn('SSR disk page cache targeted clear failed', error);
    return 0;
  }

  for (const fileName of fileNames) {
    if (!fileName.endsWith('.json')) {
      continue;
    }

    const filePath = join(diskPageCacheDirectory, fileName);

    try {
      const serializedEntry: string | null = await readMatchingDiskPageCacheEntry(
        filePath,
        (cacheKey: string): boolean => isPageCacheKeyMatched(cacheKey, request)
      );
      if (serializedEntry === null) {
        continue;
      }
      const parsedEntry = JSON.parse(serializedEntry) as PageCacheEntry;

      if (!parsedEntry.cacheKey || isPageCacheKeyMatched(parsedEntry.cacheKey, request)) {
        if (parsedEntry.cacheKey && request.allowStale && stalePageCacheSeconds > 0 && typeof parsedEntry.html === 'string') {
          const staleEntry = markPageCacheEntryStale(parsedEntry.cacheKey, parsedEntry);
          writeFileSync(filePath, JSON.stringify(staleEntry), 'utf8');
          matchedCacheKeys.add(parsedEntry.cacheKey);
        } else if (removeDiskPageCacheFile(filePath)) {
          if (parsedEntry.cacheKey) {
            pageCache.delete(parsedEntry.cacheKey);
          }
        }

        affected += 1;
      }
    } catch {
      if (removeDiskPageCacheFile(filePath)) {
        affected += 1;
      }
    } finally {
      processed += 1;
      if (processed % targetedInvalidationDiskBatchSize === 0) {
        await waitForTargetedInvalidationDiskYield();
      }
    }
  }

  return affected;
}

function findActiveTargetedInvalidationRequest(cacheKey: string): NormalizedCacheInvalidationRequest | null {
  let matchedRequest: NormalizedCacheInvalidationRequest | null = null;

  if (activeTargetedInvalidationRequest !== null && isPageCacheKeyMatched(cacheKey, activeTargetedInvalidationRequest)) {
    matchedRequest = activeTargetedInvalidationRequest;
  }

  for (const immediateInvalidationRequest of immediateTargetedInvalidationRequests) {
    if (isPageCacheKeyMatched(cacheKey, immediateInvalidationRequest)) {
      matchedRequest = immediateInvalidationRequest;
    }
  }

  if (pendingTargetedInvalidationRequest !== null && isPageCacheKeyMatched(cacheKey, pendingTargetedInvalidationRequest)) {
    if (matchedRequest === null || !pendingTargetedInvalidationRequest.allowStale) {
      matchedRequest = pendingTargetedInvalidationRequest;
    }
  }

  return matchedRequest;
}

function waitForTargetedInvalidationDiskYield(): Promise<void> {
  return new Promise((resolvePromise: () => void): void => {
    setTimeout(resolvePromise, targetedInvalidationDiskYieldMilliseconds);
  });
}

function removeDiskPageCacheFile(filePath: string): boolean {
  let fileSize: number | null = null;

  try {
    const fileStats = statSync(filePath);
    if (fileStats.isFile()) {
      fileSize = fileStats.size;
    }
  } catch {
    fileSize = null;
  }

  try {
    unlinkSync(filePath);
    addDiskPageCacheMeasurementDelta(fileSize === null ? 0 : -1, -(fileSize ?? 0));
    return true;
  } catch {
    return false;
  }
}

function clearDiskPageCache(): number {
  if (!diskPageCacheEnabled || !existsSync(diskPageCacheDirectory)) {
    return 0;
  }

  let removed: number = 0;

  try {
    for (const fileName of readdirSync(diskPageCacheDirectory)) {
      if (!fileName.endsWith('.json')) {
        continue;
      }

      if (removeDiskPageCacheFile(join(diskPageCacheDirectory, fileName))) {
        removed += 1;
      }
    }
  } catch (error: unknown) {
    console.warn('SSR disk page cache clear failed', error);
  }

  return removed;
}

function markPageCacheEntryStale(cacheKey: string, entry: PageCacheEntry): PageCacheEntry {
  const now = Date.now();
  return {
    ...entry,
    cacheKey,
    expiresAt: Math.min(entry.expiresAt, now),
    staleUntil: Math.max(entry.staleUntil ?? 0, now + stalePageCacheSeconds * 1000)
  };
}

function normalizeCacheInvalidationRequest(body: unknown): NormalizedCacheInvalidationRequest {
  const request: CacheInvalidationRequest = isObject(body) ? body as CacheInvalidationRequest : {};
  const paths = normalizeInvalidationPaths(request.paths);
  const prefixes = normalizeInvalidationPaths(request.prefixes);
  const pageGroups = normalizeInvalidationPageGroups(request.pageGroups);
  const includeSeoDocuments = request.includeSeoDocuments === true;
  const all = request.all === true
    || (paths.length === 0 && prefixes.length === 0 && pageGroups.length === 0 && !includeSeoDocuments);
  const allowStale = !all && pageGroups.length === 0 && request.allowStale !== false;
  const refresh = allowStale && targetedRefreshEnabled && request.refresh !== false;

  return {
    all,
    paths,
    prefixes,
    pageGroups,
    includeSeoDocuments: all || includeSeoDocuments,
    allowStale,
    refresh
  };
}

function enqueueTargetedRefreshes(cacheKeys: string[]): number {
  if (!targetedRefreshEnabled || targetedRefreshMaxUrls <= 0) {
    return 0;
  }

  let queued = 0;
  for (const cacheKey of cacheKeys) {
    if (queued >= targetedRefreshMaxUrls) {
      break;
    }

    if (!isCacheKeyRefreshable(cacheKey) || queuedTargetedRefreshKeys.has(cacheKey)) {
      continue;
    }

    queuedTargetedRefreshKeys.add(cacheKey);
    pendingTargetedRefreshQueue.push(cacheKey);
    queued += 1;
  }

  technicalStatsCounters.targetedRefreshQueued += queued;
  drainTargetedRefreshQueue();
  return queued;
}

function drainTargetedRefreshQueue(): void {
  while (activeTargetedRefreshCount < targetedRefreshConcurrency && pendingTargetedRefreshQueue.length > 0) {
    const cacheKey = pendingTargetedRefreshQueue.shift();
    if (!cacheKey) {
      continue;
    }

    activeTargetedRefreshCount += 1;
    void refreshTargetedCacheKey(cacheKey)
      .then(() => {
        technicalStatsCounters.targetedRefreshSucceeded += 1;
      })
      .catch((error: unknown) => {
        technicalStatsCounters.targetedRefreshFailed += 1;
        console.warn(`SSR targeted refresh failed: key=${cacheKey}`, error);
      })
      .finally(() => {
        activeTargetedRefreshCount -= 1;
        queuedTargetedRefreshKeys.delete(cacheKey);
        if (targetedRefreshDelayMilliseconds > 0) {
          setTimeout(drainTargetedRefreshQueue, targetedRefreshDelayMilliseconds);
        } else {
          drainTargetedRefreshQueue();
        }
      });
  }
}

function refreshTargetedCacheKey(cacheKey: string): Promise<void> {
  const originalUrl = new URL(cacheKey);
  const localPort = normalizeInteger(process.env['PORT'], 4000, 1, 65535);
  const refreshUrl = new URL(`${originalUrl.pathname}${originalUrl.search}`, `http://127.0.0.1:${localPort}`);
  const client = refreshUrl.protocol === 'https:' ? https : http;
  // A variant cache entry must be refreshed with the cookies that produced
  // it, otherwise the refresh would render the default variant and store it
  // under the wrong key.
  const refreshHeaders: Record<string, string> = {
    Accept: 'text/html,*/*',
    Host: originalUrl.host,
    'User-Agent': 'AmusementPark-SSR-TargetedRefresh/1.0',
    'X-Forwarded-Host': originalUrl.host,
    'X-Forwarded-Proto': originalUrl.protocol.replace(':', ''),
    'X-AmusementPark-SSR-Warmup': '1',
    'X-AmusementPark-SSR-Warmup-Refresh': '1'
  };
  const refreshCookies: string[] = [];
  if (originalUrl.hash.includes('consent=decided')) {
    refreshCookies.push('amusementpark_cookie_consent=accepted');
  }
  if (originalUrl.hash.includes('theme=light')) {
    refreshCookies.push('amusementpark_theme=light');
  } else if (originalUrl.hash.includes('theme=dark')) {
    refreshCookies.push('amusementpark_theme=dark');
  }
  if (originalUrl.hash.includes('design=v2')) {
    refreshCookies.push('amusementpark_design=v2');
  } else if (originalUrl.hash.includes('design=v1')) {
    refreshCookies.push('amusementpark_design=v1');
  }
  if (refreshCookies.length > 0) {
    refreshHeaders['Cookie'] = refreshCookies.join('; ');
  }

  return new Promise<void>((resolvePromise, rejectPromise) => {
    const request = client.request(refreshUrl, {
      method: 'GET',
      timeout: targetedRefreshTimeoutSeconds * 1000,
      headers: refreshHeaders
    }, (response) => {
      response.resume();
      response.on('end', () => {
        const statusCode = response.statusCode ?? 0;
        if (statusCode >= 200 && statusCode < 300) {
          resolvePromise();
          return;
        }

        rejectPromise(new Error(`HTTP ${statusCode}`));
      });
    });

    request.on('timeout', () => {
      request.destroy(new Error(`timeout after ${targetedRefreshTimeoutSeconds}s`));
    });
    request.on('error', rejectPromise);
    request.end();
  });
}

function isCacheKeyRefreshable(cacheKey: string): boolean {
  try {
    const parsed = new URL(cacheKey);
    return parsed.protocol === 'http:' || parsed.protocol === 'https:';
  } catch {
    return false;
  }
}

function normalizeInvalidationPaths(values: string[] | undefined): string[] {
  if (!Array.isArray(values)) {
    return [];
  }

  return Array.from(new Set(values
    .map((value: string): string | null => normalizeInvalidationPath(value))
    .filter((value: string | null): value is string => value !== null)));
}

function normalizeInvalidationPageGroups(values: string[] | undefined): string[] {
  if (!Array.isArray(values)) {
    return [];
  }

  return values.includes(RATING_RANKING_PAGE_GROUP) ? [RATING_RANKING_PAGE_GROUP] : [];
}

function normalizeInvalidationPath(value: string): string | null {
  if (typeof value !== 'string' || value.trim().length === 0) {
    return null;
  }

  const trimmed = value.trim();
  let path = trimmed;

  try {
    path = new URL(trimmed, 'https://amusement-parks.fun').pathname;
  } catch {
    path = trimmed.split(/[?#]/, 1)[0] ?? trimmed;
  }

  if (!path.startsWith('/')) {
    path = `/${path}`;
  }

  return normalizePathForComparison(path);
}

function isPageCacheKeyMatched(cacheKey: string, request: NormalizedCacheInvalidationRequest): boolean {
  if (request.pageGroups.includes(RATING_RANKING_PAGE_GROUP)
    && isRatingRankingDependentCacheKey(cacheKey)) {
    return true;
  }

  const path = extractPathFromCacheKey(cacheKey);

  if (path === null) {
    return false;
  }

  if (request.paths.some((candidate: string): boolean => path === candidate)) {
    return true;
  }

  return request.prefixes.some((prefix: string): boolean => path === prefix || path.startsWith(ensureTrailingSlash(prefix)));
}

function extractPathFromCacheKey(cacheKey: string): string | null {
  try {
    return normalizePathForComparison(new URL(cacheKey).pathname);
  } catch {
    const schemeIndex = cacheKey.indexOf('://');
    const pathStart = schemeIndex >= 0 ? cacheKey.indexOf('/', schemeIndex + 3) : cacheKey.indexOf('/');

    if (pathStart < 0) {
      return null;
    }

    return normalizePathForComparison(cacheKey.slice(pathStart).split(/[?#]/, 1)[0] ?? '');
  }
}

function normalizePathForComparison(path: string): string {
  if (path.length > 1 && path.endsWith('/')) {
    return path.slice(0, -1);
  }

  return path;
}

function ensureTrailingSlash(path: string): string {
  return path.endsWith('/') ? path : `${path}/`;
}

function isObject(value: unknown): value is Record<string, unknown> {
  return typeof value === 'object' && value !== null;
}

function containsAuthenticationCookie(req: Request): boolean {
  const cookieHeader = req.headers.cookie;

  if (!cookieHeader) {
    return false;
  }

  const headerValue: string = Array.isArray(cookieHeader) ? cookieHeader.join(';') : cookieHeader;
  return /(?:^|;\s*)(amusementpark\.refresh|amusementpark\.auth|\.AspNetCore\.|access_token|refresh_token)=/i.test(headerValue);
}

function redirectRootToPreferredLanguage(req: Request, res: Response, next: NextFunction): void {
  // The root answer depends on the language preference cookie (redirect to
  // the preferred home page, or the language selector without one): shared
  // caches must key on it.
  appendVaryHeader(res, 'Cookie');

  const language: string | null = resolveLanguagePreferenceCookie(req.headers.cookie);
  if (language === null) {
    next();
    return;
  }

  res.setHeader('Cache-Control', 'private, no-store');
  res.redirect(302, buildPreferredLanguageHomeUrl(language, req.originalUrl));
}

function isSsrWarmupRequest(req: Request): boolean {
  const headerValue = req.headers['x-amusementpark-ssr-warmup'];

  if (Array.isArray(headerValue)) {
    return headerValue.some((value: string) => value === '1');
  }

  return headerValue === '1';
}

function isSsrWarmupRefreshRequest(req: Request): boolean {
  const headerValue = req.headers['x-amusementpark-ssr-warmup-refresh'];

  if (Array.isArray(headerValue)) {
    return headerValue.some((value: string) => value === '1' || value.toLowerCase() === 'true');
  }

  return headerValue === '1' || headerValue?.toLowerCase() === 'true';
}

function redirectHttpToHttps(req: Request, res: Response, next: NextFunction): void {
  if (!forceHttps || req.method === 'OPTIONS') {
    next();
    return;
  }

  const forwardedProto = getForwardedValue(req, 'x-forwarded-proto');
  const protocol = forwardedProto ?? req.protocol;

  if (protocol.toLowerCase() === 'https') {
    next();
    return;
  }

  const forwardedHost = getForwardedValue(req, 'x-forwarded-host');
  const host = forwardedHost ?? req.headers.host;

  if (!host) {
    next();
    return;
  }

  res.redirect(308, `https://${host}${req.originalUrl}`);
}

function applySecurityHeaders(req: Request, res: Response, next: NextFunction): void {
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('X-Frame-Options', 'DENY');
  res.setHeader('Cross-Origin-Opener-Policy', CROSS_ORIGIN_OPENER_POLICY);
  res.setHeader(
    'Referrer-Policy',
    isPublicSharedVisitRecapSsrRoute(getPathOnly(req.originalUrl))
      || isPublicSharedYearRecapSsrRoute(getPathOnly(req.originalUrl))
      || isPublicSharedPassportProfileSsrRoute(getPathOnly(req.originalUrl))
      || isPublicSharedProfileComparisonSsrRoute(getPathOnly(req.originalUrl))
      || isPublicTripInvitationRoute(getPathOnly(req.originalUrl))
      ? 'no-referrer'
      : 'strict-origin-when-cross-origin'
  );
  res.setHeader('Permissions-Policy', 'camera=(), microphone=(), geolocation=(self)');

  if (cspEnabled) {
    const cspHeaderName = cspReportOnly ? 'Content-Security-Policy-Report-Only' : 'Content-Security-Policy';
    res.setHeader(cspHeaderName, buildContentSecurityPolicy({
      allowLocalSources: allowLocalCspSources,
      reportUri: process.env['SSR_CSP_REPORT_URI'] ?? '/api/security/csp-report'
    }));
  }

  next();
}

function proxySeoDocumentToApi(req: Request, res: Response, next: NextFunction, targetPath: string): void {
  const normalizedMethod = req.method.toUpperCase();
  if (!isSeoDocumentCacheableMethod(normalizedMethod)) {
    proxyToApi(req, res, next, targetPath);
    return;
  }

  technicalStatsCounters.seoDocumentRequests += 1;
  const cacheKey = buildSeoDocumentCacheKey(targetPath);
  if (isSeoDocumentCacheEnabled()) {
    const cachedEntry = getCachedSeoDocument(cacheKey);

    if (cachedEntry !== null) {
      technicalStatsCounters.seoDocumentHits += 1;
      writeCachedSeoDocument(req, res, cachedEntry, 'HIT');
      return;
    }
  }

  if (normalizedMethod === 'HEAD') {
    proxyToApi(req, res, next, targetPath);
    return;
  }

  if (!isSeoDocumentCacheEnabled()) {
    fetchSeoDocumentFromApi(req, targetPath, (error: Error | null, entry: SeoDocumentCacheEntry | null) => {
      if (error !== null) {
        next(error);
        return;
      }

      if (entry === null) {
        proxyToApi(req, res, next, targetPath);
        return;
      }

      technicalStatsCounters.seoDocumentMisses += 1;
      writeCachedSeoDocument(req, res, entry, 'BYPASS');
    });
    return;
  }

  getOrFetchSeoDocument(req, targetPath, cacheKey, (error: Error | null, entry: SeoDocumentCacheEntry | null) => {
    if (error !== null) {
      next(error);
      return;
    }

    if (entry === null) {
      proxyToApi(req, res, next, targetPath);
      return;
    }

    technicalStatsCounters.seoDocumentMisses += 1;
    writeCachedSeoDocument(req, res, entry, 'MISS');
  });
}

function isSeoDocumentCacheEnabled(): boolean {
  return seoDocumentCacheTtlSeconds >= 0 && seoDocumentCacheMaxEntries > 0;
}

function isSeoDocumentCacheableMethod(method: string): boolean {
  return method === 'GET' || method === 'HEAD';
}

function buildSeoDocumentCacheKey(targetPath: string): string {
  return targetPath.toLowerCase();
}

function getCachedSeoDocument(cacheKey: string): SeoDocumentCacheEntry | null {
  const entry = seoDocumentCache.get(cacheKey);
  if (!entry) {
    return null;
  }

  if (entry.expiresAt !== null && entry.expiresAt <= Date.now()) {
    seoDocumentCache.delete(cacheKey);
    return null;
  }

  return entry;
}

function setCachedSeoDocument(cacheKey: string, entry: SeoDocumentCacheEntry): void {
  seoDocumentCache.set(cacheKey, entry);

  while (seoDocumentCache.size > seoDocumentCacheMaxEntries) {
    const oldestKey = seoDocumentCache.keys().next().value as string | undefined;
    if (!oldestKey) {
      break;
    }

    seoDocumentCache.delete(oldestKey);
  }
}

function getOrFetchSeoDocument(req: Request, targetPath: string, cacheKey: string, callback: SeoDocumentCacheCallback): void {
  const pendingCallbacks = pendingSeoDocumentCacheRequests.get(cacheKey);
  if (pendingCallbacks) {
    pendingCallbacks.push(callback);
    return;
  }

  pendingSeoDocumentCacheRequests.set(cacheKey, [callback]);

  fetchSeoDocumentFromApi(req, targetPath, (error: Error | null, entry: SeoDocumentCacheEntry | null) => {
    if (entry !== null && entry.statusCode >= 200 && entry.statusCode < 300) {
      setCachedSeoDocument(cacheKey, entry);
    }

    const callbacks = pendingSeoDocumentCacheRequests.get(cacheKey) ?? [];
    pendingSeoDocumentCacheRequests.delete(cacheKey);

    callbacks.forEach((pendingCallback: SeoDocumentCacheCallback) => {
      pendingCallback(error, entry);
    });
  });
}

function fetchSeoDocumentFromApi(
  req: Request,
  targetPath: string,
  callback: (error: Error | null, entry: SeoDocumentCacheEntry | null) => void
): void {
  const targetUrl = new URL(targetPath, apiInternalOrigin);
  const client = targetUrl.protocol === 'https:' ? https : http;
  const headers = buildSeoDocumentFetchHeaders(req, targetUrl);
  let isSettled = false;
  const complete = (error: Error | null, entry: SeoDocumentCacheEntry | null): void => {
    if (isSettled) {
      return;
    }

    isSettled = true;
    callback(error, entry);
  };

  const proxyRequest = client.request(
    targetUrl,
    {
      method: 'GET',
      headers
    },
    (proxyResponse: http.IncomingMessage) => {
      const chunks: Buffer[] = [];

      proxyResponse.on('data', (chunk: Buffer | string) => {
        chunks.push(Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk));
      });

      proxyResponse.on('end', () => {
        const body = Buffer.concat(chunks);
        const responseHeaders = buildCachedSeoDocumentHeaders(proxyResponse.headers, body.length);
        const entry: SeoDocumentCacheEntry = {
          statusCode: proxyResponse.statusCode ?? 502,
          headers: responseHeaders,
          body,
          expiresAt: seoDocumentCacheTtlSeconds === 0 ? null : Date.now() + seoDocumentCacheTtlSeconds * 1000
        };

        complete(null, entry);
      });

      proxyResponse.on('aborted', () => {
        complete(new Error(`SEO document API response aborted for ${targetPath}`), null);
      });

      proxyResponse.on('error', (error: Error) => {
        complete(error, null);
      });
    }
  );

  proxyRequest.on('error', (error: Error) => complete(error, null));
  proxyRequest.end();
}

function fetchSeoStaticDocumentFromApi(targetPath: string): Promise<SeoStaticDocumentResponse> {
  return new Promise((resolvePromise, rejectPromise): void => {
    const targetUrl = new URL(targetPath, apiInternalOrigin);
    const publicUrl = new URL(seoStaticSnapshotPublicOrigin);
    const client = targetUrl.protocol === 'https:' ? https : http;
    let isSettled: boolean = false;
    const complete = (error: Error | null, response: SeoStaticDocumentResponse | null): void => {
      if (isSettled) {
        return;
      }

      isSettled = true;
      if (error !== null) {
        rejectPromise(error);
        return;
      }

      if (response === null) {
        rejectPromise(new Error(`SEO static snapshot received no response for ${targetPath}.`));
        return;
      }

      resolvePromise(response);
    };
    const request = client.request(
      targetUrl,
      {
        method: 'GET',
        headers: {
          'host': publicUrl.host,
          'x-forwarded-host': publicUrl.host,
          'x-forwarded-proto': publicUrl.protocol.replace(':', ''),
          'x-forwarded-for': '127.0.0.1',
          'accept': 'application/xml, text/plain, */*',
          'accept-language': 'en',
          'user-agent': 'AmusementPark-SEO-StaticPublisher/1.0',
          [internalSsrHeaderName]: '1',
        },
      },
      (response: http.IncomingMessage): void => {
        const chunks: Buffer[] = [];
        let receivedBytes: number = 0;

        response.on('data', (chunk: Buffer | string): void => {
          const buffer: Buffer = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
          receivedBytes += buffer.length;
          if (receivedBytes > seoStaticSnapshotMaxDocumentBytes) {
            request.destroy(new Error(`SEO document ${targetPath} exceeds ${seoStaticSnapshotMaxDocumentBytes} bytes.`));
            return;
          }

          chunks.push(buffer);
        });
        response.on('end', (): void => {
          complete(null, {
            statusCode: response.statusCode ?? 502,
            body: Buffer.concat(chunks),
          });
        });
        response.on('aborted', (): void => {
          complete(new Error(`SEO static snapshot API response aborted for ${targetPath}.`), null);
        });
        response.on('error', (error: Error): void => complete(error, null));
      },
    );

    request.setTimeout(seoStaticSnapshotFetchTimeoutSeconds * 1000, (): void => {
      request.destroy(new Error(`SEO static snapshot API request timed out for ${targetPath}.`));
    });
    request.on('error', (error: Error): void => complete(error, null));
    request.end();
  });
}

function buildCachedSeoDocumentHeaders(headers: http.IncomingHttpHeaders, bodyLength: number): Record<string, string | string[]> {
  const responseHeaders: Record<string, string | string[]> = {};

  Object.entries(headers).forEach(([name, value]: [string, string | string[] | undefined]) => {
    if (value === undefined || isApiHeaderHiddenFromPublicProxy(name) || isHopByHopHttpHeader(name)) {
      return;
    }

    const normalizedName = name.toLowerCase();
    if (normalizedName === 'cache-control' || normalizedName === 'content-length' || normalizedName === 'vary') {
      return;
    }

    responseHeaders[name] = value;
  });

  responseHeaders['content-length'] = bodyLength.toString();

  responseHeaders['cache-control'] = seoDocumentBrowserCacheControl;

  return responseHeaders;
}

function writeCachedSeoDocument(req: Request, res: Response, entry: SeoDocumentCacheEntry, cacheStatus: SeoDocumentCacheStatus): void {
  disablePublicProxyResponseBuffering(res);
  res.status(entry.statusCode);

  Object.entries(entry.headers).forEach(([name, value]: [string, string | string[]]) => {
    res.setHeader(name, value);
  });

  res.setHeader('X-AmusementPark-SEO-Cache', cacheStatus);

  if (req.method.toUpperCase() === 'HEAD') {
    res.end();
    return;
  }

  res.end(entry.body);
}

function proxyRootSitemapSectionToApi(req: Request, res: Response, next: NextFunction): void {
  const fileName = req.params['fileName'];
  const normalizedFileName = fileName?.toLowerCase();
  if (!normalizedFileName || normalizedFileName === 'sitemap.xml') {
    next();
    return;
  }

  if (normalizedFileName === 'sitemaps.xml') {
    res.redirect(308, '/sitemap.xml');
    return;
  }

  proxySeoDocumentToApi(req, res, next, `/sitemaps/${fileName}`);
}

function redirectLegacySitemapSectionRoute(req: Request, res: Response): void {
  const fileName = req.params['fileName'];
  res.redirect(308, `/${fileName}`);
}

function proxyToApi(req: Request, res: Response, next: NextFunction, targetPath: string): void {
  const targetUrl = new URL(targetPath, apiInternalOrigin);
  const client = targetUrl.protocol === 'https:' ? https : http;
  const headers = buildApiProxyHeaders(req, targetUrl);

  disablePublicProxyResponseBuffering(res);

  const proxyRequest = client.request(
    targetUrl,
    {
      method: req.method,
      headers
    },
    (proxyResponse: http.IncomingMessage) => {
      res.status(proxyResponse.statusCode ?? 502);

      Object.entries(proxyResponse.headers).forEach(([name, value]: [string, string | string[] | undefined]) => {
        if (value === undefined
          || isApiHeaderHiddenFromPublicProxy(name)
          || isHopByHopHttpHeader(name)) {
          return;
        }

        res.setHeader(name, value);
      });

      proxyResponse.pipe(res);
    }
  );

  proxyRequest.on('error', (error: Error) => next(error));
  req.pipe(proxyRequest);
}

function buildApiProxyHeaders(req: Request, targetUrl: URL): http.OutgoingHttpHeaders {
  const publicProtocol = getForwardedValue(req, 'x-forwarded-proto') ?? req.protocol;
  const publicHost = getForwardedValue(req, 'x-forwarded-host') ?? req.headers.host ?? targetUrl.host;
  const headers: http.OutgoingHttpHeaders = { ...req.headers };
  Object.keys(headers).forEach((name: string) => {
    if (isHopByHopHttpHeader(name)) {
      delete headers[name];
    }
  });
  delete headers['host'];
  delete headers[internalSsrHeaderName];
  delete headers[internalSsrHeaderName.toLowerCase()];
  headers['host'] = publicHost;
  headers['x-forwarded-host'] = publicHost;
  headers['x-forwarded-proto'] = publicProtocol;
  headers['x-forwarded-for'] = appendForwardedFor(
    req.headers['x-forwarded-for'],
    req.socket.remoteAddress,
  );

  if (req.originalUrl.toLowerCase().startsWith('/api')) {
    headers['x-forwarded-prefix'] = '/api';
  }

  return headers;
}

function buildSeoDocumentFetchHeaders(req: Request, targetUrl: URL): http.OutgoingHttpHeaders {
  const publicProtocol = getForwardedValue(req, 'x-forwarded-proto') ?? req.protocol;
  const publicHost = getForwardedValue(req, 'x-forwarded-host') ?? req.headers.host ?? targetUrl.host;

  const headers: http.OutgoingHttpHeaders = {
    'host': publicHost,
    'x-forwarded-host': publicHost,
    'x-forwarded-proto': publicProtocol,
    'x-forwarded-for': appendForwardedFor(
      req.headers['x-forwarded-for'],
      req.socket.remoteAddress,
    ),
    'accept': 'application/xml, text/plain, */*',
    'accept-language': 'en',
    'user-agent': 'AmusementPark-SSR-SeoCache/1.0',
    [internalSsrHeaderName]: '1',
  };

  return headers;
}

function getPublicRequestUrl(req: Request): string {
  const forwardedProto = getForwardedValue(req, 'x-forwarded-proto');
  const forwardedHost = getForwardedValue(req, 'x-forwarded-host');
  const protocol = forwardedProto ?? req.protocol;
  const host = forwardedHost ?? req.headers.host ?? 'localhost';

  return `${protocol}://${host}${req.originalUrl}`;
}

function getForwardedValue(req: Request, headerName: string): string | null {
  const value = req.headers[headerName.toLowerCase()];

  if (Array.isArray(value)) {
    return value[0] ?? null;
  }

  if (!value) {
    return null;
  }

  return value.split(',')[0]?.trim() || null;
}

function normalizeOrigin(value: string): string {
  const normalizedValue = value.trim().replace(/\/+$/, '');

  if (!normalizedValue) {
    return defaultApiInternalOrigin;
  }

  return normalizedValue;
}

function splitConfiguredValues(value: string): string[] {
  const values = value
    .split(/[;,]/)
    .map((item: string) => item.trim())
    .filter((item: string) => item.length > 0);

  if (values.length === 0) {
    return ['localhost', '127.0.0.1', 'amusement.localhost'];
  }

  return Array.from(new Set(values));
}

run();
