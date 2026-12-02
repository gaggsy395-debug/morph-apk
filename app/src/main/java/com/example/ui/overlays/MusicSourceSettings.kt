package com.example.ui.overlays

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.domain.models.MusicSourceState
import com.example.domain.models.ThemeConfig

@Composable
fun MusicSourceSettings(
    sourceState: MusicSourceState,
    theme: ThemeConfig,
    onChooseFolder: () -> Unit,
    onRescan: () -> Unit,
    onToggleSubfolders: (Boolean) -> Unit
) {
    val colors = theme.colors

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.secondaryNavyColor.copy(alpha = 0.52f),
            border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(12.dp)
            ) {
                Text(
                    text = "ACTIVE FOLDER",
                    fontFamily = MorphFonts.SpaceGrotesk,
                    fontSize = 10.sp,
                    letterSpacing = 1.4.sp,
                    color = colors.mutedTextColor
                )
                Text(
                    text = sourceState.folderDisplayName ?: "No folder selected",
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                    color = colors.primaryTextColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (sourceState.isScanning) {
                        if (sourceState.scanProgressTotal > 0) {
                            "Scanning ${sourceState.scanProgressCurrent} of ${sourceState.scanProgressTotal} tracks..."
                        } else {
                            "Scanning directory..."
                        }
                    } else {
                        "${sourceState.songCount} local tracks indexed"
                    },
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontSize = 12.sp,
                    color = if (sourceState.permissionRevoked) colors.activeAccentColor else colors.secondaryTextColor
                )
                if (!sourceState.errorMessage.isNullOrBlank()) {
                    Text(
                        text = sourceState.errorMessage,
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 11.sp,
                        color = colors.activeAccentColor
                    )
                }
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = colors.activeAccentColor.copy(alpha = 0.18f),
                border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.55f)),
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .clickable(enabled = !sourceState.isScanning, onClick = onChooseFolder)
                    .testTag("settings_choose_folder_button")
            ) {
                Row(
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = null,
                        tint = colors.activeAccentColor,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (sourceState.folderUri == null) "Choose Folder" else "Change Folder",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontWeight = FontWeight.Medium,
                        fontSize = 12.sp,
                        color = colors.activeAccentColor
                    )
                }
            }

            if (sourceState.folderUri != null) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = colors.secondaryNavyColor.copy(alpha = 0.65f),
                    border = BorderStroke(0.75.dp, colors.glassHighlightColor.copy(alpha = 0.2f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable(enabled = !sourceState.isScanning, onClick = onRescan)
                        .testTag("settings_rescan_button")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        if (sourceState.isScanning) {
                            CircularProgressIndicator(
                                color = colors.activeAccentColor,
                                strokeWidth = 1.5.dp,
                                modifier = Modifier.size(15.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Rescan folder",
                                tint = colors.primaryTextColor,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Rescan",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = colors.primaryTextColor
                        )
                    }
                }
            }
        }

        MorphToggleRow(
            label = "Include subfolders",
            description = "Recursively scan nested folders inside the selected directory",
            checked = sourceState.includeSubfolders,
            theme = theme,
            onCheckedChange = onToggleSubfolders
        )
    }
}
