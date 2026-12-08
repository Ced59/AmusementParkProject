using System.Text.RegularExpressions;

namespace AmusementPark.WebAPI.Configuration;

public sealed class MobileCapabilitiesSettings
{
    public const string SectionName = "MobileCapabilities";

    // Disabled at deployment: the existing public catalogue remains readable,
    // optional mobile capabilities are off, and no flag evaluation is performed.
    public bool Enabled { get; set; }
    public string MinimumAppVersion { get; set; } = "0.1.0";
    public int MinimumPackSchema { get; set; } = 1;
    public int MaximumPackSchema { get; set; } = 1;
    public bool Maintenance { get; set; }
    public bool CatalogEnabled { get; set; } = true;
    public int TtlSeconds { get; set; } = 60;

    public bool IsValid()
    {
        return this.MinimumAppVersion is not null
            && Regex.IsMatch(this.MinimumAppVersion, @"\A[0-9]{1,6}\.[0-9]{1,6}\.[0-9]{1,6}\z")
            && this.MinimumPackSchema is >= 1 and <= 100000
            && this.MaximumPackSchema >= this.MinimumPackSchema
            && this.MaximumPackSchema <= 100000
            && this.TtlSeconds is >= 1 and <= 600;
    }
}
