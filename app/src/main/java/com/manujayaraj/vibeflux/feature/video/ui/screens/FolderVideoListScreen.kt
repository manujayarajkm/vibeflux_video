package com.manujayaraj.vibeflux.feature.video.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import coil.size.Precision
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.feature.video.ui.components.*
import com.manujayaraj.vibeflux.feature.video.ui.viewmodel.VideoViewModel
import com.manujayaraj.vibeflux.ui.components.*
import com.manujayaraj.vibeflux.ui.theme.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderVideoListScreen(
    folderPath: String,
    onBackClick: () -> Unit,
    onVideoClick: (VideoFile, Boolean) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VideoViewModel = viewModel()
) {
    val videos by viewModel.getVideosInFolder(folderPath).collectAsState(initial = emptyList())
    val isScanning by viewModel.isScanning.collectAsState()
    val folderName = java.io.File(folderPath).name.ifEmpty { "Internal Storage" }
    
    val listState = rememberLazyListState()
    val isScrolling by remember { derivedStateOf { listState.isScrollInProgress } }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    
    var selectedVideoForResume by remember { mutableStateOf<VideoFile?>(null) }
    var selectedVideoForContext by remember { mutableStateOf<VideoFile?>(null) }
    
    var showContextSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }

    val intentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        selectedVideoForContext?.let {
            val success = result.resultCode == android.app.Activity.RESULT_OK
            viewModel.onIntentSenderResult(success, it.id)
            if (success) {
                scope.launch {
                    snackbarHostState.showSnackbar("Video deleted successfully")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        viewModel.pendingIntentSender.collect { sender ->
            intentLauncher.launch(IntentSenderRequest.Builder(sender).build())
        }
    }

    var isSearchOpen by remember { mutableStateOf(false) }
    var videoSearchQuery by remember { mutableStateOf("") }

    val filteredVideos = remember(videos, videoSearchQuery) {
        if (videoSearchQuery.isBlank()) videos
        else videos.filter { it.displayName.contains(videoSearchQuery, ignoreCase = true) }
    }

    Scaffold(
        containerColor = BgCanvas,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            VibeTopBar(
                title = folderName,
                navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
                onNavigationClick = onBackClick,
                actions = {
                    IconButton(onClick = { 
                        isSearchOpen = !isSearchOpen 
                        if (!isSearchOpen) videoSearchQuery = ""
                    }) {
                        Icon(
                            if (isSearchOpen) Icons.Default.Close else Icons.Default.Search,
                            contentDescription = "Search",
                            tint = if (isSearchOpen || videoSearchQuery.isNotEmpty()) AccentCyan else TextPrimary
                        )
                    }
                    if (videos.isNotEmpty()) {
                        VibeBadge(
                            text = "${filteredVideos.size}",
                            containerColor = AccentCyanDim,
                            contentColor = AccentCyan
                        )
                    }
                }
            )
        }
    ) { padding ->
        VibePullToRefreshBox(
            isRefreshing = isScanning,
            onRefresh = { viewModel.rescanStorage() },
            modifier = Modifier.padding(padding)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                androidx.compose.animation.AnimatedVisibility(
                    visible = isSearchOpen || videoSearchQuery.isNotEmpty(),
                    enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(),
                    exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically()
                ) {
                    VibeSearchBar(
                        value = videoSearchQuery,
                        onValueChange = { videoSearchQuery = it },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        placeholder = "Search videos in $folderName..."
                    )
                }

                LazyColumn(
                    modifier = modifier.weight(1f),
                    state = listState,
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredVideos, key = { it.id }) { video ->
                        VideoItem(
                            video = video,
                            isScrolling = isScrolling,
                            onClick = {
                                if (video.isEligibleForResume()) {
                                    selectedVideoForResume = video
                                } else {
                                    onVideoClick(video, false)
                                }
                            },
                            onLongClick = {
                                selectedVideoForContext = video
                                showContextSheet = true
                            }
                        )
                    }
                }
            }
        }

        if (selectedVideoForResume != null) {
            ResumePlaybackDialog(
                video = selectedVideoForResume!!,
                onDismiss = { selectedVideoForResume = null },
                onResume = {
                    onVideoClick(selectedVideoForResume!!, false)
                    selectedVideoForResume = null
                },
                onStartOver = {
                    val video = selectedVideoForResume!!
                    viewModel.updatePlaybackProgress(video.id, 0L)
                    onVideoClick(video.copy(lastPlayedPositionMs = 0L), true)
                    selectedVideoForResume = null
                }
            )
        }

        if (showContextSheet && selectedVideoForContext != null) {
            VideoContextMenuSheet(
                video = selectedVideoForContext!!,
                onDismiss = { showContextSheet = false },
                onRename = { showRenameDialog = true },
                onMove = { showMoveDialog = true },
                onDelete = { showDeleteDialog = true },
                onInfo = { showInfoDialog = true }
            )
        }

        if (showRenameDialog && selectedVideoForContext != null) {
            RenameVideoDialog(
                video = selectedVideoForContext!!,
                onDismiss = { showRenameDialog = false },
                onSave = { newName ->
                    viewModel.renameVideo(selectedVideoForContext!!, newName)
                    showRenameDialog = false
                }
            )
        }

        if (showDeleteDialog && selectedVideoForContext != null) {
            VibeDeleteConfirmDialog(
                videoTitle = selectedVideoForContext!!.displayName,
                onDismissRequest = { showDeleteDialog = false },
                onConfirmDelete = {
                    viewModel.deleteVideo(selectedVideoForContext!!)
                    showDeleteDialog = false
                }
            )
        }

        if (showMoveDialog && selectedVideoForContext != null) {
            MoveVideoFolderPicker(
                onDismiss = { showMoveDialog = false },
                onFolderSelect = { destPath ->
                    viewModel.moveVideo(selectedVideoForContext!!, destPath)
                    showMoveDialog = false
                }
            )
        }

        if (showInfoDialog && selectedVideoForContext != null) {
            VideoInfoDialog(
                video = selectedVideoForContext!!,
                onDismiss = { showInfoDialog = false }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoItem(video: VideoFile, isScrolling: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val context = LocalContext.current
    
    val imageRequest = remember(video.uri, isScrolling) {
        ImageRequest.Builder(context)
            .data(video.uri)
            .apply {
                if (isScrolling) {
                    // While scrolling, only allow from cache to keep it smooth
                    placeholderMemoryCacheKey(null as String?)
                    memoryCachePolicy(CachePolicy.ENABLED)
                    diskCachePolicy(CachePolicy.DISABLED)
                } else {
                    videoFrameMillis(if (video.durationMs > 10_000L) 5_000L else 1_000L)
                    decoderFactory(VideoFrameDecoder.Factory())
                    memoryCachePolicy(CachePolicy.ENABLED)
                    diskCachePolicy(CachePolicy.ENABLED)
                }
            }
            .precision(Precision.INEXACT)
            .crossfade(true)
            .size(320, 180)
            .build()
    }

    VibeGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // 16:9 Thumbnail
            Box(
                modifier = Modifier
                    .size(width = 110.dp, height = 62.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(BgCanvas)
            ) {
                AsyncImage(
                    model = imageRequest,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                
                // Duration Badge
                Surface(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp),
                    color = Color.Black.copy(alpha = 0.7f),
                    shape = RoundedCornerShape(4.dp)
                ) {
                    Text(
                        text = formatDuration(video.durationMs),
                        color = Color.White,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(16.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold
                )
                
                Text(
                    text = "${video.getFormattedSize()} • ${formatDate(video.dateAddedMs)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                
                Spacer(modifier = Modifier.height(4.dp))
                
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (video.isNew()) {
                        VibeBadge(text = "NEW", containerColor = AccentCyanDim, contentColor = AccentCyan)
                    }
                }
            }
        }
    }
}

private fun formatDuration(durationMs: Long): String {
    val hours = TimeUnit.MILLISECONDS.toHours(durationMs)
    val minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs) % 60
    val seconds = TimeUnit.MILLISECONDS.toSeconds(durationMs) % 60
    return if (hours > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
    }
}

private fun formatDate(timestamp: Long): String {
    val sdf = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
    return sdf.format(Date(timestamp))
}
