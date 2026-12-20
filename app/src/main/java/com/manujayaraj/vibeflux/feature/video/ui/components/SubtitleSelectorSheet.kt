package com.manujayaraj.vibeflux.feature.video.ui.components

import android.content.res.Configuration
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.manujayaraj.vibeflux.feature.video.ui.viewmodel.SubtitleTrackInfo
import com.manujayaraj.vibeflux.feature.video.ui.viewmodel.SubtitleType
import com.manujayaraj.vibeflux.ui.components.VibeBadge
import com.manujayaraj.vibeflux.ui.theme.*
import java.util.Locale

private enum class SubtitleSheetTab(val title: String) {
    TRACKS("Tracks"),
    FOLDER("Folder"),
    ONLINE("Online")
}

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
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    var selectedTab by remember { mutableStateOf(SubtitleSheetTab.TRACKS) }
    var showStylePanel by remember { mutableStateOf(false) }
    var onlineQuery by remember { mutableStateOf("") }
    var onlineLang by remember { mutableStateOf("en") }
    var langMenuExpanded by remember { mutableStateOf(false) }

    val embeddedTracks = remember(tracks) {
        tracks.filter { it.type == SubtitleType.EMBEDDED }
    }
    val folderTracks = remember(tracks) {
        tracks.filter { it.type == SubtitleType.SIDECAR || it.type == SubtitleType.MANUAL }
    }
    val onlineTracks = remember(tracks) {
        tracks.filter { it.type == SubtitleType.ONLINE }
    }
    val isSubtitlesOff = remember(tracks) { tracks.none { it.isSelected } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) { onDismiss() }
        ) {
            Surface(
                modifier = Modifier
                    .align(if (isLandscape) Alignment.Center else Alignment.BottomCenter)
                    .then(
                        if (isLandscape) {
                            Modifier.widthIn(max = 680.dp).fillMaxHeight(0.92f)
                        } else {
                            Modifier.fillMaxWidth().fillMaxHeight(0.88f)
                        }
                    )
                    .imePadding()
                    .navigationBarsPadding()
                    .clickable(
                        indication = null,
                        interactionSource = remember { MutableInteractionSource() }
                    ) {},
                shape = if (isLandscape) {
                    RoundedCornerShape(20.dp)
                } else {
                    RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                },
                color = Color(0xFF0D1519),
                border = BorderStroke(1.dp, Color(0xFF1E2C33))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
            // Slim Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Subtitles,
                        contentDescription = null,
                        tint = AccentCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        "Subtitles",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                    if (!isSubtitlesOff) {
                        Spacer(modifier = Modifier.width(6.dp))
                        VibeBadge(text = "ON", containerColor = AccentCyanDim, contentColor = AccentCyan)
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Load Local pill
                    Surface(
                        onClick = onLoadLocal,
                        shape = RoundedCornerShape(50),
                        color = ObsidianSurfaceVariant,
                        border = BorderStroke(1.dp, ObsidianOutline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.FolderOpen,
                                contentDescription = "Load Local",
                                tint = AccentPurple,
                                modifier = Modifier.size(14.dp)
                            )
                            Text("Local", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }

                    // Style & Sync toggle pill
                    Surface(
                        onClick = { showStylePanel = !showStylePanel },
                        shape = RoundedCornerShape(50),
                        color = if (showStylePanel) ObsidianPrimaryContainer else ObsidianSurfaceVariant,
                        border = BorderStroke(1.dp, if (showStylePanel) ObsidianPrimary else ObsidianOutline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Tune,
                                contentDescription = "Style & Sync",
                                tint = if (showStylePanel) AccentCyan else TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                "Style",
                                color = if (showStylePanel) AccentCyan else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    // Off (disable subtitles) pill
                    Surface(
                        onClick = onDisable,
                        shape = RoundedCornerShape(50),
                        color = if (isSubtitlesOff) ObsidianPrimaryContainer else ObsidianSurfaceVariant,
                        border = BorderStroke(1.dp, if (isSubtitlesOff) ObsidianPrimary else ObsidianOutline)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                Icons.Rounded.SubtitlesOff,
                                contentDescription = "Off",
                                tint = if (isSubtitlesOff) AccentCyan else TextSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                "Off",
                                color = if (isSubtitlesOff) AccentCyan else TextPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = TextTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Single-row Segmented Tab Strip (Tracks | Folder | Online)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = ObsidianSurfaceVariant,
                border = BorderStroke(1.dp, ObsidianOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SubtitleSheetTab.entries.forEach { tab ->
                        val isTabSelected = selectedTab == tab
                        val count = when (tab) {
                            SubtitleSheetTab.TRACKS -> embeddedTracks.size
                            SubtitleSheetTab.FOLDER -> folderTracks.size
                            SubtitleSheetTab.ONLINE -> onlineTracks.size
                        }
                        Surface(
                            onClick = { selectedTab = tab },
                            shape = RoundedCornerShape(9.dp),
                            color = if (isTabSelected) ObsidianPrimaryContainer else Color.Transparent,
                            border = if (isTabSelected) BorderStroke(1.dp, ObsidianPrimary) else null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 7.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = if (count > 0) "${tab.title} ($count)" else tab.title,
                                    color = if (isTabSelected) Color.White else ObsidianOnSurfaceVariant,
                                    fontSize = 12.sp,
                                    fontWeight = if (isTabSelected) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                }
            }

            // Slim 44.dp Online Search Bar (Online tab only)
            if (selectedTab == SubtitleSheetTab.ONLINE) {
                Spacer(modifier = Modifier.height(8.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ObsidianSurfaceVariant,
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(44.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Search,
                            contentDescription = null,
                            tint = AccentCyan,
                            modifier = Modifier.size(18.dp)
                        )
                        BasicTextField(
                            value = onlineQuery,
                            onValueChange = { onlineQuery = it },
                            singleLine = true,
                            textStyle = TextStyle(color = TextPrimary, fontSize = 13.sp),
                            cursorBrush = SolidColor(AccentCyan),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                            keyboardActions = KeyboardActions(onSearch = { onSearchOnline() }),
                            decorationBox = { innerTextField ->
                                Box(contentAlignment = Alignment.CenterStart) {
                                    if (onlineQuery.isEmpty()) {
                                        Text(
                                            "Search online subtitles...",
                                            color = TextTertiary,
                                            fontSize = 13.sp
                                        )
                                    }
                                    innerTextField()
                                }
                            },
                            modifier = Modifier.weight(1f)
                        )
                        Box {
                            Surface(
                                onClick = { langMenuExpanded = true },
                                shape = RoundedCornerShape(50),
                                color = ObsidianSurface,
                                border = BorderStroke(1.dp, ObsidianOutline)
                            ) {
                                Text(
                                    text = onlineLang.uppercase(),
                                    color = AccentCyan,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = langMenuExpanded,
                                onDismissRequest = { langMenuExpanded = false },
                                containerColor = ObsidianSurface
                            ) {
                                listOf("en", "es", "fr", "hi", "de", "all").forEach { code ->
                                    DropdownMenuItem(
                                        text = { Text(code.uppercase(), color = TextPrimary) },
                                        onClick = {
                                            onlineLang = code
                                            langMenuExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = onSearchOnline,
                            shape = RoundedCornerShape(8.dp),
                            color = AccentCyan
                        ) {
                            Text(
                                text = "Search",
                                color = Color.Black,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (showStylePanel) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianSurfaceVariant,
                        border = BorderStroke(1.dp, ObsidianOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                            // Sync Timing Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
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

                            HorizontalDivider(color = ObsidianOutline, modifier = Modifier.padding(vertical = 8.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Subtitle Style", style = MaterialTheme.typography.labelMedium, color = ObsidianPrimary, fontWeight = FontWeight.SemiBold)
                                Text("${fontSizeSp.toInt()}sp • ${(bgOpacity * 100).toInt()}% bg", style = MaterialTheme.typography.labelSmall, color = ObsidianOnSurfaceVariant)
                            }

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
                }
            } else {
                val displayedTracks = when (selectedTab) {
                    SubtitleSheetTab.TRACKS -> embeddedTracks
                    SubtitleSheetTab.FOLDER -> folderTracks
                    SubtitleSheetTab.ONLINE -> onlineTracks
                }

                // Subtitle Files List (takes all remaining vertical height)
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    if (displayedTracks.isEmpty()) {
                        item(key = "empty_${selectedTab.name}") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 32.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = when (selectedTab) {
                                        SubtitleSheetTab.TRACKS -> "No embedded subtitle tracks in this video."
                                        SubtitleSheetTab.FOLDER -> "No local or folder subtitle files loaded."
                                        SubtitleSheetTab.ONLINE -> "Tap Search above to browse online subtitles."
                                    },
                                    color = ObsidianOnSurfaceVariant,
                                    fontSize = 13.sp
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = displayedTracks,
                            key = { index, track ->
                                "${track.type.name}_${track.groupIndex}_${track.trackIndex}_${track.uri}_${track.label}_$index"
                            }
                        ) { _, track ->
                            CompactSubtitleItem(
                                label = track.label,
                                languageLabel = formatSubtitleLanguage(track),
                                sourceLabel = formatSubtitleSourceAndFormat(track),
                                isSelected = track.isSelected,
                                icon = if (track.type == SubtitleType.EMBEDDED) {
                                    Icons.Rounded.ClosedCaption
                                } else {
                                    Icons.Rounded.Description
                                },
                                onClick = { onSelect(track) }
                            )
                        }
                    }
                }
            }
        }
            }
        }
    }
}

private fun formatSubtitleLanguage(track: SubtitleTrackInfo): String {
    return track.language?.let { tag ->
        Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH).ifBlank { tag }
    } ?: "Undetermined"
}

private fun formatSubtitleSourceAndFormat(track: SubtitleTrackInfo): String {
    val type = when (track.type) {
        SubtitleType.EMBEDDED -> "Embedded"
        SubtitleType.SIDECAR -> "File"
        SubtitleType.MANUAL -> "Loaded"
        SubtitleType.ONLINE -> "Online"
    }
    val mime = track.mimeType?.substringAfterLast("/")?.uppercase() ?: "SRT"
    return "$type • $mime"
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
    languageLabel: String?,
    sourceLabel: String,
    isSelected: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = if (isSelected) ObsidianPrimaryContainer else ObsidianSurfaceVariant,
        border = BorderStroke(1.dp, if (isSelected) ObsidianPrimary else ObsidianOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (isSelected) AccentCyan else TextSecondary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (isSelected) TextPrimary else TextSecondary,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (!languageLabel.isNullOrBlank()) {
                        VibeBadge(
                            text = languageLabel,
                            containerColor = AccentCyanDim,
                            contentColor = AccentCyan
                        )
                    }
                    VibeBadge(
                        text = sourceLabel,
                        containerColor = ObsidianSurface,
                        contentColor = ObsidianOnSurfaceVariant
                    )
                }
            }
            if (isSelected) {
                Spacer(modifier = Modifier.width(8.dp))
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = AccentCyan,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
