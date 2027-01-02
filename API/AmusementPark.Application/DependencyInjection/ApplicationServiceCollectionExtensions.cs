using System.Reflection;
using AmusementPark.Application.Abstractions;
using AmusementPark.Application.Common.Measurements;
using AmusementPark.Application.Features.BackgroundJobs.Ports;
using AmusementPark.Application.Features.BackgroundJobs.Services;
using AmusementPark.Application.Features.Contact.Ports;
using AmusementPark.Application.Features.Contact.Services;
using AmusementPark.Application.Features.Comments.Services;
using AmusementPark.Application.Features.Countries.Ports;
using AmusementPark.Application.Features.Countries.Services;
using AmusementPark.Application.Features.FactualEvents.Ports;
using AmusementPark.Application.Features.FactualEvents.Services;
using AmusementPark.Application.Features.FeatureFlags.Ports;
using AmusementPark.Application.Features.FeatureFlags.Services;
using AmusementPark.Application.Features.History.Handlers;
using AmusementPark.Application.Features.History.Ports;
using AmusementPark.Application.Features.History.Services;
using AmusementPark.Application.Features.LiveData.Ports;
using AmusementPark.Application.Features.News.Services;
using AmusementPark.Application.Features.LiveData.Services;
using AmusementPark.Application.Features.ParkItems;
using AmusementPark.Application.Features.ParkItems.Services;
using AmusementPark.Application.Features.ParkGraphUpserts.Services;
using AmusementPark.Application.Features.ParkOpeningHours.Ports;
using AmusementPark.Application.Features.ParkOpeningHours.Services;
using AmusementPark.Application.Features.ParkWeather.Ports;
using AmusementPark.Application.Features.ParkWeather.Services;
using AmusementPark.Application.Features.ParkFit.Services;
using AmusementPark.Application.Features.Parks.Services;
using AmusementPark.Application.Features.Passport.Ports;
using AmusementPark.Application.Features.Passport.Services;
using AmusementPark.Application.Features.Ratings.Ports;
using AmusementPark.Application.Features.Ratings.Services;
using AmusementPark.Application.Features.Sharing.Ports;
using AmusementPark.Application.Features.Sharing.Services;
using AmusementPark.Application.Features.Seo.Ports;
using AmusementPark.Application.Features.Seo.Services;
using AmusementPark.Application.Features.StandaloneAttractions.Ports;
using AmusementPark.Core.Domain.Trips;
using AmusementPark.Application.Features.SocialPublishing.Ports;
using AmusementPark.Application.Features.SocialPublishing.Services;
using AmusementPark.Application.Features.Trips.Services;
using AmusementPark.Application.Features.Users.Services;
using AmusementPark.Application.Features.Watchlists.Services;
using AmusementPark.Application.Features.Watchlists.Ports;
using AmusementPark.Application.Validation;
using AmusementPark.Core.Domain.History;
using AmusementPark.Core.Domain.LiveData;
using AmusementPark.Core.Domain.Parks;
using AmusementPark.Core.Domain.Ratings;
using Microsoft.Extensions.DependencyInjection;

namespace AmusementPark.Application.DependencyInjection;

/// <summary>
/// Point d'entrée d'enregistrement de la couche Application.
/// </summary>
public static class ApplicationServiceCollectionExtensions
{
    /// <summary>
    /// Enregistre la couche Application en mode minimal.
    /// </summary>
    /// <remarks>
    /// Cette surcharge n'enregistre volontairement pas tous les handlers automatiquement.
    /// Pendant la migration progressive du legacy vers la Clean Architecture,
    /// seuls les services applicatifs sans dépendances Infrastructure obligatoires
    /// doivent être activés explicitement via <see cref="AddApplicationHandlers"/>.
    /// </remarks>
    /// <param name="services">Conteneur d'injection de dépendances.</param>
    /// <returns>Le même conteneur pour chaînage.</returns>
    public static IServiceCollection AddApplication(this IServiceCollection services)
    {
        ArgumentNullException.ThrowIfNull(services);

        services.AddSingleton<PagedQueryValidator>();
        services.AddSingleton<IFeatureFlagCatalog, FeatureFlagCatalog>();
        services.AddScoped<IFeatureFlagEvaluator, FeatureFlagEvaluator>();
        services.AddScoped<FeatureFlagAdministrationService>();
        services.AddScoped<PublicFeatureCapabilityReader>();
        services.AddSingleton<IApplicationValidator<AmusementPark.Application.Common.Requests.PagedQuery>, PagedQueryValidator>();
        services.AddScoped<IDurableBackgroundJobHandlerResolver, DurableBackgroundJobHandlerRegistry>();
        services.AddSingleton<DurableBackgroundJobRetryDelayCalculator>();
        services.AddScoped<DurableBackgroundJobExecutionOrchestrator>();
        services.AddScoped<IFactualChangeCaptureService, FactualChangeCaptureService>();
        services.AddScoped<IFactualChangeMaterializationScheduler, FactualChangeMaterializationScheduler>();
        services.AddScoped<FactualChangeEventAdministrationService>();
        services.AddScoped<HistoricalNarrativeCanonicalFactRetractionService>();
        services.AddScoped<HistoricalCanonicalSourceRetractionService>();
        services.AddScoped<HistoricalCanonicalResourceRetractionService>();
        services.AddScoped<HistoricalNarrativeCanonicalSubjectResolver>();
        services.AddScoped<HistoricalNarrativeCanonicalSourcePlanner>();
        services.AddScoped<HistoricalNarrativeCanonicalFactFactory>();
        services.AddScoped<HistoricalNarrativeCanonicalRevisionWriter>();
        services.AddScoped<HistoricalNarrativeCanonicalizationService>(serviceProvider =>
            new HistoricalNarrativeCanonicalizationService(
                serviceProvider.GetRequiredService<HistoricalNarrativeCanonicalSubjectResolver>(),
                serviceProvider.GetRequiredService<HistoricalNarrativeCanonicalSourcePlanner>(),
                serviceProvider.GetRequiredService<HistoricalNarrativeCanonicalFactFactory>(),
                serviceProvider.GetRequiredService<HistoricalNarrativeCanonicalRevisionWriter>()));
        services.AddScoped<IHistoricalNarrativeCanonicalizer>(serviceProvider =>
            serviceProvider.GetRequiredService<HistoricalNarrativeCanonicalizationService>());
        services.AddScoped<HistoricalParkEditorialScopeLoader>();
        services.AddScoped<HistoricalParkEditorialSubjectResolver>();
        services.AddScoped<HistoricalLineagePublicationValidator>();
        services.AddSingleton<IParkHistoricalSnapshotBuilder, ParkHistoricalSnapshotBuilder>();
        services.AddSingleton<IParkHistoricalComparisonBuilder, ParkHistoricalComparisonBuilder>();
        services.AddSingleton<HistoricalParkDiagnosticsEvaluator>();
        services.AddSingleton<HistoricalParkRolloutGateEvaluator>();
        services.AddScoped<IHistoricalParkRolloutGateAssessmentService, HistoricalParkRolloutGateAssessmentService>();
        services.AddScoped<PublicParkHistoricalDataLoader>();
        services.AddScoped<IHistoricalParkRolloutGateAccessService, HistoricalParkRolloutGateAccessService>();
        services.AddScoped<IHistoricalParkPublicTimelineAccessService, HistoricalParkPublicTimelineAccessService>();
        services.AddScoped<LiveTargetReferenceResolver>();
        services.AddScoped<ILiveLatestObservationIngestor, LiveLatestObservationIngestor>();
        services.AddScoped<LiveQualityIncidentReplayService>();
        services.AddScoped<LiveHistoryCaptureService>();
        services.AddScoped<LivePollingOrchestrator>();
        services.AddSingleton<LiveOperationalControlPolicy>();
        services.AddSingleton<LiveOperationalWriteCoordinator>();
        services.AddScoped<ILiveOperationalGate, LiveOperationalGate>();
        services.AddScoped<ILivePublicExperienceGate, LivePublicExperienceGate>();
        services.AddScoped<LiveOperationalScopeResultFactory>();
        services.AddScoped<LiveOperationsDashboardReader>();
        services.AddSingleton<LiveLatestObservationSelectionPolicy>();
        services.AddSingleton<LiveWaitHistoryStatisticsCalculator>();
        services.AddSingleton<LiveWaitForecastBacktestPolicy>();
        services.AddSingleton<LiveWaitForecastBacktestCalculator>();
        services.AddSingleton<LiveWaitForecastCalculator>();
        services.AddScoped<PublicLiveTargetResultFactory>();
        services.AddScoped<PublicLiveLatestReader>();
        services.AddScoped<PublicLiveHistoryReader>();
        services.AddScoped<LiveWaitForecastBacktestReader>();
        services.AddScoped<PublicLiveForecastReader>();
        services.AddDurableBackgroundJobHandler<FactualChangeMaterializationJobHandler>();
        services.AddScoped<ParkItemReferenceValidator>();
        services.AddScoped<CommentTargetResolver>();
        services.AddScoped<CommentImageManager>();
        services.AddScoped<CommentImageReconciler>();
        services.AddScoped<ParkItemsBulkCreatePreviewService>();
        services.AddScoped<BulkParkGraphJsonExportDataLoader>();
        services.AddScoped<ParkGraphUpsertProcessor>();
        services.AddScoped<BulkParkGraphUpsertProcessor>();
        services.AddScoped<ISocialPublicationService, SocialPublicationService>();
        services.AddScoped<SocialPublicationReconciler>();
        services.AddScoped<SocialPublicationImageResolver>();
        services.AddScoped<ParkSocialPublicationTargetResolver>();
        services.AddScoped<StandaloneAttractionSocialPublicationTargetResolver>();
        services.AddScoped<ReferenceSocialPublicationTargetResolver>();
        services.AddScoped<ContentSocialPublicationTargetResolver>();
        services.AddScoped<AmusementPark.Application.Features.SocialPublishing.Services.NewsSocialPublicationTargetResolver>();
        services.AddScoped<SocialPublicationTargetResolver>();
        services.AddScoped<ISocialPublicationComposerService, SocialPublicationComposerService>();
        services.AddScoped<ParkOpeningHoursScheduleNormalizer>();
        services.AddScoped<IParkOpeningHoursFactualChangeCapture, ParkOpeningHoursFactualChangeCaptureService>();
        services.AddSingleton<ParkOpeningHoursCoverageSegmentBuilder>();
        services.AddSingleton<ParkOpeningHoursAdminStatusResolver>();
        services.AddScoped<ParkOpeningHoursCoverageNotificationProcessor>();
        services.AddScoped<ParkOpeningHoursExpiredDigestProcessor>();
        services.AddSingleton<ParkOpeningHoursCalendarBuilder>();
        services.AddSingleton<ParkFitSearchParkEvaluator>();
        services.AddScoped<ParkFitCandidatePortfolioLoader>();
        services.AddScoped<ParkFitEvidenceSourceResolver>();
        services.AddScoped<ParkFitGroupProfileLifecycleService>();
        services.AddScoped<UserCollectionTargetReader>();
        services.AddScoped<UserCollectionLifecycleService>();
        services.AddScoped<WatchSubscriptionLifecycleService>();
        services.AddScoped<LiveAlertLifecycleService>();
        services.AddScoped<LiveAlertEvaluationService>();
        services.AddScoped<TripPlanLifecycleService>();
        services.AddScoped<TripPlanDateService>();
        services.AddScoped<TripPlanDeletionReconciler>();
        services.AddScoped<TripProgramService>();
        services.AddScoped<TripDayProgramService>();
        services.AddScoped<TripChildMutationExecutor>();
        services.AddScoped<TripEligibleItemReader>();
        services.AddScoped<TripProgramResultFactory>();
        services.AddScoped<TripInvitationService>();
        services.AddScoped<TripInvitationExpirationReconciler>();
        services.AddScoped<TripAdmissionService>();
        services.AddScoped<TripAdmissionReconciler>();
        services.AddScoped<TripParticipantService>();
        services.AddScoped<TripPreferenceService>();
        services.AddScoped<TripPreferenceSummaryService>();
        services.AddSingleton<TripProgramEvidenceBuilder>();
        services.AddSingleton<TripProgramAttractionFactBuilder>();
        services.AddSingleton<TripProgramCoherenceIssueMapper>();
        services.AddScoped<TripProgramCoherenceService>();
        services.AddSingleton<TripProgramCoherenceEvaluator>();
        services.AddScoped<TripActivityRecorder>();
        services.AddScoped<TripActivityService>();
        services.AddScoped<TripNotificationService>();
        services.AddScoped<TripNotificationCleanupReconciler>();
        services.AddScoped<TripExportService>();
        services.AddScoped<TripPassportTransitionReader>();
        services.AddScoped<TripPassportTransitionConfirmer>();
        services.AddScoped<TripCandidateMutationService>();
        services.AddScoped<TripPreferenceCleanupReconciler>();
        services.AddScoped<UserNotificationCenterService>();
        services.AddScoped<WatchPilotMetricsRecorder>();
        services.AddScoped<UserNotificationCreationService>();
        services.AddScoped<NotificationEmailPreferenceService>();
        services.AddScoped<IWatchlistAccountDeletionService, WatchlistAccountDeletionService>();
        services.AddScoped<NotificationDigestEmailEntryResolver>();
        services.AddScoped<IFactualNotificationDistributionScheduler, FactualNotificationDistributionScheduler>();
        services.AddScoped<INotificationDigestScheduler, NotificationDigestScheduler>();
        services.AddScoped<INotificationEmailDeliveryScheduler, NotificationEmailDeliveryScheduler>();
        services.AddDurableBackgroundJobHandler<FactualNotificationDistributionJobHandler>();
        services.AddDurableBackgroundJobHandler<FactualNotificationCorrectionJobHandler>();
        services.AddDurableBackgroundJobHandler<NotificationDigestJobHandler>();
        services.AddDurableBackgroundJobHandler<NotificationEmailDeliveryJobHandler>();
        services.AddScoped<ParkWeatherRefreshStarter>();
        services.AddScoped<ParkWeatherRefreshOrchestrator>();
        services.AddSingleton<ParkWeatherLocalDateResolver>();
        services.AddSingleton<ParkWeatherHistoricalComparisonDateResolver>();
        services.AddScoped<IContactNotificationService, NoOpContactNotificationService>();
        services.AddScoped<IParkWeatherNotificationService, NoOpParkWeatherNotificationService>();
        services.AddScoped<IParkOpeningHoursNotificationService, NoOpParkOpeningHoursNotificationService>();
        services.AddSingleton<IMeasurementConversionService>(MeasurementConversionService.Instance);
        services.AddSingleton<IRankingScopeRegistry>(
            new RankingScopeRegistry(CanonicalRankingScopes.Version, CanonicalRankingScopes.All));
        services.AddSingleton<RankingSnapshotChecksumCalculator>();
        services.AddSingleton<RankingSnapshotIntegrityValidator>();
        services.AddScoped<RatingRankingSnapshotBuilder>();
        services.AddScoped<IRatingRankingSnapshotBuilder>(provider =>
            provider.GetRequiredService<RatingRankingSnapshotBuilder>());
        services.AddScoped<IRatingRankingPolicyEvaluationBuilder>(provider =>
            provider.GetRequiredService<RatingRankingSnapshotBuilder>());
        services.AddScoped<RatingRankingAdministrationDashboardReader>();
        services.AddScoped<RatingRankingPolicyImpactPreviewer>();
        services.AddScoped<RatingRankingRebuildRequester>();
        services.AddScoped<IRatingRankingRebuildScheduler, RatingRankingRebuildScheduler>();
        services.AddScoped<IRatingRankingRecoveryCoordinator, RatingRankingRecoveryCoordinator>();
        services.AddDurableBackgroundJobHandler<RatingRankingRebuildScopeJobHandler>();
        services.AddScoped<IRatingRankProvider, RatingRankProvider>();
        services.AddScoped<ICanonicalParkRatingRankingReader, CanonicalParkRatingRankingReader>();
        services.AddScoped<ICanonicalParkItemRatingRankingReader, CanonicalParkItemRatingRankingReader>();
        services.AddScoped<RatingRankingSourceRevisionGuard>();
        services.AddScoped<IRatingRankingMutationGuard>(provider =>
            provider.GetRequiredService<RatingRankingSourceRevisionGuard>());
        services.AddScoped<IRatingRankingSourceChangeCoordinator>(provider =>
            provider.GetRequiredService<RatingRankingSourceRevisionGuard>());
        services.AddScoped<ISharePublicationAccessResolver, SharePublicationAccessResolver>();
        services.AddScoped<ISharePublicationPreviewBuilder, PersonalRankingSharePreviewBuilder>();
        services.AddScoped<ISharePublicationSourceDescriptor, PersonalRankingSharePublicationSource>();
        services.AddScoped<VisitRecapSharePublicationSource>();
        services.AddScoped<ISharePublicationSourceDescriptor>(provider =>
            provider.GetRequiredService<VisitRecapSharePublicationSource>());
        services.AddScoped<IVisitRecapShareSourceVersionProvider>(provider =>
            provider.GetRequiredService<VisitRecapSharePublicationSource>());
        services.AddScoped<VisitRecapSharePreviewBuilder>();
        services.AddScoped<IVisitRecapSharePreviewBuilder>(provider =>
            provider.GetRequiredService<VisitRecapSharePreviewBuilder>());
        services.AddScoped<ISharePublicationPreviewBuilder>(provider =>
            provider.GetRequiredService<VisitRecapSharePreviewBuilder>());
        services.AddScoped<ISharePublicationSnapshotWriter, VisitRecapShareSnapshotWriter>();
        services.AddScoped<YearRecapSharePublicationSource>();
        services.AddScoped<ISharePublicationSourceDescriptor>(provider =>
            provider.GetRequiredService<YearRecapSharePublicationSource>());
        services.AddScoped<IYearRecapShareSourceVersionProvider>(provider =>
            provider.GetRequiredService<YearRecapSharePublicationSource>());
        services.AddScoped<YearRecapSharePreviewBuilder>();
        services.AddScoped<IYearRecapSharePreviewBuilder>(provider =>
            provider.GetRequiredService<YearRecapSharePreviewBuilder>());
        services.AddScoped<ISharePublicationPreviewBuilder>(provider =>
            provider.GetRequiredService<YearRecapSharePreviewBuilder>());
        services.AddScoped<ISharePublicationSnapshotWriter, YearRecapShareSnapshotWriter>();
        services.AddScoped<PassportProfileSharePublicationSource>();
        services.AddScoped<ISharePublicationSourceDescriptor>(provider =>
            provider.GetRequiredService<PassportProfileSharePublicationSource>());
        services.AddScoped<IPassportProfileShareSourceVersionProvider>(provider =>
            provider.GetRequiredService<PassportProfileSharePublicationSource>());
        services.AddScoped<PassportProfileSharePreviewBuilder>();
        services.AddScoped<IPassportProfileSharePreviewBuilder>(provider =>
            provider.GetRequiredService<PassportProfileSharePreviewBuilder>());
        services.AddScoped<ISharePublicationPreviewBuilder>(provider =>
            provider.GetRequiredService<PassportProfileSharePreviewBuilder>());
        services.AddScoped<ISharePublicationSnapshotWriter, PassportProfileShareSnapshotWriter>();
        services.AddScoped<SharePublicationPublisher>();
        services.AddScoped<SharePublicationLifecycleService>();
        services.AddScoped<IShareAccountDeletionService, ShareAccountDeletionService>();
        services.AddScoped<ProfileComparisonPassportResolver>();
        services.AddScoped<ProfileComparisonInvitationService>();
        services.AddScoped<ProfileComparisonMaterializer>();
        services.AddScoped<ProfileComparisonReader>();
        services.AddScoped<ProfileComparisonLifecycleService>();
        services.AddScoped<ShareModerationComparisonTargetExecutor>();
        services.AddScoped<ShareModerationDecisionExecutor>();
        services.AddScoped<ShareModerationPublicationTargetExecutor>();
        services.AddScoped<ShareModerationDecisionScheduler>();
        services.AddScoped<ShareModerationService>();
        services.AddScoped<SharePublicationCacheInvalidationScheduler>();
        services.AddScoped<SharePublicationSourceCacheInvalidator>();
        services.AddDurableBackgroundJobHandler<ShareModerationDecisionJobHandler>();
        services.AddDurableBackgroundJobHandler<SharePublicationCacheInvalidationJobHandler>();
        services.AddScoped<IPassportProfileShareSourceRevisionGuard,
            PassportProfileShareSourceRevisionGuard>();
        services.AddScoped<IPersonalRankingShareSourceRevisionGuard, PersonalRankingShareSourceRevisionGuard>();
        services.AddScoped<ICountryReferenceService, CountryReferenceService>();
        services.AddScoped<IVisitTargetResolver, VisitTargetResolver>();
        services.AddScoped<IPassportHistoricalTargetResolver, PassportHistoricalTargetResolver>();
        services.AddSingleton<IVisitExportWriter, CanonicalVisitExportWriter>();
        services.AddScoped<IPassportWatchlistExportSource, PassportWatchlistExportSource>();
        services.AddScoped<IAccountTripExportSource, AccountTripExportSource>();
        services.AddScoped<IFederatedAccountExportSource, FederatedAccountExportSource>();
        services.AddScoped<PassportExportScheduler>();
        services.AddDurableBackgroundJobHandler<PassportExportJobHandler>();
        services.AddScoped<AccountDeletionScheduler>();
        services.AddScoped<AccountRatingDeletionService>();
        services.AddScoped<AccountDeletionCoordinator>();
        services.AddDurableBackgroundJobHandler<AccountDeletionJobHandler>();
        services.AddScoped<VisitPurgeScheduler>();
        services.AddDurableBackgroundJobHandler<VisitPurgeJobHandler>();
        services.AddScoped<RideOccurrenceAppendOrderNormalizer>();
        services.AddScoped<IPassportPendingMutationReconciler,
            PassportPendingMutationReconciler>();
        services.AddSingleton<GlobalRatingSuggestionPolicy>();
        services.AddScoped<ISitemapSectionProvider, StaticPagesSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ParksSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ParkOpeningHoursSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ParkPricingSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, HistoryTimelinesSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, HistoryArticlesSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ParkImagesSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ParkVideosSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ParkItemListsSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ParkZonesSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ParkItemsSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, StandaloneAttractionsSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ParkItemImagesSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ParkItemVideosSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, ReferencesSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, TechnicalPagesSitemapSectionProvider>();
        services.AddScoped<NewsArticleHydration>();
        services.AddScoped<NewsArticlePublicationValidator>();
        services.AddScoped<NewsFeedXmlBuilder>();
        services.AddScoped<ISitemapSectionProvider, NewsArticlesSitemapSectionProvider>();
        services.AddScoped<ISitemapSectionProvider, NewsSitemapSectionProvider>();
        services.AddScoped<ISitemapXmlWriter, SitemapXmlWriter>();
        services.AddScoped<SeoSitemapGenerationOrchestrator>();
        services.AddScoped<PublicSeoUrlResolver>();
        services.AddScoped<IPublicSeoUpdateNotifier, PublicSeoUpdateNotifier>();
        services.AddSingleton<ISeoSitemapRefreshScheduler, NoOpSeoSitemapRefreshScheduler>();
        services.AddSingleton<ISeoSitemapRuntimeStateStore, InMemorySeoSitemapRuntimeStateStore>();
        return services;
    }

    public static IServiceCollection AddDurableBackgroundJobHandler<THandler>(this IServiceCollection services)
        where THandler : class, IDurableBackgroundJobHandler
    {
        ArgumentNullException.ThrowIfNull(services);
        services.AddScoped<IDurableBackgroundJobHandler, THandler>();
        return services;
    }

    /// <summary>
    /// Enregistre explicitement les handlers Application sélectionnés.
    /// </summary>
    /// <param name="services">Conteneur d'injection de dépendances.</param>
    /// <param name="predicate">Filtre optionnel permettant d'activer seulement certains handlers.</param>
    /// <returns>Le même conteneur pour chaînage.</returns>
    public static IServiceCollection AddApplicationHandlers(this IServiceCollection services, Func<Type, bool>? predicate = null)
    {
        ArgumentNullException.ThrowIfNull(services);

        RegisterHandlers(services, typeof(ApplicationServiceCollectionExtensions).Assembly, predicate);
        return services;
    }

    private static void RegisterHandlers(IServiceCollection services, Assembly assembly, Func<Type, bool>? predicate)
    {
        IEnumerable<Type> implementationTypes = assembly
            .GetTypes()
            .Where(static type => type is { IsAbstract: false, IsInterface: false })
            .Where(type => predicate == null || predicate(type));

        foreach (Type implementationType in implementationTypes)
        {
            IEnumerable<Type> serviceTypes = implementationType
                .GetInterfaces()
                .Where(static type => type.IsGenericType)
                .Where(static type =>
                    type.GetGenericTypeDefinition() == typeof(ICommandHandler<,>) ||
                    type.GetGenericTypeDefinition() == typeof(IQueryHandler<,>) ||
                    type.GetGenericTypeDefinition() == typeof(IApplicationValidator<>));

            foreach (Type serviceType in serviceTypes)
            {
                services.AddScoped(serviceType, implementationType);
            }
        }
    }
}
