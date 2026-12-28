import { Routes } from '@angular/router';

import { languageGuard } from '@core/guards/language.guard';
import { authGuard } from '@core/guards/auth.guard';
import { adminGuard } from '@core/guards/admin.guard';
import { completeTranslationsGuard } from '@core/guards/complete-translations.guard';
import { HISTORY_ARTICLE_ROUTE_DATA_KEY, historyArticleResolver } from '@features/public/history/state/history-article.resolver';
import { HISTORY_TIMELINE_ROUTE_DATA_KEY, historyTimelineResolver } from '@features/public/history/state/history-timeline.resolver';
import { HISTORICAL_LINEAGE_ROUTE_DATA_KEY, historicalLineageResolver } from '@features/public/history/state/historical-lineage.resolver';
import { NEWS_ARTICLE_ROUTE_DATA_KEY, newsArticleResolver } from '@features/public/news/state/news-article.resolver';
import {
  PARK_HISTORY_EXPLORER_ROUTE_DATA_KEY,
  parkHistoricalComparisonResolver,
  parkHistoricalSnapshotResolver,
  parkHistoryTimelineResolver
} from '@features/public/history/state/park-history-explorer.resolver';
import { languageEntryGuard } from '@core/guards/language-entry.guard';

export const routes: Routes = [
  {
    path: '',
    pathMatch: 'full',
    canActivate: [languageEntryGuard],
    loadComponent: () => import('@features/public/language-entry/pages/language-entry-page.component').then((m) => m.LanguageEntryPageComponent)
  },
  {
    path: ':lang',
    canActivate: [languageGuard],
    children: [
      {
        path: 'admin',
        loadComponent: () => import('@ui/layouts/admin-app-layout/admin-app-layout.component').then((m) => m.AdminAppLayoutComponent),
        canActivate: [authGuard, adminGuard],
        canActivateChild: [completeTranslationsGuard],
        children: [
          {
            path: '',
            pathMatch: 'full',
            loadComponent: () => import('@features/admin/dashboard/pages/admin-dashboard/admin-dashboard.component').then((m) => m.AdminDashboardComponent)
          },
          {
            path: 'users',
            loadChildren: () =>
              import('@features/admin/users/pages/admin-users/admin-users.module')
                .then((m) => m.AdminUsersModule)
          },
          {
            path: 'parks',
            loadChildren: () =>
              import('@features/admin/parks/pages/admin-parks/admin-parks.module')
                .then((m) => m.AdminParksModule)
          },
          {
            path: 'items',
            loadChildren: () =>
              import('@features/admin/park-items/pages/admin-park-items-index/admin-park-items-index.module')
                .then((m) => m.AdminParkItemsIndexModule)
          },
          {
            path: 'standalone-attractions',
            loadComponent: () => import('@features/admin/standalone-attractions/pages/admin-standalone-attractions/admin-standalone-attractions.component').then((m) => m.AdminStandaloneAttractionsComponent)
          },
          {
            path: 'field-mode/item/:itemId',
            loadComponent: () => import('@features/admin/field-mode/pages/admin-field-mode/admin-field-mode.component').then((m) => m.AdminFieldModeComponent)
          },
          {
            path: 'field-mode',
            loadComponent: () => import('@features/admin/field-mode/pages/admin-field-mode/admin-field-mode.component').then((m) => m.AdminFieldModeComponent)
          },
          {
            path: 'operators',
            loadChildren: () =>
              import('@features/admin/operators/pages/admin-operators/admin-operators.module')
                .then((m) => m.AdminOperatorsModule)
          },
          {
            path: 'founders',
            loadChildren: () =>
              import('@features/admin/founders/pages/admin-founders/admin-founders.module')
                .then((m) => m.AdminFoundersModule)
          },
          {
            path: 'manufacturers',
            loadChildren: () =>
              import('@features/admin/manufacturers/pages/admin-manufacturers/admin-manufacturers.module')
                .then((m) => m.AdminManufacturersModule)
          },
          {
            path: 'technical-pages',
            loadChildren: () =>
              import('@features/admin/technical-pages/pages/admin-technical-pages/admin-technical-pages.module')
                .then((m) => m.AdminTechnicalPagesModule)
          },
          {
            path: 'data',
            loadChildren: () =>
              import('@features/admin/data/pages/admin-data/admin-data.module')
                .then((m) => m.AdminDataModule)
          },
          {
            path: 'park-graph-upserts',
            loadComponent: () => import('@features/admin/park-graph-upserts/pages/admin-park-graph-upserts/admin-park-graph-upserts.component').then((m) => m.AdminParkGraphUpsertsComponent)
          },
          {
            path: 'bulk-park-graph-upserts',
            loadComponent: () => import('@features/admin/park-graph-upserts/pages/admin-bulk-park-graph-upserts/admin-bulk-park-graph-upserts.component').then((m) => m.AdminBulkParkGraphUpsertsComponent)
          },
          {
            path: 'history/diagnostics',
            loadComponent: () => import('@features/admin/history/pages/admin-history-diagnostics/admin-history-diagnostics.component').then((m) => m.AdminHistoryDiagnosticsComponent)
          },
          {
            path: 'history/workbench/:parkId',
            loadComponent: () => import('@features/admin/history/pages/admin-history-workbench/admin-history-workbench.component').then((m) => m.AdminHistoryWorkbenchComponent)
          },
          {
            path: 'history',
            loadComponent: () => import('@features/admin/history/pages/admin-history/admin-history.component').then((m) => m.AdminHistoryComponent)
          },
          {
            path: 'news/new',
            loadComponent: () => import('@features/admin/news/pages/admin-news-editor/admin-news-editor.component').then((m) => m.AdminNewsEditorComponent)
          },
          {
            path: 'news/:articleId/edit',
            loadComponent: () => import('@features/admin/news/pages/admin-news-editor/admin-news-editor.component').then((m) => m.AdminNewsEditorComponent)
          },
          {
            path: 'news',
            loadComponent: () => import('@features/admin/news/pages/admin-news/admin-news.component').then((m) => m.AdminNewsComponent)
          },
          {
            path: 'live-operations',
            loadComponent: () => import('@features/admin/live-data/pages/admin-live-operations/admin-live-operations.component').then((m) => m.AdminLiveOperationsComponent)
          },
          {
            path: 'live-mappings',
            loadComponent: () => import('@features/admin/live-data/pages/admin-live-target-mappings/admin-live-target-mappings.component').then((m) => m.AdminLiveTargetMappingsComponent)
          },
          {
            path: 'audit-logs',
            loadComponent: () => import('@features/admin/audit-logs/pages/admin-audit-logs/admin-audit-logs.component').then((m) => m.AdminAuditLogsComponent)
          },
          {
            path: 'seo-sitemaps',
            loadComponent: () => import('@features/admin/seo-sitemaps/pages/admin-seo-sitemaps/admin-seo-sitemaps.component').then((m) => m.AdminSeoSitemapsComponent)
          },
          {
            path: 'park-weather',
            loadComponent: () => import('@features/admin/park-weather/pages/admin-park-weather/admin-park-weather.component').then((m) => m.AdminParkWeatherComponent)
          },
          {
            path: 'contact-grievances',
            loadComponent: () => import('@features/admin/contact/pages/admin-contact-grievances/admin-contact-grievances.component').then((m) => m.AdminContactGrievancesComponent)
          },
          {
            path: 'social-share',
            loadComponent: () => import('@features/admin/social-share/pages/admin-social-share-stats/admin-social-share-stats.component').then((m) => m.AdminSocialShareStatsComponent)
          },
          {
            path: 'product-quality',
            loadComponent: () => import('@features/admin/product-quality/pages/admin-product-quality/admin-product-quality.component').then((m) => m.AdminProductQualityComponent)
          },
          {
            path: 'passport-beta',
            loadComponent: () => import('@features/admin/passport-beta/pages/admin-passport-beta/admin-passport-beta.component').then((m) => m.AdminPassportBetaComponent)
          },
          {
            path: 'park-fit-data-quality',
            loadComponent: () => import('@features/admin/park-fit-data-quality/pages/admin-park-fit-data-quality/admin-park-fit-data-quality.component').then((m) => m.AdminParkFitDataQualityComponent)
          },
          {
            path: 'park-fit-pilot',
            loadComponent: () => import('@features/admin/park-fit-pilot/pages/admin-park-fit-pilot/admin-park-fit-pilot.component').then((m) => m.AdminParkFitPilotComponent)
          },
          {
            path: 'social-publications',
            loadComponent: () => import('@features/admin/social-publishing/pages/admin-social-publishing/admin-social-publishing.component').then((m) => m.AdminSocialPublishingComponent)
          },
          {
            path: 'rating-rankings',
            loadComponent: () => import('@features/admin/rating-ranking/pages/admin-rating-ranking/admin-rating-ranking.component').then((m) => m.AdminRatingRankingComponent)
          },
          {
            path: 'share-moderation',
            loadComponent: () => import('@features/admin/share-moderation/pages/admin-share-moderation/admin-share-moderation.component').then((m) => m.AdminShareModerationComponent)
          },
          {
            path: 'factual-events',
            loadComponent: () => import('@features/admin/factual-events/pages/admin-factual-events/admin-factual-events.component').then((m) => m.AdminFactualEventsComponent)
          },
          {
            path: 'watch-pilot',
            loadComponent: () => import('@features/admin/watch-pilot/pages/admin-watch-pilot/admin-watch-pilot.component').then((m) => m.AdminWatchPilotComponent)
          },
          {
            path: 'trip-pilot',
            loadComponent: () => import('@features/admin/trip-pilot/pages/admin-trip-pilot/admin-trip-pilot.component').then((m) => m.AdminTripPilotComponent)
          },
          {
            path: 'technical-stats',
            loadComponent: () => import('@features/admin/technical-stats/pages/admin-technical-stats/admin-technical-stats.component').then((m) => m.AdminTechnicalStatsComponent)
          },
          {
            path: 'images',
            loadChildren: () =>
              import('@features/admin/site/pages/admin-site/admin-site.module')
                .then((m) => m.AdminSiteModule)
          },
          {
            path: 'videos',
            loadComponent: () => import('@features/admin/videos/pages/admin-videos/admin-videos.component').then((m) => m.AdminVideosComponent)
          },
          {
            path: 'site',
            redirectTo: 'images',
            pathMatch: 'full'
          }
        ]
      },
      {
        path: '',
        redirectTo: 'home',
        pathMatch: 'full'
      },
      {
        path: '',
        loadComponent: () => import('@ui/layouts/account-layout/account-layout.component').then((m) => m.AccountLayoutComponent),
        children: [
          {
            path: 'profile',
            loadChildren: () => import('@features/profile/profile.module').then((m) => m.ProfileModule),
            data: { accountLayout: 'wide' }
          },
          { path: 'confirm-account', loadComponent: () => import('@features/auth/pages/confirm-account-page/confirm-account-page.component').then((m) => m.ConfirmAccountPageComponent) },
          { path: 'forgot-password', loadComponent: () => import('@features/auth/pages/forgot-password-page/forgot-password-page.component').then((m) => m.ForgotPasswordPageComponent) },
          { path: 'reset-password', loadComponent: () => import('@features/auth/pages/reset-password-page/reset-password-page.component').then((m) => m.ResetPasswordPageComponent) }
        ]
      },
      {
        path: '',
        loadComponent: () => import('@ui/layouts/public-app-layout/public-app-layout.component').then((m) => m.PublicAppLayoutComponent),
        children: [
          { path: 'home', loadComponent: () => import('@features/public/home/pages/home.component').then((m) => m.HomeComponent) },
          { path: 'parks', loadComponent: () => import('./features/public/parks/pages/park-list-page.component').then((m) => m.ParkListPageComponent) },
          { path: 'park-fit/compare', loadComponent: () => import('@features/public/park-fit/pages/park-fit-comparison-page.component').then((m) => m.ParkFitComparisonPageComponent) },
          { path: 'park-fit/results', loadComponent: () => import('@features/public/park-fit/pages/park-fit-results-page.component').then((m) => m.ParkFitResultsPageComponent) },
          { path: 'park-fit', loadComponent: () => import('@features/public/park-fit/pages/park-fit-start-page.component').then((m) => m.ParkFitStartPageComponent) },
          { path: 'trip-invitations/:token', loadComponent: () => import('@features/public/trips/pages/trip-invitation-preview-page/trip-invitation-preview-page.component').then((m) => m.TripInvitationPreviewPageComponent) },
          { path: 'sitemap', loadComponent: () => import('./features/public/sitemap/pages/public-sitemap-page.component').then((m) => m.PublicSitemapPageComponent) },
          { path: 'technical', loadComponent: () => import('./features/public/technical-pages/pages/technical-pages-page.component').then((m) => m.TechnicalPagesPageComponent) },
          { path: 'technical/:slug', loadComponent: () => import('./features/public/technical-pages/pages/technical-page-detail-page.component').then((m) => m.TechnicalPageDetailPageComponent) },
          { path: 'manufacturers', loadComponent: () => import('@features/public/manufacturers/pages/manufacturers-page.component').then((m) => m.ManufacturersPageComponent) },
          { path: 'rankings/shared/:shareId', loadComponent: () => import('@features/public/ratings/pages/shared-user-rankings-page.component').then((m) => m.SharedUserRankingsPageComponent) },
          { path: 'rankings/methodology/:version', loadComponent: () => import('@features/public/ratings/pages/rating-methodology-page.component').then((m) => m.RatingMethodologyPageComponent) },
          { path: 'rankings/methodology', loadComponent: () => import('@features/public/ratings/pages/rating-methodology-page.component').then((m) => m.RatingMethodologyPageComponent) },
          { path: 'rankings', loadComponent: () => import('@features/public/ratings/pages/rankings-page.component').then((m) => m.RankingsPageComponent) },
          { path: 'passport/shared/visits/:shareId', loadComponent: () => import('@features/public/passport/pages/shared-visit-recap-page.component').then((m) => m.SharedVisitRecapPageComponent) },
          { path: 'passport/shared/years/:shareId', loadComponent: () => import('@features/public/passport/pages/shared-year-recap-page.component').then((m) => m.SharedYearRecapPageComponent) },
          { path: 'passport/shared/profiles/:shareId', loadComponent: () => import('@features/public/passport/pages/shared-passport-profile-page.component').then((m) => m.SharedPassportProfilePageComponent) },
          { path: 'passport/shared/comparisons/:shareId', loadComponent: () => import('@features/public/passport/pages/shared-profile-comparison-page.component').then((m) => m.SharedProfileComparisonPageComponent) },
          { path: 'passport/local/:draftId', loadComponent: () => import('@features/profile/passport/anonymous-drafts/pages/passport-anonymous-draft-editor-page/passport-anonymous-draft-editor-page.component').then((m) => m.PassportAnonymousDraftEditorPageComponent) },
          { path: 'passport/local', loadComponent: () => import('@features/profile/passport/anonymous-drafts/pages/passport-anonymous-drafts-page/passport-anonymous-drafts-page.component').then((m) => m.PassportAnonymousDraftsPageComponent) },
          { path: 'about', loadComponent: () => import('@features/public/about/pages/about.component').then((m) => m.AboutComponent) },
          { path: 'actualites', loadComponent: () => import('@features/public/news/pages/news-list-page.component').then((m) => m.NewsListPageComponent) },
          {
            path: 'actualites/:slug',
            resolve: { [NEWS_ARTICLE_ROUTE_DATA_KEY]: newsArticleResolver },
            loadComponent: () => import('@features/public/news/pages/news-article-page.component').then((m) => m.NewsArticlePageComponent)
          },
          { path: 'contact', loadComponent: () => import('@features/public/contact/pages/contact-page.component').then((m) => m.ContactPageComponent) },
          { path: 'versions', loadComponent: () => import('@features/public/version-history/pages/version-history-page.component').then((m) => m.VersionHistoryPageComponent) },
          { path: 'privacy', loadComponent: () => import('./features/public/legal/pages/privacy-policy-page.component').then((m) => m.PrivacyPolicyPageComponent) },
          { path: 'not-found', loadComponent: () => import('./features/public/not-found/pages/public-not-found-page.component').then((m) => m.PublicNotFoundPageComponent) },

          {
            path: 'history/lineages/:contextParkId/:subjectType/:subjectId/:subjectSlug',
            resolve: { [HISTORICAL_LINEAGE_ROUTE_DATA_KEY]: historicalLineageResolver },
            loadComponent: () => import('./features/public/history/pages/historical-lineage-page.component').then((m) => m.HistoricalLineagePageComponent)
          },

          { path: 'park-operator/:id/:slug', loadComponent: () => import('./features/public/parks/pages/park-reference-detail-page.component').then((m) => m.ParkReferenceDetailPageComponent), data: { referenceKind: 'operator' } },
          { path: 'park-founder/:id/:slug', loadComponent: () => import('./features/public/parks/pages/park-reference-detail-page.component').then((m) => m.ParkReferenceDetailPageComponent), data: { referenceKind: 'founder' } },
          { path: 'park-manufacturer/:id/:slug', loadComponent: () => import('./features/public/parks/pages/park-reference-detail-page.component').then((m) => m.ParkReferenceDetailPageComponent), data: { referenceKind: 'manufacturer' } },
          {
            path: 'attraction/:standaloneAttractionId/:slug/history/page/:page',
            resolve: { [HISTORY_TIMELINE_ROUTE_DATA_KEY]: historyTimelineResolver },
            runGuardsAndResolvers: 'paramsOrQueryParamsChange',
            loadComponent: () => import('./features/public/history/pages/history-timeline-page.component').then((m) => m.HistoryTimelinePageComponent)
          },
          {
            path: 'attraction/:standaloneAttractionId/:slug/history/:eventId/:eventSlug',
            resolve: { [HISTORY_ARTICLE_ROUTE_DATA_KEY]: historyArticleResolver },
            loadComponent: () => import('./features/public/history/pages/history-article-page.component').then((m) => m.HistoryArticlePageComponent)
          },
          {
            path: 'attraction/:standaloneAttractionId/:slug/history',
            resolve: { [HISTORY_TIMELINE_ROUTE_DATA_KEY]: historyTimelineResolver },
            runGuardsAndResolvers: 'paramsOrQueryParamsChange',
            loadComponent: () => import('./features/public/history/pages/history-timeline-page.component').then((m) => m.HistoryTimelinePageComponent)
          },
          { path: 'attraction/:id/:slug', loadComponent: () => import('./features/public/standalone-attractions/pages/standalone-attraction-detail-page.component').then((m) => m.StandaloneAttractionDetailPageComponent) },
          { path: 'park/:id/:slug/images', loadComponent: () => import('./features/public/parks/pages/park-images-page.component').then((m) => m.ParkImagesPageComponent) },
          {
            path: 'park/:id/:slug/history/page/:page',
            resolve: { [PARK_HISTORY_EXPLORER_ROUTE_DATA_KEY]: parkHistoryTimelineResolver },
            runGuardsAndResolvers: 'paramsOrQueryParamsChange',
            loadComponent: () => import('./features/public/history/pages/park-history-timeline-page.component').then((m) => m.ParkHistoryTimelinePageComponent)
          },
          {
            path: 'park/:id/:slug/history/compare/:fromYear/:toYear',
            resolve: { [PARK_HISTORY_EXPLORER_ROUTE_DATA_KEY]: parkHistoricalComparisonResolver },
            runGuardsAndResolvers: 'paramsOrQueryParamsChange',
            loadComponent: () => import('./features/public/history/pages/park-history-comparison-page.component').then((m) => m.ParkHistoryComparisonPageComponent)
          },
          {
            path: 'park/:id/:slug/history/:eventId/:eventSlug',
            resolve: { [HISTORY_ARTICLE_ROUTE_DATA_KEY]: historyArticleResolver },
            loadComponent: () => import('./features/public/history/pages/history-article-page.component').then((m) => m.HistoryArticlePageComponent)
          },
          {
            path: 'park/:id/:slug/history/:year',
            resolve: { [PARK_HISTORY_EXPLORER_ROUTE_DATA_KEY]: parkHistoricalSnapshotResolver },
            runGuardsAndResolvers: 'paramsOrQueryParamsChange',
            loadComponent: () => import('./features/public/history/pages/park-historical-snapshot-page.component').then((m) => m.ParkHistoricalSnapshotPageComponent)
          },
          {
            path: 'park/:id/:slug/history',
            resolve: { [PARK_HISTORY_EXPLORER_ROUTE_DATA_KEY]: parkHistoryTimelineResolver },
            runGuardsAndResolvers: 'paramsOrQueryParamsChange',
            loadComponent: () => import('./features/public/history/pages/park-history-timeline-page.component').then((m) => m.ParkHistoryTimelinePageComponent)
          },
          { path: 'park/:id/:slug/video/s/:videoId/:videoSlug', redirectTo: 'park/:id/:slug/videos/:videoId/:videoSlug', pathMatch: 'full' },
          { path: 'park/:id/:slug/video/:videoId/:videoSlug', redirectTo: 'park/:id/:slug/videos/:videoId/:videoSlug', pathMatch: 'full' },
          { path: 'park/:id/:slug/videos/:videoId/:videoSlug', loadComponent: () => import('./features/public/parks/pages/park-video-page.component').then((m) => m.ParkVideoPageComponent) },
          { path: 'park/:id/:slug/videos', loadComponent: () => import('./features/public/parks/pages/park-videos-page.component').then((m) => m.ParkVideosPageComponent) },
          { path: 'park/:id/:slug/map', loadComponent: () => import('./features/public/parks/pages/park-map-page.component').then((m) => m.ParkMapPageComponent) },
          { path: 'park/:id/:slug/zones', loadComponent: () => import('./features/public/parks/pages/park-zones-page.component').then((m) => m.ParkZonesPageComponent) },
          { path: 'park/:id/:slug/zone/:zoneId/:zoneSlug', loadComponent: () => import('./features/public/parks/pages/park-zone-page.component').then((m) => m.ParkZonePageComponent) },
          { path: 'park/:id/:slug/weather', loadComponent: () => import('./features/public/parks/pages/park-weather-page.component').then((m) => m.ParkWeatherPageComponent) },
          { path: 'park/:id/:slug/opening-hours', loadComponent: () => import('./features/public/parks/pages/park-opening-hours-page.component').then((m) => m.ParkOpeningHoursPageComponent) },
          { path: 'park/:id/:slug/pricing', loadComponent: () => import('./features/public/parks/pages/park-pricing-page.component').then((m) => m.ParkPricingPageComponent) },
          { path: 'park/:id/:slug/comments', loadComponent: () => import('./features/public/comments/pages/comments-page.component').then((m) => m.CommentsPageComponent) },
          { path: 'park/:id/:slug/items', loadComponent: () => import('./features/public/park-items/pages/park-items-page.component').then((m) => m.ParkItemsPageComponent) },
          { path: 'park/:id/:slug/item/:itemId/:itemSlug/images', loadComponent: () => import('./features/public/park-items/pages/park-item-images-page.component').then((m) => m.ParkItemImagesPageComponent) },
          {
            path: 'park/:id/:slug/item/:itemId/:itemSlug/history/page/:page',
            resolve: { [HISTORY_TIMELINE_ROUTE_DATA_KEY]: historyTimelineResolver },
            runGuardsAndResolvers: 'paramsOrQueryParamsChange',
            loadComponent: () => import('./features/public/history/pages/history-timeline-page.component').then((m) => m.HistoryTimelinePageComponent)
          },
          {
            path: 'park/:id/:slug/item/:itemId/:itemSlug/history/:eventId/:eventSlug',
            resolve: { [HISTORY_ARTICLE_ROUTE_DATA_KEY]: historyArticleResolver },
            loadComponent: () => import('./features/public/history/pages/history-article-page.component').then((m) => m.HistoryArticlePageComponent)
          },
          {
            path: 'park/:id/:slug/item/:itemId/:itemSlug/history',
            resolve: { [HISTORY_TIMELINE_ROUTE_DATA_KEY]: historyTimelineResolver },
            runGuardsAndResolvers: 'paramsOrQueryParamsChange',
            loadComponent: () => import('./features/public/history/pages/history-timeline-page.component').then((m) => m.HistoryTimelinePageComponent)
          },
          { path: 'park/:id/:slug/item/:itemId/:itemSlug/video/s/:videoId/:videoSlug', redirectTo: 'park/:id/:slug/item/:itemId/:itemSlug/videos/:videoId/:videoSlug', pathMatch: 'full' },
          { path: 'park/:id/:slug/item/:itemId/:itemSlug/video/:videoId/:videoSlug', redirectTo: 'park/:id/:slug/item/:itemId/:itemSlug/videos/:videoId/:videoSlug', pathMatch: 'full' },
          { path: 'park/:id/:slug/item/:itemId/:itemSlug/videos/:videoId/:videoSlug', loadComponent: () => import('./features/public/park-items/pages/park-item-video-page.component').then((m) => m.ParkItemVideoPageComponent) },
          { path: 'park/:id/:slug/item/:itemId/:itemSlug/videos', loadComponent: () => import('./features/public/park-items/pages/park-item-videos-page.component').then((m) => m.ParkItemVideosPageComponent) },
          { path: 'park/:id/:slug/item/:itemId/:itemSlug/comments', loadComponent: () => import('./features/public/comments/pages/comments-page.component').then((m) => m.CommentsPageComponent) },
          { path: 'park/:id/:slug/item/:itemId/:itemSlug', loadComponent: () => import('./features/public/park-items/pages/park-item-detail-page.component').then((m) => m.ParkItemDetailPageComponent) },
          { path: 'park/:id/:slug', loadComponent: () => import('./features/public/parks/pages/park-detail-page.component').then((m) => m.ParkDetailPageComponent) },

          { path: '', redirectTo: 'home', pathMatch: 'full' },
          { path: '**', loadComponent: () => import('./features/public/not-found/pages/public-not-found-page.component').then((m) => m.PublicNotFoundPageComponent) }
        ]
      }
    ]
  },
  { path: '**', redirectTo: 'en/not-found', pathMatch: 'full' }
];
