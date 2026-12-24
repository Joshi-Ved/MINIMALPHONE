package com.example.minimalphone.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    background = OffWhite,
    onBackground = Black,
    surface = White,
    onSurface = DarkGray,
    primary = Black,
    onPrimary = White,
    secondary = SlateGray,
    onSecondary = White,
    error = Black,
    onError = White,
    // Without these, Material falls back to its default purple tints.
    primaryContainer = PaleGray,
    onPrimaryContainer = Black,
    secondaryContainer = PaleGray,
    onSecondaryContainer = Black,
    tertiary = SlateGray,
    onTertiary = White,
    tertiaryContainer = PaleGray,
    onTertiaryContainer = Black,
    surfaceVariant = PaleGray,
    onSurfaceVariant = SlateGray,
    surfaceTint = White,
    surfaceContainerLowest = White,
    surfaceContainerLow = White,
    surfaceContainer = White,
    surfaceContainerHigh = White,
    surfaceContainerHighest = PaleGray,
    outline = MediumGray,
    outlineVariant = PaleGray,
)

private val DarkColorScheme = darkColorScheme(
    background = Black,
    onBackground = White,
    surface = DarkGray,
    onSurface = LightGray,
    primary = White,
    onPrimary = Black,
    secondary = MediumGray,
    onSecondary = Black,
    error = White,
    onError = Black,
    primaryContainer = CharcoalGray,
    onPrimaryContainer = White,
    secondaryContainer = CharcoalGray,
    onSecondaryContainer = White,
    tertiary = MediumGray,
    onTertiary = Black,
    tertiaryContainer = CharcoalGray,
    onTertiaryContainer = White,
    surfaceVariant = CharcoalGray,
    onSurfaceVariant = AshGray,
    surfaceTint = DarkGray,
    surfaceContainerLowest = Black,
    surfaceContainerLow = DarkGray,
    surfaceContainer = DarkGray,
    surfaceContainerHigh = DarkGray,
    surfaceContainerHighest = IronGray,
    outline = MediumGray,
    outlineVariant = CharcoalGray,
)

/** FocusLite's black, white and grey look. [clearStatusBar] lets the wallpaper show behind the status bar. */
@Composable
fun FocusLiteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    clearStatusBar: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            @Suppress("DEPRECATION")
            window.statusBarColor = (if (clearStatusBar) Color.Transparent else colorScheme.background).toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        content = content
    )
}
