package com.nihongoroad.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Light = lightColorScheme(
    primary = Brand.Navy,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFECEEFA),
    onPrimaryContainer = Color(0xFF1B2366),
    secondary = Brand.Vermilion,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFDECE7),
    onSecondaryContainer = Color(0xFF5A1406),
    background = Color(0xFFF6F4EF),
    onBackground = Color(0xFF1F2230),
    surface = Color(0xFFF6F4EF),
    onSurface = Color(0xFF1F2230),
    surfaceVariant = Color.White,
    onSurfaceVariant = Color(0xFF6B6F80),
    outline = Color(0xFFD9D5CC),
    outlineVariant = Color(0xFFE8E5DE),
    error = Brand.Wrong,
)

private val Dark = darkColorScheme(
    primary = Color(0xFF9AA4F0),
    onPrimary = Color(0xFF101650),
    primaryContainer = Color(0xFF2B347F),
    onPrimaryContainer = Color(0xFFDDE0FF),
    secondary = Color(0xFFFFB4A1),
    onSecondary = Color(0xFF5F1500),
    secondaryContainer = Color(0xFF5A2416),
    onSecondaryContainer = Color(0xFFFFDBD1),
    background = Color(0xFF15171D),
    surface = Color(0xFF15171D),
    surfaceVariant = Color(0xFF23262F),
    onSurfaceVariant = Color(0xFFA3A7B5),
)

val Good = Brand.Right
val Bad = Brand.Wrong

@Composable
fun NihongoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
