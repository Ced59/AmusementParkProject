package apf.mobile.presentation.features.downloads

import androidx.compose.runtime.Composable
import apf.mobile.presentation.designsystem.components.itemKindLabel

/**
 * Pilot catalogue kind label. The mapping itself is shared since
 * IMP-037 (`itemKindLabel` in the design system): the offline pilot
 * catalogue and the online pages resolve the same wire values through
 * the same localized labels.
 */
@Composable
internal fun pilotKindLabel(identifier: String): String = itemKindLabel(identifier)
