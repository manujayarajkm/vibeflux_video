package com.manujayaraj.vibeflux.feature.video.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.manujayaraj.vibeflux.feature.video.ui.viewmodel.SubtitleTrackInfo
import com.manujayaraj.vibeflux.feature.video.ui.viewmodel.SubtitleType
import com.manujayaraj.vibeflux.ui.components.VibeBadge
import com.manujayaraj.vibeflux.ui.theme.*
import java.util.Locale

@Composable
fun SubtitleSelectorSheet(
    tracks: List<SubtitleTrackInfo>,
    currentOffset: Long,
    fontSizeSp: Float = 18f,
    textColorInt: Int = android.graphics.Color.WHITE,
    bgOpacity: Float = 0.6f,
    onDismiss: () -> Unit,
    onSelect: (SubtitleTrackInfo) -> Unit,
    onDisable: () -> Unit,
    onSearchOnline: () -> Unit,
    onLoadLocal: () -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onFontSizeChange: (Float) -> Unit = {},
    onTextColorChange: (Int) -> Unit = {},
    onBgOpacityChange: (Float) -> Unit = {}
) {
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(20.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianOutline)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Subtitles, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Subtitles",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        val activeCount = tracks.count { it.isSelected }
                        if (activeCount > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            VibeBadge(text = "ON", containerColor = AccentCyanDim, contentColor = AccentCyan)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onLoadLocal, modifier = Modifier.size(32.dp)) {
                            Icon(Icons.Rounded.FolderOpen, contentDescription = "Load Local", tint = AccentPurple, modifier = Modifier.size(18.dp))
                        }
                        Spacer(modifier = Modifier.width(4.dp))
                        Surface(
                            onClick = onSearchOnline,
                            shape = RoundedCornerShape(12.dp),
                            color = AccentCyan,
                            modifier = Modifier.height(28.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Rounded.Search, contentDescription = null, tint = Color.Black, modifier = Modifier.size(13.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Online", color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 11.sp)
                            }
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextTertiary, modifier = Modifier.size(18.dp))
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Compact Subtitle Sync Adjuster HUD
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianSurfaceVariant,
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Sync Timing", style = MaterialTheme.typography.labelSmall, color = AccentCyan)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = { onAdjustOffset(-50L) },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "-50ms", tint = TextPrimary, modifier = Modifier.size(14.dp))
                                }
                            }

                            Text(
                                text = "${if (currentOffset >= 0) "+" else ""}${currentOffset}ms",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            )

                            Surface(
                                onClick = { onAdjustOffset(50L) },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Rounded.Add, contentDescription = "+50ms", tint = TextPrimary, modifier = Modifier.size(14.dp))
                                }
                            }

                            if (currentOffset != 0L) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "RESET",
                                    fontSize = 10.sp,
                                    color = AccentPurple,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .clickable { onResetOffset() }
                                        .padding(4.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                HorizontalDivider(color = ObsidianOutline)

                Spacer(modifier = Modifier.height(10.dp))

                // Subtitle Style Section
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianSurfaceVariant,
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Subtitle Style", style = MaterialTheme.typography.labelMedium, color = ObsidianPrimary, fontWeight = FontWeight.SemiBold)
                            Text("${fontSizeSp.toInt()}sp • ${(bgOpacity * 100).toInt()}% bg", style = MaterialTheme.typography.labelSmall, color = ObsidianOnSurfaceVariant)
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Size", fontSize = 11.sp, color = ObsidianOnSurfaceVariant)
                            Slider(
                                value = fontSizeSp,
                                onValueChange = onFontSizeChange,
                                valueRange = 12f..32f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = ObsidianPrimary,
                                    activeTrackColor = ObsidianPrimary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                                )
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Bg", fontSize = 11.sp, color = ObsidianOnSurfaceVariant)
                            Slider(
                                value = bgOpacity,
                                onValueChange = onBgOpacityChange,
                                valueRange = 0f..1f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(
                                    thumbColor = ObsidianPrimary,
                                    activeTrackColor = ObsidianPrimary,
                                    inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                                )
                            )
                        }

                        val colorPresets = listOf(
                            "White" to android.graphics.Color.WHITE,
                            "Cyan" to android.graphics.Color.parseColor("#06B6D4"),
                            "Yellow" to android.graphics.Color.parseColor("#FACC15"),
                            "Green" to android.graphics.Color.parseColor("#4ADE80")
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            colorPresets.forEach { (label, colorInt) ->
                                val isColorSelected = textColorInt == colorInt
                                Surface(
                                    onClick = { onTextColorChange(colorInt) },
                                    shape = RoundedCornerShape(50),
                                    color = if (isColorSelected) ObsidianPrimaryContainer else ObsidianSurface,
                                    border = BorderStroke(1.dp, if (isColorSelected) ObsidianPrimary else ObsidianOutline),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 5.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = label,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(colorInt)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Compact Tracks List
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    // None / Off
                    item {
                        CompactSubtitleItem(
                            label = "Off / None",
                            subLabel = "Disable subtitles",
                            isSelected = tracks.none { it.isSelected },
                            icon = Icons.Rounded.SubtitlesOff,
                            onClick = onDisable
                        )
                    }

                    // External / Directory Tracks
                    val sidecar = tracks.filter { it.type == SubtitleType.SIDECAR || it.type == SubtitleType.MANUAL || it.type == SubtitleType.ONLINE }
                    if (sidecar.isNotEmpty()) {
                        item { CompactSectionTitle("Directory Subtitles") }
                        items(sidecar) { track ->
                            CompactSubtitleItem(
                                label = track.label,
                                subLabel = formatSubtitleSubLabel(track),
                                isSelected = track.isSelected,
                                icon = Icons.Rounded.Description,
                                onClick = { onSelect(track) }
                            )
                        }
                    }

                    // Embedded Tracks
                    val embedded = tracks.filter { it.type == SubtitleType.EMBEDDED }
                    if (embedded.isNotEmpty()) {
                        item { CompactSectionTitle("Internal Tracks") }
                        items(embedded) { track ->
                            CompactSubtitleItem(
                                label = track.label,
                                subLabel = formatSubtitleSubLabel(track),
                                isSelected = track.isSelected,
                                icon = Icons.Rounded.ClosedCaption,
                                onClick = { onSelect(track) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatSubtitleSubLabel(track: SubtitleTrackInfo): String {
    val lang = track.language?.let { tag ->
        Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH).ifBlank { tag }
    } ?: "Undetermined"
    val type = when (track.type) {
        SubtitleType.EMBEDDED -> "Embedded"
        SubtitleType.SIDECAR -> "File"
        SubtitleType.MANUAL -> "Loaded"
        SubtitleType.ONLINE -> "Online"
    }
    val mime = track.mimeType?.substringAfterLast("/")?.uppercase() ?: "SRT"
    return "$lang • $type • $mime"
}

@Composable
private fun CompactSectionTitle(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = TextTertiary,
        letterSpacing = 0.8.sp,
        fontSize = 9.sp,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)
    )
}

@Composable
private fun CompactSubtitleItem(
    label: String,
    subLabel: String,
    isSelected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (isSelected) ObsidianPrimaryContainer else ObsidianSurfaceVariant,
        border = BorderStroke(1.dp, if (isSelected) ObsidianPrimary else ObsidianOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (isSelected) AccentCyan else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSelected) TextPrimary else TextSecondary,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isSelected) AccentCyan else TextTertiary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (isSelected) {
                Spacer(modifier = Modifier.width(6.dp))
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = AccentCyan,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
