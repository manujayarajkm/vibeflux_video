package com.manujayaraj.vibeflux.feature.video.ui.screens

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.decode.VideoFrameDecoder
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.videoFrameMillis
import coil.size.Precision
import com.manujayaraj.vibeflux.R
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFolder
import com.manujayaraj.vibeflux.feature.video.ui.viewmodel.VideoViewModel
import com.manujayaraj.vibeflux.ui.components.VibeBadge
import com.manujayaraj.vibeflux.ui.components.VibeGlassCard
import com.manujayaraj.vibeflux.ui.components.VibePullToRefreshBox
import com.manujayaraj.vibeflux.ui.components.VibeSearchBar
import com.manujayaraj.vibeflux.ui.components.VibeTopBar
import com.manujayaraj.vibeflux.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VideoFolderScreen(
    onBackClick: () -> Unit,
    onFolderClick: (String) -> Unit,
    onVideoClick: (VideoFile) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VideoViewModel = viewModel()
) {
    val folders by viewModel.allFolders.collectAsState()
    val recentlyPlayed by viewModel.recentlyPlayedVideos.collectAsState()
    val searchResults by viewModel.searchResults.collectAsState()
    val isGridView by viewModel.isGridView.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()
    val totalVideosCount = remember(folders) { folders.sumOf { it.videoCount } }

    val context = LocalContext.current
    val permission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        android.Manifest.permission.READ_MEDIA_VIDEO
    } else {
        android.Manifest.permission.READ_EXTERNAL_STORAGE
    }

    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        )
    }

    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        hasPermission = isGranted
        if (isGranted) {
            viewModel.startStartupScan(forceRefresh = false)
        }
    }

    LaunchedEffect(Unit) {
        if (hasPermission) {
            viewModel.startStartupScan(forceRefresh = false)
        }
    }

    var isSearchOpen by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(BgCanvas)
    ) {
        // Background Ambient Glow
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.radialGradient(
                        colors = listOf(AccentCyanDim, Color.Transparent),
                        center = androidx.compose.ui.geometry.Offset(x = 1000f, y = 100f),
                        radius = 800f
                    )
                )
        )

        Scaffold(
            containerColor = Color.Transparent,
            topBar = {
                Surface(
                    color = ObsidianSurface.copy(alpha = 0.92f),
                    border = BorderStroke(1.dp, ObsidianOutline)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .shadow(10.dp, RoundedCornerShape(10.dp), spotColor = ObsidianPrimary, ambientColor = ObsidianPrimary)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ObsidianPrimaryContainer)
                                .border(1.dp, ObsidianPrimary, RoundedCornerShape(10.dp))
                                .clickable { onBackClick() },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.PlayArrow,
                                contentDescription = "VibeFlux",
                                tint = ObsidianPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        Text(
                            text = "VIBEFLUX",
                            color = ObsidianOnSurface,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 2.sp
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Box(
                            modifier = Modifier
                                .width(1.dp)
                                .height(18.dp)
                                .background(ObsidianOutline)
                        )

                        Spacer(modifier = Modifier.width(12.dp))

                        Surface(
                            shape = RoundedCornerShape(50),
                            color = ObsidianSurfaceVariant,
                            border = BorderStroke(1.dp, ObsidianOutline)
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
                                        .background(ObsidianPrimary)
                                )
                                Text(
                                    text = "$totalVideosCount videos",
                                    color = ObsidianOnSurfaceVariant,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1
                                )
                            }
                        }

                        Spacer(modifier = Modifier.weight(1f))

                        IconButton(
                            onClick = {
                                isSearchOpen = !isSearchOpen
                                if (!isSearchOpen) viewModel.updateSearchQuery("")
                            },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                if (isSearchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Search",
                                tint = if (isSearchOpen || searchQuery.isNotEmpty()) ObsidianPrimary else ObsidianOnSurface
                            )
                        }

                        IconButton(
                            onClick = { viewModel.toggleGridView() },
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                if (isGridView) Icons.Rounded.ViewAgenda else Icons.Rounded.GridView,
                                contentDescription = "Toggle Layout",
                                tint = ObsidianOnSurface
                            )
                        }

                        IconButton(
                            onClick = onSettingsClick,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                Icons.Rounded.Settings,
                                contentDescription = "Settings",
                                tint = ObsidianOnSurface
                            )
                        }
                    }
                }
            }
        ) { padding ->
            VibePullToRefreshBox(
                isRefreshing = isScanning,
                onRefresh = { viewModel.rescanStorage() },
                modifier = Modifier.padding(padding)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Collapsible Animated Search Bar
                    androidx.compose.animation.AnimatedVisibility(
                        visible = isSearchOpen || searchQuery.isNotEmpty(),
                        enter = androidx.compose.animation.fadeIn() + androidx.compose.animation.expandVertically(),
                        exit = androidx.compose.animation.fadeOut() + androidx.compose.animation.shrinkVertically()
                    ) {
                        VibeSearchBar(
                            value = searchQuery,
                            onValueChange = { viewModel.updateSearchQuery(it) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            placeholder = "Search video folders..."
                        )
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        if (!hasPermission) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                PermissionCard(onGrantClick = { launcher.launch(permission) })
                            }
                        } else if (isScanning && folders.isEmpty() && searchQuery.isBlank()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                GlassLoadingIndicator()
                            }
                        } else if (searchQuery.isNotBlank() && folders.isEmpty() && searchResults.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize().padding(24.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Icon(
                                        imageVector = Icons.Rounded.SearchOff,
                                        contentDescription = null,
                                        tint = ObsidianOnSurfaceVariant,
                                        modifier = Modifier.size(44.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "No results for \"$searchQuery\"",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = ObsidianOnSurface,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = "Try a different folder or video name.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ObsidianOnSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        } else if (folders.isEmpty() && searchQuery.isBlank()) {
                            EmptyState(
                                onRescan = { viewModel.rescanStorage() },
                                onSettings = onSettingsClick
                            )
                        } else if (isGridView) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (searchQuery.isBlank() && recentlyPlayed.isNotEmpty()) {
                                    item(span = { GridItemSpan(2) }) {
                                        ContinueWatchingSection(
                                            videos = recentlyPlayed,
                                            onVideoClick = onVideoClick
                                        )
                                    }
                                }
                                if (searchQuery.isNotBlank() && searchResults.isNotEmpty()) {
                                    item(span = { GridItemSpan(2) }) {
                                        Text(
                                            text = "MATCHING VIDEOS (${searchResults.size})",
                                            color = ObsidianOnSurfaceVariant,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.5.sp,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                    }
                                    gridItems(searchResults, key = { "search_${it.id}" }) { video ->
                                        SearchVideoResultCard(video = video, onClick = { onVideoClick(video) })
                                    }
                                }
                                gridItems(folders) { folder ->
                                    FolderItem(folder = folder, onClick = { onFolderClick(folder.folderPath) })
                                }
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                if (searchQuery.isBlank() && recentlyPlayed.isNotEmpty()) {
                                    item {
                                        ContinueWatchingSection(
                                            videos = recentlyPlayed,
                                            onVideoClick = onVideoClick
                                        )
                                    }
                                }
                                if (searchQuery.isNotBlank() && searchResults.isNotEmpty()) {
                                    item {
                                        Text(
                                            text = "MATCHING VIDEOS (${searchResults.size})",
                                            color = ObsidianOnSurfaceVariant,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.5.sp,
                                            modifier = Modifier.padding(bottom = 4.dp)
                                        )
                                    }
                                    items(searchResults, key = { "search_${it.id}" }) { video ->
                                        SearchVideoResultCard(video = video, onClick = { onVideoClick(video) })
                                    }
                                }
                                items(folders) { folder ->
                                    FolderItem(folder = folder, onClick = { onFolderClick(folder.folderPath) })
                                }
                            }
                        }

                        // Background scanning indicator
                        if (isScanning && folders.isNotEmpty()) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .padding(16.dp)
                            ) {
                                Surface(
                                    color = GlassSheetBg.copy(alpha = 0.8f),
                                    shape = RoundedCornerShape(20.dp),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassStroke)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = AccentCyan
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Text(
                                            "Updating library...",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextPrimary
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
}

@Composable
fun PermissionCard(onGrantClick: () -> Unit) {
    VibeGlassCard(
        modifier = Modifier.padding(24.dp)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("📽️", fontSize = 48.sp)
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                "Access Required",
                style = MaterialTheme.typography.headlineSmall,
                color = TextPrimary,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "VibeFlux needs permission to scan your storage for video files.",
                textAlign = TextAlign.Center,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onGrantClick,
                colors = ButtonDefaults.buttonColors(containerColor = AccentCyan),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("GRANT ACCESS", color = Color.Black, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun GlassLoadingIndicator() {
    VibeGlassCard(
        modifier = Modifier.size(120.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            CircularProgressIndicator(
                color = AccentCyan,
                strokeWidth = 3.dp,
                modifier = Modifier.size(48.dp)
            )
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "SCANNING",
                style = MaterialTheme.typography.labelSmall,
                color = AccentCyan,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
        }
    }
}

@Composable
fun FolderItem(folder: VideoFolder, onClick: () -> Unit) {
    val folderName = folder.getSanitizedName()
    
    VibeGlassCard(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AccentPurpleDim),
                contentAlignment = Alignment.Center
            ) {
                Text("📁", fontSize = 24.sp)
            }
            
            Spacer(modifier = Modifier.width(16.dp))
            
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = folderName,
                    style = MaterialTheme.typography.titleMedium,
                    color = TextPrimary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${folder.videoCount} videos",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
            }
            
            Icon(
                painter = painterResource(id = R.drawable.ic_nav_folders),
                contentDescription = null,
                tint = AccentCyan.copy(alpha = 0.6f),
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
fun ContinueWatchingSection(
    videos: List<VideoFile>,
    onVideoClick: (VideoFile) -> Unit
) {
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
        Text(
            text = "CONTINUE WATCHING",
            color = ObsidianOnSurfaceVariant,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.5.sp,
            modifier = Modifier.padding(bottom = 10.dp)
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(videos, key = { it.id }) { video ->
                val progress = if (video.durationMs > 0L) {
                    (video.lastPlayedPositionMs.toFloat() / video.durationMs.toFloat()).coerceIn(0f, 1f)
                } else 0f
                val imageRequest = remember(video.uri) {
                    ImageRequest.Builder(context)
                        .data(video.uri)
                        .videoFrameMillis(video.lastPlayedPositionMs.coerceAtLeast(1000L))
                        .decoderFactory(VideoFrameDecoder.Factory())
                        .memoryCachePolicy(CachePolicy.ENABLED)
                        .diskCachePolicy(CachePolicy.ENABLED)
                        .precision(Precision.INEXACT)
                        .size(480, 270)
                        .build()
                }
                Surface(
                    onClick = { onVideoClick(video) },
                    shape = RoundedCornerShape(14.dp),
                    color = ObsidianSurface,
                    border = BorderStroke(1.dp, ObsidianOutline),
                    modifier = Modifier.width(176.dp)
                ) {
                    Column {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(98.dp)
                                .background(ObsidianBackground)
                        ) {
                            AsyncImage(
                                model = imageRequest,
                                contentDescription = video.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (video.lastPlayedTimestamp == null &&
                                (System.currentTimeMillis() - video.dateAddedMs) <= 172_800_000L
                            ) {
                                NewVideoBadge(
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(6.dp)
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .fillMaxWidth()
                                    .height(3.dp)
                                    .background(Color.White.copy(alpha = 0.14f))
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(progress)
                                        .fillMaxHeight()
                                        .background(ObsidianPrimary)
                                )
                            }
                        }
                        Text(
                            text = video.displayName,
                            color = ObsidianOnSurface,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchVideoResultCard(
    video: VideoFile,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = ObsidianSurface,
        border = BorderStroke(1.dp, ObsidianOutline),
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
                imageVector = Icons.Rounded.PlayCircleOutline,
                contentDescription = null,
                tint = ObsidianPrimary,
                modifier = Modifier.size(22.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = video.displayName,
                    color = ObsidianOnSurface,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = video.folderName,
                    color = ObsidianOnSurfaceVariant,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (video.lastPlayedTimestamp == null &&
                (System.currentTimeMillis() - video.dateAddedMs) <= 172_800_000L
            ) {
                NewVideoBadge()
            }
        }
    }
}

@Composable
fun EmptyState(
    onRescan: () -> Unit,
    onSettings: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = ObsidianSurface,
            border = BorderStroke(1.dp, ObsidianOutline),
            modifier = Modifier.widthIn(max = 360.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .shadow(16.dp, RoundedCornerShape(18.dp), spotColor = ObsidianPrimary, ambientColor = ObsidianPrimary)
                        .clip(RoundedCornerShape(18.dp))
                        .background(ObsidianPrimaryContainer)
                        .border(1.dp, ObsidianPrimary, RoundedCornerShape(18.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VideoLibrary,
                        contentDescription = null,
                        tint = ObsidianPrimary,
                        modifier = Modifier.size(32.dp)
                    )
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = "No Videos Found",
                    style = MaterialTheme.typography.titleLarge,
                    color = ObsidianOnSurface,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "Rescan your device storage or check excluded folder settings.",
                    style = MaterialTheme.typography.bodySmall,
                    color = ObsidianOnSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = onRescan,
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianPrimaryContainer,
                        border = BorderStroke(1.dp, ObsidianPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Refresh,
                                contentDescription = null,
                                tint = ObsidianPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Rescan",
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Surface(
                        onClick = onSettings,
                        shape = RoundedCornerShape(12.dp),
                        color = ObsidianSurfaceVariant,
                        border = BorderStroke(1.dp, ObsidianOutline),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier.padding(vertical = 11.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.Settings,
                                contentDescription = null,
                                tint = ObsidianOnSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Settings",
                                color = ObsidianOnSurface,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}
