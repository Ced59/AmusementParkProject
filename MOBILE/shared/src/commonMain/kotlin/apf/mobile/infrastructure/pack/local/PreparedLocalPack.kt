package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.PackManifestV1

/** Ephemeral staging input only, never proof of current permission to activate a revision. */
internal data class PreparedLocalPack(
    val manifest: PackManifestV1,
    val payloadSha256: String,
    val catalog: LocalPackCatalog,
)
