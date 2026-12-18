using AmusementPark.Infrastructure.Services.OfflinePacks;
using AmusementPark.Infrastructure.Configuration.BackgroundJobs;
using AmusementPark.Infrastructure.DependencyInjection;
using AmusementPark.WebAPI.DependencyInjection;
using Microsoft.AspNetCore.Builder;
using Microsoft.Extensions.Hosting;

if (args.Any(arg => arg.StartsWith("--offline-pack-projection-fr", StringComparison.Ordinal)))
{
    if (args is not ["--offline-pack-projection-fr", var parkId])
    {
        Environment.ExitCode = 2;
        return;
    }
    try
    {
        using CancellationTokenSource deadline = new(TimeSpan.FromSeconds(20));
        WebApplicationBuilder inspection = WebApplication.CreateBuilder(Array.Empty<string>());
        string? report = await OfflinePackProjectionInspection.ReadAsync(inspection.Configuration, parkId, deadline.Token);
        if (report is not null)
        {
            Console.WriteLine(report);
            return;
        }
    }
    catch (Exception)
    {
        // Never print connection strings, credentials, catalogue values or stack traces.
    }
    Console.Error.WriteLine("offline_pack_projection_unavailable");
    Environment.ExitCode = 1;
    return;
}

WebApplicationBuilder builder = WebApplication.CreateBuilder(args);

builder.Services.AddApplicationModules(builder.Configuration);
builder.Services.AddInfrastructure(builder.Configuration);
builder.Services.AddOfflinePackPilotServing(builder.Configuration, builder.Environment.IsStaging(),
    builder.Environment.IsProduction(),
    DurableBackgroundJobWorkerSettings.Bind(builder.Configuration).Enabled);
builder.Services.AddPilotAuthorities(builder.Configuration, builder.Environment.IsProduction());
builder.Services.AddSingleton<AmusementPark.WebAPI.Controllers.OfflinePackDeviceAccess>();
builder.Services.AddMongoInitialization();
builder.Services.AddApiAuthentication(builder.Configuration);
builder.Services.AddApiCors(builder.Configuration, builder.Environment);
builder.Services.AddApiRateLimiting(builder.Configuration);
builder.Services.AddApiForwardedHeaders(builder.Configuration);
builder.Services.AddApiContentSecurityPolicy(builder.Configuration);
builder.Services.AddApiSwagger();
builder.Services.AddHttpApi(builder.Configuration);
WebApplication app = builder.Build();

await app.InitializeMongoAsync();

if (app.Environment.IsDevelopment())
{
    app.UseApiSwagger();
}

app.UseApiPipeline();
app.MapDiagnosticEndpoints();

app.Run();
