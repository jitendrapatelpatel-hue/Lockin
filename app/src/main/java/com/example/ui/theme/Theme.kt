package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = AmberStreak,
    onSecondary = Color(0xFF2B1B00),
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberOnContainer,
    tertiary = FlexibleViolet,
    onTertiary = Color(0xFF1E0E42),
    tertiaryContainer = FlexibleContainer,
    onTertiaryContainer = Color(0xFFDDD6FE),
    error = StrictCoral,
    onError = Color(0xFF3E0A0E),
    errorContainer = StrictContainer,
    onErrorContainer = Color(0xFFFECACA),
    background = ObsidianBg,
    onBackground = InkPrimary,
    surface = SlateSurface,
    onSurface = InkPrimary,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceHigh,
    surfaceContainerHigh = SlateSurfaceHighest,
    surfaceContainerHighest = Color(0xFF2D3849),
    outline = SlateOutline,
    outlineVariant = SlateOutlineVariant,
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = EmeraldOnContainerLight,
    secondary = AmberStreakLight,
    onSecondary = Color.White,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = Color(0xFF78350F),
    tertiary = FlexibleVioletLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFEDE9FE),
    onTertiaryContainer = Color(0xFF4C1D95),
    error = StrictCoralLight,
    onError = Color.White,
    errorContainer = Color(0xFFFEE2E2),
    onErrorContainer = Color(0xFF7F1D1D),
    background = LightBg,
    onBackground = LightInkPrimary,
    surface = LightSurface,
    onSurface = LightInkPrimary,
    surfaceVariant = LightSurfaceHigh,
    onSurfaceVariant = LightInkSecondary,
    surfaceContainerLowest = LightSurface,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = LightSurfaceHigh,
    surfaceContainerHigh = LightSurfaceHighest,
    surfaceContainerHighest = Color(0xFFD5DCE6),
    outline = LightOutline,
    outlineVariant = Color(0xFFE2E8F0),
)

private val LockInShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Immutable
data class LockInExtraColors(
    val strictAccent: Color,
    val strictContainer: Color,
    val moderateAccent: Color,
    val moderateContainer: Color,
    val flexibleAccent: Color,
    val flexibleContainer: Color,
    val streakAmber: Color,
    val streakContainer: Color,
    val subtleText: Color,
    val isDark: Boolean,
)

val LocalLockInColors = staticCompositionLocalOf {
    LockInExtraColors(
        strictAccent = StrictCoral,
        strictContainer = StrictContainer,
        moderateAccent = ModerateSky,
        moderateContainer = ModerateContainer,
        flexibleAccent = FlexibleViolet,
        flexibleContainer = FlexibleContainer,
        streakAmber = AmberStreak,
        streakContainer = AmberContainer,
        subtleText = InkTertiary,
        isDark = true,
    )
}

@Composable
fun LockInTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val extras = if (darkTheme) {
        LockInExtraColors(
            strictAccent = StrictCoral,
            strictContainer = StrictContainer,
            moderateAccent = ModerateSky,
            moderateContainer = ModerateContainer,
            flexibleAccent = FlexibleViolet,
            flexibleContainer = FlexibleContainer,
            streakAmber = AmberStreak,
            streakContainer = AmberContainer,
            subtleText = InkTertiary,
            isDark = true,
        )
    } else {
        LockInExtraColors(
            strictAccent = StrictCoralLight,
            strictContainer = Color(0xFFFEE2E2),
            moderateAccent = ModerateSkyLight,
            moderateContainer = Color(0xFFE0F2FE),
            flexibleAccent = FlexibleVioletLight,
            flexibleContainer = Color(0xFFEDE9FE),
            streakAmber = AmberStreakLight,
            streakContainer = AmberContainerLight,
            subtleText = Color(0xFF64748B),
            isDark = false,
        )
    }

    androidx.compose.runtime.CompositionLocalProvider(LocalLockInColors provides extras) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = LockInTypography,
            shapes = LockInShapes,
            content = content,
        )
    }
}
