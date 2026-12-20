package com.example.ui.overlays

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.design.MorphFonts
import com.example.domain.models.AudioQuality
import com.example.domain.models.CacheUsageSummary
import com.example.domain.models.MusicProviderInfo
import com.example.domain.models.ProviderConnectionState
import com.example.domain.models.StreamingPreferences
import com.example.domain.models.SubsonicServerConfig
import com.example.domain.models.ThemeConfig
import com.example.domain.models.TrackSourceType

@Composable
fun MusicSourcesAndStreamingSection(
    theme: ThemeConfig,
    providers: List<MusicProviderInfo>,
    streamingPrefs: StreamingPreferences,
    subsonicConfig: SubsonicServerConfig,
    subsonicStatusMessage: String?,
    subsonicTesting: Boolean,
    cacheUsage: CacheUsageSummary,
    downloadedCount: Int = 0,
    downloadedBytes: Long = 0L,
    onToggleAudius: (Boolean) -> Unit,
    onToggleSubsonic: (Boolean) -> Unit,
    onTestAndSaveSubsonic: (serverUrl: String, username: String, password: String, displayName: String) -> Unit,
    onDisconnectSubsonic: () -> Unit,
    onSelectAudioQuality: (AudioQuality) -> Unit,
    onToggleWifiOnly: (Boolean) -> Unit,
    onToggleDiscoverySuggestions: (Boolean) -> Unit,
    onToggleRadio: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onClearSearchHistory: () -> Unit,
    onClearDownloads: () -> Unit = {}
) {
    val colors = theme.colors
    var showServerEditor by remember { mutableStateOf(false) }
    var serverUrl by remember(subsonicConfig.serverUrl) { mutableStateOf(subsonicConfig.serverUrl) }
    var username by remember(subsonicConfig.username) { mutableStateOf(subsonicConfig.username) }
    var displayName by remember(subsonicConfig.displayName) { mutableStateOf(subsonicConfig.displayName) }
    var password by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        MorphSettingsCard(
            title = "Music Sources",
            subtitle = "On device · Online catalog · Personal server",
            theme = theme
        ) {
            val audiusInfo = providers.firstOrNull { it.sourceType == TrackSourceType.ONLINE_AUDIUS }
            MorphToggleRow(
                label = "Online catalog (Audius)",
                description = audiusInfo?.statusDetail ?: "Independent & creator tracks — no sign-in needed",
                checked = streamingPrefs.audiusEnabled,
                theme = theme,
                onCheckedChange = onToggleAudius
            )
            if (!audiusInfo?.catalogNote.isNullOrBlank()) {
                Text(
                    text = audiusInfo?.catalogNote.orEmpty(),
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontSize = 11.sp,
                    color = colors.mutedTextColor,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )
            }

            val subInfo = providers.firstOrNull { it.sourceType == TrackSourceType.PERSONAL_SUBSONIC }
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.secondaryNavyColor.copy(alpha = 0.45f),
                border = BorderStroke(0.65.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable { showServerEditor = !showServerEditor }
                    .testTag("settings_personal_server_row")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Dns,
                        contentDescription = null,
                        tint = if (subInfo?.connectionState == ProviderConnectionState.ACTIVE) colors.activeAccentColor else colors.secondaryTextColor,
                        modifier = Modifier.size(19.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (subsonicConfig.isConfigured) subsonicConfig.displayName else "Personal music server",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = colors.primaryTextColor
                        )
                        Text(
                            text = subInfo?.statusDetail ?: "Subsonic / OpenSubsonic / Navidrome",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontSize = 11.sp,
                            color = colors.secondaryTextColor
                        )
                    }
                    Icon(
                        imageVector = when (subInfo?.connectionState) {
                            ProviderConnectionState.ACTIVE -> Icons.Rounded.CloudDone
                            ProviderConnectionState.ERROR -> Icons.Rounded.ErrorOutline
                            else -> Icons.Rounded.CloudOff
                        },
                        contentDescription = null,
                        tint = when (subInfo?.connectionState) {
                            ProviderConnectionState.ACTIVE -> colors.activeAccentColor
                            ProviderConnectionState.ERROR -> Color(0xFFFF7182)
                            else -> colors.mutedTextColor
                        },
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            if (subsonicConfig.isConfigured) {
                MorphToggleRow(
                    label = "Enable personal server",
                    description = "Include your server in search and streaming",
                    checked = streamingPrefs.subsonicEnabled,
                    theme = theme,
                    onCheckedChange = onToggleSubsonic
                )
            }

            if (showServerEditor) {
                val fieldColors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.activeAccentColor,
                    unfocusedBorderColor = colors.glassHighlightColor.copy(alpha = 0.22f),
                    focusedTextColor = colors.primaryTextColor,
                    unfocusedTextColor = colors.primaryTextColor,
                    focusedLabelColor = colors.activeAccentColor,
                    unfocusedLabelColor = colors.secondaryTextColor,
                    cursorColor = colors.activeAccentColor
                )
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("Label (optional)", fontSize = 12.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = serverUrl,
                        onValueChange = { serverUrl = it },
                        label = { Text("Server URL (https://…)", fontSize = 12.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("subsonic_url_input")
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Username", fontSize = 12.sp) },
                        singleLine = true,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("subsonic_user_input")
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text("Password", fontSize = 12.sp) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().testTag("subsonic_pass_input")
                    )
                    Text(
                        text = "Credentials are encrypted with Android Keystore and excluded from backups. Uses salted token auth.",
                        fontFamily = MorphFonts.PlusJakartaSans,
                        fontSize = 10.5.sp,
                        color = colors.mutedTextColor
                    )
                    if (!subsonicStatusMessage.isNullOrBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Icon(
                                imageVector = if (subsonicStatusMessage.startsWith("Connected")) Icons.Rounded.CheckCircle else Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = if (subsonicStatusMessage.startsWith("Connected")) colors.activeAccentColor else Color(0xFFFF7182),
                                modifier = Modifier.size(15.dp)
                            )
                            Text(
                                text = subsonicStatusMessage,
                                fontFamily = MorphFonts.PlusJakartaSans,
                                fontSize = 11.5.sp,
                                color = if (subsonicStatusMessage.startsWith("Connected")) colors.activeAccentColor else Color(0xFFFF7182)
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.activeAccentColor.copy(alpha = 0.22f),
                            border = BorderStroke(0.75.dp, colors.activeAccentColor.copy(alpha = 0.65f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = !subsonicTesting) {
                                    onTestAndSaveSubsonic(serverUrl, username, password, displayName)
                                }
                                .testTag("subsonic_connect_button")
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp)
                            ) {
                                if (subsonicTesting) {
                                    CircularProgressIndicator(
                                        color = colors.activeAccentColor,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(16.dp)
                                    )
                                } else {
                                    Text(
                                        text = "Test & Connect",
                                        fontFamily = MorphFonts.PlusJakartaSans,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 12.5.sp,
                                        color = colors.activeAccentColor
                                    )
                                }
                            }
                        }
                        if (subsonicConfig.isConfigured) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFFFF7182).copy(alpha = 0.12f),
                                border = BorderStroke(0.7.dp, Color(0xFFFF7182).copy(alpha = 0.30f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        password = ""
                                        onDisconnectSubsonic()
                                    }
                                    .testTag("subsonic_disconnect_button")
                            ) {
                                Row(
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = "Disconnect",
                                        fontFamily = MorphFonts.PlusJakartaSans,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 12.sp,
                                        color = Color(0xFFFF7182)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        MorphSettingsCard(
            title = "Streaming & Discovery",
            subtitle = "${streamingPrefs.audioQuality.label}${if (streamingPrefs.wifiOnlyStreaming) " · Wi-Fi only" else ""}",
            theme = theme
        ) {
            MorphChipSelector(
                label = "Streaming Quality",
                options = AudioQuality.entries,
                selected = streamingPrefs.audioQuality,
                optionLabel = { it.label },
                theme = theme,
                onSelect = onSelectAudioQuality
            )
            Text(
                text = streamingPrefs.audioQuality.subtitle,
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 11.sp,
                color = colors.mutedTextColor
            )
            MorphToggleRow(
                label = "Stream on Wi-Fi only",
                description = "Prevent online playback on metered mobile data",
                checked = streamingPrefs.wifiOnlyStreaming,
                theme = theme,
                onCheckedChange = onToggleWifiOnly
            )
            MorphToggleRow(
                label = "Show trending & suggestions",
                description = "Display discovery picks when search is empty",
                checked = streamingPrefs.showDiscoverySuggestions,
                theme = theme,
                onCheckedChange = onToggleDiscoverySuggestions
            )
            MorphToggleRow(
                label = "MORPH Radio autoplay",
                description = "Queue related tracks automatically when a queue ends",
                checked = streamingPrefs.radioEnabled,
                theme = theme,
                onCheckedChange = onToggleRadio
            )
        }

        MorphSettingsCard(
            title = "Storage & Privacy",
            subtitle = "${formatBytes(cacheUsage.totalBytes)} cached · ${cacheUsage.remoteTrackCount} saved online track refs",
            theme = theme
        ) {
            Text(
                text = "Artwork cache: ${formatBytes(cacheUsage.artworkCacheBytes)} · Track metadata: ${formatBytes(cacheUsage.metadataCacheBytes)}",
                fontFamily = MorphFonts.PlusJakartaSans,
                fontSize = 11.5.sp,
                color = colors.secondaryTextColor
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.secondaryNavyColor.copy(alpha = 0.52f),
                    border = BorderStroke(0.7.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onClearCache)
                        .testTag("settings_clear_cache")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = colors.secondaryTextColor, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear cache", fontFamily = MorphFonts.PlusJakartaSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = colors.primaryTextColor)
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.secondaryNavyColor.copy(alpha = 0.52f),
                    border = BorderStroke(0.7.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onClearSearchHistory)
                        .testTag("settings_clear_search_history")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = colors.secondaryTextColor, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Clear searches", fontFamily = MorphFonts.PlusJakartaSans, fontWeight = FontWeight.Medium, fontSize = 12.sp, color = colors.primaryTextColor)
                    }
                }
            }
            if (downloadedCount > 0) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Offline downloads: $downloadedCount song${if (downloadedCount == 1) "" else "s"} (${formatBytes(downloadedBytes)})",
                    fontFamily = MorphFonts.PlusJakartaSans,
                    fontSize = 11.5.sp,
                    color = colors.secondaryTextColor
                )
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.secondaryNavyColor.copy(alpha = 0.52f),
                    border = BorderStroke(0.7.dp, colors.glassHighlightColor.copy(alpha = 0.14f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onClearDownloads)
                        .testTag("settings_clear_downloads")
                ) {
                    Row(
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, null, tint = colors.activeAccentColor, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            "Remove all offline downloads",
                            fontFamily = MorphFonts.PlusJakartaSans,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.sp,
                            color = colors.activeAccentColor
                        )
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.0f KB", kb)
    val mb = kb / 1024.0
    return String.format("%.1f MB", mb)
}
