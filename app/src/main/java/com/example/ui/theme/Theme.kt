package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = ChampagneGold,
    onPrimary = GoldInkDark,
    primaryContainer = GoldGlowContainer,
    onPrimaryContainer = GoldInkLight,
    secondary = AuroraTeal,
    onSecondary = AuroraInkDark,
    secondaryContainer = AuroraContainerDark,
    onSecondaryContainer = AuroraInkLight,
    tertiary = EmeraldLuxe,
    onTertiary = EmeraldInkDark,
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = EmeraldInkLight,
    background = MidnightVelvet,
    onBackground = PearlWhite,
    surface = RoyalSlateGlass,
    onSurface = PearlWhite,
    surfaceVariant = ElevatedIndigo,
    onSurfaceVariant = SilverMist,
    surfaceContainerLowest = VelvetAbyss,
    surfaceContainerLow = MidnightVelvet,
    surfaceContainer = RoyalSlateGlass,
    surfaceContainerHigh = ElevatedIndigo,
    surfaceContainerHighest = Color(0xFF243462),
    outline = LuminousBorder,
    outlineVariant = Color(0xFF253459),
    error = RoseCrimson,
    onError = RoseInkDark,
    errorContainer = RoseContainerDark,
    onErrorContainer = RoseInkLight
)

private val LightColorScheme = lightColorScheme(
    primary = RoyalGoldLight,
    onPrimary = Color.White,
    primaryContainer = GoldContainerLight,
    onPrimaryContainer = Color(0xFF2E1B00),
    secondary = DeepAuroraTeal,
    onSecondary = Color.White,
    secondaryContainer = AuroraContainerLight,
    onSecondaryContainer = Color(0xFF042F2E),
    tertiary = EmeraldDeep,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldContainerLight,
    onTertiaryContainer = Color(0xFF064E3B),
    background = WarmIvory,
    onBackground = InkPrimaryLight,
    surface = IvorySurface,
    onSurface = InkPrimaryLight,
    surfaceVariant = WarmStoneVariant,
    onSurfaceVariant = InkSecondaryLight,
    outline = WarmBorderLight,
    error = RoseCrimsonDeep,
    onError = Color.White,
    errorContainer = RoseContainerLight,
    onErrorContainer = Color(0xFF881337)
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun FutureVisionTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content
    )
}
