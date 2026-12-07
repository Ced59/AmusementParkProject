package apf.mobile.infrastructure
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
internal actual fun createPlatformClient(): HttpClient = HttpClient(OkHttp) {
    configurePublicClient()
    engine { config { retryOnConnectionFailure(false) } }
}
