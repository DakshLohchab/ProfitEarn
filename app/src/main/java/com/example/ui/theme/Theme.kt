package com.example.ui.theme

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
data class ProfitEarnExtendedColors(
    val bullish: Color,
    val bullishContainer: Color,
    val bearish: Color,
    val bearishContainer: Color,
    val caution: Color,
    val cautionContainer: Color,
    val intelligence: Color,
    val intelligenceContainer: Color,
    val cardBorder: Color,
    val elevatedCard: Color
)

private val DarkExtendedColors = ProfitEarnExtendedColors(
    bullish = EmeraldBullish,
    bullishContainer = EmeraldContainerDark,
    bearish = CrimsonBearish,
    bearishContainer = CrimsonContainerDark,
    caution = AmberCaution,
    cautionContainer = AmberContainerDark,
    intelligence = CobaltAccent,
    intelligenceContainer = CobaltContainerDark,
    cardBorder = ObsidianBorder,
    elevatedCard = ObsidianSlate850
)

private val LightExtendedColors = ProfitEarnExtendedColors(
    bullish = EmeraldBullishDark,
    bullishContainer = EmeraldContainerLight,
    bearish = CrimsonBearishDark,
    bearishContainer = CrimsonContainerLight,
    caution = AmberCautionDark,
    cautionContainer = AmberContainerLight,
    intelligence = CobaltAccentDark,
    intelligenceContainer = CobaltContainerLight,
    cardBorder = SlateBorderLight,
    elevatedCard = PureWhite
)

val LocalProfitEarnColors = staticCompositionLocalOf { DarkExtendedColors }

private val ProfitEarnDarkColorScheme = darkColorScheme(
    primary = EmeraldBullish,
    onPrimary = ObsidianSlate950,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = ChalkWhite,
    secondary = CobaltAccent,
    onSecondary = ObsidianSlate950,
    secondaryContainer = CobaltContainerDark,
    onSecondaryContainer = ChalkWhite,
    tertiary = AmberCaution,
    onTertiary = ObsidianSlate950,
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = ChalkWhite,
    background = ObsidianSlate950,
    onBackground = ChalkWhite,
    surface = ObsidianSlate900,
    onSurface = ChalkWhite,
    surfaceVariant = ObsidianSlate800,
    onSurfaceVariant = MutedSteel,
    outline = ObsidianBorder,
    outlineVariant = ObsidianSlate800,
    error = CrimsonBearish,
    onError = ChalkWhite,
    errorContainer = CrimsonContainerDark,
    onErrorContainer = ChalkWhite
)

private val ProfitEarnLightColorScheme = lightColorScheme(
    primary = EmeraldBullishDark,
    onPrimary = PureWhite,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = DeepInk900,
    secondary = CobaltAccentDark,
    onSecondary = PureWhite,
    secondaryContainer = CobaltContainerLight,
    onSecondaryContainer = DeepInk900,
    tertiary = AmberCautionDark,
    onTertiary = PureWhite,
    tertiaryContainer = AmberContainerLight,
    onTertiaryContainer = DeepInk900,
    background = Alabaster50,
    onBackground = DeepInk900,
    surface = PureWhite,
    onSurface = DeepInk900,
    surfaceVariant = SlateSurface100,
    onSurfaceVariant = SlateText600,
    outline = SlateBorderLight,
    outlineVariant = SlateSurface100,
    error = CrimsonBearishDark,
    onError = PureWhite,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = DeepInk900
)

val ProfitEarnShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp)
)

@Composable
fun ProfitEarnTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) ProfitEarnDarkColorScheme else ProfitEarnLightColorScheme
    val extendedColors = if (darkTheme) DarkExtendedColors else LightExtendedColors

    CompositionLocalProvider(LocalProfitEarnColors provides extendedColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = ProfitEarnTypography,
            shapes = ProfitEarnShapes,
            content = content
        )
    }
}

object ProfitEarnThemeExtras {
    val colors: ProfitEarnExtendedColors
        @Composable get() = LocalProfitEarnColors.current
}
