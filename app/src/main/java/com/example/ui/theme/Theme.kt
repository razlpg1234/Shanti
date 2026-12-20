package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ShantiDarkColorScheme = darkColorScheme(
    primary = ShantiSage,
    onPrimary = ShantiOnSage,
    primaryContainer = ShantiSageContainer,
    onPrimaryContainer = ShantiOnSageContainer,
    secondary = ShantiGold,
    onSecondary = ShantiOnGold,
    secondaryContainer = ShantiGoldContainer,
    onSecondaryContainer = ShantiOnGoldContainer,
    tertiary = ShantiDusk,
    onTertiary = ShantiOnDusk,
    tertiaryContainer = ShantiDuskContainer,
    onTertiaryContainer = ShantiOnDuskContainer,
    error = ShantiCoral,
    onError = ShantiOnCoral,
    errorContainer = ShantiCoralContainer,
    onErrorContainer = ShantiOnCoralContainer,
    background = ShantiBackground,
    onBackground = ShantiTextPrimary,
    surface = ShantiSurface,
    onSurface = ShantiTextPrimary,
    surfaceVariant = ShantiSurfaceHigh,
    onSurfaceVariant = ShantiTextSecondary,
    surfaceContainerLowest = ShantiVoid,
    surfaceContainerLow = ShantiSurfaceLow,
    surfaceContainer = ShantiSurfaceContainer,
    surfaceContainerHigh = ShantiSurfaceHigh,
    surfaceContainerHighest = ShantiSurfaceHighest,
    outline = ShantiOutline,
    outlineVariant = ShantiOutlineVariant,
)

private val ShantiShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp),
)

@Composable
fun ShantiTheme(
    isBangla: Boolean = true,
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = ShantiDarkColorScheme,
        typography = buildShantiTypography(isBangla = isBangla),
        shapes = ShantiShapes,
        content = content,
    )
}
