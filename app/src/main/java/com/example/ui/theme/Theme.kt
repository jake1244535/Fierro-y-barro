package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FierroColorScheme = darkColorScheme(
    primary = SunsetOrange,
    onPrimary = IronVoid,
    primaryContainer = BurntCopper,
    onPrimaryContainer = OffWhiteSteel,
    secondary = SunsetAmber,
    onSecondary = IronVoid,
    secondaryContainer = PanelElevated,
    onSecondaryContainer = SunsetAmber,
    tertiary = SignalEmerald,
    onTertiary = IronVoid,
    background = IronVoid,
    onBackground = OffWhiteSteel,
    surface = AsphaltCharcoal,
    onSurface = OffWhiteSteel,
    surfaceVariant = RustedSteel,
    onSurfaceVariant = MutedAsh,
    outline = BorderBrass,
    outlineVariant = ColorTokens.SubtleDivider,
    error = HazardCrimson,
    onError = OffWhiteSteel
)

object ColorTokens {
    val SubtleDivider = androidx.compose.ui.graphics.Color(0xFF382D24)
}

private val IndustrialShapes = Shapes(
    small = RoundedCornerShape(4.dp),
    medium = RoundedCornerShape(8.dp),
    large = RoundedCornerShape(12.dp),
    extraLarge = RoundedCornerShape(16.dp)
)

@Composable
fun FierroBarroTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FierroColorScheme,
        typography = Typography,
        shapes = IndustrialShapes,
        content = content
    )
}
