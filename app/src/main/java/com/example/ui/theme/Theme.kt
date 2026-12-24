package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val BbfDarkColorScheme = darkColorScheme(
    primary = BbfGold,
    onPrimary = MidnightBlack,
    primaryContainer = BbfGoldSoft,
    onPrimaryContainer = BbfGold,
    secondary = TealUpi,
    onSecondary = MidnightBlack,
    secondaryContainer = NavyElevated,
    onSecondaryContainer = OffWhite,
    tertiary = BlueCard,
    onTertiary = Color.White,
    tertiaryContainer = NavyHighlight,
    onTertiaryContainer = OffWhite,
    background = MidnightBlack,
    onBackground = OffWhite,
    surface = DeepNavy,
    onSurface = OffWhite,
    surfaceVariant = NavySurface,
    onSurfaceVariant = SlateText,
    surfaceContainerLowest = MidnightBlack,
    surfaceContainerLow = DeepNavy,
    surfaceContainer = NavySurface,
    surfaceContainerHigh = NavyElevated,
    surfaceContainerHighest = NavyHighlight,
    outline = NavyOutline,
    outlineVariant = NavyOutlineSubtle,
    error = CrimsonAlert,
    onError = Color.White,
    errorContainer = CrimsonSoft,
    onErrorContainer = Color(0xFFFFB4AB)
)

private val BbfLightColorScheme = lightColorScheme(
    primary = DayGoldPrimary,
    onPrimary = Color.White,
    primaryContainer = DayGoldContainer,
    onPrimaryContainer = Color(0xFF422C00),
    secondary = DeepNavy,
    onSecondary = Color.White,
    secondaryContainer = DaySurfaceVariant,
    onSecondaryContainer = DayInk,
    tertiary = BlueCard,
    onTertiary = Color.White,
    background = DayBackground,
    onBackground = DayInk,
    surface = DaySurface,
    onSurface = DayInk,
    surfaceVariant = DaySurfaceVariant,
    onSurfaceVariant = DayMutedInk,
    surfaceContainerLowest = DaySurface,
    surfaceContainerLow = Color(0xFFFAFBFD),
    surfaceContainer = Color(0xFFF1F4F9),
    surfaceContainerHigh = DaySurfaceVariant,
    surfaceContainerHighest = Color(0xFFDFE6F2),
    outline = DayOutline,
    outlineVariant = Color(0xFFE2E8F2),
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

val BbfShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun BbfPosTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) BbfDarkColorScheme else BbfLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = BbfTypography,
        shapes = BbfShapes,
        content = content
    )
}
