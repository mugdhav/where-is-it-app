package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val YaadRakhoColorScheme = lightColorScheme(
    primary = DeepGreen,
    onPrimary = PureWhite,
    primaryContainer = DeepGreenLight,
    onPrimaryContainer = DeepGreen,
    secondary = DeepBlue,
    onSecondary = PureWhite,
    secondaryContainer = DeepBlueLight,
    onSecondaryContainer = DeepBlue,
    tertiary = DarkSlate,
    onTertiary = PureWhite,
    tertiaryContainer = DarkSlateLight,
    onTertiaryContainer = DarkSlate,
    error = DeepCrimson,
    onError = PureWhite,
    errorContainer = DeepCrimsonLight,
    onErrorContainer = DeepCrimson,
    background = WarmOffWhite,
    onBackground = DarkCharcoal,
    surface = WarmCardSurface,
    onSurface = DarkCharcoal,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = MutedCharcoal,
    outline = CrispBorder
)

val YaadRakhoShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun YaadRakhoTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = YaadRakhoColorScheme,
        typography = YaadRakhoTypography,
        shapes = YaadRakhoShapes,
        content = content
    )
}
