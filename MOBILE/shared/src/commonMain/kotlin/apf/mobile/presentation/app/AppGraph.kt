package apf.mobile.presentation.app
import apf.mobile.application.BrowseParks
import apf.mobile.application.DiagnosticCatalogRepository
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.DiagnosticContext
import apf.mobile.application.DiagnosticDeviceProbe
import apf.mobile.application.CapabilityCatalogRepository
import apf.mobile.application.MobileCapabilityGate
import apf.mobile.infrastructure.PublicMobileCapabilitySource
import apf.mobile.application.Environment
import apf.mobile.application.ResilientCatalogRepository
import apf.mobile.infrastructure.PublicCatalogRepository
import apf.mobile.infrastructure.createPlatformClient
import apf.mobile.infrastructure.platformLanguageTag

internal class AppGraph(
    environment: Environment, version: String,
    diagnosticContext: DiagnosticContext = DiagnosticContext(),
    diagnosticProbe: DiagnosticDeviceProbe? = null,
) {
    private val client = createPlatformClient()
    private val gate = MobileCapabilityGate(PublicMobileCapabilitySource(client, environment.baseUrl), version)
    val diagnostics = if (environment == Environment.DEV) LocalDiagnostics(diagnosticContext, diagnosticProbe) else null
    private val catalogue = ResilientCatalogRepository(
        CapabilityCatalogRepository(PublicCatalogRepository(client, environment.baseUrl, platformLanguageTag()), gate))
    val browse = BrowseParks(diagnostics?.let { DiagnosticCatalogRepository(catalogue, it) } ?: catalogue)
    fun close() = client.close()
}
