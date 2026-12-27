package apf.mobile.presentation.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import apf.mobile.resources.Res
import apf.mobile.resources.fredoka_bold
import apf.mobile.resources.fredoka_medium
import apf.mobile.resources.fredoka_semibold
import apf.mobile.resources.nunito_bold
import apf.mobile.resources.nunito_extrabold
import apf.mobile.resources.nunito_regular
import apf.mobile.resources.nunito_semibold
import org.jetbrains.compose.resources.Font

/**
 * Train 0.3 typography: Fredoka (bundled, SIL OFL) for display, headings,
 * titles, buttons and figures; Nunito (bundled, SIL OFL) for body text.
 * Mirrors the site identity (Fredoka display face, rounded body face).
 * Font binaries live in composeResources/font (see MOBILE/ARCHITECTURE.md).
 */
@Composable
internal fun apfTypography(): Typography {
    val fredoka = FontFamily(
        Font(Res.font.fredoka_medium, FontWeight.Medium),
        Font(Res.font.fredoka_semibold, FontWeight.SemiBold),
        Font(Res.font.fredoka_bold, FontWeight.Bold),
    )
    val nunito = FontFamily(
        Font(Res.font.nunito_regular, FontWeight.Normal),
        Font(Res.font.nunito_semibold, FontWeight.SemiBold),
        Font(Res.font.nunito_bold, FontWeight.Bold),
        Font(Res.font.nunito_extrabold, FontWeight.ExtraBold),
    )
    val base = Typography()
    return Typography(
        displayLarge = base.displayLarge.copy(fontFamily = fredoka),
        displayMedium = base.displayMedium.copy(fontFamily = fredoka),
        displaySmall = base.displaySmall.copy(fontFamily = fredoka),
        headlineLarge = base.headlineLarge.copy(fontFamily = fredoka),
        headlineMedium = base.headlineMedium.copy(fontFamily = fredoka),
        headlineSmall = base.headlineSmall.copy(fontFamily = fredoka),
        titleLarge = base.titleLarge.copy(fontFamily = fredoka),
        titleMedium = base.titleMedium.copy(fontFamily = fredoka),
        titleSmall = base.titleSmall.copy(fontFamily = fredoka),
        bodyLarge = base.bodyLarge.copy(fontFamily = nunito),
        bodyMedium = base.bodyMedium.copy(fontFamily = nunito),
        bodySmall = base.bodySmall.copy(fontFamily = nunito),
        labelLarge = base.labelLarge.copy(fontFamily = fredoka),
        labelMedium = base.labelMedium.copy(fontFamily = nunito),
        labelSmall = base.labelSmall.copy(fontFamily = nunito),
    )
}
