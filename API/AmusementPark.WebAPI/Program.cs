using AmusementPark.Infrastructure.DependencyInjection;
using AmusementPark.WebAPI.DependencyInjection;
using Microsoft.AspNetCore.Builder;
using Microsoft.Extensions.Hosting;

WebApplicationBuilder builder = WebApplication.CreateBuilder(args);

builder.Services.AddApplicationModules(builder.Configuration);
builder.Services.AddInfrastructure(builder.Configuration);
builder.Services.AddOfflinePackPilotServing(builder.Configuration, builder.Environment.IsStaging());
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
