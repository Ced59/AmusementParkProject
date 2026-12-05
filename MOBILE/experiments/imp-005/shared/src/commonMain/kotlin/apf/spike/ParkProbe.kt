package apf.spike

import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal const val PARK_ID = "4e0155db-9dbf-4755-a32f-0cc8950d61c4"
internal const val PROBE_URL = "https://amusement-parks.fun/api/parks/$PARK_ID/detail-summary"
private const val MAX_BYTES = 524288

@Serializable
internal data class ParkSummary(val park: ParkDto)

@Serializable
internal data class ParkDto(
    val id: String,
    val name: String,
    val isVisible: Boolean,
    val city: String? = null,
    val countryCode: String? = null
)

internal sealed interface ProbeResult {
    data class Success(val park: ParkDto) : ProbeResult
    data class HttpError(val status: Int) : ProbeResult
    data object InvalidResponse : ProbeResult
    data object NetworkError : ProbeResult
}

internal fun HttpClientConfig<*>.configureProbe() {
    expectSuccess = false
    followRedirects = false
    install(HttpTimeout) {
        requestTimeoutMillis = 15000
        connectTimeoutMillis = 5000
        socketTimeoutMillis = 10000
    }
}

internal class ParkProbe(private val client: HttpClient) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun read(): ProbeResult {
        return try {
            client.prepareGet(PROBE_URL) { accept(ContentType.Application.Json) }.execute { response ->
                if (!response.status.isSuccess()) return@execute ProbeResult.HttpError(response.status.value)
                val bytes = response.bodyAsChannel().readRemaining(MAX_BYTES.toLong() + 1).readByteArray()
                if (bytes.size > MAX_BYTES) return@execute ProbeResult.InvalidResponse
                decode(bytes)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            ProbeResult.NetworkError
        }
    }

    private fun decode(bytes: ByteArray): ProbeResult = try {
        val park = json.decodeFromString<ParkSummary>(bytes.decodeToString(throwOnInvalidSequence = true)).park
        if (!park.id.equals(PARK_ID, ignoreCase = true) || !park.isVisible || park.name.isBlank()) {
            ProbeResult.InvalidResponse
        } else {
            ProbeResult.Success(park)
        }
    } catch (_: Exception) {
        ProbeResult.InvalidResponse
    }
}

internal expect fun createPlatformClient(): HttpClient
internal expect fun platformName(): String
