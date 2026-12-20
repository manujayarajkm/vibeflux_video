package com.manujayaraj.vibeflux.feature.video.ui

import android.app.PictureInPictureParams
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsControllerCompat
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
import com.manujayaraj.vibeflux.feature.video.ui.screens.AboutScreen
import com.manujayaraj.vibeflux.feature.video.ui.screens.FolderVideoListScreen
import com.manujayaraj.vibeflux.feature.video.ui.screens.NetworkStreamScreen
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
    private var isPlayerActivelyPlaying: Boolean = false
    private var pipAspectRatio: Rational = Rational(16, 9)
    private var isBackgroundAudioEnabled: Boolean = false
    private var onStopPlaybackHandler: (() -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowCompat.getInsetsController(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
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

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !isFinishing &&
            !isInPictureInPictureMode &&
            isPlayerActivelyPlaying
        ) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(pipAspectRatio)
                .build()
            runCatching {
                enterPictureInPictureMode(params)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        val inPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && isInPictureInPictureMode
        if (!inPip && !isBackgroundAudioEnabled) {
            onStopPlaybackHandler?.invoke()
        }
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
                        onBack = onDirectFinish,
                        onPlayerPipStateChanged = { playing, rational ->
                            isPlayerActivelyPlaying = playing
                            pipAspectRatio = rational
                        },
                        onBackgroundAudioChanged = { enabled ->
                            isBackgroundAudioEnabled = enabled
                        },
                        onRegisterStopPlayback = { handler ->
                            onStopPlaybackHandler = handler
                        }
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
                    onVideoClick = { video ->
                        val encodedFolder = URLEncoder.encode(video.folderPath, StandardCharsets.UTF_8.toString())
                        navController.navigate("player/$encodedFolder/${video.id}?startFromBeginning=false")
                    },
                    onSettingsClick = {
                        navController.navigate("settings")
                    },
                    onNetworkStreamClick = {
                        navController.navigate("network_stream")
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
                    onBack = { navController.popBackStack() },
                    onPlayerPipStateChanged = { playing, rational ->
                        isPlayerActivelyPlaying = playing
                        pipAspectRatio = rational
                    },
                    onBackgroundAudioChanged = { enabled ->
                        isBackgroundAudioEnabled = enabled
                    },
                    onRegisterStopPlayback = { handler ->
                        onStopPlaybackHandler = handler
                    }
                )
            }

            composable("settings") {
                VideoScannerSettingsScreen(
                    onBackClick = { navController.popBackStack() },
                    onAboutClick = { navController.navigate("about") },
                    viewModel = viewModel
                )
            }

            composable("about") {
                AboutScreen(
                    onBackClick = { navController.popBackStack() }
                )
            }

            composable("network_stream") {
                NetworkStreamScreen(
                    onBackClick = { navController.popBackStack() },
                    onOpenStream = { streamUrl ->
                        val encodedUrl = URLEncoder.encode(streamUrl, StandardCharsets.UTF_8.toString())
                        navController.navigate("network_player/$encodedUrl")
                    },
                    viewModel = viewModel
                )
            }

            composable(
                route = "network_player/{streamUrl}",
                arguments = listOf(navArgument("streamUrl") { type = NavType.StringType })
            ) { backStackEntry ->
                val encodedUrl = backStackEntry.arguments?.getString("streamUrl") ?: ""
                val streamUrl = URLDecoder.decode(encodedUrl, StandardCharsets.UTF_8.toString())
                VideoPlayerScreen(
                    folderPath = "network",
                    videoId = -1L,
                    directUri = Uri.parse(streamUrl),
                    onBack = { navController.popBackStack() },
                    onPlayerPipStateChanged = { playing, rational ->
                        isPlayerActivelyPlaying = playing
                        pipAspectRatio = rational
                    },
                    onBackgroundAudioChanged = { enabled ->
                        isBackgroundAudioEnabled = enabled
                    },
                    onRegisterStopPlayback = { handler ->
                        onStopPlaybackHandler = handler
                    }
                )
            }
        }
    }
}
