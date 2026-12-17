namespace AmusementPark.WebAPI.RateLimiting;

/// <summary>
/// Policies de rate limiting applicatif appliquées explicitement aux endpoints sensibles.
/// </summary>
public static class RateLimitPolicyNames
{
    public const string AuthLogin = "auth-login";
    public const string AuthExternalLogin = "auth-external-login";
    public const string AuthRefresh = "auth-refresh";
    public const string AuthRegistration = "auth-registration";
    public const string AuthEmailChallenge = "auth-email-challenge";
    public const string NotificationEmailUnsubscribe = "notification-email-unsubscribe";
    public const string AuthPasswordReset = "auth-password-reset";
    public const string ContactSubmission = "contact-submission";
    public const string SocialShareEvents = "social-share-events";
    public const string ImageUploadProcessing = "image-upload-processing";
    public const string ParkDataEditorOperationStatus = "park-data-editor-operation-status";
    public const string RatingDiagnostics = "rating-diagnostics";
    public const string PassportExports = "passport-exports";
    public const string OfflinePackReads = "offline-pack-reads";
    public const string PilotAuthorities = "pilot-authorities";
    public const string PassportExportDownloads = "passport-export-downloads";
    public const string HistoricalExistenceReports = "historical-existence-reports";
    public const string HistoricalExistenceReportAdministration =
        "historical-existence-report-administration";
    public const string HistoricalEditorialAdministration =
        "historical-editorial-administration";
    public const string LiveDataAdministration = "live-data-administration";
    public const string SharePublicationPreviews = "share-publication-previews";
    public const string SharePublicationConfirmations = "share-publication-confirmations";
    public const string ShareModerationReports = "share-moderation-reports";
    public const string ShareModerationAdministration = "share-moderation-administration";
    public const string ShareSocialImageRendering = "share-social-image-rendering";
    public const string ParkFitSearch = "park-fit-search";
    public const string ParkFitReports = "park-fit-reports";
    public const string ParkFitPilotEvents = "park-fit-pilot-events";
    public const string ParkFitAdministration = "park-fit-administration";
    public const string FactualEventAdministration = "factual-event-administration";
    public const string WatchPilotInteractions = "watch-pilot-interactions";
    public const string TripInvitationMutations = "trip-invitation-mutations";
}
