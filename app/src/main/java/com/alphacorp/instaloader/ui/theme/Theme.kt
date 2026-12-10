package com.alphacorp.instaloader.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val AmoledColors = darkColorScheme(
    primary = BrandMagenta,
    onPrimary = Color.White,
    primaryContainer = BrandMagentaDark,
    onPrimaryContainer = BrandMagentaLight,
    secondary = InstaOrange,
    onSecondary = Color(0xFF24120A),
    tertiary = InstaPurple,
    onTertiary = Color.White,
    background = Color.Black,
    onBackground = Color.White,
    surface = Color.Black,
    onSurface = Color.White,
    surfaceVariant = Color(0xFF101010),
    onSurfaceVariant = Color(0xFFBDBDBD),
    outline = Color(0xFF666666),
    outlineVariant = Color(0xFF333333),
    surfaceDim = Color.Black,
    surfaceBright = Color(0xFF171717),
    surfaceContainerLowest = Color.Black,
    surfaceContainerLow = Color(0xFF050505),
    surfaceContainer = Color(0xFF090909),
    surfaceContainerHigh = Color(0xFF101010),
    surfaceContainerHighest = Color(0xFF171717),
)

@Composable
fun InstaLoaderTheme(
    darkTheme: Boolean = true,
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = AmoledColors,
        typography = Typography,
        content = content,
    )
}
