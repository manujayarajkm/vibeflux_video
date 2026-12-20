package com.manujayaraj.vibeflux.feature.video.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.ImageRequest
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.ui.components.VibeGlassCard
import com.manujayaraj.vibeflux.ui.theme.*
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoContextMenuSheet(
    video: VideoFile,
    onDismiss: () -> Unit,
    onRename: () -> Unit,
    onShare: () -> Unit,
    onCopy: () -> Unit,
    onMove: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onInfo: () -> Unit,
    onDelete: () -> Unit,
    onSelectMultiple: () -> Unit
) {
    val sheetSurface = Color(0xFF0D1519)
    val sheetBorder = Color(0xFF1E2C33)
    val mutedRed = Color(0xFFEF4444)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = sheetSurface,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = sheetBorder,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                )
                .padding(horizontal = 16.dp)
        ) {
            // Header: Thumbnail + Info
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 120.dp, height = 68.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BgCanvas)
                ) {
                    AsyncImage(
                        model = ImageRequest.Builder(LocalContext.current)
                            .data(video.uri)
                            .decoderFactory(VideoFrameDecoder.Factory())
                            .crossfade(true)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.displayName,
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${formatDuration(video.durationMs)} • ${video.getFormattedSize()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }
            }

            HorizontalDivider(color = sheetBorder, thickness = 1.dp)
            Spacer(modifier = Modifier.height(12.dp))

            // Action Items
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                item {
                    ContextActionItem(
                        icon = Icons.Rounded.Edit,
                        label = "Rename",
                        onClick = { onDismiss(); onRename() }
                    )
                }
                item {
                    ContextActionItem(
                        icon = Icons.Rounded.Share,
                        label = "Share",
                        onClick = { onDismiss(); onShare() }
                    )
                }
                item {
                    ContextActionItem(
                        icon = Icons.Rounded.ContentCopy,
                        label = "Copy",
                        onClick = { onDismiss(); onCopy() }
                    )
                }
                item {
                    ContextActionItem(
                        icon = Icons.Rounded.DriveFileMove,
                        label = "Move",
                        onClick = { onDismiss(); onMove() }
                    )
                }
                item {
                    ContextActionItem(
                        icon = Icons.Rounded.PlaylistAdd,
                        label = "Add to Playlist",
                        onClick = { onDismiss(); onAddToPlaylist() }
                    )
                }
                item {
                    ContextActionItem(
                        icon = Icons.Rounded.Info,
                        label = "Info",
                        onClick = { onDismiss(); onInfo() }
                    )
                }
                item {
                    ContextActionItem(
                        icon = Icons.Rounded.Delete,
                        label = "Delete",
                        labelColor = mutedRed,
                        iconColor = mutedRed,
                        onClick = { onDismiss(); onDelete() }
                    )
                }
                item {
                    ContextActionItem(
                        icon = Icons.Rounded.CheckCircleOutline,
                        label = "Select Multiple",
                        labelColor = TextSecondary,
                        iconColor = TextSecondary,
                        onClick = { onDismiss(); onSelectMultiple() }
                    )
                }
            }
        }
    }
}

@Composable
fun ContextActionItem(
    icon: ImageVector,
    label: String,
    labelColor: Color = TextPrimary,
    iconColor: Color = AccentCyan,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF151D22),
        border = BorderStroke(1.dp, Color(0xFF1E2C33)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = iconColor,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = labelColor,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val hours = TimeUnit.MILLISECONDS.toHours(durationMs)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs) % 60
    val seconds = TimeUnit.MILLISECONDS.toSeconds(durationMs) % 60
    return if (hours > 0) {
        String.format("%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format("%02d:%02d", minutes, seconds)
    }
}
