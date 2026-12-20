package com.manujayaraj.vibeflux.feature.video.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.manujayaraj.vibeflux.feature.video.data.db.DetectedFolder
import com.manujayaraj.vibeflux.ui.components.VibeGlassCard
import com.manujayaraj.vibeflux.ui.components.VibeTopBar
import com.manujayaraj.vibeflux.ui.theme.*
import com.manujayaraj.vibeflux.feature.video.ui.viewmodel.VideoViewModel
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoScannerSettingsScreen(
    onBackClick: () -> Unit,
    onAboutClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: VideoViewModel = viewModel()
) {
    val excludedFolders by viewModel.excludedFolderPaths.collectAsState()
    val detectedFolders by viewModel.detectedFolders.collectAsState()
    val scanHidden by viewModel.scanHiddenAndNoMedia.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val seekSeconds by viewModel.doubleTapSeekSeconds.collectAsState()

    var showExcludeDialog by remember { mutableStateOf(false) }

    ObsidianBackground {
        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF040A0E).copy(alpha = 0.92f))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBackClick, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFFF1F5F9)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Scanner Settings",
                            color = Color(0xFFF1F5F9),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = onAboutClick, modifier = Modifier.size(36.dp)) {
                            Icon(
                                Icons.Rounded.Info,
                                contentDescription = "About",
                                tint = Color(0xFF06B6D4)
                            )
                        }
                    }
                    HorizontalDivider(color = Color(0xFF1E2C33), thickness = 1.dp)
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item {
                    SectionHeader("Media Scanner")
                }

                // Hidden Folders Toggle
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0D1519),
                        border = BorderStroke(1.dp, Color(0xFF1E2C33)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Scan hidden & .nomedia", style = MaterialTheme.typography.bodyLarge, color = Color(0xFFF1F5F9), fontWeight = FontWeight.SemiBold)
                                Text("Find videos in hidden directories", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8598A4))
                            }
                            Switch(
                                checked = scanHidden,
                                onCheckedChange = { viewModel.setScanHidden(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF06B6D4),
                                    uncheckedThumbColor = Color(0xFF8598A4),
                                    uncheckedTrackColor = Color(0xFF151D22),
                                    uncheckedBorderColor = Color(0xFF243038)
                                )
                            )
                        }
                    }
                }

                // Excluded Folders Section
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0D1519),
                        border = BorderStroke(1.dp, Color(0xFF1E2C33)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column {
                                    Text("Excluded Folders", style = MaterialTheme.typography.bodyLarge, color = Color(0xFFF1F5F9), fontWeight = FontWeight.SemiBold)
                                    Text("Paths to ignore during scan", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8598A4))
                                }
                                IconButton(onClick = { showExcludeDialog = true }) {
                                    Icon(Icons.Rounded.Block, contentDescription = "Exclude Folder", tint = AccentRed)
                                }
                            }

                            if (showExcludeDialog) {
                                FolderExclusionDialog(
                                    allFolders = detectedFolders,
                                    excludedPaths = excludedFolders,
                                    onDismiss = { showExcludeDialog = false },
                                    onToggleFolder = { path, isExcluded ->
                                        if (isExcluded) {
                                            viewModel.excludeFolderPath(path)
                                        } else {
                                            viewModel.removeExcludedPath(path)
                                        }
                                    }
                                )
                            }

                            if (excludedFolders.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                excludedFolders.forEach { path ->
                                    FolderChip(
                                        path = path,
                                        icon = Icons.Rounded.FolderOff,
                                        tint = Color(0xFF151D22),
                                        onRemove = { viewModel.removeExcludedPath(path) }
                                    )
                                }
                            } else {
                                Text(
                                    "No folders excluded",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF8598A4),
                                    modifier = Modifier.padding(top = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Rescan Button
                item {
                    Surface(
                        onClick = { if (!isScanning) viewModel.rescanStorage() },
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0D323A),
                        border = BorderStroke(1.dp, Color(0xFF06B6D4)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            if (isScanning) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(22.dp),
                                    color = Color(0xFF06B6D4),
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Text(
                                    "Rescan Storage Now",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color(0xFFF1F5F9),
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                item {
                    SectionHeader("Playback")
                }

                // Double Tap Seek
                item {
                    var showSeekDialog by remember { mutableStateOf(false) }

                    Surface(
                        onClick = { showSeekDialog = true },
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFF0D1519),
                        border = BorderStroke(1.dp, Color(0xFF1E2C33)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Double-tap Seek Duration", style = MaterialTheme.typography.bodyLarge, color = Color(0xFFF1F5F9), fontWeight = FontWeight.SemiBold)
                                Text("Current: ${seekSeconds}s", style = MaterialTheme.typography.bodySmall, color = Color(0xFF8598A4))
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color(0xFF151D22),
                                border = BorderStroke(1.dp, Color(0xFF243038))
                            ) {
                                Text(
                                    "${seekSeconds}s",
                                    color = Color(0xFF06B6D4),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                )
                            }
                        }
                    }

                    if (showSeekDialog) {
                        SeekDurationDialog(
                            currentValue = seekSeconds,
                            onDismiss = { showSeekDialog = false },
                            onSelect = {
                                viewModel.setDoubleTapSeek(it)
                                showSeekDialog = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = AccentCyan,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.sp
    )
}

@Composable
fun FolderChip(
    path: String,
    icon: ImageVector = Icons.Rounded.Folder,
    tint: androidx.compose.ui.graphics.Color = BgCanvas.copy(alpha = 0.5f),
    onRemove: () -> Unit
) {
    val folderName = File(path).name.ifBlank { "Internal Storage" }
    
    Surface(
        modifier = Modifier.padding(vertical = 4.dp),
        color = tint,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFF243038))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon, 
                contentDescription = null, 
                modifier = Modifier.size(16.dp), 
                tint = TextSecondary
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = folderName,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onRemove, modifier = Modifier.size(24.dp)) {
                Icon(
                    Icons.Rounded.Close, 
                    contentDescription = "Remove", 
                    tint = TextTertiary, 
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun FolderExclusionDialog(
    allFolders: List<DetectedFolder>,
    excludedPaths: Set<String>,
    onDismiss: () -> Unit,
    onToggleFolder: (String, Boolean) -> Unit
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .heightIn(max = 480.dp)
                .fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0D1519),
            border = BorderStroke(1.dp, Color(0xFF1E2C33))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.FolderOff, contentDescription = null, tint = AccentRed, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Exclude Folders",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextTertiary, modifier = Modifier.size(18.dp))
                    }
                }

                Text(
                    "Select folders to hide from your library.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                if (allFolders.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No folders detected yet", color = TextTertiary, style = MaterialTheme.typography.bodyMedium)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(allFolders) { folder ->
                            val isExcluded = excludedPaths.contains(folder.folderPath)
                            Surface(
                                onClick = { onToggleFolder(folder.folderPath, !isExcluded) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (isExcluded) AccentRed.copy(alpha = 0.12f) else GlassCardBg,
                                border = androidx.compose.foundation.BorderStroke(
                                    1.dp,
                                    if (isExcluded) AccentRed.copy(alpha = 0.4f) else GlassStroke.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = isExcluded,
                                        onCheckedChange = { onToggleFolder(folder.folderPath, it) },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = AccentRed,
                                            uncheckedColor = GlassStroke,
                                            checkmarkColor = Color.Black
                                        ),
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = folder.folderName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = if (isExcluded) TextSecondary else TextPrimary,
                                            fontWeight = if (isExcluded) FontWeight.Normal else FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = folder.folderPath,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextTertiary,
                                            fontSize = 10.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(40.dp)
                ) {
                    Text("Done", color = Color.Black, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun SeekDurationDialog(
    currentValue: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val durations = listOf(5, 10, 15, 30, 60)
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .heightIn(max = 440.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color(0xFF0D1519),
            border = BorderStroke(1.dp, Color(0xFF1E2C33))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.FastForward, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Seek Duration",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextTertiary, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(durations) { seconds ->
                        val isSelected = currentValue == seconds
                        Surface(
                            onClick = { onSelect(seconds) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) AccentCyanDim.copy(alpha = 0.25f) else GlassCardBg,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSelected) AccentCyan.copy(alpha = 0.6f) else GlassStroke.copy(alpha = 0.4f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Rounded.AvTimer,
                                        contentDescription = null,
                                        tint = if (isSelected) AccentCyan else TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "$seconds seconds",
                                        color = if (isSelected) TextPrimary else TextSecondary,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                                if (isSelected) {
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
                }
            }
        }
    }
}
