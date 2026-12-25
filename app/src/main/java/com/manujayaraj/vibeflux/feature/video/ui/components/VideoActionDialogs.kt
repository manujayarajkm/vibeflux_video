package com.manujayaraj.vibeflux.feature.video.ui.components

import android.media.MediaMetadataRetriever
import android.net.Uri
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.manujayaraj.vibeflux.feature.video.data.db.DetectedFolder
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.ui.components.VibeGlassCard
import com.manujayaraj.vibeflux.ui.theme.*
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun RenameVideoDialog(
    video: VideoFile,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember { 
        mutableStateOf(video.displayName.substringBeforeLast(".")) 
    }
    val extension = video.displayName.substringAfterLast(".", "")

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0D1519),
        shape = RoundedCornerShape(16.dp),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .background(Color(0xFF0D323A), RoundedCornerShape(8.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, tint = Color(0xFF06B6D4), modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
                Text("Rename Video", color = Color(0xFFF1F5F9), fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("File Name", color = Color(0xFF8598A4)) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color(0xFF06B6D4),
                        unfocusedBorderColor = Color(0xFF1E2C33),
                        focusedTextColor = Color(0xFFF1F5F9),
                        unfocusedTextColor = Color(0xFFF1F5F9)
                    )
                )
                if (extension.isNotEmpty()) {
                    Text(
                        text = "Extension: .$extension",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8598A4),
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val finalName = if (extension.isNotEmpty()) "$name.$extension" else name
                    onSave(finalName)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("SAVE", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", color = Color(0xFF8598A4))
            }
        }
    )
}

@Composable
fun MoveVideoFolderPicker(
    onDismiss: () -> Unit,
    onFolderSelect: (String) -> Unit
) {
    var currentDir by remember { mutableStateOf(android.os.Environment.getExternalStorageDirectory()) }
    val subDirs = remember(currentDir) {
        currentDir.listFiles { file -> file.isDirectory && !file.name.startsWith(".") }?.toList()?.sortedBy { it.name } ?: emptyList()
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            color = Color(0xFF0D1519),
            shape = RoundedCornerShape(16.dp),
            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E2C33))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                // Header & Breadcrumbs
                Text(
                    "Move to Folder",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                
                Text(
                    text = currentDir.absolutePath.replace(android.os.Environment.getExternalStorageDirectory().absolutePath, "Home"),
                    style = MaterialTheme.typography.labelSmall,
                    color = AccentCyan,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(vertical = 8.dp)
                )

                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.heightIn(max = 400.dp)
                ) {
                    // Create New Folder
                    item {
                        var showCreateDialog by remember { mutableStateOf(false) }
                        VibeGlassCard(
                            onClick = { showCreateDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.CreateNewFolder, contentDescription = null, tint = AccentCyan)
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Create New Folder", color = AccentCyan, fontWeight = FontWeight.Bold)
                            }
                        }

                        if (showCreateDialog) {
                            var newFolderName by remember { mutableStateOf("") }
                            Dialog(onDismissRequest = { showCreateDialog = false }) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = Color(0xFF0D1519),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF1E2C33)),
                                    shadowElevation = 16.dp
                                ) {
                                    Column(modifier = Modifier.padding(20.dp)) {
                                        Text(
                                            text = "New Folder",
                                            color = Color(0xFFF1F5F9),
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        OutlinedTextField(
                                            value = newFolderName,
                                            onValueChange = { newFolderName = it },
                                            label = { Text("Folder Name", color = Color(0xFF8598A4)) },
                                            singleLine = true,
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = Color(0xFF06B6D4),
                                                unfocusedBorderColor = Color(0xFF1E2C33),
                                                focusedTextColor = Color(0xFFF1F5F9),
                                                unfocusedTextColor = Color(0xFFF1F5F9),
                                                cursorColor = Color(0xFF06B6D4)
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        Spacer(modifier = Modifier.height(18.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.End
                                        ) {
                                            TextButton(onClick = { showCreateDialog = false }) {
                                                Text("CANCEL", color = Color(0xFF8598A4))
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Button(
                                                onClick = {
                                                    if (newFolderName.isNotBlank()) {
                                                        val newDir = File(currentDir, newFolderName)
                                                        if (!newDir.exists()) newDir.mkdirs()
                                                        currentDir = newDir
                                                    }
                                                    showCreateDialog = false
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF06B6D4)),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Text("CREATE", color = Color.Black, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Back Option
                    if (currentDir != android.os.Environment.getExternalStorageDirectory()) {
                        item {
                            VibeGlassCard(
                                onClick = { currentDir = currentDir.parentFile ?: currentDir },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = AccentPurple)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(".. (Go Back)", color = TextPrimary)
                                }
                            }
                        }
                    }

                    items(subDirs) { folder ->
                        VibeGlassCard(
                            onClick = { currentDir = folder },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Folder, contentDescription = null, tint = AccentCyan)
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text(
                                        text = folder.name,
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onDismiss) {
                        Text("CANCEL", color = TextSecondary)
                    }
                    Button(
                        onClick = { onFolderSelect(currentDir.absolutePath) },
                        colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("MOVE HERE", color = Color.Black, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun VideoInfoDialog(
    video: VideoFile,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var resolution by remember { mutableStateOf("Loading...") }
    var codec by remember { mutableStateOf("Loading...") }
    var framerate by remember { mutableStateOf("Loading...") }

    LaunchedEffect(video.uri) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, Uri.parse(video.uri))
            val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
            val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
            resolution = if (w != null && h != null) "${w}x${h}" else "Unknown"
            
            val mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)
            codec = mime?.substringAfter("/")?.uppercase() ?: "Unknown"
            
            val fr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
            framerate = if (fr != null) "${fr} fps" else "N/A"
        } catch (e: Exception) {
            resolution = "Error"
            codec = "Error"
        } finally {
            retriever.release()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF0D1519),
        shape = RoundedCornerShape(16.dp),
        title = {
            Text("File Information", color = Color(0xFFF1F5F9), fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                InfoRow("Name", video.displayName)
                InfoRow("Path", video.filePath)
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        InfoRow("Size", video.getFormattedSize())
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        InfoRow("Duration", formatDurationLong(video.durationMs))
                    }
                }
                Row(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.weight(1f)) {
                        InfoRow("Resolution", resolution)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        InfoRow("Codec", codec)
                    }
                }
                InfoRow("Added On", SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault()).format(Date(video.dateAddedMs)))
                InfoRow("Folder", video.folderName)
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                shape = RoundedCornerShape(12.dp)
            ) {
                Text("CLOSE", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    )
}

@Composable
private fun InfoRow(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = AccentCyan)
        Text(text = value, style = MaterialTheme.typography.bodySmall, color = TextPrimary)
    }
}

private fun formatDurationLong(ms: Long): String {
    val seconds = (ms / 1000) % 60
    val minutes = (ms / (1000 * 60)) % 60
    val hours = ms / (1000 * 60 * 60)
    return String.format(Locale.getDefault(), "%02d:%02d:%02d", hours, minutes, seconds)
}
