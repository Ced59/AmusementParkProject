package apf.mobile.presentation.features.catalog.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import apf.mobile.application.Environment
import apf.mobile.presentation.designsystem.components.ApfHeading
import apf.mobile.presentation.designsystem.components.ApfStatusChip

@Composable
internal fun CatalogFrame(
    environment: Environment, version: String, state: LazyListState,
    content: LazyListScope.() -> Unit,
) {
    LazyColumn(
        state = state,
        modifier = Modifier.fillMaxSize().testTag("catalog"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item { ApfHeading("Amusement Parks Fun", major = true) }
        if (environment != Environment.PRODUCTION) item {
            ApfStatusChip("APF " + environment.label + if (version.isBlank()) "" else " · $version")
        }
        content()
    }
}
