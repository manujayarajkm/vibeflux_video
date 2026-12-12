package com.manujayaraj.vibeflux.feature.video.ui.screens

import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.manujayaraj.vibeflux.R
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
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VideoViewModel = viewModel()
) {
    val folders by viewModel.allFolders.collectAsState()
    val isScanning by viewModel.isScanning.collectAsState()
    val searchQuery by viewModel.searchQuery.collectAsState()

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
                VibeTopBar(
                    title = "Vibeflux Video",
                    navigationIcon = Icons.Default.Home,
                    onNavigationClick = onBackClick,
                    actions = {
                        IconButton(onClick = { 
                            isSearchOpen = !isSearchOpen
                            if (!isSearchOpen) {
                                viewModel.updateSearchQuery("")
                            }
                        }) {
                            Icon(
                                if (isSearchOpen) Icons.Default.Close else Icons.Default.Search,
                                contentDescription = "Search",
                                tint = if (isSearchOpen || searchQuery.isNotEmpty()) AccentCyan else TextPrimary
                            )
                        }

                        if (folders.isNotEmpty()) {
                            VibeBadge(
                                text = "${folders.size}",
                                containerColor = AccentCyanDim,
                                contentColor = AccentCyan
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                        }

                        IconButton(onClick = onSettingsClick) {
                            Icon(
                                Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = TextPrimary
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
                        } else if (isScanning && folders.isEmpty()) {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                GlassLoadingIndicator()
                            }
                        } else if (folders.isEmpty()) {
                            EmptyState()
                        } else {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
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
fun EmptyState() {
    Column(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("🎬", fontSize = 64.sp)
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            "No Videos Found",
            style = MaterialTheme.typography.headlineSmall,
            color = TextPrimary,
            fontWeight = FontWeight.Bold
        )
        Text(
            "Add some video files to your device storage.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}
