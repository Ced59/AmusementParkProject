package apf.mobile.presentation
import apf.mobile.application.BrowseParks
import apf.mobile.application.DiagnosticCatalogRepository
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.DiagnosticContext
import apf.mobile.application.CapabilityCatalogRepository
import apf.mobile.application.MobileCapabilityGate
import apf.mobile.infrastructure.PublicMobileCapabilitySource
import apf.mobile.application.Environment
import apf.mobile.application.ResilientCatalogRepository
import apf.mobile.infrastructure.PublicCatalogRepository
import apf.mobile.infrastructure.createPlatformClient

internal class AppGraph(environment: Environment, version: String, diagnosticContext: DiagnosticContext = DiagnosticContext()) {
    private val client = createPlatformClient()
    private val gate = MobileCapabilityGate(PublicMobileCapabilitySource(client, environment.baseUrl), version)
    val diagnostics = if (environment == Environment.DEV) LocalDiagnostics(diagnosticContext) else null
    private val catalogue = ResilientCatalogRepository(
        CapabilityCatalogRepository(PublicCatalogRepository(client, environment.baseUrl), gate))
    val browse = BrowseParks(diagnostics?.let { DiagnosticCatalogRepository(catalogue, it) } ?: catalogue)
    fun close() = client.close()
}
