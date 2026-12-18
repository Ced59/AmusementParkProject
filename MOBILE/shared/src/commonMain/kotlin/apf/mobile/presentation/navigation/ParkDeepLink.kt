package apf.mobile.presentation.navigation

/** IMP-026 park deep-link contract (MOB-APP-08).
 *
 * Only one public shape is an app link: the canonical public park page
 * `https://amusement-parks.fun/{lang}/park/{id}` with an optional slug
 * segment. The host must match exactly (no www, no port, no user info),
 * the language must be one of the eight supported public languages, the
 * route type must be exactly `park` (no admin, account or item route) and
 * the park ID must satisfy the same bounded alphabet as the public
 * catalogue repository. Anything else is [ParkDeepLinkResult.Unavailable]:
 * a dedicated state that discloses nothing about whether a park exists,
 * is hidden or is forbidden. Visibility itself is enforced by the public
 * catalogue: a link to a non-visible park yields no detail data and the
 * shell falls back to the same dedicated state. */
internal sealed interface ParkDeepLinkResult {
    data class OpenPark(val parkId: String, val language: String) : ParkDeepLinkResult
    data object Unavailable : ParkDeepLinkResult
}

internal object ParkDeepLink {
    const val HOST: String = "amusement-parks.fun"
    private const val MAX_URL_LENGTH: Int = 2048
    private val SUPPORTED_LANGUAGES: Set<String> =
        setOf("en", "fr", "de", "es", "it", "nl", "pl", "pt")
    private val safeId: Regex = Regex("[A-Za-z0-9_-]{1,128}")

    /** Canonical public URL of a park page, used as the Web fallback. */
    fun webUrl(parkId: String, language: String): String {
        val lang = language.takeIf { it in SUPPORTED_LANGUAGES } ?: "en"
        val id = parkId.takeIf { safeId.matches(it) } ?: return "https://$HOST/$lang"
        return "https://$HOST/$lang/park/$id"
    }

    /** True when [rawUrl] at least targets the exact public host over
     * HTTPS, so offering it back to the browser as Web fallback is safe. */
    fun isPublicHostUrl(rawUrl: String?): Boolean {
        val url = rawUrl?.trim().orEmpty()
        if (url.length > MAX_URL_LENGTH || !url.startsWith("https://", ignoreCase = true)) return false
        val authority = url.substring(8).substringBefore('/').substringBefore('?').substringBefore('#')
        return authority.equals(HOST, ignoreCase = true)
    }

    fun parse(rawUrl: String?): ParkDeepLinkResult {
        val url = rawUrl?.trim().orEmpty()
        if (url.isEmpty() || url.length > MAX_URL_LENGTH) return ParkDeepLinkResult.Unavailable
        if (!url.startsWith("https://", ignoreCase = true)) return ParkDeepLinkResult.Unavailable
        val rest = url.substring(8).substringBefore('#').substringBefore('?')
        val authority = rest.substringBefore('/')
        // Exact domain association: no user info, no port, no www alias.
        if (!authority.equals(HOST, ignoreCase = true)) return ParkDeepLinkResult.Unavailable
        val path = rest.removePrefix(authority)
        if (!path.startsWith("/")) return ParkDeepLinkResult.Unavailable
        var segments = path.removePrefix("/").split('/')
        if (segments.lastOrNull()?.isEmpty() == true) segments = segments.dropLast(1)
        if (segments.size !in 3..4) return ParkDeepLinkResult.Unavailable
        if (segments.any { it.isEmpty() || '%' in it }) return ParkDeepLinkResult.Unavailable
        val language = segments[0]
        if (language !in SUPPORTED_LANGUAGES) return ParkDeepLinkResult.Unavailable
        if (segments[1] != "park") return ParkDeepLinkResult.Unavailable
        val parkId = segments[2]
        if (!safeId.matches(parkId)) return ParkDeepLinkResult.Unavailable
        return ParkDeepLinkResult.OpenPark(parkId, language)
    }
}
