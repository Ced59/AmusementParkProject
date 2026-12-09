package apf.mobile.infrastructure.pack.download

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class PackResumePolicyTest {
    private val etag = "\"" + "a".repeat(64) + "\""

    @Test fun exactRangeAndFullRestart() {
        assertEquals(PackResponsePlan(true, 4, 6), PackResumePolicy.plan(10, etag, 4, 206, etag, 6, "bytes 4-9/10", null))
        assertEquals(PackResponsePlan(false, 0, 10), PackResumePolicy.plan(10, etag, 4, 200, etag, 10, null, "identity"))
    }

    @Test fun rejectsUntrustedResponseMetadata() {
        fun reject(status: Int = 206, tag: String? = etag, length: Long = 6, range: String? = "bytes 4-9/10", encoding: String? = null, offset: Long = 4) {
            assertFailsWith<IllegalArgumentException> { PackResumePolicy.plan(10, etag, offset, status, tag, length, range, encoding) }
        }
        reject(tag = "\"changed\"")
        reject(tag = null)
        reject(tag = "W/$etag")
        reject(length = 5)
        reject(range = "bytes 3-9/10")
        reject(range = "bytes 4-9/11")
        reject(encoding = "gzip")
        reject(status = 416)
        reject(status = 302)
        reject(offset = 10)
        reject(offset = 0)
        reject(status = 200, length = 10)
    }
}
