package com.manujayaraj.vibeflux.feature.video.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.manujayaraj.vibeflux.feature.video.data.network.ResolvedStream
import com.manujayaraj.vibeflux.feature.video.data.network.StreamUrlResolver
import com.manujayaraj.vibeflux.feature.video.ui.viewmodel.VideoViewModel
import com.manujayaraj.vibeflux.ui.theme.ObsidianBackdrop
import kotlinx.coroutines.launch

@Composable
fun NetworkStreamScreen(
    onBackClick: () -> Unit,
    onOpenStream: (videoUrl: String, audioUrl: String?, title: String?) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VideoViewModel = viewModel()
) {
    val amoledBlack by viewModel.amoledBlack.collectAsState()
    val recentStreams by viewModel.recentStreamUrls.collectAsState()
    val clipboardManager = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val streamUrlResolver = remember { StreamUrlResolver() }

    var urlInput by remember { mutableStateOf("") }
    var isResolving by remember { mutableStateOf(false) }
    var resolveError by remember { mutableStateOf<String?>(null) }

    val trimmedUrl = urlInput.trim()
    val isValidUrl = remember(trimmedUrl) {
        val lower = trimmedUrl.lowercase()
        lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("rtsp://")
    }
    val showValidationError = trimmedUrl.isNotEmpty() && !isValidUrl

    val launchStream: (String) -> Unit = { raw ->
        val clean = raw.trim()
        val lower = clean.lowercase()
        if (!isResolving && (lower.startsWith("http://") || lower.startsWith("https://") || lower.startsWith("rtsp://"))) {
            isResolving = true
            resolveError = null
            scope.launch {
                val result = streamUrlResolver.resolve(clean)
                isResolving = false
                result.onSuccess { resolved ->
                    viewModel.addRecentStreamUrl(clean)
                    when (resolved) {
                        is ResolvedStream.Direct -> onOpenStream(resolved.url, null, resolved.title)
                        is ResolvedStream.Single -> onOpenStream(resolved.videoUrl, null, resolved.title)
                        is ResolvedStream.Merged -> onOpenStream(resolved.videoUrl, resolved.audioUrl, resolved.title)
                    }
                }.onFailure { error ->
                    resolveError = error.message ?: "Unable to resolve stream URL."
                }
            }
        }
    }

    ObsidianBackdrop(amoledBlack = amoledBlack, modifier = modifier) {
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
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = Color(0xFFF1F5F9)
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "NETWORK STREAM",
                            color = Color(0xFFF1F5F9),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.6.sp
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(18.dp)
                                .background(Color(0xFF1E2C33))
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF151D22),
                            border = BorderStroke(1.dp, Color(0xFF243038))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF06B6D4))
                                )
                                Text(
                                    text = "HTTP / HLS / RTSP",
                                    color = Color(0xFF8598A4),
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = Color(0xFF1E2C33), thickness = 1.dp)
                }
            }
        ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                contentPadding = PaddingValues(vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color(0xFF0D1519),
                        border = BorderStroke(1.dp, Color(0xFF1E2C33)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(18.dp)
                        ) {
                            Text(
                                text = "Open Network Stream",
                                color = Color(0xFFF1F5F9),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Enter a video or stream URL.",
                                color = Color(0xFF8598A4),
                                style = MaterialTheme.typography.bodySmall
                            )

                            Spacer(modifier = Modifier.height(14.dp))

                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = {
                                    urlInput = it
                                    resolveError = null
                                },
                                enabled = !isResolving,
                                placeholder = {
                                    Text(
                                        text = "https://example.com/video.mp4",
                                        color = Color(0xFF8598A4).copy(alpha = 0.7f),
                                        fontSize = 13.sp
                                    )
                                },
                                singleLine = true,
                                isError = showValidationError || resolveError != null,
                                shape = RoundedCornerShape(14.dp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Go
                                ),
                                keyboardActions = KeyboardActions(
                                    onGo = { if (isValidUrl) launchStream(trimmedUrl) }
                                ),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = Color(0xFF151D22),
                                    unfocusedContainerColor = Color(0xFF151D22),
                                    errorContainerColor = Color(0xFF151D22),
                                    focusedBorderColor = Color(0xFF06B6D4),
                                    unfocusedBorderColor = Color(0xFF1E2C33),
                                    errorBorderColor = Color(0xFFEF4444),
                                    focusedTextColor = Color(0xFFF1F5F9),
                                    unfocusedTextColor = Color(0xFFF1F5F9),
                                    errorTextColor = Color(0xFFF1F5F9),
                                    cursorColor = Color(0xFF06B6D4)
                                ),
                                trailingIcon = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (urlInput.isNotEmpty() && !isResolving) {
                                            IconButton(
                                                onClick = {
                                                    urlInput = ""
                                                    resolveError = null
                                                }
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.Close,
                                                    contentDescription = "Clear",
                                                    tint = Color(0xFF8598A4),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        IconButton(
                                            enabled = !isResolving,
                                            onClick = {
                                                clipboardManager.getText()?.text?.let { pasted ->
                                                    urlInput = pasted.trim()
                                                    resolveError = null
                                                }
                                            }
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ContentPaste,
                                                contentDescription = "Paste",
                                                tint = Color(0xFF22D3EE),
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            )

                            val errorMessage = when {
                                showValidationError -> "URL must start with http://, https://, or rtsp://"
                                resolveError != null -> resolveError
                                else -> null
                            }

                            if (errorMessage != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF151D22),
                                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.55f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ErrorOutline,
                                            contentDescription = null,
                                            tint = Color(0xFFEF4444),
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = errorMessage,
                                            color = Color(0xFFFCA5A5),
                                            fontSize = 11.5.sp,
                                            lineHeight = 15.sp
                                        )
                                    }
                                }
                            }

                            if (isResolving) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = Color(0xFF0D323A).copy(alpha = 0.55f),
                                    border = BorderStroke(1.dp, Color(0xFF06B6D4).copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            color = Color(0xFF06B6D4),
                                            strokeWidth = 2.dp
                                        )
                                        Text(
                                            text = "Resolving stream...",
                                            color = Color(0xFF22D3EE),
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(14.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End
                            ) {
                                val canSubmit = isValidUrl && !isResolving
                                Surface(
                                    onClick = { if (canSubmit) launchStream(trimmedUrl) },
                                    enabled = canSubmit,
                                    shape = RoundedCornerShape(50),
                                    color = if (canSubmit) Color(0xFF0D323A) else Color(0xFF151D22),
                                    border = BorderStroke(
                                        1.dp,
                                        if (canSubmit) Color(0xFF06B6D4) else Color(0xFF243038)
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            tint = if (canSubmit) Color(0xFF22D3EE) else Color(0xFF8598A4).copy(alpha = 0.6f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = if (isResolving) "Resolving..." else "Open Stream",
                                            color = if (canSubmit) Color(0xFF22D3EE) else Color(0xFF8598A4).copy(alpha = 0.6f),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "RECENT STREAMS",
                            color = Color(0xFF8598A4),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.5.sp
                        )
                        if (recentStreams.isNotEmpty()) {
                            TextButton(
                                onClick = { viewModel.clearRecentStreamUrls() },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text(
                                    text = "Clear",
                                    color = Color(0xFF22D3EE),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                if (recentStreams.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.widthIn(max = 300.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .shadow(
                                            elevation = 12.dp,
                                            shape = RoundedCornerShape(16.dp),
                                            ambientColor = Color(0xFF06B6D4),
                                            spotColor = Color(0xFF06B6D4)
                                        )
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(Color(0xFF0D323A))
                                        .border(1.dp, Color(0xFF1E8494).copy(alpha = 0.55f), RoundedCornerShape(16.dp)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.WifiTethering,
                                        contentDescription = null,
                                        tint = Color(0xFF22D3EE),
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(14.dp))
                                Text(
                                    text = "No recent streams",
                                    color = Color(0xFFF1F5F9),
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Supported protocols: HTTP, HTTPS, HLS (.m3u8), RTSP",
                                    color = Color(0xFF8598A4),
                                    fontSize = 12.sp,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    items(recentStreams) { streamUrl ->
                        Surface(
                            enabled = !isResolving,
                            onClick = {
                                urlInput = streamUrl
                                launchStream(streamUrl)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF0D1519),
                            border = BorderStroke(1.dp, Color(0xFF1E2C33)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Replay,
                                    contentDescription = "Replay stream",
                                    tint = Color(0xFF06B6D4),
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    text = streamUrl,
                                    color = Color(0xFFF1F5F9),
                                    fontSize = 13.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = Color(0xFF8598A4),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
