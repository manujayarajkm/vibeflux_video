package com.manujayaraj.vibeflux.feature.video.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
fun VibeDeleteConfirmDialog(
    videoTitle: String,
    onConfirmDelete: () -> Unit,
    onDismissRequest: () -> Unit
) {
    // Design Tokens
    val obsidianSurface = Color(0xFF0D1519)
    val obsidianOutline = Color(0xFF1E2C33)
    val secondaryBg = Color(0xFF151D22)
    val secondaryBorder = Color(0xFF243038)
    val accentRed = Color(0xFFFF5252)
    val accentRedDim = Color(0x29FF5252)
    val textPrimary = Color(0xFFF1F5F9)
    val textSecondary = Color(0xFF8598A4)

    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .wrapContentHeight(),
            shape = RoundedCornerShape(16.dp),
            color = obsidianSurface,
            border = BorderStroke(1.dp, obsidianOutline),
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
                        .background(accentRedDim, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Delete,
                        contentDescription = null,
                        tint = accentRed,
                        modifier = Modifier.size(18.dp)
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Title
                Text(
                    text = "Delete Video?",
                    color = textPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.W800,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Message
                Text(
                    text = "Are you sure you want to permanently delete \"$videoTitle\" from your device? This action cannot be undone.",
                    color = textSecondary,
                    fontSize = 12.5.sp,
                    lineHeight = 17.5.sp, // 1.4 * 12.5
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 8.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Cancel Button
                    Surface(
                        onClick = onDismissRequest,
                        color = secondaryBg,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, secondaryBorder)
                    ) {
                        Text(
                            text = "Cancel",
                            color = textSecondary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.W600,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    // Delete Button
                    Button(
                        onClick = onConfirmDelete,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentRed,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp),
                        modifier = Modifier.height(IntrinsicSize.Min)
                    ) {
                        Text(
                            text = "Delete",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.W700
                        )
                    }
                }
            }
        }
    }
}
