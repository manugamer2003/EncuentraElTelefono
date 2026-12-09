package com.encuentraeltelefono.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Blue = Color(0xFF2B6CB0)
private val LightBlue = Color(0xFF9CC3F0)
private val Yellow = Color(0xFFFFC233)
private val Coral = Color(0xFFE8604C)

private val LightColors = lightColorScheme(
    primary = Blue,
    onPrimary = Color.White,
    secondary = Yellow,
    onSecondary = Color(0xFF2A2000),
    tertiary = Coral,
    background = Color(0xFFF7F9FC),
    surface = Color(0xFFF7F9FC),
)

private val DarkColors = darkColorScheme(
    primary = LightBlue,
    onPrimary = Color(0xFF0B2A4A),
    secondary = Yellow,
    onSecondary = Color(0xFF2A2000),
    tertiary = Coral,
)

@Composable
fun EncuentraTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
