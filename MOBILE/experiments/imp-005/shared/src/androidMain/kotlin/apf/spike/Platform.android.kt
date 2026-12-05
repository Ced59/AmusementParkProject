package apf.spike

import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp

internal actual fun createPlatformClient(): HttpClient = HttpClient(OkHttp) { configureProbe() }
internal actual fun platformName(): String = "Android"
