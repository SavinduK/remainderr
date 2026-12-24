package com.savindu.slate.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.savindu.slate.R

val OutfitFontFamily = FontFamily(
    Font(R.font.outfit, FontWeight.Light),
    Font(R.font.outfit, FontWeight.Normal),
    Font(R.font.outfit, FontWeight.Medium),
    Font(R.font.outfit, FontWeight.SemiBold)
)

@Immutable
data class SlatePalette(
    val isDark: Boolean,
    val canvasBackground: Color,
    val homeBackgroundTop: Color,
    val homeBackgroundBottom: Color,
    val glassTint: Color,
    val menuGlassSurface: Color,
    val glassPressedBrightenAlpha: Float,
    val glassBubbleActive: Color,
    val iconTint: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accentGlow: Color
)

/**
 * Light Board Liquid Glass Palette:
 * - True clear white tint at 9% alpha (within 6-12% range), zero dark/gray opaque plastic!
 * - Adaptive dark slate icons & text (#1C1F26 at 85% alpha = 0xD91C1F26)
 * - Selected tool bubble: white at 22% alpha (0x38FFFFFF) + crisp rim highlight
 */
val LightSlatePalette = SlatePalette(
    isDark = false,
    canvasBackground = Color(0xFFF7F8FA),
    homeBackgroundTop = Color(0xFFF3F6FB),
    homeBackgroundBottom = Color(0xFFE8EEF7),
    glassTint = Color.White.copy(alpha = 0.09f),
    menuGlassSurface = Color(0xFFF6F8FC).copy(alpha = 0.88f),
    glassPressedBrightenAlpha = 0.14f,
    glassBubbleActive = Color.White.copy(alpha = 0.22f),
    iconTint = Color(0xFF1C1F26).copy(alpha = 0.85f),
    textPrimary = Color(0xFF1C1F26).copy(alpha = 0.85f),
    textSecondary = Color(0xFF1C1F26).copy(alpha = 0.58f),
    accentGlow = Color(0xFF5DA9FF)
)

/**
 * Dark Board Liquid Glass Palette:
 * - True clear white tint at 11% alpha (within 8-14% range), zero opaque gray!
 * - Adaptive white icons & text (white at 92% alpha)
 * - Selected tool bubble: white at 22% alpha + crisp rim highlight
 */
val DarkSlatePalette = SlatePalette(
    isDark = true,
    canvasBackground = Color(0xFF12151C),
    homeBackgroundTop = Color(0xFF0E121A),
    homeBackgroundBottom = Color(0xFF171D2B),
    glassTint = Color.White.copy(alpha = 0.11f),
    menuGlassSurface = Color(0xFF141923).copy(alpha = 0.90f),
    glassPressedBrightenAlpha = 0.14f,
    glassBubbleActive = Color.White.copy(alpha = 0.22f),
    iconTint = Color.White.copy(alpha = 0.92f),
    textPrimary = Color.White.copy(alpha = 0.92f),
    textSecondary = Color.White.copy(alpha = 0.62f),
    accentGlow = Color(0xFF70B5FF)
)

val LocalSlatePalette = staticCompositionLocalOf { LightSlatePalette }

private val LightColors = lightColorScheme(
    primary = Color(0xFF2563EB),
    onPrimary = Color.White,
    background = Color(0xFFF7F8FA),
    onBackground = Color(0xFF1C1F26),
    surface = Color(0xFFF7F8FA),
    onSurface = Color(0xFF1C1F26),
    surfaceVariant = Color(0xFFE6ECF5),
    onSurfaceVariant = Color(0xFF4F5B6E)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0B1528),
    background = Color(0xFF12151C),
    onBackground = Color(0xFFF3F6FC),
    surface = Color(0xFF181D27),
    onSurface = Color(0xFFF3F6FC),
    surfaceVariant = Color(0xFF242B3A),
    onSurfaceVariant = Color(0xFFA2AEC2)
)

val SlateTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Light,
        fontSize = 42.sp,
        lineHeight = 48.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Light,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.4).sp
    ),
    titleMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = OutfitFontFamily,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.3.sp
    )
)

@Composable
fun SlateTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val palette = if (darkTheme) DarkSlatePalette else LightSlatePalette
    val colorScheme = if (darkTheme) DarkColors else LightColors

    CompositionLocalProvider(LocalSlatePalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SlateTypography,
            content = content
        )
    }
}
