package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val BentoColorScheme = lightColorScheme(
    primary = BentoPrimary,
    onPrimary = Color.White,
    primaryContainer = BentoPrimaryContainer,
    onPrimaryContainer = BentoOnPrimaryContainer,

    secondary = BentoPrimaryDark,
    onSecondary = Color.White,
    secondaryContainer = BentoPrimaryLight,
    onSecondaryContainer = BentoPrimaryDark,

    tertiary = BentoTextSecondary,
    onTertiary = Color.White,
    tertiaryContainer = BentoSurfaceVariant,
    onTertiaryContainer = BentoTextPrimary,

    background = BentoBg,
    onBackground = BentoTextPrimary,
    surface = BentoSurface,
    onSurface = BentoTextPrimary,
    surfaceVariant = BentoSurfaceVariant,
    onSurfaceVariant = BentoTextSecondary,
    outline = BentoBorder,
    outlineVariant = BentoBorderLight,
    error = BentoError,
    onError = Color.White,
    errorContainer = BentoErrorContainer,
    onErrorContainer = BentoError
)

@Composable
fun SovereignTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BentoColorScheme,
        typography = Typography,
        content = content
    )
}
