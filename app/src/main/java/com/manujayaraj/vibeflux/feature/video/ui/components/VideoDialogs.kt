package com.manujayaraj.vibeflux.feature.video.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.ui.theme.*
import java.util.*
import java.util.concurrent.TimeUnit

@Composable
fun ResumePlaybackDialog(
    video: VideoFile,
    onDismiss: () -> Unit,
    onResume: () -> Unit,
    onStartOver: () -> Unit
) {
    // Design Tokens
    val obsidianSurface = Color(0xFF0D1519)
    val obsidianOutline = Color(0xFF1E2C33)
    val secondaryBg = Color(0xFF151D22)
    val secondaryBorder = Color(0xFF243038)
    val accentCyan = Color(0xFF06B6D4)
    val accentCyanDim = Color(0xFF0D323A)
    val textPrimary = Color(0xFFF1F5F9)
    val textSecondary = Color(0xFF8598A4)

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = obsidianSurface,
            border = androidx.compose.foundation.BorderStroke(1.dp, obsidianOutline),
            shadowElevation = 16.dp
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Header Icon
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(accentCyanDim, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("⏱️", fontSize = 18.sp)
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Title
                Text(
                    text = "Resume Playback?",
                    color = textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Body
                val formattedProgress = formatTime(video.lastPlayedPositionMs)
                val formattedTotal = formatTime(video.durationMs)
                Text(
                    text = "You left off at $formattedProgress of $formattedTotal.",
                    fontSize = 12.5.sp,
                    lineHeight = 17.5.sp,
                    color = textSecondary,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Start Over Button
                    Surface(
                        onClick = onStartOver,
                        color = secondaryBg,
                        shape = RoundedCornerShape(10.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, secondaryBorder)
                    ) {
                        Text(
                            text = "Start Over",
                            color = textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.W600,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Resume Button
                    Button(
                        onClick = onResume,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentCyan,
                            contentColor = Color.Black
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                        modifier = Modifier.height(IntrinsicSize.Min)
                    ) {
                        Text(
                            text = "Resume",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

private fun formatTime(timeMs: Long): String {
    val hours = TimeUnit.MILLISECONDS.toHours(timeMs)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(timeMs) % 60
    val seconds = TimeUnit.MILLISECONDS.toSeconds(timeMs) % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}
