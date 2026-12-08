package apf.mobile.infrastructure.pack.local

internal data class LocalPackPoint(
    val entityKind: String, val entityId: String, val kind: String, val latitudeE6: Long, val longitudeE6: Long,
)
