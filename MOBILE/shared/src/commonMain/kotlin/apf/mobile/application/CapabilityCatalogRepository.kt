package apf.mobile.application

import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.SearchPage
import apf.mobile.domain.StandaloneAttraction

/** Consult the policy only when the catalogue is requested, before the existing read. */
internal class CapabilityCatalogRepository(
    private val upstream: CatalogRepository,
    private val gate: MobileCapabilityGate,
) : CatalogRepository {
    override suspend fun parks(query: String, filters: ParkFilters, page: Int): CatalogResult<ParkPage> =
        gate.restriction() ?: upstream.parks(query, filters, page)

    override suspend fun detail(id: String): CatalogResult<ParkDetail> =
        gate.restriction() ?: upstream.detail(id)

    override suspend fun search(query: String, category: SearchCategory?, page: Int): CatalogResult<SearchPage> =
        gate.restriction() ?: upstream.search(query, category, page)

    override suspend fun standalone(id: String): CatalogResult<StandaloneAttraction> =
        gate.restriction() ?: upstream.standalone(id)
}
