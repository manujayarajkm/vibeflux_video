package com.manujayaraj.vibeflux.feature.video.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.manujayaraj.vibeflux.feature.video.ui.screens.FolderVideoListScreen
import com.manujayaraj.vibeflux.feature.video.ui.screens.VideoFolderScreen
import com.manujayaraj.vibeflux.feature.video.ui.screens.VideoPlayerScreen
import com.manujayaraj.vibeflux.feature.video.ui.screens.VideoScannerSettingsScreen
import com.manujayaraj.vibeflux.feature.video.ui.viewmodel.VideoViewModel
import com.manujayaraj.vibeflux.ui.theme.VibeFluxTheme
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

class VideoStudioActivity : ComponentActivity() {

    private var directUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIntent(intent)

        setContent {
            VibeFluxTheme {
                VideoStudioNavigation(
                    directUri = directUri,
                    onDirectFinish = { finish() }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW && intent.data != null) {
            directUri = intent.data
        }
    }

    @Composable
    fun VideoStudioNavigation(
        directUri: Uri? = null,
        onDirectFinish: () -> Unit = {},
        viewModel: VideoViewModel = viewModel()
    ) {
        val navController = rememberNavController()
        val startDest = if (directUri != null) "direct_player" else "folders"

        NavHost(navController = navController, startDestination = startDest) {
            if (directUri != null) {
                composable("direct_player") {
                    VideoPlayerScreen(
                        folderPath = "external",
                        videoId = -1L,
                        directUri = directUri,
                        onBack = onDirectFinish
                    )
                }
            }

            composable("folders") {
                VideoFolderScreen(
                    onBackClick = { finish() },
                    onFolderClick = { path ->
                        val encodedPath = URLEncoder.encode(path, StandardCharsets.UTF_8.toString())
                        navController.navigate("videos/$encodedPath")
                    },
                    onSettingsClick = {
                        navController.navigate("settings")
                    },
                    viewModel = viewModel
                )
            }
            
            composable(
                route = "videos/{folderPath}",
                arguments = listOf(navArgument("folderPath") { type = NavType.StringType })
            ) { backStackEntry ->
                val encodedPath = backStackEntry.arguments?.getString("folderPath") ?: ""
                val folderPath = URLDecoder.decode(encodedPath, StandardCharsets.UTF_8.toString())
                
                FolderVideoListScreen(
                    folderPath = folderPath,
                    onBackClick = { navController.popBackStack() },
                    onVideoClick = { video, startFromBeginning ->
                        val encodedFolder = URLEncoder.encode(folderPath, StandardCharsets.UTF_8.toString())
                        navController.navigate("player/$encodedFolder/${video.id}?startFromBeginning=$startFromBeginning")
                    },
                    viewModel = viewModel
                )
            }

            composable(
                route = "player/{folderPath}/{videoId}?startFromBeginning={startFromBeginning}",
                arguments = listOf(
                    navArgument("folderPath") { type = NavType.StringType },
                    navArgument("videoId") { type = NavType.LongType },
                    navArgument("startFromBeginning") {
                        type = NavType.BoolType
                        defaultValue = false
                    }
                )
            ) { backStackEntry ->
                val encodedFolder = backStackEntry.arguments?.getString("folderPath") ?: ""
                val folderPath = URLDecoder.decode(encodedFolder, StandardCharsets.UTF_8.toString())
                val videoId = backStackEntry.arguments?.getLong("videoId") ?: -1L
                val startFromBeginning = backStackEntry.arguments?.getBoolean("startFromBeginning") ?: false
                
                VideoPlayerScreen(
                    folderPath = folderPath,
                    videoId = videoId,
                    startFromBeginning = startFromBeginning,
                    onBack = { navController.popBackStack() }
                )
            }

            composable("settings") {
                VideoScannerSettingsScreen(
                    onBackClick = { navController.popBackStack() },
                    viewModel = viewModel
                )
            }
        }
    }
}
