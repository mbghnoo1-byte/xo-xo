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

val ArabicFont = FontFamily(
    Font(R.font.ibm_plex_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_arabic_semibold, FontWeight.SemiBold),
    Font(R.font.ibm_plex_arabic_bold, FontWeight.Bold),
    Font(R.font.ibm_plex_arabic_bold, FontWeight.ExtraBold)
)

val LatinFont = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_regular, FontWeight.Medium),
    Font(R.font.inter_regular, FontWeight.SemiBold),
    Font(R.font.inter_regular, FontWeight.Bold),
    Font(R.font.inter_regular, FontWeight.ExtraBold)
)

val XoBackground = Color(0xFF050814)
val XoBackgroundEnd = Color(0xFF0D1428)
val XoSurface = Color(0xFF0F172A)
val XoGlass = Color(0x99162036)
val XoSurfaceVariant = Color(0xFF1E293B)
val XoPrimary = Color(0xFF22D3EE)   // Neon Cyan for X
val XoMagenta = Color(0xFFE879F9)   // Neon Magenta for O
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

private fun buildTypography(fontFamily: FontFamily) = Typography(
    displayLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 32.sp),
    headlineMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = 15.sp),
    bodyMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = 13.sp),
    labelLarge = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    labelMedium = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontFamily = fontFamily, fontWeight = FontWeight.Normal, fontSize = 11.sp)
)

@Composable
fun XoTheme(
    isArabic: Boolean = true,
    content: @Composable () -> Unit
) {
    val fontFamily = if (isArabic) ArabicFont else LatinFont
    MaterialTheme(
        colorScheme = DarkColors,
        typography = buildTypography(fontFamily),
        content = content
    )
}
