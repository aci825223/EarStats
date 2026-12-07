package com.earstats.app.ui.components

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.hypot

/**
 * Circular iris reveal shape centered at [center] with current [radius].
 * Expands from the exact center of the tapped card/button by diameter until covering the screen,
 * and contracts symmetrically back to the same center on dismiss ("从哪来，回哪去").
 */
class CircularRevealShape(
    private val center: Offset,
    private val radius: Float
) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = radius.coerceAtLeast(0.5f)
        val path = Path().apply {
            addOval(Rect(center.x - r, center.y - r, center.x + r, center.y + r))
        }
        return Outline.Generic(path)
    }

    companion object {
        fun maxRadius(center: Offset, width: Float, height: Float): Float {
            val d1 = hypot(center.x, center.y)
            val d2 = hypot(width - center.x, center.y)
            val d3 = hypot(center.x, height - center.y)
            val d4 = hypot(width - center.x, height - center.y)
            return maxOf(d1, d2, d3, d4)
        }
    }
}
