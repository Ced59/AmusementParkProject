package apf.mobile.presentation.diagnostics

import apf.mobile.presentation.designsystem.theme.*
import apf.mobile.presentation.designsystem.components.*
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import apf.mobile.application.*
import apf.mobile.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PackManagementRecipePanel(probe: PackRecipeProbe) {
    val scope = rememberCoroutineScope()
    var request by remember(probe) { mutableStateOf(ManagementRecipeRequest()) }
    var result by remember(probe) { mutableStateOf<ManagementRecipeResult?>(null) }
    var busy by remember(probe) { mutableStateOf(false) }

    fun select(next: ManagementRecipeRequest) {
        if (!busy) {
            request = next
            result = null
        }
    }

    fun run(action: ManagementRecipeAction) {
        if (busy) return
        val token = result?.confirmation
        busy = true
        result = null
        scope.launch {
            try {
                result = probe.manage(request.copy(action = action, confirmation = token))
            } finally { busy = false }
        }
    }

    val yes = stringResource(Res.string.management_yes)
    val no = stringResource(Res.string.management_no)
    val none = stringResource(Res.string.install_recipe_none)
    val locales = listOf("fr","en","de","es","it","nl","pl","pt")
    ApfPanel(Modifier.testTag("dev:management-recipe")) {
        ApfHeading(stringResource(Res.string.management_title))
        Text(stringResource(Res.string.management_hint))
        ApfAction(stringResource(Res.string.management_locale, request.locale.uppercase()), !busy, {
            select(request.copy(locale = locales[(locales.indexOf(request.locale) + 1) % locales.size]))
        }, primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:management:locale"))
        ApfAction(stringResource(Res.string.management_tier, stringResource(
            if (request.tier == "essential") Res.string.management_essential else Res.string.management_complete)), !busy, {
            select(request.copy(tier = if (request.tier == "essential") "complete" else "essential"))
        }, primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:management:tier"))
        val network = stringResource(when (request.network) {
            ManagementRecipeNetwork.UNMETERED -> Res.string.management_wifi
            ManagementRecipeNetwork.METERED -> Res.string.management_metered
            ManagementRecipeNetwork.OFFLINE -> Res.string.management_offline
            ManagementRecipeNetwork.UNKNOWN -> Res.string.management_unknown
        })
        ApfAction(stringResource(Res.string.management_network, network), !busy, {
            val values = ManagementRecipeNetwork.entries
            select(request.copy(network = values[(request.network.ordinal + 1) % values.size]))
        }, primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:management:network"))
        ApfAction(stringResource(Res.string.management_metered_optin, if (request.allowMetered) yes else no), !busy, {
            select(request.copy(allowMetered = !request.allowMetered))
        }, primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:management:metered"))
        ApfAction(stringResource(Res.string.management_low_space, if (request.simulateLowSpace) yes else no), !busy, {
            select(request.copy(simulateLowSpace = !request.simulateLowSpace))
        }, primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:management:space"))
        val freshness = stringResource(when (request.freshness) {
            ManagementRecipeFreshness.WITHIN_TTL -> Res.string.management_within_ttl
            ManagementRecipeFreshness.EXPIRED -> Res.string.management_expired
            ManagementRecipeFreshness.WITHDRAWN -> Res.string.management_withdrawn
        })
        ApfAction(stringResource(Res.string.management_freshness_scenario, freshness), !busy, {
            val values = ManagementRecipeFreshness.entries
            select(request.copy(freshness = values[(request.freshness.ordinal + 1) % values.size]))
        }, primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:management:freshness"))
        ApfAction(stringResource(Res.string.management_reader, if (request.simulateReaderSession) yes else no), !busy, {
            select(request.copy(simulateReaderSession = !request.simulateReaderSession))
        }, primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:management:reader"))
        ApfAction(stringResource(Res.string.management_inspect), !busy, { run(ManagementRecipeAction.INSPECT) },
            modifier = Modifier.fillMaxWidth().testTag("dev:management:inspect"))
        ApfAction(stringResource(Res.string.management_preview), !busy && request.locale == "fr" && request.tier == "essential",
            { run(ManagementRecipeAction.PREVIEW_REMOVAL) }, primary = false,
            modifier = Modifier.fillMaxWidth().testTag("dev:management:preview"))
        if (busy) ApfLoading(stringResource(Res.string.loading))
        result?.let { value ->
            if (value.failed) ApfStatus(stringResource(Res.string.management_failed), error = true)
            else {
                value.choiceCode?.let { ApfStatus(stringResource(Res.string.management_choice,
                    stringResource(managementLabel(it)))) }
                value.freshnessCode?.let { ApfStatus(stringResource(Res.string.management_freshness,
                    stringResource(managementLabel(it)))) }
                value.removalCode?.let { ApfStatus(stringResource(Res.string.management_removal,
                    stringResource(managementLabel(it)))) }
                value.transferBytes?.let {
                    Text(stringResource(Res.string.management_sizes, it.toString(),
                        value.expandedBytes.toString(), value.requiredFreeBytes.toString()))
                }
                value.actualFreeBytes?.let {
                    Text(stringResource(Res.string.management_space_report, it.toString(),
                        value.evaluatedFreeBytes.toString(), value.reserveBytes.toString()))
                }
                value.highWater?.let {
                    Text(stringResource(Res.string.install_recipe_active, value.activeRevision?.toString() ?: none))
                    Text(stringResource(Res.string.install_recipe_previous, value.previousRevision?.toString() ?: none))
                    Text(stringResource(Res.string.install_recipe_highwater, it.toString()))
                    Text(stringResource(Res.string.management_inventory, value.activeBytes.toString(),
                        value.previousBytes.toString(), value.unreferencedBytes.toString()))
                }
                value.publishedUtc?.let { Text(stringResource(Res.string.management_dates, it, value.expiryUtc ?: none)) }
                value.journalFixtureIntact?.let {
                    ApfStatus(stringResource(Res.string.management_journal, if (it) yes else no), error = !it)
                }
                if (value.confirmation != null) {
                    Text(stringResource(Res.string.management_confirm_hint))
                    ApfAction(stringResource(Res.string.management_confirm), !busy,
                        { run(ManagementRecipeAction.CONFIRM_REMOVAL) }, primary = false,
                        modifier = Modifier.fillMaxWidth().testTag("dev:management:confirm"))
                    ApfAction(stringResource(Res.string.management_cancel), !busy,
                        { run(ManagementRecipeAction.CANCEL_REMOVAL) }, primary = false,
                        modifier = Modifier.fillMaxWidth().testTag("dev:management:cancel"))
                }
            }
        }
    }
}

private fun managementLabel(code: String): StringResource = when (code) {
    "READY" -> Res.string.management_ready
    "NO_VERIFIED_OFFER", "WRONG_SCOPE", "UNSUPPORTED_TIER" -> Res.string.management_no_offer
    "NOT_CURRENT", "UNAVAILABLE", "NOTHING_INSTALLED" -> Res.string.management_unavailable
    "OFFLINE" -> Res.string.management_offline
    "NETWORK_CONFIRMATION" -> Res.string.management_network_confirmation
    "SPACE_UNKNOWN", "UNKNOWN_TIME" -> Res.string.management_unknown
    "SPACE_INSUFFICIENT" -> Res.string.management_insufficient
    "WITHDRAWN" -> Res.string.management_withdrawn
    "EXPIRED" -> Res.string.management_expired
    "OFFLINE_COPY" -> Res.string.management_offline_copy
    "CURRENT_COPY" -> Res.string.management_current_copy
    "CONFIRMATION_REQUIRED" -> Res.string.management_confirmation_required
    "STATE_CHANGED", "CONFIRMATION_EXPIRED" -> Res.string.management_state_changed
    "SESSION_ACTIVE" -> Res.string.management_session_active
    "REMOVED" -> Res.string.management_removed
    "CANCELLED" -> Res.string.management_cancelled
    else -> Res.string.management_unknown
}
