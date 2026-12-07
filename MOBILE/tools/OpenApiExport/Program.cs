using AmusementPark.WebAPI.DependencyInjection;
using Microsoft.AspNetCore.Hosting.Server;
using Microsoft.AspNetCore.Hosting.Server.Features;

if (args.Length != 1)
{
    throw new ArgumentException("Expected an output path for the temporary raw OpenAPI document.");
}

string destination = Path.GetFullPath(args[0]);
WebApplicationBuilder builder = WebApplication.CreateBuilder(new WebApplicationOptions
{
    Args = [],
    ApplicationName = typeof(AmusementPark.WebAPI.DependencyInjection.SwaggerServiceCollectionExtensions).Assembly.GetName().Name!,
    EnvironmentName = "OpenApiExport",
    ContentRootPath = AppContext.BaseDirectory,
});
builder.Configuration.Sources.Clear();
// Keep an isolated writable provider for host settings, without external configuration.
builder.Configuration.AddInMemoryCollection();
builder.WebHost.UseUrls("http://127.0.0.1:0");
builder.Host.UseDefaultServiceProvider(options =>
{
    options.ValidateScopes = true;
    // This metadata-only host deliberately does not resolve application or persistence services.
    options.ValidateOnBuild = false;
});
builder.Services.AddHttpApi(builder.Configuration);
builder.Services.AddControllers().AddApplicationPart(typeof(AmusementPark.WebAPI.DependencyInjection.SwaggerServiceCollectionExtensions).Assembly);
builder.Services.AddApiSwagger();

await using WebApplication app = builder.Build();
// No production pipeline, mapped controllers, Mongo initialization, or external services.
app.UseApiSwagger();
using CancellationTokenSource deadline = new(TimeSpan.FromSeconds(30));
await app.StartAsync(deadline.Token);
try
{
    IServer server = app.Services.GetRequiredService<IServer>();
    string address = server.Features.Get<IServerAddressesFeature>()!.Addresses.Single();
    using HttpClient client = new(new HttpClientHandler { AllowAutoRedirect = false });
    using HttpResponseMessage response = await client.GetAsync(
        new Uri(new Uri(address), "/swagger/v1/swagger.json"), deadline.Token);
    response.EnsureSuccessStatusCode();
    string document = await response.Content.ReadAsStringAsync(deadline.Token);
    await File.WriteAllTextAsync(destination, document, deadline.Token);
}
finally
{
    await app.StopAsync(CancellationToken.None);
}
