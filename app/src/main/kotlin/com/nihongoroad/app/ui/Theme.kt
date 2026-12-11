package com.nihongoroad.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val Brand = Color(0xFFC8553D)

private val Light = lightColorScheme(
    primary = Brand,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBD1),
    onPrimaryContainer = Color(0xFF3B0A00),
    secondary = Color(0xFF3D5A80),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD6E3FF),
    onSecondaryContainer = Color(0xFF001B3D),
    background = Color(0xFFFFFBF7),
    surface = Color(0xFFFFFBF7),
    surfaceVariant = Color(0xFFF3E7E2),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFFB4A1),
    onPrimary = Color(0xFF5F1500),
    primaryContainer = Color(0xFF86250F),
    onPrimaryContainer = Color(0xFFFFDBD1),
    secondary = Color(0xFFA9C7FF),
    onSecondary = Color(0xFF0A305F),
    secondaryContainer = Color(0xFF284777),
    onSecondaryContainer = Color(0xFFD6E3FF),
)

val Good = Color(0xFF2E7D32)
val Bad = Color(0xFFC62828)

@Composable
fun NihongoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, content = content)
}
