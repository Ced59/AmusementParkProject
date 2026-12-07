package apf.mobile.application

/** Local settings only. Never pass the anonymous identity or navigation snapshot to the API. */
interface LocalPreferences {
    fun readAppearance(): String?
    fun writeAppearance(value: String)
    fun readNavigation(): String?
    fun writeNavigation(value: String)
    fun readAnonymousId(): String?
    fun writeAnonymousId(value: String)
    fun newAnonymousId(): String
    fun onboardingDismissed(): Boolean
    fun dismissOnboarding()
}

enum class Appearance {
    SYSTEM, LIGHT, DARK;
    fun isDark(systemDark: Boolean): Boolean = when (this) {
        SYSTEM -> systemDark
        LIGHT -> false
        DARK -> true
    }
    companion object {
        fun fromStored(value: String?): Appearance = entries.firstOrNull { it.name == value } ?: SYSTEM
    }
}

private val anonymousIdPattern = Regex("[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}")

internal fun ensureAnonymousIdentity(preferences: LocalPreferences) {
    if (preferences.readAnonymousId()?.matches(anonymousIdPattern) == true) return
    val id = preferences.newAnonymousId()
    require(id.matches(anonymousIdPattern))
    preferences.writeAnonymousId(id)
}
