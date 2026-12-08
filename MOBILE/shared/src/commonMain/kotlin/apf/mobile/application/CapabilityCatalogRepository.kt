package apf.mobile.application

import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail

/** Consult the policy only when the catalogue is requested, before the existing read. */
internal class CapabilityCatalogRepository(
    private val upstream: CatalogRepository,
    private val gate: MobileCapabilityGate,
) : CatalogRepository {
    override suspend fun parks(query: String, page: Int): CatalogResult<ParkPage> =
        gate.restriction() ?: upstream.parks(query, page)

    override suspend fun detail(id: String): CatalogResult<ParkDetail> =
        gate.restriction() ?: upstream.detail(id)
}
