namespace AmusementPark.WebAPI.Contracts.Parks;

public sealed class ParkCategoryCountDto
{
    public string Category { get; set; } = string.Empty;

    public int Count { get; set; }
}
