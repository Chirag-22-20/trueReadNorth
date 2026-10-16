package com.sujanix.truereadlink.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = PrimaryCharcoal,
    secondary = AccentRust,
    tertiary = AccentSoft,

    background = Background,
    surface = Surface,

    onPrimary = Color.White,
    onSecondary = Color.White,
    onTertiary = TextPrimary,

    onBackground = TextPrimary,
    onSurface = TextPrimary,

    error = Error,
    onError = Color.White
)
@Composable
fun TrueReadLinkTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = AppTypography,
        content = content
    )
}