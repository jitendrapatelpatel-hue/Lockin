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
import com.example.data.AppThemePreset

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

private val MidnightColorScheme = darkColorScheme(
    primary = Color(0xFF60A5FA),
    onPrimary = Color(0xFF0A1D3D),
    primaryContainer = Color(0xFF142A4A),
    onPrimaryContainer = Color(0xFFBFDBFE),
    secondary = AmberStreak,
    onSecondary = Color(0xFF2B1B00),
    secondaryContainer = AmberContainer,
    onSecondaryContainer = AmberOnContainer,
    tertiary = Color(0xFF818CF8),
    onTertiary = Color(0xFF1E1B4B),
    tertiaryContainer = Color(0xFF22214A),
    onTertiaryContainer = Color(0xFFC7D2FE),
    error = StrictCoral,
    onError = Color(0xFF3E0A0E),
    errorContainer = StrictContainer,
    onErrorContainer = Color(0xFFFECACA),
    background = Color(0xFF0B1020),
    onBackground = InkPrimary,
    surface = Color(0xFF11192E),
    onSurface = InkPrimary,
    surfaceVariant = Color(0xFF18223D),
    onSurfaceVariant = InkSecondary,
    surfaceContainerLowest = Color(0xFF0B1020),
    surfaceContainerLow = Color(0xFF11192E),
    surfaceContainer = Color(0xFF18223D),
    surfaceContainerHigh = Color(0xFF1F2B4C),
    surfaceContainerHighest = Color(0xFF28375E),
    outline = Color(0xFF33446E),
    outlineVariant = Color(0xFF202C4D),
)

private val ForestColorScheme = darkColorScheme(
    primary = Color(0xFF6EE7B7),
    onPrimary = Color(0xFF062C1E),
    primaryContainer = Color(0xFF163529),
    onPrimaryContainer = Color(0xFFA7F3D0),
    secondary = Color(0xFFFCD34D),
    onSecondary = Color(0xFF2B1F00),
    secondaryContainer = Color(0xFF3B2E0D),
    onSecondaryContainer = Color(0xFFFEF08A),
    tertiary = Color(0xFF86EFAC),
    onTertiary = Color(0xFF062C1E),
    tertiaryContainer = Color(0xFF163827),
    onTertiaryContainer = Color(0xFFBBF7D0),
    error = StrictCoral,
    onError = Color(0xFF3E0A0E),
    errorContainer = StrictContainer,
    onErrorContainer = Color(0xFFFECACA),
    background = Color(0xFF0D1512),
    onBackground = Color(0xFFECFDF5),
    surface = Color(0xFF131F1A),
    onSurface = Color(0xFFECFDF5),
    surfaceVariant = Color(0xFF1B2B24),
    onSurfaceVariant = Color(0xFF9FB8AC),
    surfaceContainerLowest = Color(0xFF0D1512),
    surfaceContainerLow = Color(0xFF131F1A),
    surfaceContainer = Color(0xFF1B2B24),
    surfaceContainerHigh = Color(0xFF243830),
    surfaceContainerHighest = Color(0xFF2D463C),
    outline = Color(0xFF39564A),
    outlineVariant = Color(0xFF23372E),
)

private val AmberColorScheme = darkColorScheme(
    primary = Color(0xFFFBBF24),
    onPrimary = Color(0xFF2D1B00),
    primaryContainer = Color(0xFF3D2A0B),
    onPrimaryContainer = Color(0xFFFDE68A),
    secondary = Color(0xFFFB923C),
    onSecondary = Color(0xFF321600),
    secondaryContainer = Color(0xFF3D200C),
    onSecondaryContainer = Color(0xFFFED7AA),
    tertiary = Color(0xFFA78BFA),
    onTertiary = Color(0xFF1E0E42),
    tertiaryContainer = FlexibleContainer,
    onTertiaryContainer = Color(0xFFDDD6FE),
    error = StrictCoral,
    onError = Color(0xFF3E0A0E),
    errorContainer = StrictContainer,
    onErrorContainer = Color(0xFFFECACA),
    background = Color(0xFF14110D),
    onBackground = Color(0xFFFEF3E2),
    surface = Color(0xFF1D1812),
    onSurface = Color(0xFFFEF3E2),
    surfaceVariant = Color(0xFF282018),
    onSurfaceVariant = Color(0xFFBFA98D),
    surfaceContainerLowest = Color(0xFF14110D),
    surfaceContainerLow = Color(0xFF1D1812),
    surfaceContainer = Color(0xFF282018),
    surfaceContainerHigh = Color(0xFF342A20),
    surfaceContainerHighest = Color(0xFF423528),
    outline = Color(0xFF534334),
    outlineVariant = Color(0xFF352B21),
)

@Composable
fun LockInTheme(
    darkTheme: Boolean = true,
    preset: AppThemePreset = if (darkTheme) AppThemePreset.OBSIDIAN else AppThemePreset.LIGHT,
    content: @Composable () -> Unit,
) {
    val colorScheme = when (preset) {
        AppThemePreset.OBSIDIAN -> DarkColorScheme
        AppThemePreset.MIDNIGHT -> MidnightColorScheme
        AppThemePreset.FOREST -> ForestColorScheme
        AppThemePreset.AMBER -> AmberColorScheme
        AppThemePreset.LIGHT -> LightColorScheme
    }
    val extras = if (preset.isDark) {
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
