package apf.mobile.presentation.designsystem.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics

@Composable
internal fun ApfHeading(text: String, major: Boolean = false) {
    Text(text, modifier = Modifier.semantics { heading() },
        style = if (major) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge)
}
