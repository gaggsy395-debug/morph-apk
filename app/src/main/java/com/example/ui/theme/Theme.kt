package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.shape.RoundedCornerShape
import com.example.domain.models.ThemeConfig
import com.example.domain.models.ThemePresets

private val MorphShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp)
)

@Composable
fun MorphTheme(
    themeConfig: ThemeConfig = ThemePresets.MidnightGlass,
    content: @Composable () -> Unit
) {
    val colors = themeConfig.colors
    val isLight = colors.deepBackgroundColor.luminance() > 0.45f

    val colorScheme = if (isLight) {
        lightColorScheme(
            primary = colors.activeAccentColor,
            onPrimary = colors.primaryTextColor,
            secondary = colors.glassHighlightColor,
            background = colors.deepBackgroundColor,
            onBackground = colors.primaryTextColor,
            surface = colors.glassSurfaceColor,
            onSurface = colors.primaryTextColor,
            surfaceVariant = colors.secondaryNavyColor,
            onSurfaceVariant = colors.secondaryTextColor,
            outline = colors.glassHighlightColor.copy(alpha = 0.35f)
        )
    } else {
        darkColorScheme(
            primary = colors.activeAccentColor,
            onPrimary = colors.deepBackgroundColor,
            secondary = colors.glassHighlightColor,
            background = colors.deepBackgroundColor,
            onBackground = colors.primaryTextColor,
            surface = colors.glassSurfaceColor,
            onSurface = colors.primaryTextColor,
            surfaceVariant = colors.secondaryNavyColor,
            onSurfaceVariant = colors.secondaryTextColor,
            outline = colors.glassHighlightColor.copy(alpha = 0.25f)
        )
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        shapes = MorphShapes,
        content = content
    )
}
