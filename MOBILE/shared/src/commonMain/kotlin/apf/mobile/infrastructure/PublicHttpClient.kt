package apf.mobile.infrastructure

import apf.mobile.application.CatalogResult
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.request.accept
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.readRemaining
import kotlinx.coroutines.CancellationException
import kotlinx.io.readByteArray
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private const val MAX_BYTES = 524288
private const val MAX_PROBLEM_BYTES = 8192
private val languageTag = Regex("[A-Za-z]{2,8}(-[A-Za-z0-9]{1,8}){0,3}")

@Serializable
private data class ProblemDto(val status: Int? = null)

internal fun HttpClientConfig<*>.configurePublicClient() {
    expectSuccess = false
    followRedirects = false
    install(HttpTimeout) {
        requestTimeoutMillis = 15000
        connectTimeoutMillis = 5000
        socketTimeoutMillis = 10000
    }
}
internal expect fun createPlatformClient(): HttpClient

/** Common typed, bounded GET transport. Never forwards credentials or follows redirects. */
internal class PublicHttpClient(private val client: HttpClient, private val baseUrl: String?) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun <T, R> get(
        path: String,
        serializer: DeserializationStrategy<T>,
        parameters: Map<String, String> = emptyMap(),
        language: String? = null,
        ifNoneMatch: String? = null,
        onNotModified: (() -> R)? = null,
        onEntityTag: ((String?) -> Unit)? = null,
        map: (T) -> R,
    ): CatalogResult<R> {
        val base = baseUrl ?: return CatalogResult.Unconfigured
        require(path.startsWith("/") && !path.startsWith("//") && '?' !in path && '#' !in path)
        require(language == null || languageTag.matches(language))
        return try {
            client.prepareGet(base + path) {
                accept(ContentType.Application.Json)
                ifNoneMatch?.let { header(HttpHeaders.IfNoneMatch, it) }
                language?.let { header(HttpHeaders.AcceptLanguage, it) }
                parameters.forEach { (key, value) -> parameter(key, value) }
            }.execute { response ->
                if (response.status.value == 304 && ifNoneMatch != null && onNotModified != null) {
                    if (response.headers[HttpHeaders.ETag] != ifNoneMatch) return@execute CatalogResult.InvalidResponse
                    onEntityTag?.invoke(ifNoneMatch)
                    return@execute CatalogResult.Data(onNotModified())
                }
                if (!response.status.isSuccess()) return@execute readError(response)
                val bytes = response.bodyAsChannel().readRemaining(MAX_BYTES.toLong() + 1).readByteArray()
                if (bytes.size > MAX_BYTES) return@execute CatalogResult.InvalidResponse
                try {
                    val value = map(json.decodeFromString(serializer, bytes.decodeToString(throwOnInvalidSequence = true)))
                    onEntityTag?.invoke(response.headers[HttpHeaders.ETag])
                    CatalogResult.Data(value)
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    CatalogResult.InvalidResponse
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            CatalogResult.NetworkError
        }
    }

    private suspend fun readError(response: HttpResponse): CatalogResult.HttpError {
        val status = response.status.value
        // A bounded delta-seconds or HTTP-date hint only. Never automatically retry or trust arbitrary server text.
        val retryAfter = retryAfterSeconds(response.headers[HttpHeaders.RetryAfter])
        val contentType = response.headers[HttpHeaders.ContentType]?.substringBefore(';')?.trim()
        if (!contentType.equals("application/problem+json", ignoreCase = true)) return CatalogResult.HttpError(status, retryAfterSeconds = retryAfter)
        val validProblem = try {
            val bytes = response.bodyAsChannel().readRemaining(MAX_PROBLEM_BYTES.toLong() + 1).readByteArray()
            bytes.size <= MAX_PROBLEM_BYTES &&
                json.decodeFromString(ProblemDto.serializer(), bytes.decodeToString(throwOnInvalidSequence = true)).status == status
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
        // HTTP status is authoritative. Never propagate server detail, traceId or instance into UI.
        return CatalogResult.HttpError(status, validProblem, retryAfter)
    }
}
