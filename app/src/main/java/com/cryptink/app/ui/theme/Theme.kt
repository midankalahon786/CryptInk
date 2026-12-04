package com.cryptink.app.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

private val SakuraDarkColorScheme = darkColorScheme(
    primary = SakuraDarkPrimary,
    onPrimary = SakuraDarkOnPrimary,
    primaryContainer = SakuraDarkPrimaryContainer,
    onPrimaryContainer = SakuraDarkOnPrimaryContainer,
    secondary = SakuraDarkSecondary,
    secondaryContainer = SakuraDarkSecondaryContainer,
    onSecondaryContainer = SakuraDarkOnSecondaryContainer,
    background = SakuraDarkBackground,
    onBackground = SakuraDarkOnSurface,
    surface = SakuraDarkSurface,
    onSurface = SakuraDarkOnSurface,
    onSurfaceVariant = SakuraDarkOnSurfaceVariant,
    surfaceContainerLow = SakuraDarkSurfaceLow,
    surfaceContainer = SakuraDarkSurfaceLow,
    surfaceContainerHigh = SakuraDarkSurfaceHigh,
    surfaceContainerHighest = SakuraDarkSurfaceHighest,
    outline = SakuraDarkOutline,
    outlineVariant = SakuraDarkOutlineVariant
)

private val SakuraLightColorScheme = lightColorScheme(
    primary = SakuraLightPrimary,
    onPrimary = SakuraLightOnPrimary,
    primaryContainer = SakuraLightPrimaryContainer,
    onPrimaryContainer = SakuraLightOnPrimaryContainer,
    secondary = SakuraLightSecondary,
    secondaryContainer = SakuraLightSecondaryContainer,
    onSecondaryContainer = SakuraLightOnSecondaryContainer,
    background = SakuraLightBackground,
    onBackground = SakuraLightOnSurface,
    surface = SakuraLightSurface,
    onSurface = SakuraLightOnSurface,
    onSurfaceVariant = SakuraLightOnSurfaceVariant,
    surfaceContainerLow = SakuraLightSurfaceLow,
    surfaceContainer = SakuraLightSurfaceLow,
    surfaceContainerHigh = SakuraLightSurfaceHigh,
    surfaceContainerHighest = SakuraLightSurfaceHighest,
    outline = SakuraLightOutline,
    outlineVariant = SakuraLightOutlineVariant
)

@Composable
fun CryptInkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> SakuraDarkColorScheme
        else -> SakuraLightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}