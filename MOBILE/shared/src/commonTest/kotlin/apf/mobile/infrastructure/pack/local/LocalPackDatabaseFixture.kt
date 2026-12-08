package apf.mobile.infrastructure.pack.local

import apf.mobile.infrastructure.contract.pack.PackManifestV1
import apf.mobile.infrastructure.contract.pack.PackSyntheticFixture
import kotlinx.serialization.json.Json

/** Synthetic database-only fixture. Does not stand for a verified download or trusted clock. */
internal object LocalPackDatabaseFixture {
    fun prepared() = PreparedLocalPack(
        Json.decodeFromString<PackManifestV1>(PackSyntheticFixture.payload),
        PackSyntheticFixture.payloadSha256,
        LocalPackCatalog("fixture-park", "Parc fictif",
            listOf(LocalPackZone("z1", "Zone 1", 1)),
            List(900) { n -> LocalPackItem("ride-" + n.toString().padStart(4, '0'),
                "Attraction " + n.toString().padStart(4, '0'), "z1", "Attraction", "RollerCoaster") },
            listOf(LocalPackPoint("item","ride-0000","entrance",50_123_456,3_123_456))),
    )
}
