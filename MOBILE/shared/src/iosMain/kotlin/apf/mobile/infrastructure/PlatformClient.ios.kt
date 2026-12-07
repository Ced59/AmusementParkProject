package apf.mobile.infrastructure
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
internal actual fun createPlatformClient(): HttpClient = HttpClient(Darwin) { configurePublicClient() }
