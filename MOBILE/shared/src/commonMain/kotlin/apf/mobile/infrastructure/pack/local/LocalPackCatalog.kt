package apf.mobile.infrastructure.pack.local

/** Parsed public data only. No account data, SQL, file paths or URLs from the pack. */
internal data class LocalPackCatalog(
    val parkId: String,
    val name: String,
    val zones: List<LocalPackZone>,
    val items: List<LocalPackItem>,
    val points: List<LocalPackPoint>,
)
