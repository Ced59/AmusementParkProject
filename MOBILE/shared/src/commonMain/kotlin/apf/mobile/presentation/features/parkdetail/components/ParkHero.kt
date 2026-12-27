package apf.mobile.presentation.features.parkdetail.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import apf.mobile.presentation.designsystem.theme.ApfSurfaceShape
import apf.mobile.presentation.designsystem.theme.apfColors
import apf.mobile.presentation.designsystem.theme.apfHardShadow

/**
 * Park detail hero (train 0.3 lot 2, owner arbitration of 2026-12-27:
 * a real photo when one is available, the sun gradient otherwise).
 *
 * PHOTO STATE IN THE PILOT PERIMETER — why this renders the gradient
 * today, precisely: no photo source reaches this screen.
 * - The online detail-summary payload does carry a main image on the
 *   server (`ParkDetailSummaryDto.mainImage`), but the mobile catalog
 *   projection deliberately does not project it: the generated models
 *   (`MOBILE/tools/generate_catalog_models.py`) carry only
 *   id/name/city/countryCode and the category counts, and the domain
 *   `Park` has no image field.
 * - The app has no image-loading component at all (no Coil or
 *   equivalent dependency anywhere in MOBILE/).
 * - Offline, a photo is impossible by construction: pilot packs are
 *   Essential tier, whose manifest validator rejects `image` chunks
 *   (`essential_media`), and photos sit outside the DEC-019 metadata
 *   rights policy — only an image whose rights are cleared may ever
 *   be shown (arbitration 4 of the train doc).
 *
 * THE READY SOCKET: this hero is the single, isolated integration
 * point. When a cleared photo source is one day projected (contract
 * projection + an approved image loader + a rights-cleared image),
 * only this component gains a photo background layer behind the same
 * name/location content; the call site in `ParkDetailScreen` and every
 * other screen stay untouched. Until then the sun gradient of the
 * validated mockups is the hero, in both themes, with the fixed night
 * inks of the site hero.
 */
@Composable
internal fun ParkHero(name: String, location: String, modifier: Modifier = Modifier) {
    val p = apfColors
    Column(
        modifier.fillMaxWidth()
            .apfHardShadow(ApfSurfaceShape, p.shadow)
            .clip(ApfSurfaceShape)
            .background(Brush.linearGradient(listOf(p.heroStart, p.heroEnd)))
            .border(2.dp, p.strongLine, ApfSurfaceShape)
            .padding(horizontal = 18.dp, vertical = 20.dp),
    ) {
        // Heading semantics preserved from the ApfHeading this hero
        // replaced: screen-reader heading navigation must still find
        // the park name (Codex review, PR #1591).
        Text(name, modifier = Modifier.semantics { heading() },
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, color = p.heroInk)
        if (location.isNotBlank()) {
            Text(location, style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.ExtraBold, color = p.heroMuted)
        }
    }
}
