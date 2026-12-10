package apf.mobile.presentation.features.catalog.components

import apf.mobile.presentation.designsystem.components.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.isSystemInDarkTheme
import apf.mobile.application.LocalPreferences
import apf.mobile.application.LocalDiagnostics
import apf.mobile.application.DiagnosticContext
import apf.mobile.application.DiagnosticDeviceProbe
import apf.mobile.application.PackRecipeProbe
import apf.mobile.application.Appearance
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.application.CatalogResult
import apf.mobile.application.BrowseParks
import androidx.compose.ui.platform.testTag
import apf.mobile.application.Environment
import apf.mobile.domain.ParkPage
import apf.mobile.domain.ParkDetail
import apf.mobile.application.ensureAnonymousIdentity
import kotlinx.coroutines.flow.collect
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.ui.platform.LocalFocusManager
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun catalogMessage(result: CatalogResult<*>): String = when (result) {
    is CatalogResult.HttpError -> when (result.status) {
        429 -> result.retryAfterSeconds?.let { stringResource(Res.string.rate_limit_delay, it.toInt()) }
            ?: stringResource(Res.string.rate_limit)
        503 -> stringResource(Res.string.service_unavailable)
        502, 504 -> stringResource(Res.string.server_unavailable)
        else -> stringResource(Res.string.http_error, result.status)
    }
    CatalogResult.Restricted.MAINTENANCE -> stringResource(Res.string.catalog_maintenance)
    CatalogResult.Restricted.UPDATE_REQUIRED -> stringResource(Res.string.catalog_update_required)
    CatalogResult.Restricted.CATALOG_DISABLED -> stringResource(Res.string.catalog_disabled)
    CatalogResult.NetworkError -> stringResource(Res.string.network_error)
    CatalogResult.InvalidResponse -> stringResource(Res.string.invalid_response)
    CatalogResult.Unconfigured -> stringResource(Res.string.unconfigured)
    is CatalogResult.Data -> ""
}

@Composable
internal fun CatalogFreshness(fallback: CatalogResult<Nothing>?, busy: Boolean, onRefresh: () -> Unit) {
    if (fallback != null) {
        ApfPanel {
            ApfStatus(stringResource(Res.string.cached_catalog))
            ApfStatus(catalogMessage(fallback), error = true)
            ApfAction(stringResource(Res.string.retry), !busy, onRefresh, primary = false)
        }
    } else {
        ApfAction(stringResource(Res.string.refresh_catalog), !busy, onRefresh, primary = false)
    }
}
