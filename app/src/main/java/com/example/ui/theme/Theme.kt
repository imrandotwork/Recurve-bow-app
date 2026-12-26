package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class TargetPalette(
    val gold: Color,
    val goldStroke: Color,
    val red: Color,
    val redStroke: Color,
    val blue: Color,
    val blueStroke: Color,
    val black: Color,
    val white: Color,
    val miss: Color,
    val missStroke: Color,
    val leaderTint: Color,
    val border: Color,
    val danger: Color
)

private val LightTargetPalette = TargetPalette(
    gold = TargetGold,
    goldStroke = TargetGoldStroke,
    red = TargetRed,
    redStroke = TargetRedStroke,
    blue = TargetBlue,
    blueStroke = TargetBlueStroke,
    black = TargetBlackLight,
    white = TargetWhiteLight,
    miss = TargetMiss,
    missStroke = TargetMissStroke,
    leaderTint = TargetGold.copy(alpha = 0.22f),
    border = LineLight,
    danger = DangerRed
)

private val DarkTargetPalette = TargetPalette(
    gold = TargetGold,
    goldStroke = TargetGoldStroke,
    red = TargetRed,
    redStroke = TargetRedStroke,
    blue = TargetBlue,
    blueStroke = TargetBlueStroke,
    black = TargetBlackDark,
    white = TargetWhiteDark,
    miss = TargetMiss,
    missStroke = TargetMissStroke,
    leaderTint = TargetGold.copy(alpha = 0.20f),
    border = LineDark,
    danger = Color(0xFFFF6B5B)
)

val LocalTargetPalette = staticCompositionLocalOf { LightTargetPalette }

private val LightColorScheme = lightColorScheme(
    primary = ForestLight,
    onPrimary = Color.White,
    primaryContainer = ForestLightContainer,
    onPrimaryContainer = OnForestLightContainer,
    secondary = TargetGold,
    onSecondary = Color(0xFF222222),
    secondaryContainer = TargetGold.copy(alpha = 0.24f),
    onSecondaryContainer = Color(0xFF222222),
    background = PaperBgLight,
    onBackground = InkLight,
    surface = PaperSurfaceLight,
    onSurface = InkLight,
    surfaceVariant = PaperSurfaceVariantLight,
    onSurfaceVariant = MutedInkLight,
    outline = LineLight,
    outlineVariant = LineLight.copy(alpha = 0.65f),
    error = DangerRed,
    onError = Color.White
)

private val DarkColorScheme = darkColorScheme(
    primary = ForestDark,
    onPrimary = OnForestDark,
    primaryContainer = ForestDarkContainer,
    onPrimaryContainer = OnForestDarkContainer,
    secondary = TargetGold,
    onSecondary = Color(0xFF222222),
    secondaryContainer = TargetGold.copy(alpha = 0.22f),
    onSecondaryContainer = InkDark,
    background = FieldBgDark,
    onBackground = InkDark,
    surface = FieldSurfaceDark,
    onSurface = InkDark,
    surfaceVariant = FieldSurfaceVariantDark,
    onSurfaceVariant = MutedInkDark,
    outline = LineDark,
    outlineVariant = LineDark.copy(alpha = 0.7f),
    error = Color(0xFFFF6B5B),
    onError = Color(0xFF2B0805)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp)
)

@Composable
fun RecurveScorebookTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val targetPalette = if (darkTheme) DarkTargetPalette else LightTargetPalette

    CompositionLocalProvider(LocalTargetPalette provides targetPalette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = AppShapes,
            content = content
        )
    }
}
