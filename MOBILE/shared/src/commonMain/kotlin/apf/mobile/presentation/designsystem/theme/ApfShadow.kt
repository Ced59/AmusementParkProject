package apf.mobile.presentation.designsystem.theme

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Train 0.3 lot 2: the site's signature flat offset shadow ("ombre
 * franche décalée") — a solid copy of the component's own outline,
 * shifted by [offset] on both axes with no blur. Material elevation
 * shadows are always blurred, so the offset copy is painted behind the
 * component instead; it never affects layout, and the component's own
 * background (drawn after its modifiers) covers the non-shifted part.
 * The colour comes from the palette ([ApfPalette.shadow]): translucent
 * ink in light theme, translucent black in dark theme, so the shadow
 * lands naturally on whatever surface is underneath.
 */
internal fun Modifier.apfHardShadow(shape: Shape, color: Color, offset: Dp = 5.dp): Modifier =
    drawBehind {
        val outline = shape.createOutline(size, layoutDirection, this)
        val shift = offset.toPx()
        withTransform({ translate(shift, shift) }) {
            // Painted through the DrawScope primitives of each outline
            // kind (the shapes in use are uniform rounded corners, so
            // the top-left radius of a Rounded outline is its radius).
            // RoundRect exposes its edges, not topLeft/size: rebuild
            // both from left/top/width/height.
            when (outline) {
                is Outline.Rectangle -> drawRect(color, topLeft = outline.rect.topLeft, size = outline.rect.size)
                is Outline.Rounded -> drawRoundRect(color,
                    topLeft = Offset(outline.roundRect.left, outline.roundRect.top),
                    size = Size(outline.roundRect.width, outline.roundRect.height),
                    cornerRadius = outline.roundRect.topLeftCornerRadius)
                is Outline.Generic -> drawPath(outline.path, color = color)
            }
        }
    }
