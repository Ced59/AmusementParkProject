package apf.mobile.presentation
import apf.mobile.application.BrowseParks
import apf.mobile.application.Environment
import apf.mobile.infrastructure.PublicCatalogRepository
import apf.mobile.infrastructure.createPlatformClient

internal class AppGraph(environment: Environment) {
    private val client = createPlatformClient()
    val browse = BrowseParks(PublicCatalogRepository(client, environment.baseUrl))
    fun close() = client.close()
}
