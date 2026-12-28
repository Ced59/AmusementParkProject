package apf.mobile.presentation.features.standalone

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import apf.mobile.application.CatalogResult
import apf.mobile.application.Environment
import apf.mobile.presentation.designsystem.components.*
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.features.catalog.components.*
import apf.mobile.presentation.features.parkdetail.components.ParkHero
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Dedicated page for a standalone attraction (IMP-035): read from its own
 * public contract, never through a fictitious parent park. An unknown or
 * no-longer-visible place (HTTP 404) gets a named, non-disclosing state.
 */
@Composable
internal fun StandaloneScreen(
    environment: Environment, version: String, uiState: StandaloneUiState,
    listState: LazyListState, onBack: () -> Unit, onRetry: () -> Unit,
    onOpenWebUrl: ((String) -> Unit)? = null,
) {
    val busy = uiState.busy
    CatalogFrame(environment, version, listState) {
        item { ApfAction(stringResource(Res.string.standalone_back), true, onBack, primary = false, modifier = Modifier.testTag("catalog:back")) }
        if (busy) item { ApfLoading(stringResource(Res.string.loading)) }
        when (val current = uiState.result) {
            is CatalogResult.Data -> {
                val place = current.value
                item { CatalogFreshness(current.fallback, busy, onRetry) }
                item { ParkHero(place.name, place.location) }
                item {
                    ApfPanel {
                        // IMP-037: the type wire value gets its shared
                        // localized label instead of staying invisible.
                        place.type?.takeIf { it.isNotBlank() }?.let {
                            Text(itemKindLabel(it), style = MaterialTheme.typography.titleMedium)
                        }
                        place.subtype?.takeIf { it.isNotBlank() }?.let {
                            Text(it, style = MaterialTheme.typography.titleMedium)
                        }
                        place.description?.takeIf { it.isNotBlank() }?.let {
                            Text(it, color = apfColors.muted)
                        }
                        place.websiteUrl?.let { url ->
                            if (onOpenWebUrl != null) {
                                ApfAction(stringResource(Res.string.standalone_website), !busy,
                                    { onOpenWebUrl(url) }, primary = false,
                                    modifier = Modifier.testTag("standalone:website"))
                            }
                        }
                    }
                }
                item { ApfStatus(stringResource(Res.string.source)) }
            }
            null -> Unit
            is CatalogResult.HttpError -> if (current.status == 404) {
                item { ApfStatus(stringResource(Res.string.standalone_not_found)) }
            } else {
                item { ApfStatus(catalogMessage(current), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
            }
            else -> item { ApfStatus(catalogMessage(current), error = true); ApfAction(stringResource(Res.string.retry), !busy, onRetry) }
        }
    }
}
