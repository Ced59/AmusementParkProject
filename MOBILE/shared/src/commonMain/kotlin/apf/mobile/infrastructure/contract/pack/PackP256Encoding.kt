package apf.mobile.infrastructure.contract.pack

/** Encoding adapter, not cryptographic arithmetic. Native platform verifies the signature. */
internal object PackP256Encoding {
    private val prefix = "3059301306072a8648ce3d020106082a8648ce3d03010703420004"
        .chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    fun isP256Spki(bytes: ByteArray): Boolean =
        bytes.size == 91 && prefix.indices.all { bytes[it] == prefix[it] }

    fun signatureDer(raw: ByteArray): ByteArray {
        require(raw.size == 64) { "signature_size" }
        fun component(offset: Int): ByteArray {
            var start = offset
            while (start < offset + 31 && raw[start] == 0.toByte()) start++
            var part = raw.copyOfRange(start, offset + 32)
            if (part[0].toInt() < 0) part = byteArrayOf(0) + part
            return byteArrayOf(2, part.size.toByte()) + part
        }
        val sequence = component(0) + component(32)
        return byteArrayOf(0x30, sequence.size.toByte()) + sequence
    }
}
