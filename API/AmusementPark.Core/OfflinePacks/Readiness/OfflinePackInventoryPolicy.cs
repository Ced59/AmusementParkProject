namespace AmusementPark.Core.OfflinePacks.Readiness;

/// <summary>Domain eligibility for the bounded v1 pilot inventory. Independent of
/// signed wire models, storage, URLs and approval IO.</summary>
public static class OfflinePackInventoryPolicy
{
    public const int MaximumImages = 8;
    public const int MaximumPlans = 1;
    public const int MaximumAssets = MaximumImages + MaximumPlans;
    private static readonly string[] RequiredRoles = ["catalog", "items", "points", "zones"];

    public static bool IsCatalogueRole(string role) => role is "catalog" or "items" or "points" or "zones";
    public static bool IsMediaRole(string role) => role is "image" or "plan";

    public static bool IsEligible(string tier, IReadOnlyList<string> roles,
        bool catalog, bool map, bool plan, bool hours, bool pricing, bool restrictions, bool live, bool routing)
    {
        if (tier is not ("essential" or "complete") || roles is null
            || roles.Count < RequiredRoles.Length || roles.Count > RequiredRoles.Length + MaximumAssets
            || !catalog || map || hours || pricing || restrictions || live || routing
            || RequiredRoles.Any(role => roles.Count(x => x == role) != 1)
            || roles.Any(role => !IsCatalogueRole(role) && !IsMediaRole(role)))
        {
            return false;
        }
        int images = roles.Count(x => x == "image");
        int plans = roles.Count(x => x == "plan");
        return images <= MaximumImages && plans <= MaximumPlans && plan == (plans > 0)
            && (tier == "complete" ? images + plans > 0 : images + plans == 0);
    }
}
