package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun HomaLogoMark(
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    showContainer: Boolean = true
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val containerColor = Color(0xFF0F1420)
    val borderColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)

    Box(
        modifier = modifier
            .size(size)
            .then(
                if (showContainer) {
                    Modifier
                        .clip(RoundedCornerShape(size * 0.28f))
                        .background(containerColor)
                        .border(1.dp, borderColor, RoundedCornerShape(size * 0.28f))
                } else Modifier
            )
            .padding(size * 0.16f),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.68f)) {
            val w = this.size.width
            val h = this.size.height

            // Lower golden wing ribbon
            val lowerWing = Path().apply {
                moveTo(w * 0.12f, h * 0.36f)
                cubicTo(w * 0.22f, h * 0.64f, w * 0.56f, h * 0.58f, w * 0.40f, h * 0.94f)
                cubicTo(w * 0.58f, h * 0.78f, w * 0.86f, h * 0.60f, w * 0.90f, h * 0.34f)
                cubicTo(w * 0.68f, h * 0.48f, w * 0.42f, h * 0.48f, w * 0.12f, h * 0.36f)
                close()
            }
            drawPath(
                path = lowerWing,
                brush = Brush.linearGradient(
                    colors = listOf(secondary, secondary.copy(alpha = 0.78f))
                )
            )

            // Upper luminous teal soaring ribbon
            val upperWing = Path().apply {
                moveTo(w * 0.10f, h * 0.12f)
                cubicTo(w * 0.30f, h * 0.34f, w * 0.62f, h * 0.32f, w * 0.68f, h * 0.66f)
                cubicTo(w * 0.72f, h * 0.40f, w * 0.88f, h * 0.26f, w * 0.92f, h * 0.10f)
                cubicTo(w * 0.66f, h * 0.26f, w * 0.36f, h * 0.24f, w * 0.10f, h * 0.12f)
                close()
            }
            drawPath(
                path = upperWing,
                brush = Brush.linearGradient(
                    colors = listOf(primary, primary.copy(alpha = 0.82f))
                )
            )
        }
    }
}
