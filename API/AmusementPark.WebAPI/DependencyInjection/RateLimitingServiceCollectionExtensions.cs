using System;
using System.Globalization;
using System.Linq;
using System.Security.Cryptography;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using System.Threading.RateLimiting;
using AmusementPark.WebAPI.ClientIp;
using AmusementPark.WebAPI.Configuration;
using AmusementPark.WebAPI.Extensions;
using AmusementPark.WebAPI.RateLimiting;
using AmusementPark.WebAPI.Responses;
using Microsoft.AspNetCore.Builder;
using Microsoft.AspNetCore.Http;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;
using Microsoft.Extensions.Configuration;
using Microsoft.Extensions.DependencyInjection;

namespace AmusementPark.WebAPI.DependencyInjection;

/// <summary>
/// Enregistre le rate limiting global IP et les policies ciblées de l'API.
/// </summary>
public static class RateLimitingServiceCollectionExtensions
{
    private const int InternalSsrPermitLimit = 300;
    private const int InternalSsrWindowSeconds = 1;
    private const int PublicReadPermitLimit = 120;
    private const int PublicReadWindowSeconds = 1;
    private const int PassportExportDownloadConcurrency = 1;
    private const int ShareSocialImageRenderConcurrency = 2;
    private const int ShareSocialImageRenderQueueLimit = 4;

    public static IServiceCollection AddApiRateLimiting(this IServiceCollection services, IConfiguration configuration)
    {
        ArgumentNullException.ThrowIfNull(services);
        ArgumentNullException.ThrowIfNull(configuration);

        services.AddHttpContextAccessor();
        services.AddSingleton<IAvatarUploadAttemptLimiter, AvatarUploadAttemptLimiter>();
        services.AddSingleton<PreAuthenticationIpRateLimitingMiddleware>();

        AuthenticationRateLimitingSettings authenticationSettings = configuration
            .GetSection(AuthenticationRateLimitingSettings.ConfigurationSectionName)
            .Get<AuthenticationRateLimitingSettings>() ?? new AuthenticationRateLimitingSettings();

        FixedWindowRateLimitSettings contactSubmissionSettings = configuration
            .GetSection("RateLimiting:Contact:Submission")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(3, 900);
        FixedWindowRateLimitSettings socialShareEventSettings = configuration
            .GetSection("RateLimiting:SocialShare:Events")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(60, 60);
        FixedWindowRateLimitSettings notificationEmailUnsubscribeSettings = configuration
            .GetSection("RateLimiting:Notifications:EmailUnsubscribe")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(5, 3600);
        FixedWindowRateLimitSettings passportExportSettings = configuration
            .GetSection("RateLimiting:Passport:Exports")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(3, 600);
        FixedWindowRateLimitSettings historicalExistenceReportSettings = configuration
            .GetSection("RateLimiting:Passport:HistoricalExistenceReports")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(10, 3600);
        FixedWindowRateLimitSettings passportExportDownloadSettings = configuration
            .GetSection("RateLimiting:Passport:ExportDownloads")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(3, 600);
        FixedWindowRateLimitSettings sharePublicationPreviewSettings = configuration
            .GetSection("RateLimiting:Sharing:Previews")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(6, 60);
        FixedWindowRateLimitSettings sharePublicationConfirmationSettings = configuration
            .GetSection("RateLimiting:Sharing:Confirmations")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(6, 60);
        FixedWindowRateLimitSettings shareModerationReportSettings = configuration
            .GetSection("RateLimiting:Sharing:Reports")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(3, 3600);
        FixedWindowRateLimitSettings parkFitSearchSettings = configuration
            .GetSection("RateLimiting:ParkFit:Search")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(6, 60);
        FixedWindowRateLimitSettings parkFitReportSettings = configuration
            .GetSection("RateLimiting:ParkFit:Reports")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(3, 3600);
        FixedWindowRateLimitSettings parkFitPilotEventSettings = configuration
            .GetSection("RateLimiting:ParkFit:PilotEvents")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(30, 60);
        FixedWindowRateLimitSettings watchPilotInteractionSettings = configuration
            .GetSection("RateLimiting:WatchPilot:Interactions")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(60, 60);
        FixedWindowRateLimitSettings tripInvitationMutationSettings = configuration
            .GetSection("RateLimiting:Trips:InvitationMutations")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(60, 3600);

        services.AddRateLimiter(options =>
        {
            options.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
            options.OnRejected = static (context, cancellationToken) =>
                new ValueTask(WriteRateLimitRejectionAsync(
                    context.HttpContext,
                    context.Lease,
                    cancellationToken));
            PartitionedRateLimiter<HttpContext> passportDownloadConcurrencyLimiter =
                PartitionedRateLimiter.Create<HttpContext, string>(context =>
                    IsPassportExportDownload(context)
                        ? RateLimitPartition.GetConcurrencyLimiter(
                            partitionKey: "passport-export-download-global",
                            factory: _ => new ConcurrencyLimiterOptions
                            {
                                PermitLimit = PassportExportDownloadConcurrency,
                                QueueProcessingOrder = QueueProcessingOrder.OldestFirst,
                                QueueLimit = 0,
                            })
                        : RateLimitPartition.GetNoLimiter<string>("non-passport-export-download"));
            options.GlobalLimiter = passportDownloadConcurrencyLimiter;

            AddFixedWindowIpPolicy(options, RateLimitPolicyNames.OfflinePackReads, FixedWindowRateLimitSettings.Create(30, 60));
            AddFixedWindowIpPolicy(options, RateLimitPolicyNames.PilotAuthorities, FixedWindowRateLimitSettings.Create(30, 60));
            AddFixedWindowIpPolicy(options, RateLimitPolicyNames.AuthLogin, authenticationSettings.Login);
            AddFixedWindowIpPolicy(options, RateLimitPolicyNames.AuthExternalLogin, authenticationSettings.ExternalLogin);
            AddFixedWindowIpPolicy(options, RateLimitPolicyNames.AuthRefresh, authenticationSettings.RefreshToken);
            AddFixedWindowIpPolicy(options, RateLimitPolicyNames.AuthRegistration, authenticationSettings.Registration);
            AddFixedWindowIpPolicy(options, RateLimitPolicyNames.AuthEmailChallenge, authenticationSettings.EmailChallenge);
            options.AddPolicy(RateLimitPolicyNames.NotificationEmailUnsubscribe, context =>
                RateLimitPartition.GetFixedWindowLimiter(
                    partitionKey: GetNotificationEmailUnsubscribePartitionKey(context),
                    factory: _ => CreateFixedWindowOptions(notificationEmailUnsubscribeSettings)));
            AddFixedWindowIpPolicy(options, RateLimitPolicyNames.AuthPasswordReset, authenticationSettings.PasswordReset);
            AddFixedWindowIpPolicy(options, RateLimitPolicyNames.ContactSubmission, contactSubmissionSettings);
            AddFixedWindowIpPolicy(options, RateLimitPolicyNames.SocialShareEvents, socialShareEventSettings);
            options.AddPolicy(RateLimitPolicyNames.PassportExports, context =>
                RateLimitPartition.GetFixedWindowLimiter(
                    partitionKey: GetAuthenticatedUserPartitionKey(context),
                    factory: _ => CreateFixedWindowOptions(passportExportSettings)));
            options.AddPolicy(RateLimitPolicyNames.HistoricalExistenceReports, context =>
                RateLimitPartition.GetFixedWindowLimiter(
                    partitionKey: GetAuthenticatedUserPartitionKey(context),
                    factory: _ => CreateFixedWindowOptions(
                        historicalExistenceReportSettings)));
            options.AddPolicy(RateLimitPolicyNames.PassportExportDownloads, context =>
                IsPassportExportDownload(context)
                    ? RateLimitPartition.GetFixedWindowLimiter(
                        partitionKey: GetAuthenticatedUserPartitionKey(context),
                        factory: _ => CreateFixedWindowOptions(passportExportDownloadSettings))
                    : RateLimitPartition.GetNoLimiter<string>("passport-export-status"));
            options.AddPolicy(RateLimitPolicyNames.SharePublicationPreviews, context =>
                RateLimitPartition.GetFixedWindowLimiter(
                    partitionKey: GetSharePublicationPreviewPartitionKey(context),
                    factory: _ => CreateFixedWindowOptions(sharePublicationPreviewSettings)));
            options.AddPolicy(RateLimitPolicyNames.SharePublicationConfirmations, context =>
                RateLimitPartition.GetFixedWindowLimiter(
                    partitionKey: GetSharePublicationConfirmationPartitionKey(context),
                    factory: _ => CreateFixedWindowOptions(sharePublicationConfirmationSettings)));
            AddFixedWindowIpPolicy(
                options,
                RateLimitPolicyNames.ShareModerationReports,
                shareModerationReportSettings);
            AddFixedWindowIpPolicy(
                options,
                RateLimitPolicyNames.ParkFitSearch,
                parkFitSearchSettings);
            AddFixedWindowIpPolicy(
                options,
                RateLimitPolicyNames.ParkFitReports,
                parkFitReportSettings);
            AddFixedWindowIpPolicy(
                options,
                RateLimitPolicyNames.ParkFitPilotEvents,
                parkFitPilotEventSettings);
            options.AddPolicy(RateLimitPolicyNames.WatchPilotInteractions, context =>
                RateLimitPartition.GetFixedWindowLimiter(
                    partitionKey: GetAuthenticatedUserPartitionKey(context),
                    factory: _ => CreateFixedWindowOptions(watchPilotInteractionSettings)));
            options.AddPolicy(RateLimitPolicyNames.TripInvitationMutations, context =>
                RateLimitPartition.GetFixedWindowLimiter(
                    partitionKey: GetTripInvitationMutationPartitionKey(context),
                    factory: _ => CreateFixedWindowOptions(tripInvitationMutationSettings)));
            options.AddConcurrencyLimiter(RateLimitPolicyNames.ImageUploadProcessing, limiterOptions =>
            {
                limiterOptions.PermitLimit = 1;
                limiterOptions.QueueProcessingOrder = QueueProcessingOrder.OldestFirst;
                limiterOptions.QueueLimit = 8;
            });
            options.AddConcurrencyLimiter(RateLimitPolicyNames.RatingDiagnostics, limiterOptions =>
            {
                limiterOptions.PermitLimit = 1;
                limiterOptions.QueueProcessingOrder = QueueProcessingOrder.OldestFirst;
                limiterOptions.QueueLimit = 0;
            });
            options.AddConcurrencyLimiter(RateLimitPolicyNames.ShareSocialImageRendering, limiterOptions =>
            {
                limiterOptions.PermitLimit = ShareSocialImageRenderConcurrency;
                limiterOptions.QueueProcessingOrder = QueueProcessingOrder.OldestFirst;
                limiterOptions.QueueLimit = ShareSocialImageRenderQueueLimit;
            });
            options.AddConcurrencyLimiter(RateLimitPolicyNames.ShareModerationAdministration, limiterOptions =>
            {
                limiterOptions.PermitLimit = 1;
                limiterOptions.QueueProcessingOrder = QueueProcessingOrder.OldestFirst;
                limiterOptions.QueueLimit = 0;
            });
            options.AddConcurrencyLimiter(RateLimitPolicyNames.ParkFitAdministration, limiterOptions =>
            {
                limiterOptions.PermitLimit = 1;
                limiterOptions.QueueProcessingOrder = QueueProcessingOrder.OldestFirst;
                limiterOptions.QueueLimit = 0;
            });
            options.AddConcurrencyLimiter(
                RateLimitPolicyNames.HistoricalExistenceReportAdministration,
                limiterOptions =>
                {
                    limiterOptions.PermitLimit = 1;
                    limiterOptions.QueueProcessingOrder = QueueProcessingOrder.OldestFirst;
                    limiterOptions.QueueLimit = 0;
                });
            options.AddConcurrencyLimiter(
                RateLimitPolicyNames.HistoricalEditorialAdministration,
                limiterOptions =>
                {
                    limiterOptions.PermitLimit = 1;
                    limiterOptions.QueueProcessingOrder = QueueProcessingOrder.OldestFirst;
                    limiterOptions.QueueLimit = 0;
                });
            options.AddConcurrencyLimiter(
                RateLimitPolicyNames.LiveDataAdministration,
                limiterOptions =>
                {
                    limiterOptions.PermitLimit = 1;
                    limiterOptions.QueueProcessingOrder = QueueProcessingOrder.OldestFirst;
                    limiterOptions.QueueLimit = 0;
                });
            options.AddConcurrencyLimiter(RateLimitPolicyNames.FactualEventAdministration, limiterOptions =>
            {
                limiterOptions.PermitLimit = 1;
                limiterOptions.QueueProcessingOrder = QueueProcessingOrder.OldestFirst;
                limiterOptions.QueueLimit = 0;
            });
            options.AddPolicy(RateLimitPolicyNames.ParkDataEditorOperationStatus, context =>
                RateLimitPartition.Get(
                    partitionKey: GetParkDataEditorTokenPartitionKey(context),
                    factory: _ => new MinimumIntervalRateLimiter(TimeSpan.FromSeconds(5))));
        });

        return services;
    }

    public static IApplicationBuilder UseApiRateLimiting(this IApplicationBuilder app)
    {
        ArgumentNullException.ThrowIfNull(app);
        return app.UseMiddleware<PreAuthenticationIpRateLimitingMiddleware>();
    }

    public static IApplicationBuilder UseApiAuthenticationRateLimiting(this IApplicationBuilder app)
    {
        ArgumentNullException.ThrowIfNull(app);
        return app.UseRateLimiter();
    }

    internal static Task WriteRateLimitRejectionAsync(
        HttpContext context,
        RateLimitLease lease,
        CancellationToken cancellationToken)
    {
        if (lease.TryGetMetadata(MetadataName.RetryAfter, out TimeSpan retryAfter))
        {
            context.Response.Headers["Retry-After"] = Math.Ceiling(retryAfter.TotalSeconds).ToString("0", CultureInfo.InvariantCulture);
        }

        ProblemDetails problemDetails = ApiProblemDetailsFactory.Create(
            context,
            StatusCodes.Status429TooManyRequests,
            ApiProblemDetailsFactory.GetDefaultTitle(StatusCodes.Status429TooManyRequests),
            ApiProblemDetailsFactory.GetDefaultDetail(StatusCodes.Status429TooManyRequests),
            "rate-limit.exceeded");

        return ApiProblemDetailsFactory.WriteAsync(context, problemDetails, cancellationToken);
    }

    internal static PartitionedRateLimiter<HttpContext> CreatePreAuthenticationIpLimiter(
        IConfiguration configuration)
    {
        FixedWindowRateLimitSettings globalSettings = GetGlobalRateLimitSettings(configuration);
        FixedWindowRateLimitSettings publicReadSettings = configuration
            .GetSection("RateLimiting:PublicReads")
            .Get<FixedWindowRateLimitSettings>() ?? FixedWindowRateLimitSettings.Create(
                PublicReadPermitLimit,
                PublicReadWindowSeconds);

        return PartitionedRateLimiter.Create<HttpContext, string>(context =>
        {
            if (InternalSsrRateLimitClassifier.IsInternalSsrRequest(context))
            {
                return RateLimitPartition.GetFixedWindowLimiter(
                    partitionKey: "internal-ssr",
                    factory: _ => new FixedWindowRateLimiterOptions
                    {
                        PermitLimit = InternalSsrPermitLimit,
                        Window = TimeSpan.FromSeconds(InternalSsrWindowSeconds),
                        QueueProcessingOrder = QueueProcessingOrder.OldestFirst,
                        QueueLimit = InternalSsrPermitLimit,
                        AutoReplenishment = true,
                    });
            }

            string remoteIpPartitionKey = GetRemoteIpPartitionKey(context);
            if (IsSafeReadMethod(context.Request.Method))
            {
                return RateLimitPartition.GetFixedWindowLimiter(
                    partitionKey: $"public-read:{remoteIpPartitionKey}",
                    factory: _ => CreateFixedWindowOptions(publicReadSettings));
            }

            return RateLimitPartition.GetFixedWindowLimiter(
                partitionKey: $"general:{remoteIpPartitionKey}",
                factory: _ => CreateFixedWindowOptions(globalSettings));
        });
    }

    private static void AddFixedWindowIpPolicy(RateLimiterOptions options, string policyName, FixedWindowRateLimitSettings settings)
    {
        options.AddPolicy(policyName, context => RateLimitPartition.GetFixedWindowLimiter(
            partitionKey: GetRemoteIpPartitionKey(context),
            factory: _ => CreateFixedWindowOptions(settings)));
    }

    private static FixedWindowRateLimiterOptions CreateFixedWindowOptions(FixedWindowRateLimitSettings settings)
    {
        int permitLimit = Math.Max(1, settings.PermitLimit);
        int windowSeconds = Math.Max(1, settings.WindowSeconds);

        return new FixedWindowRateLimiterOptions
        {
            PermitLimit = permitLimit,
            Window = TimeSpan.FromSeconds(windowSeconds),
            QueueProcessingOrder = QueueProcessingOrder.OldestFirst,
            QueueLimit = 0,
            AutoReplenishment = true,
        };
    }

    private static string GetRemoteIpPartitionKey(HttpContext context)
    {
        string remoteIp = ClientIpAddressResolver.Resolve(context) ?? "unknown";
        return $"ip:{remoteIp}";
    }

    private static string GetParkDataEditorTokenPartitionKey(HttpContext context)
    {
        string authorizationHeader = context.Request.Headers.Authorization.ToString();
        if (string.IsNullOrWhiteSpace(authorizationHeader))
        {
            return $"park-data-editor-status:{GetRemoteIpPartitionKey(context)}";
        }

        byte[] hash = SHA256.HashData(Encoding.UTF8.GetBytes(authorizationHeader));
        return $"park-data-editor-status:{Convert.ToHexString(hash)}";
    }

    private static string GetAuthenticatedUserPartitionKey(HttpContext context)
    {
        string? userId = context.User.GetUserId();
        return string.IsNullOrWhiteSpace(userId)
            ? $"passport-export:{GetRemoteIpPartitionKey(context)}"
            : $"passport-export:user:{userId}";
    }

    internal static string GetSharePublicationPreviewPartitionKey(HttpContext context)
    {
        string? userId = context.User.GetUserId();
        return string.IsNullOrWhiteSpace(userId)
            ? $"share-publication-preview:{GetRemoteIpPartitionKey(context)}"
            : $"share-publication-preview:user:{userId}";
    }

    internal static string GetTripInvitationMutationPartitionKey(HttpContext context)
    {
        string? userId = context.User.GetUserId();
        return string.IsNullOrWhiteSpace(userId)
            ? $"trip-invitation-mutation:{GetRemoteIpPartitionKey(context)}"
            : $"trip-invitation-mutation:user:{userId}";
    }

    internal static string GetSharePublicationConfirmationPartitionKey(HttpContext context)
    {
        string? userId = context.User.GetUserId();
        return string.IsNullOrWhiteSpace(userId)
            ? $"share-publication-confirmation:{GetRemoteIpPartitionKey(context)}"
            : $"share-publication-confirmation:user:{userId}";
    }

    internal static string GetNotificationEmailUnsubscribePartitionKey(HttpContext context)
    {
        string token = context.Request.Query["token"].ToString().Trim();
        if (token.Length == 0)
        {
            return $"notification-email-unsubscribe:{GetRemoteIpPartitionKey(context)}";
        }

        byte[] hash = SHA256.HashData(Encoding.UTF8.GetBytes(token));
        return $"notification-email-unsubscribe:token:{Convert.ToHexString(hash)}";
    }

    internal static bool IsPassportExportDownload(HttpContext context)
    {
        return context.Request.Path.StartsWithSegments("/me/passport/exports")
            && bool.TryParse(
                context.Request.Query["download"].ToString(),
                out bool download)
            && download;
    }

    private static bool IsSafeReadMethod(string method)
    {
        return HttpMethods.IsGet(method) || HttpMethods.IsHead(method);
    }

    private static FixedWindowRateLimitSettings GetGlobalRateLimitSettings(IConfiguration configuration)
    {
        IConfigurationSection? firstRule = configuration
            .GetSection("IpRateLimiting:GeneralRules")
            .GetChildren()
            .FirstOrDefault();

        if (firstRule is null)
        {
            return new FixedWindowRateLimitSettings
            {
                PermitLimit = 30,
                WindowSeconds = 1,
            };
        }

        return new FixedWindowRateLimitSettings
        {
            PermitLimit = int.TryParse(firstRule["Limit"], NumberStyles.Integer, CultureInfo.InvariantCulture, out int limit) ? limit : 30,
            WindowSeconds = ParsePeriodSeconds(firstRule["Period"]),
        };
    }

    private static int ParsePeriodSeconds(string? period)
    {
        if (string.IsNullOrWhiteSpace(period))
        {
            return 1;
        }

        string trimmedPeriod = period.Trim();
        char suffix = trimmedPeriod[^1];
        string numericPart = char.IsLetter(suffix) ? trimmedPeriod[..^1] : trimmedPeriod;

        if (!int.TryParse(numericPart, NumberStyles.Integer, CultureInfo.InvariantCulture, out int value) || value <= 0)
        {
            return 1;
        }

        return char.ToLowerInvariant(suffix) switch
        {
            's' => value,
            'm' => value * 60,
            'h' => value * 60 * 60,
            'd' => value * 60 * 60 * 24,
            _ => value,
        };
    }
}
