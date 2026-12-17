package apf.mobile.infrastructure.pack.download

import apf.mobile.infrastructure.contract.pack.PackManifestV1
import apf.mobile.infrastructure.contract.pack.PackManifestV1ChunksItem

/**
 * Private resumable staging only. Caller authenticates the manifest before entering.
 * Implementations bind all files to its exact scope/revision/signed descriptor and
 * serialize the complete download session. A stored prefix is never trusted data.
 */
internal interface PilotChunkStaging {
    suspend fun <T> withManifest(manifest: PackManifestV1, block: suspend (PilotChunkSession) -> T): T
    /** True when staged bytes for this scope remain (removal retry). */
    suspend fun hasStaged(): Boolean
    /** Delete every staged revision of this scope under its lock.
     * True only when nothing remains; failure stays retryable. */
    suspend fun clearStaged(): Boolean
}

internal interface PilotChunkSession {
    fun readPrefix(chunk: PackManifestV1ChunksItem): ByteArray
    fun checkpoint(chunk: PackManifestV1ChunksItem, prefix: ByteArray)
    fun discard(chunk: PackManifestV1ChunksItem)
}
