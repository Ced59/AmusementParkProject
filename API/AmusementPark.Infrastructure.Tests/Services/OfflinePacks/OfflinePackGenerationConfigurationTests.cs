using AmusementPark.Infrastructure.Configuration.OfflinePacks;
using Microsoft.Extensions.Configuration;
using Xunit;

namespace AmusementPark.Infrastructure.Tests.Services.OfflinePacks;

public sealed class OfflinePackGenerationConfigurationTests : IDisposable
{
    private readonly DirectoryInfo directory = Directory.CreateTempSubdirectory("apf-generation-");
    private readonly IConfiguration configuration = new ConfigurationBuilder().AddInMemoryCollection(
        new Dictionary<string, string?> { ["OfflinePacks:UseMountedGeneration"] = "true" }).Build();

    private string Manifest => Path.Combine(directory.FullName, "generation.json");

    [Fact]
    public void EmptyVolumeIsOffAndMountedMaterialIsNotAddedToConfiguration()
    {
        Assert.False(OfflinePackGenerationConfiguration.Read(configuration, directory.FullName).Enabled);
        File.WriteAllText(Manifest, """{"Enabled":true,"PrebuildParkId":"fixture","StorageSecretKey":"fixture-only"}""");
        Assert.Throws<InvalidOperationException>(() => OfflinePackGenerationConfiguration.Read(configuration, directory.FullName));
        File.WriteAllText(Path.Combine(directory.FullName, "signing.der"), "fixture");
        File.WriteAllText(Path.Combine(directory.FullName, "trust.json"), "{}");
        OfflinePackGenerationSettings settings = OfflinePackGenerationConfiguration.Read(configuration, directory.FullName);
        Assert.Equal("fixture", settings.PrebuildParkId);
        Assert.Equal("fixture-only", settings.StorageSecretKey);
        Assert.Equal(Path.Combine(directory.FullName, "signing.der"), settings.SigningKeyPath);
        Assert.Equal(Path.Combine(directory.FullName, "trust.json"), settings.TrustRegistryPath);
        Assert.False(configuration.GetSection("OfflinePacks:Generation").Exists());
        // Loading a document does not bypass the existing generation policy.
        Assert.Throws<InvalidOperationException>(() => settings.Validate("mongo", "images", "image-user", true));
    }

    [Theory]
    [InlineData("")]
    [InlineData("null")]
    [InlineData("{\"Enabled\":false,\"Enabled\":true}")]
    [InlineData("{\"MongoDB\":{\"Url\":\"fixture-only\"}}")]
    [InlineData("{\"SigningKeyPath\":\"/other\"}")]
    [InlineData("{\"TrustRegistryPath\":\"/other\"}")]
    [InlineData("{\"StorageSecretKey\":\"fixture-only\",\"PrebuildParkId\":null}")]
    public void RejectsMalformedOrOutOfScopeSettingsWithoutLeakingInput(string json)
    {
        File.WriteAllText(Manifest, json);
        InvalidOperationException error = Assert.Throws<InvalidOperationException>(
            () => OfflinePackGenerationConfiguration.Read(configuration, directory.FullName));
        Assert.DoesNotContain("fixture-only", error.ToString());
        Assert.Null(error.InnerException);
    }

    [Fact]
    public void EnforcesSizeAndRejectsTwoSourcesEvenIfOneIsDisabled()
    {
        File.WriteAllText(Manifest, "{}" + new string(' ', 16 * 1024));
        Assert.Throws<InvalidOperationException>(() => OfflinePackGenerationConfiguration.Read(configuration, directory.FullName));
        IConfiguration both = new ConfigurationBuilder().AddInMemoryCollection(new Dictionary<string, string?>
        {
            ["OfflinePacks:UseMountedGeneration"] = "true",
            ["OfflinePacks:Generation:Enabled"] = "false"
        }).Build();
        File.Delete(Manifest);
        Assert.Throws<InvalidOperationException>(() => OfflinePackGenerationConfiguration.Read(both, directory.FullName));
    }

    [Fact]
    public void SeparateServingFileIsStrictAndCannotSwitchOnGeneration()
    {
        Assert.False(OfflinePackGenerationConfiguration.ReadServing(configuration, directory.FullName).Enabled);
        string file = Path.Combine(directory.FullName, "serving.json");
        File.WriteAllText(file, """{"Enabled":true,"ReadAccessKey":"test"}""");
        Assert.True(OfflinePackGenerationConfiguration.ReadServing(configuration, directory.FullName).Enabled);
        Assert.False(OfflinePackGenerationConfiguration.Read(configuration, directory.FullName).Enabled);
        File.WriteAllText(file, """{"Enabled":true,"Enabled":false,"ReadSecretKey":"private-test"}""");
        InvalidOperationException error = Assert.Throws<InvalidOperationException>(
            () => OfflinePackGenerationConfiguration.ReadServing(configuration, directory.FullName));
        Assert.DoesNotContain("private-test", error.ToString());
    }

    public void Dispose() => directory.Delete(true);
}
