package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val PlatoLightColorScheme = lightColorScheme(
    primary = TerracottaPrimary,
    onPrimary = TerracottaOnPrimary,
    primaryContainer = TerracottaContainer,
    onPrimaryContainer = TerracottaOnContainer,
    secondary = OliveSecondary,
    onSecondary = OliveOnSecondary,
    secondaryContainer = OliveContainer,
    onSecondaryContainer = OliveOnContainer,
    tertiary = SaffronTertiary,
    onTertiary = SaffronOnTertiary,
    tertiaryContainer = SaffronContainer,
    onTertiaryContainer = SaffronOnContainer,
    background = ParchmentBackground,
    onBackground = ParchmentOnBackground,
    surface = WarmSurface,
    onSurface = ParchmentOnBackground,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = WarmOnSurfaceVariant,
    surfaceContainer = WarmSurfaceContainer,
    surfaceContainerHigh = WarmSurfaceContainerHigh,
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = SemanticError,
    errorContainer = SemanticErrorContainer,
)

private val PlatoDarkColorScheme = darkColorScheme(
    primary = TerracottaDarkPrimary,
    onPrimary = TerracottaDarkOnPrimary,
    primaryContainer = TerracottaDarkContainer,
    onPrimaryContainer = TerracottaDarkOnContainer,
    secondary = OliveDarkSecondary,
    onSecondary = OliveDarkOnSecondary,
    secondaryContainer = OliveDarkContainer,
    onSecondaryContainer = OliveDarkOnContainer,
    tertiary = SaffronDarkTertiary,
    onTertiary = SaffronDarkOnTertiary,
    tertiaryContainer = SaffronDarkContainer,
    onTertiaryContainer = SaffronDarkOnContainer,
    background = EspressoBackground,
    onBackground = EspressoOnBackground,
    surface = EspressoSurface,
    onSurface = EspressoOnBackground,
    surfaceVariant = EspressoSurfaceVariant,
    onSurfaceVariant = EspressoOnSurfaceVariant,
    surfaceContainer = EspressoSurfaceContainer,
    surfaceContainerHigh = EspressoSurfaceContainerHigh,
    outline = EspressoOutline,
)

private val PlatoShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun PlatoProTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) PlatoDarkColorScheme else PlatoLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = PlatoProTypography,
        shapes = PlatoShapes,
        content = content,
    )
}
