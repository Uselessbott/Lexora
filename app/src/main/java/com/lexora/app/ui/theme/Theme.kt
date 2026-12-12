package com.lexora.app.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import com.lexora.app.domain.model.ThemeMode

/**
 * Extended colors for Lexora's editorial aesthetic beyond Material's slots.
 */
data class LexoraColors(
    val background: Color,
    val surface: Color,
    val elevated: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accent: Color,
    val accentSoft: Color,
    val border: Color,
    val borderSubtle: Color,
    val error: Color,
    val success: Color,
    val isDark: Boolean
)

private val DarkLexoraColors = LexoraColors(
    background = DarkBackground,
    surface = DarkSurface,
    elevated = DarkElevated,
    textPrimary = DarkTextPrimary,
    textSecondary = DarkTextSecondary,
    accent = DarkAccent,
    accentSoft = DarkAccentSoft,
    border = DarkBorder,
    borderSubtle = DarkBorderSubtle,
    error = DarkError,
    success = DarkSuccess,
    isDark = true
)

private val LightLexoraColors = LexoraColors(
    background = LightBackground,
    surface = LightSurface,
    elevated = LightElevated,
    textPrimary = LightTextPrimary,
    textSecondary = LightTextSecondary,
    accent = LightAccent,
    accentSoft = LightAccentSoft,
    border = LightBorder,
    borderSubtle = LightBorderSubtle,
    error = LightError,
    success = LightSuccess,
    isDark = false
)

val LocalLexoraColors = staticCompositionLocalOf { DarkLexoraColors }

private val DarkMaterialScheme = darkColorScheme(
    primary = DarkAccent,
    onPrimary = DarkBackground,
    primaryContainer = DarkAccentSoft,
    onPrimaryContainer = DarkTextPrimary,
    secondary = DarkTextSecondary,
    onSecondary = DarkBackground,
    background = DarkBackground,
    onBackground = DarkTextPrimary,
    surface = DarkSurface,
    onSurface = DarkTextPrimary,
    surfaceVariant = DarkElevated,
    onSurfaceVariant = DarkTextSecondary,
    outline = DarkBorder,
    outlineVariant = DarkBorderSubtle,
    error = DarkError,
    onError = DarkBackground
)

private val LightMaterialScheme = lightColorScheme(
    primary = LightAccent,
    onPrimary = Color.White,
    primaryContainer = LightAccentSoft,
    onPrimaryContainer = LightTextPrimary,
    secondary = LightTextSecondary,
    onSecondary = Color.White,
    background = LightBackground,
    onBackground = LightTextPrimary,
    surface = LightSurface,
    onSurface = LightTextPrimary,
    surfaceVariant = LightElevated,
    onSurfaceVariant = LightTextSecondary,
    outline = LightBorder,
    outlineVariant = LightBorderSubtle,
    error = LightError,
    onError = Color.White
)

object LexoraTheme {
    val colors: LexoraColors
        @Composable get() = LocalLexoraColors.current
}

@Composable
fun LexoraTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
    }
    val lexoraColors = if (dark) DarkLexoraColors else LightLexoraColors
    val materialScheme = if (dark) DarkMaterialScheme else LightMaterialScheme

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !dark
                isAppearanceLightNavigationBars = !dark
            }
        }
    }

    CompositionLocalProvider(LocalLexoraColors provides lexoraColors) {
        MaterialTheme(
            colorScheme = materialScheme,
            typography = LexoraTypography,
            content = content
        )
    }
}
