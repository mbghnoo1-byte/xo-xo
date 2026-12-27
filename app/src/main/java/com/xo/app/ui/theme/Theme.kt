package com.xo.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val XoBackground = Color(0xFF060913)
val XoSurface = Color(0xFF0F172A)
val XoSurfaceVariant = Color(0xFF1E293B)
val XoPrimary = Color(0xFF38BDF8)
val XoSecondary = Color(0xFF818CF8)
val XoDanger = Color(0xFFF43F5E)
val XoSuccess = Color(0xFF34D399)
val XoTextPrimary = Color(0xFFF8FAFC)
val XoTextSecondary = Color(0xFF94A3B8)

private val DarkColors = darkColorScheme(
    primary = XoPrimary,
    secondary = XoSecondary,
    background = XoBackground,
    surface = XoSurface,
    surfaceVariant = XoSurfaceVariant,
    onPrimary = Color(0xFF04101A),
    onSecondary = Color.White,
    onBackground = XoTextPrimary,
    onSurface = XoTextPrimary,
    error = XoDanger
)

@Composable
fun XoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        content = content
    )
}
