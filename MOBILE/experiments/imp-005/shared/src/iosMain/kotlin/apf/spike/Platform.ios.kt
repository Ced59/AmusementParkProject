package apf.spike

import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin

internal actual fun createPlatformClient(): HttpClient = HttpClient(Darwin) { configureProbe() }
internal actual fun platformName(): String = "iOS"
