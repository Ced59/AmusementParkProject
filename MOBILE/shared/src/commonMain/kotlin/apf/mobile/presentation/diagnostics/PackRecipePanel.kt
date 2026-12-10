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
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun PackRecipePanel(probe: PackRecipeProbe) {
    val scope = rememberCoroutineScope()
    var busy by remember(probe) { mutableStateOf(false) }
    var result by remember(probe) { mutableStateOf<PackRecipeResult?>(null) }
    fun run(action: PackRecipeAction) {
        if (busy) return
        busy = true
        scope.launch {
            try { result = probe.run(action) } finally { busy = false }
        }
    }
    ApfPanel(Modifier.testTag("dev:pack-recipe")) {
        ApfHeading(stringResource(Res.string.pack_recipe_title))
        Text(stringResource(Res.string.pack_recipe_hint))
        ApfAction(stringResource(Res.string.pack_recipe_create), !busy, { run(PackRecipeAction.CREATE) },
            modifier = Modifier.fillMaxWidth().testTag("dev:pack-recipe:create"))
        ApfAction(stringResource(Res.string.pack_recipe_read), !busy, { run(PackRecipeAction.READ) }, primary = false,
            modifier = Modifier.fillMaxWidth().testTag("dev:pack-recipe:read"))
        ApfAction(stringResource(Res.string.pack_recipe_corrupt), !busy, { run(PackRecipeAction.CORRUPT) }, primary = false,
            modifier = Modifier.fillMaxWidth().testTag("dev:pack-recipe:corrupt"))
        ApfAction(stringResource(Res.string.pack_recipe_clear), !busy, { run(PackRecipeAction.CLEAR) }, primary = false,
            modifier = Modifier.fillMaxWidth().testTag("dev:pack-recipe:clear"))
        ApfHeading(stringResource(Res.string.download_recipe_title))
        Text(stringResource(Res.string.download_recipe_hint))
        ApfAction(stringResource(Res.string.download_recipe_pause), !busy, { run(PackRecipeAction.DOWNLOAD_PAUSE) },
            modifier = Modifier.fillMaxWidth().testTag("dev:download-recipe:pause"))
        ApfAction(stringResource(Res.string.download_recipe_resume), !busy, { run(PackRecipeAction.DOWNLOAD_RESUME) },
            primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:download-recipe:resume"))
        ApfAction(stringResource(Res.string.download_recipe_corrupt), !busy, { run(PackRecipeAction.DOWNLOAD_CORRUPT) },
            primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:download-recipe:corrupt"))
        ApfAction(stringResource(Res.string.download_recipe_clear), !busy, { run(PackRecipeAction.DOWNLOAD_CLEAR) },
            primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:download-recipe:clear"))
        ApfHeading(stringResource(Res.string.install_recipe_title))
        Text(stringResource(Res.string.install_recipe_hint))
        ApfAction(stringResource(Res.string.install_recipe_first), !busy, { run(PackRecipeAction.INSTALL_FIRST) },
            primary = true, modifier = Modifier.fillMaxWidth().testTag("dev:install-recipe:first"))
        ApfAction(stringResource(Res.string.install_recipe_before), !busy, { run(PackRecipeAction.INSTALL_FAIL_BEFORE) },
            primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:install-recipe:before"))
        ApfAction(stringResource(Res.string.install_recipe_during), !busy, { run(PackRecipeAction.INSTALL_FAIL_DURING) },
            primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:install-recipe:during"))
        ApfAction(stringResource(Res.string.install_recipe_update), !busy, { run(PackRecipeAction.INSTALL_UPDATE) },
            primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:install-recipe:update"))
        ApfAction(stringResource(Res.string.install_recipe_recover), !busy, { run(PackRecipeAction.INSTALL_RECOVER) },
            primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:install-recipe:recover"))
        ApfAction(stringResource(Res.string.install_recipe_revoke), !busy, { run(PackRecipeAction.INSTALL_REVOKE) },
            primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:install-recipe:revoke"))
        ApfAction(stringResource(Res.string.install_recipe_reset), !busy, { run(PackRecipeAction.INSTALL_RESET) },
            primary = false, modifier = Modifier.fillMaxWidth().testTag("dev:install-recipe:reset"))
        if (busy) ApfLoading(stringResource(Res.string.loading))
        result?.let { value ->
            val label = when (value.outcome) {
                PackRecipeOutcome.CREATED -> Res.string.pack_recipe_created
                PackRecipeOutcome.READ -> Res.string.pack_recipe_read_ok
                PackRecipeOutcome.CORRUPTION_REJECTED -> Res.string.pack_recipe_rejected
                PackRecipeOutcome.CLEARED -> Res.string.pack_recipe_cleared
                PackRecipeOutcome.MISSING -> Res.string.pack_recipe_missing
                PackRecipeOutcome.ALREADY_EXISTS -> Res.string.pack_recipe_exists
                PackRecipeOutcome.DOWNLOAD_PAUSED -> Res.string.download_recipe_paused
                PackRecipeOutcome.DOWNLOAD_VERIFIED -> Res.string.download_recipe_verified
                PackRecipeOutcome.DOWNLOAD_REJECTED -> Res.string.download_recipe_rejected
                PackRecipeOutcome.DOWNLOAD_CLEARED -> Res.string.download_recipe_cleared
                PackRecipeOutcome.INSTALL_COMMITTED -> Res.string.install_recipe_committed
                PackRecipeOutcome.INSTALL_FAILURE_PRESERVED -> Res.string.install_recipe_preserved
                PackRecipeOutcome.INSTALL_RECOVERED -> Res.string.install_recipe_recovered
                PackRecipeOutcome.INSTALL_RESET -> Res.string.install_recipe_reset_ok
                PackRecipeOutcome.FAILED -> Res.string.pack_recipe_failed
            }
            ApfStatus(stringResource(label), error = value.outcome == PackRecipeOutcome.FAILED)
            value.parkName?.let { Text(it) }
            value.items.forEach { Text(it) }
            value.elapsedMillis?.let { Text("Elapsed: $it ms") }
            value.databaseBytes?.let { Text("SQLite: $it B") }
            value.receivedBytes?.let { Text(stringResource(Res.string.download_recipe_received, it.toString())) }
            value.resumedBytes?.let { Text(stringResource(Res.string.download_recipe_reused, it.toString())) }
            value.partialBytes?.let { Text(stringResource(Res.string.download_recipe_partial, it.toString())) }
            value.highWater?.let {
                val none = stringResource(Res.string.install_recipe_none)
                Text(stringResource(Res.string.install_recipe_active, value.activeRevision?.toString() ?: none))
                Text(stringResource(Res.string.install_recipe_previous, value.previousRevision?.toString() ?: none))
                Text(stringResource(Res.string.install_recipe_highwater, it.toString()))
            }
        }
    }
    PackManagementRecipePanel(probe)
}
