package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.*

/**
 * Bounded immutable copies of the original signed bytes. This is NOT a trust assertion.
 * Retaining these bytes alongside the SQLite projection permits independent verification
 * after a process restart. Never serialize a PreparedLocalPack as authorization.
 */
internal class LocalPackEvidence(envelope: ByteArray, chunks: Map<String, ByteArray>) {
    companion object {
        const val maximumObjectBytes = 256 * 1024
        val roles: Set<String> get() = setOf("catalog", "items", "points", "zones")
    }

    private val signedEnvelope: ByteArray
    private val originals: Map<String, ByteArray>

    init {
        require(envelope.size in 1..PackContractReader.maxEnvelopeBytes)
        require(chunks.keys == roles && chunks.values.all { it.size in 1..maximumObjectBytes })
        signedEnvelope = envelope.copyOf()
        originals = chunks.mapValues { it.value.copyOf() }
    }

    val envelopeBytes: Long get() = signedEnvelope.size.toLong()
    val transferBytes: Long get() = originals.values.sumOf { it.size.toLong() }

    fun copyEnvelope(): ByteArray = signedEnvelope.copyOf()

    fun copyChunk(role: String): ByteArray = originals.getValue(role).copyOf()

    fun prepare(trust: PackTrustSnapshot, verifierFactory: (Map<String, ByteArray>) -> PackSignatureVerifier,
                context: PackValidationContext, preparer: LocalPackImportPreparer): PreparedLocalPack =
        preparer.prepare(signedEnvelope, trust, verifierFactory, context) { copyChunk(it.role) }
}
