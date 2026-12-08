package apf.mobile.presentation
import apf.mobile.application.BrowseParks
import apf.mobile.application.CapabilityCatalogRepository
import apf.mobile.application.MobileCapabilityGate
import apf.mobile.infrastructure.PublicMobileCapabilitySource
import apf.mobile.application.Environment
import apf.mobile.application.ResilientCatalogRepository
import apf.mobile.infrastructure.PublicCatalogRepository
import apf.mobile.infrastructure.createPlatformClient

internal class AppGraph(environment: Environment, version: String) {
    private val client = createPlatformClient()
    private val gate = MobileCapabilityGate(PublicMobileCapabilitySource(client, environment.baseUrl), version)
    val browse = BrowseParks(ResilientCatalogRepository(
        CapabilityCatalogRepository(PublicCatalogRepository(client, environment.baseUrl), gate)))
    fun close() = client.close()
}
