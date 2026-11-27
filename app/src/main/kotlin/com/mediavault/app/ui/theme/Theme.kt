package com.mediavault.app.ui.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.mediavault.app.data.ThemeMode

private val OledDarkScheme = darkColorScheme(
    primary = CrimsonPrimary,
    onPrimary = CrimsonOnPrimary,
    primaryContainer = CrimsonPrimaryContainer,
    onPrimaryContainer = CrimsonOnPrimaryContainer,
    secondary = CoralSecondary,
    onSecondary = Color(0xFF1F0507),
    secondaryContainer = CoralSecondaryContainer,
    onSecondaryContainer = CoralOnSecondaryContainer,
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

private val VaultLightScheme = lightColorScheme(
    primary = Color(0xFFD5002B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD9DC),
    onPrimaryContainer = Color(0xFF40000D),
    secondary = Color(0xFFB83B32),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDAD6),
    onSecondaryContainer = Color(0xFF3B0806),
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

@Composable
fun MediaVaultTheme(
    themeMode: ThemeMode = ThemeMode.OLED_DARK,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scheme = when (themeMode) {
        ThemeMode.OLED_DARK -> OledDarkScheme
        ThemeMode.LIGHT -> VaultLightScheme
        ThemeMode.DYNAMIC -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                dynamicDarkColorScheme(context).copy(
                    background = OledBackground,
                    surface = OledSurface
                )
            } else {
                OledDarkScheme
            }
        }
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = VaultTypography,
        shapes = VaultShapes,
        content = content
    )
}
