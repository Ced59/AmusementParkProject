package apf.mobile.presentation.features.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.components.ApfChipTone
import apf.mobile.presentation.designsystem.components.ApfTagChip
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * One "coming next" row of the home screen (train 0.3 lot 2,
 * validated mockups): the feature's name in heavy body text on the
 * field surface, and the sun "coming soon" tag. Read-only dressing of
 * the existing upcoming lines — the named features (Visit, Passport)
 * stay unbuilt and unclickable, exactly as before; the navigation
 * already shows them as unavailable for the same reason.
 */
@Composable
internal fun UpcomingRow(label: String) {
    val p = apfColors
    Surface(shape = RoundedCornerShape(18.dp), color = p.field, contentColor = p.ink,
        border = BorderStroke(2.dp, p.weakLine)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.ExtraBold)
            ApfTagChip(stringResource(Res.string.soon_label), ApfChipTone.SUN)
        }
    }
}
