package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalStrings
import com.example.core.i18n.stringsFor
import com.example.core.model.AccentPreset
import com.example.core.model.AppLanguage
import com.example.core.model.AppSettings
import com.example.core.model.ThemeMode
import com.example.core.model.UiDensity

@Immutable
data class HomaSpacing(
    val screenPadding: Dp = 16.dp,
    val cardPadding: Dp = 16.dp,
    val cardSpacing: Dp = 12.dp,
    val messageSpacing: Dp = 16.dp,
    val bubblePaddingHorizontal: Dp = 14.dp,
    val bubblePaddingVertical: Dp = 12.dp
)

fun spacingFor(density: UiDensity): HomaSpacing = when (density) {
    UiDensity.COMFORTABLE -> HomaSpacing()
    UiDensity.COMPACT -> HomaSpacing(
        screenPadding = 12.dp,
        cardPadding = 12.dp,
        cardSpacing = 8.dp,
        messageSpacing = 10.dp,
        bubblePaddingHorizontal = 11.dp,
        bubblePaddingVertical = 9.dp
    )
}

val LocalUiDensity = staticCompositionLocalOf { UiDensity.COMFORTABLE }
val LocalHomaSpacing = staticCompositionLocalOf { HomaSpacing() }

val HomaShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HomaTheme(
    settings: AppSettings,
    content: @Composable () -> Unit
) {
    val isDark = when (settings.themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    val primary = Color(settings.accentPreset.primaryHex)
    val secondary = Color(settings.accentPreset.secondaryHex)
    val primaryForLight = when (settings.accentPreset) {
        AccentPreset.TEAL -> Color(0xFF0F766E)
        AccentPreset.AMBER -> Color(0xFFB45309)
        AccentPreset.COBALT -> Color(0xFF1D4ED8)
        AccentPreset.EMERALD -> Color(0xFF047857)
        AccentPreset.VIOLET -> Color(0xFF6D28D9)
        AccentPreset.ROSE -> Color(0xFFBE123C)
    }

    val colorScheme = if (isDark) {
        darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF071318),
            primaryContainer = primary.copy(alpha = 0.20f),
            onPrimaryContainer = DarkOnSurface,
            secondary = secondary,
            onSecondary = Color(0xFF121212),
            secondaryContainer = secondary.copy(alpha = 0.20f),
            onSecondaryContainer = DarkOnSurface,
            background = DarkBackground,
            onBackground = DarkOnSurface,
            surface = DarkSurface,
            onSurface = DarkOnSurface,
            surfaceVariant = DarkSurfaceVariant,
            onSurfaceVariant = DarkOnSurfaceMuted,
            surfaceContainerLowest = DarkBackground,
            surfaceContainerLow = DarkSurface,
            surfaceContainer = DarkSurfaceVariant,
            surfaceContainerHigh = DarkSurfaceHigh,
            outline = DarkBorder,
            outlineVariant = DarkBorder.copy(alpha = 0.65f),
            error = StatusError,
            onError = Color.White,
            errorContainer = StatusError.copy(alpha = 0.16f),
            onErrorContainer = Color(0xFFFCA5A5)
        )
    } else {
        lightColorScheme(
            primary = primaryForLight,
            onPrimary = Color.White,
            primaryContainer = primaryForLight.copy(alpha = 0.14f),
            onPrimaryContainer = LightOnSurface,
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = secondary.copy(alpha = 0.14f),
            onSecondaryContainer = LightOnSurface,
            background = LightBackground,
            onBackground = LightOnSurface,
            surface = LightSurface,
            onSurface = LightOnSurface,
            surfaceVariant = LightSurfaceVariant,
            onSurfaceVariant = LightOnSurfaceMuted,
            surfaceContainerLowest = LightSurface,
            surfaceContainerLow = LightSurface,
            surfaceContainer = LightSurfaceVariant,
            surfaceContainerHigh = LightSurfaceHigh,
            outline = LightBorder,
            outlineVariant = LightBorder.copy(alpha = 0.8f),
            error = Color(0xFFDC2626),
            onError = Color.White,
            errorContainer = Color(0xFFFEE2E2),
            onErrorContainer = Color(0xFF991B1B)
        )
    }

    val strings = stringsFor(settings.language)
    val layoutDirection = if (settings.language == AppLanguage.PERSIAN) LayoutDirection.Rtl else LayoutDirection.Ltr
    val typography = homaTypography(settings.language, settings.fontScale.multiplier)
    val spacing = spacingFor(settings.density)

    CompositionLocalProvider(
        LocalStrings provides strings,
        LocalLayoutDirection provides layoutDirection,
        LocalUiDensity provides settings.density,
        LocalHomaSpacing provides spacing
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = HomaShapes,
            content = content
        )
    }
}
