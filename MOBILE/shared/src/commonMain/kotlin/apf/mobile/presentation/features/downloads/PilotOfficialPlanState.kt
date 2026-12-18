package apf.mobile.presentation.features.downloads

/** IMP-025 official-plan reader contract.
 *
 * The official park plan is outside the DEC-019 Essential metadata rights:
 * no plan is bundled, downloaded or displayed until a proven authorization
 * for that exact plan exists. This pure state is the gate every future
 * authorized plan must pass (rights, format, size, vintage, source) and it
 * never allows a GPS overlay on a plan that is not validated as
 * georeferenced (MOB-MAP-05). The Essential pack carries no plan at all,
 * so the current availability is always [PilotPlanAvailability.RightsAbsent]. */
internal enum class PilotPlanAvailability { RightsAbsent, Authorized, Rejected }

internal enum class PilotPlanFormat(val mimeType: String) {
    Pdf("application/pdf"),
    Png("image/png"),
    Jpeg("image/jpeg"),
    WebP("image/webp");

    companion object {
        fun fromMimeType(mimeType: String?): PilotPlanFormat? =
            entries.firstOrNull { it.mimeType == mimeType?.trim()?.lowercase() }
    }
}

/** Metadata of a candidate official plan. [rightsProven] must come from a
 * recorded authorization for this exact plan, never from its mere presence
 * in a catalogue; [georeferenced] only from a validated georeferencing. */
internal data class PilotOfficialPlan(
    val format: PilotPlanFormat?,
    val sizeBytes: Long,
    val vintageYear: Int?,
    val sourceLabel: String?,
    val rightsProven: Boolean,
    val georeferenced: Boolean,
)

internal object PilotOfficialPlanState {
    /** Bounded plan weight, aligned with the offline pack object budgets. */
    const val MAX_PLAN_BYTES: Long = 16L * 1024 * 1024
    const val MIN_ZOOM: Float = 1f
    const val MAX_ZOOM: Float = 6f

    /** The Essential pack contains metadata only: no plan, no rights. */
    fun availability(plan: PilotOfficialPlan?): PilotPlanAvailability = when {
        plan == null || !plan.rightsProven -> PilotPlanAvailability.RightsAbsent
        plan.format == null || plan.sizeBytes <= 0 || plan.sizeBytes > MAX_PLAN_BYTES ->
            PilotPlanAvailability.Rejected
        else -> PilotPlanAvailability.Authorized
    }

    /** A plan may be downloaded or shown only when fully authorized. */
    fun canDisplay(plan: PilotOfficialPlan?): Boolean =
        availability(plan) == PilotPlanAvailability.Authorized

    /** GPS overlay requires an authorized AND validated georeferenced plan. */
    fun canOverlayGps(plan: PilotOfficialPlan?): Boolean =
        canDisplay(plan) && plan?.georeferenced == true

    fun clampZoom(zoom: Float): Float =
        if (zoom.isNaN()) MIN_ZOOM else zoom.coerceIn(MIN_ZOOM, MAX_ZOOM)
}
