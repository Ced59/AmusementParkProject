package apf.mobile.infrastructure.contract.pack

/**
 * Local receipt containing the signed response AND the original monotonic
 * send/receive metadata. The metadata is not signed by the UTC authority:
 * restoration is only allowed from device-local authenticated storage.
 * Never accept a receipt from an API, intent, import, backup or preferences.
 */
internal object PilotUtcReceipt {
    private const val maximum = 1024
    private val sessionId = Regex("[A-Za-z0-9:_-]{1,128}")
    private val counter = Regex("0|[1-9][0-9]{0,18}")

    fun encode(nonce: ByteArray, sent: PilotMonotonicSample, received: PilotMonotonicSample,
               response: PilotUtcResponse): ByteArray {
        require(nonce.size == 32 && sent.bootSession == received.bootSession &&
            sessionId.matches(sent.bootSession) && received.elapsedMillis >= sent.elapsedMillis &&
            received.elapsedMillis - sent.elapsedMillis <= 3000 &&
            response.payload.size in 1..256 && response.signature.size == 64)
        return listOf("APF-UTC-RECEIPT-1", sent.bootSession, sent.elapsedMillis.toString(),
            received.elapsedMillis.toString(), PackContractReader.encodeBase64Url(nonce),
            PackContractReader.encodeBase64Url(response.payload),
            PackContractReader.encodeBase64Url(response.signature)).joinToString("\n").encodeToByteArray()
            .also { require(it.size <= maximum) }
    }

    /** Must be supplied only by the authenticated, non-backed-up storage port. */
    fun restoreAuthenticated(bytes: ByteArray, keyId: String, verifier: PackSignatureVerifier,
                             maximumAgeMillis: Long, sample: () -> PilotMonotonicSample?): PilotAnchoredClock? {
        return try {
            require(bytes.size in 1..maximum && bytes.all { it.toInt() in 32..126 || it.toInt() == 10 })
            val fields = bytes.decodeToString(throwOnInvalidSequence = true).split('\n')
            require(fields.size == 7 && fields[0] == "APF-UTC-RECEIPT-1" && sessionId.matches(fields[1]))
            require(counter.matches(fields[2]) && counter.matches(fields[3]))
            val sent = PilotMonotonicSample(fields[1], fields[2].toLong())
            val received = PilotMonotonicSample(fields[1], fields[3].toLong())
            val nonce = PackContractReader.decodeBase64Url(fields[4], 43)
            val payload = PackContractReader.decodeBase64Url(fields[5], 342)
            val signature = PackContractReader.decodeBase64Url(fields[6], 86)
            val clock = PilotUtcChallenge(nonce, sent, keyId, verifier)
                .accept(payload, signature, received, maximumAgeMillis, sample) ?: return null
            if (clock.now() == null) null else clock
        } catch (_: Exception) { null }
    }
}

/** Authentication, approval binding, no backup, and old-key invalidation are
 * mandatory responsibilities of the native adapter. No plaintext fallback.
 */
internal interface PilotUtcReceiptStore {
    suspend fun readAuthenticated(): ByteArray?
    suspend fun clear()
    suspend fun save(bytes: ByteArray)
}
