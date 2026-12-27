package com.xo.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.xo.app.R

val CairoFont = FontFamily(
    Font(R.font.cairo_regular, FontWeight.Normal),
    Font(R.font.cairo_regular, FontWeight.Medium),
    Font(R.font.cairo_regular, FontWeight.SemiBold),
    Font(R.font.cairo_regular, FontWeight.Bold),
    Font(R.font.cairo_regular, FontWeight.ExtraBold)
)

val XoBackground = Color(0xFF060913)
val XoBackgroundEnd = Color(0xFF0F172A)
val XoSurface = Color(0xFF0F172A)
val XoGlass = Color(0x991E293B)
val XoSurfaceVariant = Color(0xFF1E293B)
val XoPrimary = Color(0xFF38BDF8)   // Cyan for X
val XoMagenta = Color(0xFFD946EF)   // Magenta for O
val XoSecondary = Color(0xFF818CF8)
val XoDanger = Color(0xFFF43F5E)
val XoSuccess = Color(0xFF34D399)
val XoTextPrimary = Color(0xFFF8FAFC)
val XoTextSecondary = Color(0xFF94A3B8)

private val DarkColors = darkColorScheme(
    primary = XoPrimary,
    secondary = XoMagenta,
    background = XoBackground,
    surface = XoSurface,
    surfaceVariant = XoSurfaceVariant,
    onPrimary = Color(0xFF04101A),
    onSecondary = Color.White,
    onBackground = XoTextPrimary,
    onSurface = XoTextPrimary,
    error = XoDanger
)

private val XoTypography = Typography(
    displayLarge = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp),
    headlineMedium = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Normal, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Normal, fontSize = 13.sp),
    labelLarge = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Normal, fontSize = 11.sp)
)

@Composable
fun XoTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = DarkColors,
        typography = XoTypography,
        content = content
    )
}
