package com.interhost.sizefit.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val TealPrimary = Color(0xFF0F766E)
val TealPrimaryContainer = Color(0xFFCCFBF1)
val TealOnPrimaryContainer = Color(0xFF042F2E)
val AmberAccent = Color(0xFFD97706)
val SlateBackground = Color(0xFFF6F8F8)
val SlateSurface = Color(0xFFFFFFFF)
val SlateInk = Color(0xFF0F172A)
val SlateMuted = Color(0xFF64748B)
val SuccessGreen = Color(0xFF15803D)
val SuccessBg = Color(0xFFDCFCE7)

private val LightColors = lightColorScheme(
    primary = TealPrimary,
    onPrimary = Color.White,
    primaryContainer = TealPrimaryContainer,
    onPrimaryContainer = TealOnPrimaryContainer,
    secondary = AmberAccent,
    onSecondary = Color.White,
    background = SlateBackground,
    onBackground = SlateInk,
    surface = SlateSurface,
    onSurface = SlateInk,
    surfaceVariant = Color(0xFFE9EFEF),
    onSurfaceVariant = SlateMuted
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF2DD4BF),
    onPrimary = Color(0xFF042F2E),
    primaryContainer = Color(0xFF115E59),
    onPrimaryContainer = Color(0xFFCCFBF1),
    secondary = Color(0xFFFBBF24),
    onSecondary = Color(0xFF451A03),
    background = Color(0xFF0B1212),
    onBackground = Color(0xFFE2E8F0),
    surface = Color(0xFF131D1D),
    onSurface = Color(0xFFE2E8F0),
    surfaceVariant = Color(0xFF1E2D2D),
    onSurfaceVariant = Color(0xFF94A3B8)
)

@Composable
fun SizeFitTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        content = content
    )
}
