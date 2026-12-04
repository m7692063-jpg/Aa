package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val CosmicDarkColorScheme = darkColorScheme(
    primary = LuminousCyan,
    onPrimary = OnLuminousCyan,
    primaryContainer = DeepCyanContainer,
    onPrimaryContainer = IceWhite,
    secondary = ElectricViolet,
    onSecondary = CosmicAbyss,
    secondaryContainer = UserBubble,
    onSecondaryContainer = IceWhite,
    tertiary = AssistantBubble,
    onTertiary = IceWhite,
    background = CosmicAbyss,
    onBackground = IceWhite,
    surface = CosmicPanel,
    onSurface = IceWhite,
    surfaceVariant = CosmicPanelElevated,
    onSurfaceVariant = MutedIceBlue,
    surfaceContainerLowest = CosmicChatWell,
    surfaceContainerLow = CosmicAbyss,
    surfaceContainer = CosmicPanel,
    surfaceContainerHigh = CosmicPanelElevated,
    outline = CosmicBorder,
    outlineVariant = CosmicBorderSubtle,
    error = SoftErrorRed,
    onError = CosmicAbyss,
    errorContainer = SoftErrorContainer,
    onErrorContainer = IceWhite
)

private val CosmicLightColorScheme = lightColorScheme(
    primary = DaylightPrimary,
    onPrimary = Color.White,
    primaryContainer = DaylightAssistantBubble,
    onPrimaryContainer = DaylightText,
    secondary = DaylightUserBubble,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE5DEFF),
    onSecondaryContainer = DaylightText,
    background = DaylightBg,
    onBackground = DaylightText,
    surface = DaylightSurface,
    onSurface = DaylightText,
    surfaceVariant = DaylightPanel,
    onSurfaceVariant = DaylightMuted,
    surfaceContainerLowest = Color.White,
    surfaceContainer = DaylightPanel,
    outline = DaylightBorder,
    outlineVariant = DaylightBorder
)

private val AiWorldShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun AIWorldTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) CosmicDarkColorScheme else CosmicLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = AiWorldShapes,
        content = content
    )
}
