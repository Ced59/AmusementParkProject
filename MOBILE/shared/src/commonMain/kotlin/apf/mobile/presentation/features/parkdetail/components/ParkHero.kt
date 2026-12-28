package apf.mobile.presentation.features.parkdetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.ApfSurfaceShape
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.designsystem.theme.apfHardShadow
import coil3.compose.AsyncImage

/**
 * Park detail hero (train 0.3 lot 2, owner arbitration of 2026-12-27:
 * a real photo when one is available, the sun gradient otherwise).
 *
 * ONLINE PHOTO — IMP-037: the socket documented by train 0.3 is now
 * connected. The detail-summary projection carries the park's main
 * image (`ParkDetailSummaryDto.mainImage`), the domain exposes it as
 * `ParkImage` with its public binary URL, and this component loads it
 * with Coil 3 (arbitration A-V1-3: loader choice proposed in the
 * IMP-037 PR for owner confirmation). The gradient stays the hero
 * whenever there is no image or the load fails. Over a photo, the
 * name/location switch to light foreground colors under a night
 * gradient scrim that is strongest behind the text: the gradient
 * hero's dark ink colors would be unreadable over a darkened photo
 * (Codex review, IMP-037).
 *
 * OFFLINE stays gradient-only by construction: pilot packs are
 * Essential tier, whose manifest validator rejects `image` chunks
 * (`essential_media`), and photos sit outside the DEC-019 metadata
 * rights policy — pack photos are a later, separate lot.
 */
@Composable
internal fun ParkHero(
    name: String,
    location: String,
    modifier: Modifier = Modifier,
    photoUrl: String? = null,
    photoAltText: String? = null,
) {
    val p = apfColors
    var photoVisible by remember(photoUrl) { mutableStateOf(photoUrl != null) }
    Box(
        modifier.fillMaxWidth()
            .apfHardShadow(ApfSurfaceShape, p.shadow)
            .clip(ApfSurfaceShape)
            .background(Brush.linearGradient(listOf(p.heroStart, p.heroEnd)))
            .border(2.dp, p.strongLine, ApfSurfaceShape),
    ) {
        val photoShown = photoVisible && photoUrl != null
        if (photoShown) {
            AsyncImage(
                model = photoUrl,
                contentDescription = photoAltText,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
                onError = { photoVisible = false },
            )
            // Legibility scrim over the photo only, strongest behind the
            // text at the top; the gradient hero keeps its validated flat
            // rendering without it. At 70% night over even a white photo,
            // white text keeps a contrast above 5:1.
            Box(Modifier.matchParentSize().background(
                Brush.verticalGradient(listOf(Color(0xB30E1A33), Color(0x260E1A33)))))
        }
        Column(Modifier.padding(horizontal = 18.dp, vertical = 20.dp)) {
            // Heading semantics preserved from the ApfHeading this hero
            // replaced: screen-reader heading navigation must still find
            // the park name (Codex review, PR #1591).
            Text(name, modifier = Modifier.semantics { heading() },
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                color = if (photoShown) Color.White else p.heroInk)
            if (location.isNotBlank()) {
                Text(location, style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.ExtraBold,
                    color = if (photoShown) Color(0xFFE3E8F2) else p.heroMuted)
            }
        }
    }
}
