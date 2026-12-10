package apf.mobile.presentation.designsystem.components

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import apf.mobile.presentation.designsystem.theme.apfColors

@Composable
internal fun ApfStatus(text: String, error: Boolean = false) {
    Text(text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        color = if (error) apfColors.dangerInk else apfColors.muted)
}
