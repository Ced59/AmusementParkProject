package apf.mobile.infrastructure

import apf.mobile.application.CapabilitySnapshot
import apf.mobile.application.CatalogResult
import apf.mobile.application.MobileCapabilities
import apf.mobile.application.MobileCapabilitySource
import apf.mobile.application.PublicMobileFlag
import io.ktor.client.HttpClient
import kotlinx.serialization.Serializable

@Serializable
private data class MobileFlagDto(val key: String, val isEnabled: Boolean)

@Serializable
private data class MobileCapabilitiesDto(
    val contractVersion: Int,
    val minimumAppVersion: String,
    val minimumPackSchema: Int,
    val maximumPackSchema: Int,
    val maintenance: Boolean,
    val catalogEnabled: Boolean,
    val ttlSeconds: Int,
    val flags: List<MobileFlagDto>,
) {
    fun toPolicy() = MobileCapabilities(contractVersion, minimumAppVersion, minimumPackSchema,
        maximumPackSchema, maintenance, catalogEnabled, ttlSeconds,
        flags.map { PublicMobileFlag(it.key, it.isEnabled) }).validated()
}

internal class PublicMobileCapabilitySource(client: HttpClient, baseUrl: String?) : MobileCapabilitySource {
    private val http = PublicHttpClient(client, baseUrl)

    override suspend fun read(previous: CapabilitySnapshot?): CatalogResult<CapabilitySnapshot> {
        val validator = previous?.entityTag
        var responseTag: String? = null
        val response = http.get(
            "/public/mobile-capabilities",
            MobileCapabilitiesDto.serializer(),
            ifNoneMatch = validator,
            onNotModified = if (validator != null && previous != null) ({ previous.policy }) else null,
            onEntityTag = { responseTag = it?.takeIf { tag -> validEntityTag(tag) } },
        ) { it.toPolicy() }
        return when (response) {
            is CatalogResult.Data -> CatalogResult.Data(CapabilitySnapshot(response.value, responseTag))
            is CatalogResult.HttpError -> response
            CatalogResult.NetworkError -> CatalogResult.NetworkError
            CatalogResult.InvalidResponse -> CatalogResult.InvalidResponse
            CatalogResult.Unconfigured -> CatalogResult.Unconfigured
            is CatalogResult.Restricted -> response
        }
    }

    private fun validEntityTag(tag: String): Boolean =
        tag.length in 3..130 && tag.first() == '"' && tag.last() == '"' &&
            tag.substring(1, tag.lastIndex).all { it.isLetterOrDigit() && it.code < 128 || it == '-' || it == '_' }
}
