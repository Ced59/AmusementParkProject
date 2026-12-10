package apf.mobile.presentation.navigation

internal enum class Destination(val available: Boolean) {
    HOME(true), EXPLORE(true), VISIT(false), PASSPORT(false), ME(true);

    companion object {
        fun fromStored(value: String?): Destination =
            entries.firstOrNull { it.name == value && it.available } ?: HOME
    }
}
