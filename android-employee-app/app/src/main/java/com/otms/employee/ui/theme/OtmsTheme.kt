package com.otms.employee.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// ── Palette ───────────────────────────────────────────────────────────────────
val Emerald     = Color(0xFF10B981)   // primary action / success
val EmeraldDim  = Color(0xFF059669)   // darker emerald for gradients
val EmeraldGlow = Color(0xFF34D399)   // lighter hover / icon tint
val Cyan        = Color(0xFF06B6D4)   // secondary / QR / GPS
val Rose        = Color(0xFFF43F5E)   // error / absent / danger
val Amber       = Color(0xFFF59E0B)   // warning / pending
val Indigo      = Color(0xFF6366F1)   // accent for admin screen

val BgDeep      = Color(0xFF050911)   // canvas background
val BgCard      = Color(0xFF0D1526)   // card surface
val BgVariant   = Color(0xFF162033)   // surfaceVariant / chips
val BgElevated  = Color(0xFF1C2D45)   // slightly lifted

val TextPrimary = Color(0xFFF0F6FF)   // main text
val TextSub     = Color(0xFF8BA3C0)   // secondary / placeholder
val TextDim     = Color(0xFF4D6480)   // very muted

private val OtmsDarkColors = darkColorScheme(
    primary          = Emerald,
    onPrimary        = Color(0xFF022C22),
    primaryContainer = Color(0xFF064E3B),
    onPrimaryContainer = EmeraldGlow,

    secondary        = Cyan,
    onSecondary      = Color(0xFF083344),
    secondaryContainer = Color(0xFF0E4F5C),
    onSecondaryContainer = Color(0xFF67E8F9),

    tertiary         = Indigo,
    onTertiary       = Color(0xFF1E1B4B),

    error            = Rose,
    onError          = Color(0xFF4C0519),
    errorContainer   = Color(0xFF881337),
    onErrorContainer = Color(0xFFFDA4AF),

    background       = BgDeep,
    onBackground     = TextPrimary,
    surface          = BgCard,
    onSurface        = TextPrimary,
    surfaceVariant   = BgVariant,
    onSurfaceVariant = TextSub,
    outline          = Color(0xFF2D4A6B),
    outlineVariant   = Color(0xFF1A3050),
)

private val OtmsTypography = Typography(
    headlineLarge  = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold,     color = TextPrimary, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold,     color = TextPrimary, letterSpacing = (-0.3).sp),
    headlineSmall  = TextStyle(fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    titleLarge     = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    titleMedium    = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    titleSmall     = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Medium,   color = TextPrimary),
    bodyLarge      = TextStyle(fontSize = 15.sp, fontWeight = FontWeight.Normal,   color = TextPrimary),
    bodyMedium     = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Normal,   color = TextPrimary),
    bodySmall      = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal,   color = TextSub),
    labelLarge     = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    labelMedium    = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium,   color = TextSub),
    labelSmall     = TextStyle(fontSize = 10.sp, fontWeight = FontWeight.Medium,   color = TextDim),
)

@Composable
fun OtmsTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = OtmsDarkColors,
        typography  = OtmsTypography,
        content     = content
    )
}
