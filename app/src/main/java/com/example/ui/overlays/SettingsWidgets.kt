package com.example.ui.overlays

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.domain.models.ThemeConfig
import java.util.Locale

@Composable
fun MorphSettingsCard(
    title: String? = null,
    subtitle: String? = null,
    theme: ThemeConfig,
    onReset: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = theme.colors
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.glassSurfaceColor.copy(alpha = 0.50f),
        border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            if (!title.isNullOrBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 14.sp,
                            color = colors.primaryTextColor
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontSize = 11.sp,
                                color = colors.secondaryTextColor,
                                maxLines = 1
                            )
                        }
                    }
                    if (onReset != null) {
                        IconButton(
                            onClick = onReset,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.RestartAlt,
                                contentDescription = "Reset $title",
                                tint = colors.secondaryTextColor,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                    }
                }
            }
            content()
        }
    }
}

@Composable
fun MorphExpandableTweaks(
    label: String,
    expanded: Boolean,
    theme: ThemeConfig,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = theme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.secondaryNavyColor.copy(alpha = 0.38f),
        border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = 0.12f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggle)
                    .padding(horizontal = 14.dp, vertical = 11.dp)
            ) {
                Text(
                    text = label,
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = if (expanded) colors.activeAccentColor else colors.secondaryTextColor,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse $label" else "Expand $label",
                    tint = if (expanded) colors.activeAccentColor else colors.secondaryTextColor,
                    modifier = Modifier.size(18.dp)
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 14.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun CollapsibleSettingsSection(
    title: String,
    subtitle: String? = null,
    icon: ImageVector,
    expanded: Boolean,
    theme: ThemeConfig,
    onToggleExpand: () -> Unit,
    onResetSection: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = theme.colors
    val shape = RoundedCornerShape(18.dp)

    Surface(
        shape = shape,
        color = colors.glassSurfaceColor.copy(alpha = 0.52f),
        border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = 0.16f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (expanded) colors.activeAccentColor else colors.glassHighlightColor.copy(alpha = 0.78f),
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 14.sp,
                        color = colors.primaryTextColor
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 11.sp,
                            color = colors.secondaryTextColor,
                            maxLines = 1
                        )
                    }
                }
                if (expanded && onResetSection != null) {
                    IconButton(
                        onClick = onResetSection,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.RestartAlt,
                            contentDescription = "Reset $title",
                            tint = colors.secondaryTextColor,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                Icon(
                    imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (expanded) "Collapse" else "Expand",
                    tint = colors.secondaryTextColor,
                    modifier = Modifier.size(20.dp)
                )
            }

            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                ) {
                    content()
                }
            }
        }
    }
}

@Composable
fun MorphSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    valueLabel: String = String.format(Locale.US, "%.2f", value),
    theme: ThemeConfig,
    onValueChange: (Float) -> Unit
) {
    val colors = theme.colors
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                text = label,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 12.sp,
                color = colors.primaryTextColor.copy(alpha = 0.88f)
            )
            Text(
                text = valueLabel,
                fontFamily = MorphFonts.JetBrainsMono,
                fontSize = 11.sp,
                color = colors.activeAccentColor
            )
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = colors.activeAccentColor,
                activeTrackColor = colors.activeAccentColor,
                inactiveTrackColor = colors.glassHighlightColor.copy(alpha = 0.18f)
            ),
            modifier = Modifier.height(32.dp)
        )
    }
}

@Composable
fun MorphToggleRow(
    label: String,
    description: String? = null,
    checked: Boolean,
    theme: ThemeConfig,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = theme.colors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = label,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 13.sp,
                color = colors.primaryTextColor.copy(alpha = 0.92f)
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontSize = 11.sp,
                    color = colors.secondaryTextColor
                )
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = colors.primaryTextColor,
                checkedTrackColor = colors.activeAccentColor.copy(alpha = 0.78f),
                uncheckedThumbColor = colors.secondaryTextColor,
                uncheckedTrackColor = colors.secondaryNavyColor
            )
        )
    }
}

@Composable
fun <T> MorphChipSelector(
    label: String,
    options: List<T>,
    selected: T,
    optionLabel: (T) -> String,
    theme: ThemeConfig,
    onSelect: (T) -> Unit
) {
    val colors = theme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            fontFamily = MorphFonts.PlusJakartaSans,
            fontSize = 12.sp,
            color = colors.secondaryTextColor
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            options.forEach { option ->
                val isSelected = option == selected
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isSelected) {
                        colors.activeAccentColor.copy(alpha = 0.22f)
                    } else {
                        colors.secondaryNavyColor.copy(alpha = 0.55f)
                    },
                    border = BorderStroke(
                        width = 0.75.dp,
                        color = if (isSelected) {
                            colors.activeAccentColor.copy(alpha = 0.75f)
                        } else {
                            colors.glassHighlightColor.copy(alpha = 0.14f)
                        }
                    ),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { onSelect(option) }
                ) {
                    Text(
                        text = optionLabel(option),
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                        fontSize = 11.sp,
                        color = if (isSelected) colors.activeAccentColor else colors.primaryTextColor.copy(alpha = 0.85f),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun MorphColorSwatchRow(
    label: String,
    selectedColorHex: Long,
    swatches: List<Long>,
    theme: ThemeConfig,
    onSelect: (Long) -> Unit
) {
    val colors = theme.colors
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = label,
            fontFamily = MorphFonts.PlusJakartaSans,
            fontSize = 12.sp,
            color = colors.secondaryTextColor
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            swatches.forEach { hex ->
                val isSelected = hex == selectedColorHex
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(Color(hex))
                        .border(
                            width = if (isSelected) 2.dp else 0.75.dp,
                            color = if (isSelected) colors.primaryTextColor else colors.glassHighlightColor.copy(alpha = 0.35f),
                            shape = CircleShape
                        )
                        .clickable { onSelect(hex) }
                )
            }
        }
    }
}
