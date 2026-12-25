package com.officestock.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val BrandEmerald = Color(0xFF0F766E)
val BrandEmeraldDark = Color(0xFF115E59)
val BrandMint = Color(0xFFCCFBF1)
val BrandSlate = Color(0xFF0F172A)
val BrandMuted = Color(0xFF475569)
val SurfaceCanvas = Color(0xFFF4F7F6)
val SurfaceCard = Color(0xFFFFFFFF)

val StatusOkBg = Color(0xFFDCFCE7)
val StatusOkText = Color(0xFF166534)
val StatusWarnBg = Color(0xFFFEF3C7)
val StatusWarnText = Color(0xFFB45309)
val StatusDangerBg = Color(0xFFFEE2E2)
val StatusDangerText = Color(0xFFB91C1C)
val StatusInfoBg = Color(0xFFE0F2FE)
val StatusInfoText = Color(0xFF0369A1)

private val LightColors = lightColorScheme(
    primary = BrandEmerald,
    onPrimary = Color.White,
    primaryContainer = BrandMint,
    onPrimaryContainer = BrandEmeraldDark,
    secondary = Color(0xFF0284C7),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF075985),
    background = SurfaceCanvas,
    onBackground = BrandSlate,
    surface = SurfaceCard,
    onSurface = BrandSlate,
    surfaceVariant = Color(0xFFE2E8F0),
    onSurfaceVariant = BrandMuted,
    error = StatusDangerText,
    errorContainer = StatusDangerBg
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, color = BrandSlate),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, color = BrandSlate),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = BrandSlate),
    bodyLarge = TextStyle(fontSize = 15.sp, color = BrandSlate),
    bodyMedium = TextStyle(fontSize = 13.5.sp, color = BrandMuted),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
)

@Composable
fun OfficeStockTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content
    )
}
