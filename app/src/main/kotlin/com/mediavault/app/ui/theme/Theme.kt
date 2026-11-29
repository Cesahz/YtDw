package com.mediavault.app.ui.theme

import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import com.mediavault.app.data.AccentPalette
import com.mediavault.app.data.BackgroundStyle
import com.mediavault.app.data.ThemeMode

val LocalBackgroundStyle = staticCompositionLocalOf { BackgroundStyle.RIBBONS }

private fun buildOledDarkScheme(accent: Color): ColorScheme {
    val onPrimary = if (accent.luminance() > 0.56f) Color(0xFF141418) else Color.White
    val secondary = lerp(accent, Color.White, 0.24f)
    val onSecondary = if (secondary.luminance() > 0.56f) Color(0xFF141418) else Color.White
    val primaryContainer = lerp(Color(0xFF0E0E12), accent, 0.34f)
    val onPrimaryContainer = lerp(accent, Color.White, 0.72f)
    val secondaryContainer = lerp(Color(0xFF121217), secondary, 0.28f)
    val onSecondaryContainer = lerp(secondary, Color.White, 0.72f)

    return darkColorScheme(
        primary = accent,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = onSecondary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = AmberTertiary,
        onTertiary = Color(0xFF1F1600),
        error = ErrorRed,
        onError = Color.White,
        background = OledBackground,
        onBackground = OledOnBackground,
        surface = OledSurface,
        onSurface = OledOnSurface,
        onSurfaceVariant = OledOnSurfaceVariant,
        outlineVariant = OledOutlineVariant,
        surfaceContainerLowest = OledSurfaceContainerLowest,
        surfaceContainerLow = OledSurfaceContainerLow,
        surfaceContainer = OledSurfaceContainer,
        surfaceContainerHigh = OledSurfaceContainerHigh,
        surfaceContainerHighest = OledSurfaceContainerHighest
    )
}

private fun buildLightScheme(accent: Color): ColorScheme {
    val primary = lerp(accent, Color.Black, 0.14f)
    val onPrimary = if (primary.luminance() > 0.58f) Color(0xFF141418) else Color.White
    val primaryContainer = lerp(Color.White, accent, 0.22f)
    val onPrimaryContainer = lerp(accent, Color.Black, 0.65f)
    val secondary = lerp(primary, Color(0xFF333344), 0.22f)
    val secondaryContainer = lerp(Color.White, secondary, 0.18f)
    val onSecondaryContainer = lerp(secondary, Color.Black, 0.65f)

    return lightColorScheme(
        primary = primary,
        onPrimary = onPrimary,
        primaryContainer = primaryContainer,
        onPrimaryContainer = onPrimaryContainer,
        secondary = secondary,
        onSecondary = Color.White,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
        tertiary = Color(0xFFB27B00),
        error = Color(0xFFBA1A1A),
        background = Color(0xFFF9F9FB),
        onBackground = Color(0xFF141418),
        surface = Color(0xFFF9F9FB),
        onSurface = Color(0xFF141418),
        onSurfaceVariant = Color(0xFF5A5A68),
        outlineVariant = Color(0xFFDADAE3),
        surfaceContainerLowest = Color(0xFFFFFFFF),
        surfaceContainerLow = Color(0xFFF3F3F7),
        surfaceContainer = Color(0xFFECECF2),
        surfaceContainerHigh = Color(0xFFE4E4EC),
        surfaceContainerHighest = Color(0xFFDDDDE6)
    )
}

@Composable
fun MediaVaultTheme(
    themeMode: ThemeMode = ThemeMode.OLED_DARK,
    accentColorArgb: Int = AccentPalette.DEFAULT_ACCENT_ARGB,
    backgroundStyle: BackgroundStyle = BackgroundStyle.RIBBONS,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val accent = Color(accentColorArgb)
    val scheme = when (themeMode) {
        ThemeMode.OLED_DARK -> buildOledDarkScheme(accent)
        ThemeMode.LIGHT -> buildLightScheme(accent)
        ThemeMode.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(context).copy(
                    background = OledBackground,
                    surface = OledSurface
                )
            } else {
                buildOledDarkScheme(accent)
            }
        }
    }

    CompositionLocalProvider(LocalBackgroundStyle provides backgroundStyle) {
        MaterialTheme(
            colorScheme = scheme,
            typography = VaultTypography,
            shapes = VaultShapes,
            content = content
        )
    }
}
