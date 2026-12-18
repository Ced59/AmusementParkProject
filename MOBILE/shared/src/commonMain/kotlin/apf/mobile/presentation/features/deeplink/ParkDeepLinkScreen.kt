package apf.mobile.presentation.features.deeplink

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.components.ApfAction
import apf.mobile.presentation.designsystem.components.ApfStatus
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

/** IMP-026 dedicated deep-link screen (MOB-APP-08). Shown for every link
 * that cannot be opened in the app — malformed, unsupported language or
 * route type, unknown, non-visible or forbidden park: one single message
 * that discloses nothing about the target. The Web fallback is offered
 * only when a browser hand-off exists and the original link targets the
 * exact public host. URL parsing and routing coordination stay in
 * presentation/navigation (ParkDeepLink); this screen only renders the
 * dedicated state. */
@Composable
internal fun ParkDeepLinkScreen(
    webFallbackUrl: String?,
    onOpenWeb: ((String) -> Unit)?,
    onDismiss: () -> Unit,
) {
    Column(
        Modifier.padding(16.dp).testTag("deeplink:unavailable"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(Res.string.deep_link_unavailable_title),
            style = MaterialTheme.typography.titleMedium,
        )
        ApfStatus(stringResource(Res.string.deep_link_unavailable_message))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (webFallbackUrl != null && onOpenWeb != null) {
                ApfAction(
                    stringResource(Res.string.deep_link_open_web), true,
                    { onOpenWeb(webFallbackUrl) },
                    modifier = Modifier.testTag("deeplink:open-web"),
                )
            }
            ApfAction(
                stringResource(Res.string.deep_link_dismiss), true, onDismiss,
                primary = false, modifier = Modifier.testTag("deeplink:dismiss"),
            )
        }
    }
}
