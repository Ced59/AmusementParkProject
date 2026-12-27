package apf.mobile.presentation.designsystem.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.apfColors

/**
 * Train 0.3 lot 2: one "label — Fredoka figure" row of the mockups'
 * key/value blocks (park counters, visit totals, recap counts): the
 * label stays in muted body text, the figure is a Fredoka title, and
 * rows after the first are separated by the palette's soft line.
 * Pure dressing: the caller keeps owning which rows exist — a missing
 * or zero figure is never rendered by the screens, as before.
 */
@Composable
internal fun ApfStatRow(label: String, value: String, modifier: Modifier = Modifier, separated: Boolean = false) {
    val p = apfColors
    if (separated) HorizontalDivider(color = p.weakLine)
    Row(modifier.fillMaxWidth().padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        // The label takes the flexible area and wraps inside it; the
        // value keeps its own reserved space at the end of the row, so
        // a long localized label at 200% text scaling can never starve
        // the figure out of the row (Codex review, PR #1591).
        Text(label, color = p.muted, style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f))
        Text(value, color = p.ink, style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 12.dp))
    }
}
