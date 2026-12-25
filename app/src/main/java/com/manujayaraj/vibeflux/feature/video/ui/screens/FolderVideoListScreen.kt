package com.manujayaraj.vibeflux.feature.video.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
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
import com.manujayaraj.vibeflux.feature.video.data.db.Playlist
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
    val playlists by viewModel.allPlaylists.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val isGridView by viewModel.isGridView.collectAsState()
    val folderName = java.io.File(folderPath).name.ifEmpty { "Internal Storage" }
    
    val listState = rememberLazyListState()
    val gridState = rememberLazyGridState()
    val isScrolling by remember { derivedStateOf { listState.isScrollInProgress || gridState.isScrollInProgress } }

    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    
    var selectedVideoForResume by remember { mutableStateOf<VideoFile?>(null) }
    var selectedVideoForContext by remember { mutableStateOf<VideoFile?>(null) }
    var isSelectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    var pendingBatchDeleteIds by remember { mutableStateOf<List<Long>>(emptyList()) }
    var showBatchCopyDialog by remember { mutableStateOf(false) }
    var showBatchMoveDialog by remember { mutableStateOf(false) }
    var showBatchPlaylistSheet by remember { mutableStateOf(false) }
    var showBatchDeleteDialog by remember { mutableStateOf(false) }
    
    var showContextSheet by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }
    var showCopyDialog by remember { mutableStateOf(false) }
    var showMoveDialog by remember { mutableStateOf(false) }
    var showInfoDialog by remember { mutableStateOf(false) }
    var showAddToPlaylistSheet by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val intentLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        val success = result.resultCode == android.app.Activity.RESULT_OK
        if (pendingBatchDeleteIds.isNotEmpty()) {
            val count = pendingBatchDeleteIds.size
            viewModel.onBatchIntentSenderResult(success, pendingBatchDeleteIds)
            pendingBatchDeleteIds = emptyList()
            selectedIds = emptySet()
            isSelectionMode = false
            if (success) {
                scope.launch { snackbarHostState.showSnackbar("Deleted $count videos") }
            }
        } else {
            selectedVideoForContext?.let {
                viewModel.onIntentSenderResult(success, it.id)
                if (success) {
                    scope.launch {
                        snackbarHostState.showSnackbar("Video deleted successfully")
                    }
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
    val selectedVideos = remember(videos, selectedIds) {
        videos.filter { it.id in selectedIds }
    }
    val isMultiSelect = isSelectionMode || selectedIds.isNotEmpty()

    BackHandler(enabled = isMultiSelect) {
        isSelectionMode = false
        selectedIds = emptySet()
    }

    ObsidianBackground {
        Scaffold(
            containerColor = Color.Transparent,
            snackbarHost = { ObsidianSnackbarHost(hostState = snackbarHostState) },
            topBar = {
                if (isMultiSelect) {
                    val allSelected = filteredVideos.isNotEmpty() && selectedIds.size >= filteredVideos.size
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0D1519))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .statusBarsPadding()
                                .padding(horizontal = 8.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = {
                                    isSelectionMode = false
                                    selectedIds = emptySet()
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = "Close selection", tint = Color(0xFFF1F5F9))
                            }
                            Text(
                                text = "${selectedIds.size} selected",
                                color = Color(0xFFF1F5F9),
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = {
                                    selectedIds = if (allSelected) emptySet() else filteredVideos.map { it.id }.toSet()
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                            ) {
                                Text(
                                    text = if (allSelected) "Deselect All" else "Select All",
                                    color = Color(0xFF06B6D4),
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            IconButton(
                                onClick = {
                                    val uris = ArrayList(selectedVideos.map { Uri.parse(it.uri) })
                                    val shareIntent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                                        type = "video/*"
                                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, "Share ${selectedVideos.size} videos"))
                                    isSelectionMode = false
                                    selectedIds = emptySet()
                                },
                                enabled = selectedVideos.isNotEmpty(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = "Share", tint = Color(0xFFF1F5F9), modifier = Modifier.size(19.dp))
                            }
                            IconButton(
                                onClick = { showBatchCopyDialog = true },
                                enabled = selectedVideos.isNotEmpty(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.ContentCopy, contentDescription = "Copy", tint = Color(0xFFF1F5F9), modifier = Modifier.size(19.dp))
                            }
                            IconButton(
                                onClick = { showBatchMoveDialog = true },
                                enabled = selectedVideos.isNotEmpty(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.DriveFileMove, contentDescription = "Move", tint = Color(0xFFF1F5F9), modifier = Modifier.size(19.dp))
                            }
                            IconButton(
                                onClick = { showBatchPlaylistSheet = true },
                                enabled = selectedVideos.isNotEmpty(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.PlaylistAdd, contentDescription = "Add to Playlist", tint = Color(0xFF06B6D4), modifier = Modifier.size(20.dp))
                            }
                            IconButton(
                                onClick = { showBatchDeleteDialog = true },
                                enabled = selectedVideos.isNotEmpty(),
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, contentDescription = "Delete", tint = AccentRed, modifier = Modifier.size(19.dp))
                            }
                        }
                        HorizontalDivider(color = Color(0xFF1E2C33), thickness = 1.dp)
                    }
                } else {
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
                                text = folderName,
                                color = Color(0xFFF1F5F9),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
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
                                        text = "${filteredVideos.size} videos",
                                        color = Color(0xFF8598A4),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(4.dp))
                            IconButton(
                                onClick = {
                                    isSearchOpen = !isSearchOpen
                                    if (!isSearchOpen) videoSearchQuery = ""
                                },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = if (isSearchOpen || videoSearchQuery.isNotEmpty()) Color(0xFF06B6D4) else Color(0xFFF1F5F9)
                                )
                            }
                            IconButton(
                                onClick = { viewModel.toggleGridView() },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    if (isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                                    contentDescription = "Toggle Layout",
                                    tint = Color(0xFFF1F5F9)
                                )
                            }
                            IconButton(
                                onClick = { isSelectionMode = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.Checklist,
                                    contentDescription = "Select Multiple",
                                    tint = Color(0xFFF1F5F9)
                                )
                            }
                        }
                        HorizontalDivider(color = Color(0xFF1E2C33), thickness = 1.dp)
                    }
                }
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

                if (filteredVideos.isEmpty()) {
                    Box(
                        modifier = modifier.weight(1f).fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(24.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.SearchOff,
                                contentDescription = null,
                                tint = ObsidianOnSurfaceVariant,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (videoSearchQuery.isNotBlank()) {
                                    "No videos match \"$videoSearchQuery\""
                                } else {
                                    "No videos in this folder"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = ObsidianOnSurfaceVariant
                            )
                        }
                    }
                } else if (isGridView) {
                    LazyVerticalGrid(
                        columns = GridCells.Fixed(2),
                        modifier = modifier.weight(1f),
                        state = gridState,
                        contentPadding = PaddingValues(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        gridItems(
                            items = filteredVideos,
                            key = { it.id },
                            contentType = { "video_item" }
                        ) { video ->
                            val isSelected = video.id in selectedIds
                            VideoItem(
                                video = video,
                                isScrolling = isScrolling,
                                isGrid = true,
                                isSelected = isSelected,
                                onClick = {
                                    if (isMultiSelect) {
                                        selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                    } else if (video.isEligibleForResume()) {
                                        selectedVideoForResume = video
                                    } else {
                                        onVideoClick(video, false)
                                    }
                                },
                                onLongClick = {
                                    if (isMultiSelect) {
                                        selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                    } else {
                                        selectedVideoForContext = video
                                        showContextSheet = true
                                    }
                                }
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = modifier.weight(1f),
                        state = listState,
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(
                            items = filteredVideos,
                            key = { it.id },
                            contentType = { "video_item" }
                        ) { video ->
                            val isSelected = video.id in selectedIds
                            VideoItem(
                                video = video,
                                isScrolling = isScrolling,
                                isGrid = false,
                                isSelected = isSelected,
                                onClick = {
                                    if (isMultiSelect) {
                                        selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                    } else if (video.isEligibleForResume()) {
                                        selectedVideoForResume = video
                                    } else {
                                        onVideoClick(video, false)
                                    }
                                },
                                onLongClick = {
                                    if (isMultiSelect) {
                                        selectedIds = if (isSelected) selectedIds - video.id else selectedIds + video.id
                                    } else {
                                        selectedVideoForContext = video
                                        showContextSheet = true
                                    }
                                }
                            )
                        }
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
            val targetVideo = selectedVideoForContext!!
            VideoContextMenuSheet(
                video = targetVideo,
                onDismiss = { showContextSheet = false },
                onRename = { showRenameDialog = true },
                onShare = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "video/*"
                        putExtra(Intent.EXTRA_STREAM, Uri.parse(targetVideo.uri))
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(shareIntent, "Share Video"))
                },
                onCopy = { showCopyDialog = true },
                onMove = { showMoveDialog = true },
                onAddToPlaylist = { showAddToPlaylistSheet = true },
                onInfo = { showInfoDialog = true },
                onDelete = { showDeleteDialog = true },
                onSelectMultiple = {
                    isSelectionMode = true
                    selectedIds = setOf(targetVideo.id)
                }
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

        if (showCopyDialog && selectedVideoForContext != null) {
            MoveVideoFolderPicker(
                onDismiss = { showCopyDialog = false },
                onFolderSelect = { destPath ->
                    viewModel.copyVideo(selectedVideoForContext!!, destPath) { success ->
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                if (success) "Video copied" else "Failed to copy video"
                            )
                        }
                    }
                    showCopyDialog = false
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

        if (showAddToPlaylistSheet && selectedVideoForContext != null) {
            val targetVideo = selectedVideoForContext!!
            AddToPlaylistSheet(
                playlists = playlists,
                onDismiss = { showAddToPlaylistSheet = false },
                onCreatePlaylist = { name ->
                    viewModel.createPlaylistAndAddVideo(name, targetVideo.id) { playlistName ->
                        scope.launch {
                            snackbarHostState.showSnackbar("Added to \"$playlistName\"")
                        }
                    }
                    showAddToPlaylistSheet = false
                },
                onSelectPlaylist = { playlist ->
                    viewModel.addVideoToPlaylist(playlist, targetVideo.id) { playlistName ->
                        scope.launch {
                            snackbarHostState.showSnackbar("Added to \"$playlistName\"")
                        }
                    }
                    showAddToPlaylistSheet = false
                }
            )
        }

        if (showBatchDeleteDialog && selectedVideos.isNotEmpty()) {
            VibeDeleteConfirmDialog(
                videoTitle = "${selectedVideos.size} selected videos",
                onDismissRequest = { showBatchDeleteDialog = false },
                onConfirmDelete = {
                    pendingBatchDeleteIds = selectedVideos.map { it.id }
                    viewModel.deleteVideos(selectedVideos)
                    showBatchDeleteDialog = false
                }
            )
        }

        if (showBatchCopyDialog && selectedVideos.isNotEmpty()) {
            MoveVideoFolderPicker(
                onDismiss = { showBatchCopyDialog = false },
                onFolderSelect = { destPath ->
                    viewModel.copyVideos(selectedVideos, destPath) { count ->
                        scope.launch { snackbarHostState.showSnackbar("Copied $count videos") }
                    }
                    showBatchCopyDialog = false
                    isSelectionMode = false
                    selectedIds = emptySet()
                }
            )
        }

        if (showBatchMoveDialog && selectedVideos.isNotEmpty()) {
            MoveVideoFolderPicker(
                onDismiss = { showBatchMoveDialog = false },
                onFolderSelect = { destPath ->
                    viewModel.moveVideos(selectedVideos, destPath) { count ->
                        scope.launch { snackbarHostState.showSnackbar("Moved $count videos") }
                    }
                    showBatchMoveDialog = false
                    isSelectionMode = false
                    selectedIds = emptySet()
                }
            )
        }

        if (showBatchPlaylistSheet && selectedVideos.isNotEmpty()) {
            AddToPlaylistSheet(
                playlists = playlists,
                onDismiss = { showBatchPlaylistSheet = false },
                onCreatePlaylist = { name ->
                    viewModel.createPlaylistAndAddVideos(name, selectedVideos) { playlistName, count ->
                        scope.launch { snackbarHostState.showSnackbar("Added $count videos to \"$playlistName\"") }
                    }
                    showBatchPlaylistSheet = false
                    isSelectionMode = false
                    selectedIds = emptySet()
                },
                onSelectPlaylist = { playlist ->
                    viewModel.addVideosToPlaylist(playlist, selectedVideos) { playlistName, count ->
                        scope.launch { snackbarHostState.showSnackbar("Added $count videos to \"$playlistName\"") }
                    }
                    showBatchPlaylistSheet = false
                    isSelectionMode = false
                    selectedIds = emptySet()
                }
            )
        }
    }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun VideoItem(
    video: VideoFile,
    isScrolling: Boolean,
    isGrid: Boolean = false,
    isSelected: Boolean = false,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val context = LocalContext.current
    
    val cacheKey = "thumb_${video.id}_${video.size}"
    val imageRequest = remember(video.id, video.size) {
        ImageRequest.Builder(context)
            .data(video.uri)
            .memoryCacheKey(cacheKey)
            .diskCacheKey(cacheKey)
            .placeholderMemoryCacheKey(cacheKey)
            .videoFrameMillis(if (video.durationMs > 10_000L) 5_000L else 1_000L)
            .decoderFactory(VideoFrameDecoder.Factory())
            .memoryCachePolicy(CachePolicy.ENABLED)
            .diskCachePolicy(CachePolicy.ENABLED)
            .precision(Precision.INEXACT)
            .crossfade(false)
            .size(480, 270)
            .build()
    }

    val hasProgress = video.durationMs > 0L && video.lastPlayedPositionMs > 0L
    val progress = if (hasProgress) {
        (video.lastPlayedPositionMs.toFloat() / video.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val isWatched = hasProgress && progress >= 0.95f

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) Color(0xFF0D323A) else Color(0xFF0D1519),
        border = BorderStroke(1.dp, if (isSelected) Color(0xFF06B6D4) else Color(0xFF1E2C33)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        if (isGrid) {
            Column(modifier = Modifier.fillMaxWidth().padding(10.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(BgCanvas)
                ) {
                    AsyncImage(
                        model = imageRequest,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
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
                    if (isNewVideo(video)) {
                        NewVideoBadge(
                            modifier = Modifier
                                .align(Alignment.TopStart)
                                .padding(6.dp)
                        )
                    }
                    if (isSelected) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Selected",
                            tint = ObsidianPrimary,
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(20.dp)
                        )
                    } else if (isWatched) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Watched",
                            tint = Color(0xFF06B6D4),
                            modifier = Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp)
                        )
                    }
                    if (hasProgress) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color.Black.copy(alpha = 0.55f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (isWatched) 1f else progress)
                                    .fillMaxHeight()
                                    .background(Color(0xFF06B6D4))
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = video.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color(0xFFF1F5F9),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = video.getFormattedSize(),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF8598A4),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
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
                    Surface(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(start = 4.dp, top = 4.dp, end = 4.dp, bottom = if (hasProgress) 6.dp else 4.dp),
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
                    if (isWatched) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Watched",
                            tint = Color(0xFF06B6D4),
                            modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(14.dp)
                        )
                    }
                    if (hasProgress) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .fillMaxWidth()
                                .height(3.dp)
                                .background(Color.Black.copy(alpha = 0.55f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(if (isWatched) 1f else progress)
                                    .fillMaxHeight()
                                    .background(Color(0xFF06B6D4))
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = video.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color(0xFFF1F5F9),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = "${video.getFormattedSize()} • ${formatDate(video.dateAddedMs)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF8598A4),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isNewVideo(video)) {
                            NewVideoBadge()
                        }
                    }
                }

                if (isSelected) {
                    Icon(
                        Icons.Rounded.CheckCircle,
                        contentDescription = "Selected",
                        tint = ObsidianPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AddToPlaylistSheet(
    playlists: List<Playlist>,
    onDismiss: () -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onSelectPlaylist: (Playlist) -> Unit
) {
    val sheetSurface = Color(0xFF0D1519)
    val sheetBorder = Color(0xFF1E2C33)
    val accentCyan = Color(0xFF06B6D4)
    var newPlaylistName by remember { mutableStateOf("") }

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
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.PlaylistAdd,
                        contentDescription = null,
                        tint = accentCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Add to Playlist",
                        style = MaterialTheme.typography.titleMedium,
                        color = ObsidianOnSurface,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = ObsidianOnSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = newPlaylistName,
                    onValueChange = { newPlaylistName = it },
                    placeholder = { Text("+ New Playlist", color = ObsidianOnSurfaceVariant, fontSize = 13.sp) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = accentCyan,
                        unfocusedBorderColor = sheetBorder,
                        focusedTextColor = ObsidianOnSurface,
                        unfocusedTextColor = ObsidianOnSurface,
                        cursorColor = accentCyan
                    ),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        if (newPlaylistName.isNotBlank()) {
                            onCreatePlaylist(newPlaylistName)
                        }
                    },
                    enabled = newPlaylistName.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = accentCyan,
                        contentColor = Color.Black
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(52.dp)
                ) {
                    Text("Create", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            if (playlists.isEmpty()) {
                Text(
                    text = "No playlists yet. Create one above.",
                    color = ObsidianOnSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 260.dp)
                ) {
                    items(playlists, key = { it.id }) { playlist ->
                        Surface(
                            onClick = { onSelectPlaylist(playlist) },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF151D22),
                            border = BorderStroke(1.dp, sheetBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlaylistPlay,
                                    contentDescription = null,
                                    tint = accentCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ObsidianOnSurface,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

private fun isNewVideo(video: VideoFile): Boolean {
    return video.lastPlayedTimestamp == null &&
        (System.currentTimeMillis() - video.dateAddedMs) <= 172_800_000L
}

@Composable
fun NewVideoBadge(modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = Color(0xFF0D323A),
        border = BorderStroke(1.dp, Color(0xFF06B6D4))
    ) {
        Text(
            text = "NEW",
            color = Color(0xFF22D3EE),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
        )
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
