package com.example.ui.overlays

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.domain.models.ThemeConfig

@Composable
fun ThemePresetSelector(
    themes: List<ThemeConfig>,
    activeTheme: ThemeConfig,
    onSelectTheme: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = "THEME PRESETS",
            fontFamily = MorphFonts.SpaceGrotesk,
            fontSize = 10.sp,
            letterSpacing = 1.4.sp,
            color = activeTheme.colors.mutedTextColor
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
        ) {
            themes.forEach { preset ->
                val selected = preset.id == activeTheme.id
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = Color(preset.colors.midnightNavy),
                    border = BorderStroke(
                        width = if (selected) 1.4.dp else 0.75.dp,
                        color = if (selected) {
                            activeTheme.colors.activeAccentColor
                        } else {
                            Color(preset.colors.glassHighlight).copy(alpha = 0.25f)
                        }
                    ),
                    modifier = Modifier
                        .width(106.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .clickable { onSelectTheme(preset.id) }
                        .testTag("theme_preset_${preset.id}")
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    Brush.linearGradient(
                                        listOf(
                                            Color(preset.colors.deepBackground),
                                            Color(preset.colors.ambientBlue),
                                            Color(preset.colors.activeAccent).copy(alpha = 0.65f)
                                        )
                                    )
                                )
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.colors.glassHighlight))
                                )
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(Color(preset.colors.activeAccent))
                                )
                            }
                        }
                        Text(
                            text = preset.name,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 11.sp,
                            color = Color(preset.colors.primaryText),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ThemeManagementSection(
    activeTheme: ThemeConfig,
    themes: List<ThemeConfig>,
    importExportStatus: String?,
    onSaveAsCustom: (String) -> Unit,
    onRenameTheme: (String, String) -> Unit,
    onDuplicateTheme: (String) -> Unit,
    onDeleteTheme: (String) -> Unit,
    onExportTheme: () -> Unit,
    onImportTheme: () -> Unit,
    onRestoreFactoryPresets: () -> Unit
) {
    val colors = activeTheme.colors
    var showCreateDialog by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<ThemeConfig?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ActionPill(
                label = "Save Copy",
                icon = Icons.Rounded.Add,
                theme = activeTheme,
                onClick = { showCreateDialog = true },
                modifier = Modifier.weight(1f)
            )
            ActionPill(
                label = "Duplicate",
                icon = Icons.Rounded.ContentCopy,
                theme = activeTheme,
                onClick = { onDuplicateTheme(activeTheme.id) },
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            ActionPill(
                label = "Export JSON",
                icon = Icons.Rounded.Upload,
                theme = activeTheme,
                onClick = onExportTheme,
                modifier = Modifier.weight(1f)
            )
            ActionPill(
                label = "Import JSON",
                icon = Icons.Rounded.Download,
                theme = activeTheme,
                onClick = onImportTheme,
                modifier = Modifier.weight(1f)
            )
        }

        val customList = themes.filter { !it.isBuiltIn }
        if (customList.isNotEmpty()) {
            Text(
                text = "CUSTOM THEMES",
                fontFamily = MorphFonts.SpaceGrotesk,
                fontSize = 10.sp,
                letterSpacing = 1.4.sp,
                color = colors.mutedTextColor,
                modifier = Modifier.padding(top = 4.dp)
            )
            customList.forEach { custom ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.secondaryNavyColor.copy(alpha = 0.45f),
                    border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(custom.colors.activeAccent))
                                .border(0.75.dp, colors.primaryTextColor.copy(alpha = 0.4f), CircleShape)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = custom.name,
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 13.sp,
                            color = colors.primaryTextColor,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        IconButton(onClick = { renameTarget = custom }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Rename ${custom.name}",
                                tint = colors.secondaryTextColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        IconButton(onClick = { onDeleteTheme(custom.id) }, modifier = Modifier.size(34.dp)) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete ${custom.name}",
                                tint = colors.secondaryTextColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }

        ActionPill(
            label = "Restore Factory Presets",
            icon = Icons.Rounded.Restore,
            theme = activeTheme,
            onClick = onRestoreFactoryPresets,
            modifier = Modifier.fillMaxWidth()
        )

        if (!importExportStatus.isNullOrBlank()) {
            Text(
                text = importExportStatus,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 11.sp,
                color = colors.activeAccentColor
            )
        }
    }

    if (showCreateDialog) {
        var nameInput by remember { mutableStateOf("${activeTheme.name} Custom") }
        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            containerColor = colors.midnightNavyColor,
            titleContentColor = colors.primaryTextColor,
            textContentColor = colors.secondaryTextColor,
            title = { Text("Save Custom Theme") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    label = { Text("Theme name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSaveAsCustom(nameInput)
                    showCreateDialog = false
                }) {
                    Text("Save", color = colors.activeAccentColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreateDialog = false }) {
                    Text("Cancel", color = colors.secondaryTextColor)
                }
            }
        )
    }

    renameTarget?.let { target ->
        var nameInput by remember(target.id) { mutableStateOf(target.name) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            containerColor = colors.midnightNavyColor,
            titleContentColor = colors.primaryTextColor,
            textContentColor = colors.secondaryTextColor,
            title = { Text("Rename Theme") },
            text = {
                OutlinedTextField(
                    value = nameInput,
                    onValueChange = { nameInput = it },
                    singleLine = true,
                    label = { Text("Theme name") }
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRenameTheme(target.id, nameInput)
                    renameTarget = null
                }) {
                    Text("Rename", color = colors.activeAccentColor)
                }
            },
            dismissButton = {
                TextButton(onClick = { renameTarget = null }) {
                    Text("Cancel", color = colors.secondaryTextColor)
                }
            }
        )
    }
}

@Composable
private fun ActionPill(
    label: String,
    icon: ImageVector,
    theme: ThemeConfig,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = theme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.secondaryNavyColor.copy(alpha = 0.55f),
        border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = 0.16f)),
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = colors.activeAccentColor,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                color = colors.primaryTextColor,
                maxLines = 1
            )
        }
    }
}
