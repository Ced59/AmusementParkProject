package apf.mobile.application

import apf.mobile.domain.GeoParkPage
import apf.mobile.domain.ParkItem
import apf.mobile.domain.ParkItemPage
import apf.mobile.domain.ParkMapPoint
import apf.mobile.domain.ParkOpeningHours
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.domain.ParkPricing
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

    override suspend fun openingHours(parkId: String): CatalogResult<ParkOpeningHours> =
        gate.restriction() ?: upstream.openingHours(parkId)

    override suspend fun pricing(parkId: String): CatalogResult<ParkPricing> =
        gate.restriction() ?: upstream.pricing(parkId)

    override suspend fun parkItems(parkId: String, page: Int): CatalogResult<ParkItemPage> =
        gate.restriction() ?: upstream.parkItems(parkId, page)

    override suspend fun parkItem(id: String): CatalogResult<ParkItem> =
        gate.restriction() ?: upstream.parkItem(id)

    override suspend fun mapPoints(query: String): CatalogResult<List<ParkMapPoint>> =
        gate.restriction() ?: upstream.mapPoints(query)

    override suspend fun geoSearch(
        latitude: Double, longitude: Double, radiusKm: Int, page: Int,
    ): CatalogResult<GeoParkPage> =
        gate.restriction() ?: upstream.geoSearch(latitude, longitude, radiusKm, page)
}
