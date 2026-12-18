package apf.mobile.presentation.features.downloads

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PilotOfficialPlanStateTest {
    private fun plan(
        format: PilotPlanFormat? = PilotPlanFormat.Pdf,
        sizeBytes: Long = 2_000_000,
        rightsProven: Boolean = true,
        georeferenced: Boolean = false,
    ) = PilotOfficialPlan(format, sizeBytes, 2026, "Parc", rightsProven, georeferenced)

    @Test
    fun essentialPackWithoutPlanIsRightsAbsent() {
        assertEquals(
            PilotPlanAvailability.RightsAbsent,
            PilotOfficialPlanState.availability(null),
        )
        assertFalse(PilotOfficialPlanState.canDisplay(null))
        assertFalse(PilotOfficialPlanState.canOverlayGps(null))
    }

    @Test
    fun unprovenRightsNeverDisplay() {
        val candidate = plan(rightsProven = false)
        assertEquals(
            PilotPlanAvailability.RightsAbsent,
            PilotOfficialPlanState.availability(candidate),
        )
        assertFalse(PilotOfficialPlanState.canDisplay(candidate))
    }

    @Test
    fun authorizedPlanDisplaysWithoutGpsUnlessGeoreferenced() {
        assertTrue(PilotOfficialPlanState.canDisplay(plan()))
        assertFalse(PilotOfficialPlanState.canOverlayGps(plan()))
        assertTrue(PilotOfficialPlanState.canOverlayGps(plan(georeferenced = true)))
    }

    @Test
    fun unknownFormatAndOversizeAreRejected() {
        assertEquals(
            PilotPlanAvailability.Rejected,
            PilotOfficialPlanState.availability(plan(format = null)),
        )
        assertEquals(
            PilotPlanAvailability.Rejected,
            PilotOfficialPlanState.availability(
                plan(sizeBytes = PilotOfficialPlanState.MAX_PLAN_BYTES + 1),
            ),
        )
        assertEquals(
            PilotPlanAvailability.Rejected,
            PilotOfficialPlanState.availability(plan(sizeBytes = 0)),
        )
    }

    @Test
    fun mimeTypesAndZoomAreBounded() {
        assertEquals(
            PilotPlanFormat.Pdf,
            PilotPlanFormat.fromMimeType(" Application/PDF "),
        )
        assertEquals(null, PilotPlanFormat.fromMimeType("image/svg+xml"))
        assertEquals(1f, PilotOfficialPlanState.clampZoom(0.2f))
        assertEquals(6f, PilotOfficialPlanState.clampZoom(20f))
        assertEquals(1f, PilotOfficialPlanState.clampZoom(Float.NaN))
    }
}
