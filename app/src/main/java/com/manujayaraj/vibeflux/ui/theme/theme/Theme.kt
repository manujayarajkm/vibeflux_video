package com.manujayaraj.vibeflux.ui.theme

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val ObsidianColorScheme = darkColorScheme(
    primary = ObsidianPrimary,
    onPrimary = ObsidianBackground,
    primaryContainer = ObsidianPrimaryContainer,
    onPrimaryContainer = ObsidianOnSurface,
    secondary = AccentPurple,
    onSecondary = ObsidianBackground,
    tertiary = AccentCyanGlow,
    background = ObsidianBackground,
    onBackground = ObsidianOnSurface,
    surface = ObsidianSurface,
    onSurface = ObsidianOnSurface,
    surfaceVariant = ObsidianSurfaceVariant,
    onSurfaceVariant = ObsidianOnSurfaceVariant,
    outline = ObsidianOutline,
    error = AccentRed,
    onError = ObsidianOnSurface
)

private val AmoledColorScheme = ObsidianColorScheme.copy(
    background = AmoledBackground,
    surface = AmoledSurface
)

@Composable
fun VibeFluxTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    amoledBlack: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (amoledBlack) AmoledColorScheme else ObsidianColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            window.statusBarColor = colorScheme.background.toArgb()
            WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}

@Composable
fun ObsidianBackground(
    amoledBlack: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier.obsidianBackground(amoledBlack = amoledBlack),
        content = content
    )
}

fun Modifier.obsidianBackground(amoledBlack: Boolean = false): Modifier {
    val base = if (amoledBlack) Color(0xFF000000) else Color(0xFF040A0E)
    return this
        .fillMaxSize()
        .background(base)
        .then(
            if (!amoledBlack) {
                Modifier.background(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF0A1C22), Color.Transparent),
                        radius = 1100f
                    )
                )
            } else {
                Modifier
            }
        )
}

@Composable
fun ObsidianBackdrop(
    amoledBlack: Boolean = false,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    ObsidianBackground(
        amoledBlack = amoledBlack,
        modifier = modifier,
        content = content
    )
}
