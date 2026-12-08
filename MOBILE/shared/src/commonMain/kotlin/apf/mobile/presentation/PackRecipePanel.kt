package apf.mobile.presentation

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
        if (busy) ApfLoading(stringResource(Res.string.loading))
        result?.let { value ->
            val label = when (value.outcome) {
                PackRecipeOutcome.CREATED -> Res.string.pack_recipe_created
                PackRecipeOutcome.READ -> Res.string.pack_recipe_read_ok
                PackRecipeOutcome.CORRUPTION_REJECTED -> Res.string.pack_recipe_rejected
                PackRecipeOutcome.CLEARED -> Res.string.pack_recipe_cleared
                PackRecipeOutcome.MISSING -> Res.string.pack_recipe_missing
                PackRecipeOutcome.ALREADY_EXISTS -> Res.string.pack_recipe_exists
                PackRecipeOutcome.FAILED -> Res.string.pack_recipe_failed
            }
            ApfStatus(stringResource(label), error = value.outcome == PackRecipeOutcome.FAILED)
            value.parkName?.let { Text(it) }
            value.items.forEach { Text(it) }
            value.elapsedMillis?.let { Text("Elapsed: $it ms") }
            value.databaseBytes?.let { Text("SQLite: $it B") }
        }
    }
}
