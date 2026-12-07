package apf.mobile.application

/** Local UI settings only. No account, telemetry, token or server synchronization. */
interface LocalPreferences {
    fun readAppearance(): String?
    fun writeAppearance(value: String)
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
