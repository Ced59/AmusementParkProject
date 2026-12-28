package apf.mobile.presentation.features.radar

import androidx.compose.runtime.Composable
import apf.mobile.presentation.features.downloads.PilotLocationStateHolder

/**
 * Binds the radar's foreground location holder to the platform
 * (IMP-036): composed by the radar screen itself — in map AND list
 * mode alike — so a "locate me" tap is always handled, whether or not
 * the map surface exists (Codex review). Android owns the IMP-024
 * platform adapter and the permission launcher here (permission solely
 * on the explicit tap, updates only in the foreground, position in
 * memory only); the first fix of a locate request also asks the holder
 * to centre, which the map surface consumes when it is composed. iOS
 * answers a locate request as explicitly unavailable, never with an
 * invented position.
 */
@Composable
internal expect fun RadarLocationBinding(locationHolder: PilotLocationStateHolder)
