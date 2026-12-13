package com.nihongoroad.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** 해 질 녘의 길: 남색 밤 바탕 한 가지(시스템의 밝은/어두운 모드와 상관없이). */
private val Night = darkColorScheme(
    primary = Color(0xFF8E9BFF),
    onPrimary = Color(0xFF101650),
    primaryContainer = Color(0xFF3C4480),
    onPrimaryContainer = Color(0xFFDDE0FF),
    secondary = Color(0xFFFFB86B),
    onSecondary = Color(0xFF4A2400),
    secondaryContainer = Color(0xFF5A3A2A),
    onSecondaryContainer = Color(0xFFFFE2C6),
    background = Color(0xFF1B2044),
    onBackground = Color(0xFFF3F4FF),
    surface = Color(0xFF1B2044),
    onSurface = Color(0xFFF3F4FF),
    surfaceVariant = Color(0xFF2A3163),
    onSurfaceVariant = Color(0xFFB9BEE6),
    surfaceContainer = Color(0xFF161A38),
    surfaceContainerHigh = Color(0xFF2A3163),
    surfaceContainerHighest = Color(0xFF323A72),
    outline = Color(0xFF4A5394),
    outlineVariant = Color(0xFF333A70),
    error = Brand.Wrong,
)

val Good = Brand.Right
val Bad = Brand.Wrong

@Composable
fun NihongoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Night, content = content)
}
