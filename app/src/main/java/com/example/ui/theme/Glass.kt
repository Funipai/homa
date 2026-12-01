package com.example.ui.theme

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

object HomaGlassDefaults {
    @Composable
    fun isDarkTheme(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

    @Composable
    fun glassContainerColor(alphaBoost: Float = 0f): Color {
        val dark = isDarkTheme()
        return if (dark) {
            Color(0xFF131926).copy(alpha = (0.72f + alphaBoost).coerceIn(0.4f, 0.94f))
        } else {
            Color(0xFFFFFFFF).copy(alpha = (0.78f + alphaBoost).coerceIn(0.5f, 0.96f))
        }
    }

    @Composable
    fun glassSubtleColor(): Color {
        val dark = isDarkTheme()
        return if (dark) {
            Color(0xFF1B2334).copy(alpha = 0.56f)
        } else {
            Color(0xFFF8FAFC).copy(alpha = 0.68f)
        }
    }

    @Composable
    fun glassBorderBrush(accentTint: Color? = null): Brush {
        val dark = isDarkTheme()
        val top = when {
            accentTint != null -> accentTint.copy(alpha = if (dark) 0.45f else 0.35f)
            dark -> Color.White.copy(alpha = 0.18f)
            else -> Color.White.copy(alpha = 0.92f)
        }
        val bottom = when {
            accentTint != null -> accentTint.copy(alpha = if (dark) 0.12f else 0.14f)
            dark -> Color.White.copy(alpha = 0.04f)
            else -> Color(0xFF0F172A).copy(alpha = 0.08f)
        }
        return Brush.verticalGradient(listOf(top, bottom))
    }

    @Composable
    fun glassBorderStroke(width: Dp = 0.9.dp, accentTint: Color? = null): BorderStroke =
        BorderStroke(width, glassBorderBrush(accentTint))
}

@Composable
fun HomaAtmosphericBackdrop(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val bg = MaterialTheme.colorScheme.background
    val primary = MaterialTheme.colorScheme.primary
    val secondary = MaterialTheme.colorScheme.secondary
    val isDark = bg.luminance() < 0.5f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = if (isDark) {
                        listOf(
                            Color(0xFF070A10),
                            Color(0xFF0B0F18),
                            Color(0xFF0E1420)
                        )
                    } else {
                        listOf(
                            Color(0xFFF8FAFE),
                            Color(0xFFF3F6FB),
                            Color(0xFFEDF2F8)
                        )
                    }
                )
            )
            .drawBehind {
                val topGlowRadius = size.maxDimension * 0.58f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            primary.copy(alpha = if (isDark) 0.13f else 0.10f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.18f, size.height * 0.12f),
                        radius = topGlowRadius
                    ),
                    radius = topGlowRadius,
                    center = Offset(size.width * 0.18f, size.height * 0.12f)
                )

                val bottomGlowRadius = size.maxDimension * 0.52f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            secondary.copy(alpha = if (isDark) 0.09f else 0.07f),
                            Color.Transparent
                        ),
                        center = Offset(size.width * 0.86f, size.height * 0.84f),
                        radius = bottomGlowRadius
                    ),
                    radius = bottomGlowRadius,
                    center = Offset(size.width * 0.86f, size.height * 0.84f)
                )
            },
        content = content
    )
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    alphaBoost: Float = 0f,
    accentTint: Color? = null,
    shadowElevation: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    Surface(
        shape = shape,
        color = HomaGlassDefaults.glassContainerColor(alphaBoost),
        border = HomaGlassDefaults.glassBorderStroke(accentTint = accentTint),
        shadowElevation = shadowElevation,
        modifier = modifier,
        content = content
    )
}

@Composable
fun Modifier.glassPanel(
    shape: Shape = RoundedCornerShape(20.dp),
    alphaBoost: Float = 0f,
    accentTint: Color? = null
): Modifier {
    val bg = HomaGlassDefaults.glassContainerColor(alphaBoost)
    val border = HomaGlassDefaults.glassBorderBrush(accentTint)
    return this
        .clip(shape)
        .background(bg, shape)
        .border(0.9.dp, border, shape)
}
