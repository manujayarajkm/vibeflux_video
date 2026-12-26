package com.manujayaraj.vibeflux.feature.video.ui.screens

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.Context
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.util.Log
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.PictureInPictureModeChangedInfo
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_SURFACE_VIEW
import com.manujayaraj.vibeflux.feature.video.controller.DecoderMode
import com.manujayaraj.vibeflux.feature.video.controller.VideoPlayerController
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.feature.video.data.subtitle.OnlineSubtitle
import com.manujayaraj.vibeflux.feature.video.data.subtitle.SubtitleQuerySanitizer
import com.manujayaraj.vibeflux.feature.video.ui.components.DecoderSelectionDialog
import com.manujayaraj.vibeflux.feature.video.ui.components.OnlineSubtitleSearchDialog
import com.manujayaraj.vibeflux.feature.video.ui.components.SubtitleSelectorSheet
import com.manujayaraj.vibeflux.feature.video.ui.viewmodel.*
import com.manujayaraj.vibeflux.ui.theme.*
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.*
import kotlin.math.abs

enum class ActiveGesture { NONE, BRIGHTNESS, VOLUME, SEEK }

enum class VideoScaleMode(val label: String) {
    FIT("Fit to Screen"),
    ZOOM("Crop / Zoom"),
    STRETCH("Stretch"),
    ORIGINAL("Original (100%)")
}

private val DockBg = Color(0xFF0D1519)
private val DockBorder = Color(0xFF1E2C33)
private val DockCyan = Color(0xFF06B6D4)
private val DockPlayFill = Color(0xFF0E3B43)

@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    folderPath: String,
    videoId: Long,
    directUri: Uri? = null,
    directAudioUri: Uri? = null,
    directTitle: String? = null,
    startFromBeginning: Boolean = false,
    onBack: () -> Unit,
    onPlayerPipStateChanged: (Boolean, Rational) -> Unit = { _, _ -> },
    onBackgroundAudioChanged: (Boolean) -> Unit = {},
    onRegisterStopPlayback: ((() -> Unit)?) -> Unit = {},
    viewModel: VideoPlayerViewModel = viewModel()
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val activity = context as? Activity
    val lifecycleOwner = LocalLifecycleOwner.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    var isInPiPMode by remember { mutableStateOf(false) }

    // 1. Orientation & Screen On Management
    DisposableEffect(Unit) {
        val window = activity?.window ?: return@DisposableEffect onDispose {}
        val originalOrientation = activity.requestedOrientation
        
        WindowCompat.setDecorFitsSystemWindows(window, false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.hide(WindowInsetsCompat.Type.systemBars())
        insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        if (!isInPiPMode) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }

        val pipListener = Consumer<PictureInPictureModeChangedInfo> { info ->
            isInPiPMode = info.isInPictureInPictureMode
        }
        
        if (context is ComponentActivity && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.addOnPictureInPictureModeChangedListener(pipListener)
        }

        onDispose {
            WindowCompat.setDecorFitsSystemWindows(window, true)
            insetsController.show(WindowInsetsCompat.Type.systemBars())
            activity.requestedOrientation = originalOrientation
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (context is ComponentActivity && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.removeOnPictureInPictureModeChangedListener(pipListener)
            }
        }
    }

    // 2. Controller Initialization (backed by VideoPlaybackService MediaSession)
    val mediaController by viewModel.mediaController.collectAsState()
    val backgroundAudioEnabled by viewModel.backgroundAudioEnabled.collectAsState()
    val currentDecoderMode by viewModel.decoderMode.collectAsState()

    LaunchedEffect(Unit) {
        if (directUri != null) {
            viewModel.initExternalUri(directUri, directAudioUri, directTitle)
        } else {
            viewModel.initPlaylist(folderPath, videoId, startFromBeginning)
        }
    }

    val exoPlayer = mediaController
    if (exoPlayer == null) {
        Box(modifier = Modifier.fillMaxSize().background(Color.Black))
        return
    }
    
    val currentVideo by viewModel.currentVideo.collectAsState()
    val latestCurrentVideo by rememberUpdatedState(currentVideo)
    val playlist by viewModel.playlist.collectAsState()
    val audioTracks by viewModel.audioTracks.collectAsState()
    val isAudioDisabled by viewModel.isAudioDisabled.collectAsState()
    val subtitleTracks by viewModel.subtitleTracks.collectAsState()
    val subtitleFontSizeSp by viewModel.subtitleFontSizeSp.collectAsState()
    val subtitleTextColor by viewModel.subtitleTextColor.collectAsState()
    val subtitleBgOpacity by viewModel.subtitleBgOpacity.collectAsState()
    var activeCues by remember { mutableStateOf<List<androidx.media3.common.text.Cue>>(emptyList()) }

    var isPlaying by remember { mutableStateOf(true) }
    DisposableEffect(isPlaying) {
        val window = activity?.window
        if (isPlaying) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }
    var videoSize by remember { mutableStateOf(exoPlayer.videoSize) }
    var currentPosition by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var showRemainingTime by rememberSaveable { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    
    // Dialog States
    var showDecoderDialog by remember { mutableStateOf(false) }
    var showAudioTrackSheet by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showOnlineSearch by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showQueueSheet by remember { mutableStateOf(false) }

    // Subtitle Picker Launcher with Feedback
    val subPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            viewModel.applyManualSubtitle(it)
            scope.launch {
                val job = launch {
                    snackbarHostState.showSnackbar(
                        message = "Local subtitle applied!",
                        duration = SnackbarDuration.Indefinite
                    )
                }
                delay(1800L)
                snackbarHostState.currentSnackbarData?.dismiss()
                job.cancel()
            }
        }
    }

    // Playback States
    var scaleMode by rememberSaveable { mutableStateOf(VideoScaleMode.FIT) }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1.0f) }

    LaunchedEffect(exoPlayer, playbackSpeed) {
        runCatching {
            exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
        }
    }
    var isTouchLocked by rememberSaveable { mutableStateOf(false) }
    var showLockedIcon by remember { mutableStateOf(false) }
    var aspectRatioHudText by remember { mutableStateOf<String?>(null) }

    // Gesture States
    var scrubPosDelta by remember { mutableStateOf<Long?>(null) }
    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPreviewPos by remember { mutableStateOf(0L) }
    var seekActionPreviewPos by remember { mutableStateOf<Long?>(null) }
    var doubleTapAction by remember { mutableStateOf<String?>(null) }
    var doubleTapSide by remember { mutableStateOf<Alignment?>(null) }
    var centerTapFeedback by remember { mutableStateOf<Boolean?>(null) } // true=playing, false=paused

    LaunchedEffect(seekActionPreviewPos) {
        if (seekActionPreviewPos != null) {
            delay(900L)
            seekActionPreviewPos = null
        }
    }
    
    // HUD States
    var activeGesture by remember { mutableStateOf(ActiveGesture.NONE) }
    var brightnessLevel by remember { mutableStateOf(activity?.window?.attributes?.screenBrightness?.coerceIn(0f, 1f) ?: 0.5f) }
    var volumeLevel by remember { 
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).toFloat()
        val cur = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat()
        mutableStateOf(cur / max)
    }

    // Hide Controls Timeout
    LaunchedEffect(showControls, isPlaying, isTouchLocked) {
        if (showControls && isPlaying && !isTouchLocked) {
            delay(4000)
            showControls = false
        }
    }



    // Handle Resume Notification (Auto-dismisses in 4.5 seconds with "Start Over" obsidian pill)
    val resumePos by viewModel.resumePositionEvent.collectAsState()
    LaunchedEffect(resumePos) {
        if (resumePos != null) {
            delay(4500L)
            viewModel.clearResumeEvent()
        }
    }

    // Lifecycle Observer (pauses on background/screen-off only when background audio is disabled and not in PiP)
    DisposableEffect(lifecycleOwner, exoPlayer, isInPiPMode, backgroundAudioEnabled) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                runCatching {
                    if (exoPlayer.playbackState != Player.STATE_IDLE && exoPlayer.currentPosition > 0L) {
                        latestCurrentVideo?.takeIf { it.id > 0L }?.let {
                            viewModel.saveProgress(it.id, exoPlayer.currentPosition, force = false)
                        }
                    }
                }
                viewModel.onLifecyclePause(isInPiPMode)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                isPlaying = false
                android.util.Log.e(
                    "VideoPlayerScreen",
                    "Playback error [${error.errorCodeName}] (code=${error.errorCode}): ${error.message} | Cause: ${error.cause}",
                    error
                )

                val isDecoderError = error.errorCode == PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ||
                                   error.errorCode == PlaybackException.ERROR_CODE_DECODER_QUERY_FAILED ||
                                   error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                                   error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED

                val isSourceError = error.errorCode == PlaybackException.ERROR_CODE_IO_UNSPECIFIED ||
                                   error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED ||
                                   error.errorCode == PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED

                if (currentDecoderMode != DecoderMode.SW && (isDecoderError || isSourceError)) {
                    android.util.Log.w("VideoPlayerScreen", "Falling back from $currentDecoderMode to Software (FFmpeg) decoder...")
                    viewModel.fallbackToSoftwareDecoder {
                        scope.launch {
                            val job = launch {
                                snackbarHostState.showSnackbar(
                                    message = "Hardware decoder failed. Switched to Software (FFmpeg) decoder",
                                    duration = SnackbarDuration.Indefinite
                                )
                            }
                            delay(2500L)
                            snackbarHostState.currentSnackbarData?.dismiss()
                            job.cancel()
                        }
                    }
                } else {
                    val message = when {
                        isDecoderError -> "Codec unsupported on this device"
                        isSourceError -> "Unsupported or corrupted container format"
                        else -> error.localizedMessage ?: "Playback error (${error.errorCodeName})"
                    }
                    errorMessage = message

                    scope.launch {
                        snackbarHostState.showSnackbar(
                            message = message,
                            duration = SnackbarDuration.Short
                        )
                    }
                }
            }
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
            override fun onVideoSizeChanged(size: androidx.media3.common.VideoSize) {
                videoSize = size
            }
            override fun onCues(cueGroup: androidx.media3.common.text.CueGroup) {
                activeCues = cueGroup.cues
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            viewModel.stopAndClearPlayback()
        }
    }

    LaunchedEffect(aspectRatioHudText) {
        if (aspectRatioHudText != null) {
            delay(2000)
            aspectRatioHudText = null
        }
    }

    LaunchedEffect(showLockedIcon) {
        if (showLockedIcon) {
            delay(3000)
            showLockedIcon = false
        }
    }

    // Auto-dismiss double-tap seek overlay
    LaunchedEffect(doubleTapAction) {
        if (doubleTapAction != null) {
            delay(800)
            doubleTapAction = null
            doubleTapSide = null
        }
    }

    // Auto-dismiss center play/pause overlay
    LaunchedEffect(centerTapFeedback) {
        if (centerTapFeedback != null) {
            delay(700)
            centerTapFeedback = null
        }
    }

    // 0. PiP Aspect Ratio & Activity State Sync (PiP only on PiP button or onUserLeaveHint)
    LaunchedEffect(isPlaying, videoSize) {
        val rational = calculateSafePipAspectRatio(videoSize.width, videoSize.height)
        onPlayerPipStateChanged(isPlaying, rational)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            val builder = PictureInPictureParams.Builder()
                .setAspectRatio(rational)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(false)
                builder.setSeamlessResizeEnabled(true)
            }
            runCatching {
                activity.setPictureInPictureParams(builder.build())
            }.onFailure { e ->
                Log.w("VideoPlayerScreen", "Failed to set PictureInPictureParams", e)
            }
        }
    }

    LaunchedEffect(backgroundAudioEnabled) {
        onBackgroundAudioChanged(backgroundAudioEnabled)
    }

    DisposableEffect(viewModel, exoPlayer) {
        onRegisterStopPlayback {
            viewModel.pauseAndStopPlayback()
        }
        onDispose {
            onPlayerPipStateChanged(false, Rational(16, 9))
            onRegisterStopPlayback(null)
        }
    }

    // 1. UI Progress Refresh (200ms for smooth slider)
    LaunchedEffect(isPlaying, exoPlayer) {
        while (isPlaying) {
            try {
                if (exoPlayer.playbackState != Player.STATE_IDLE) {
                    currentPosition = exoPlayer.currentPosition
                    duration = exoPlayer.duration.coerceAtLeast(0L)
                }
            } catch (e: Exception) {
                // Prevent crash if player is switching/released
            }
            delay(200)
        }
    }

    // 2. Periodic Persistence (Every 5s for DB efficiency)
    LaunchedEffect(isPlaying, exoPlayer) {
        while (isPlaying) {
            delay(5000)
            try {
                if (exoPlayer.playbackState != Player.STATE_IDLE) {
                    val posMs = exoPlayer.currentPosition
                    val durMs = exoPlayer.duration
                    val shouldSave = posMs > 1_000L || (durMs > 0L && posMs >= durMs - 5_000L)
                    if (shouldSave) {
                        latestCurrentVideo?.let {
                            if (it.id > 0L) {
                                viewModel.saveProgress(it.id, posMs)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                // Prevent crash if player is switching/released
            }
        }
    }

    val handleExitPlayer: () -> Unit = {
        viewModel.stopAndClearPlayback()
        onBack()
    }

    BackHandler(enabled = !isInPiPMode) {
        handleExitPlayer()
    }

    val isAnyHudVisible = activeGesture != ActiveGesture.NONE || aspectRatioHudText != null

    Scaffold(
        snackbarHost = {
            if (!isInPiPMode) {
                SnackbarHost(
                    hostState = snackbarHostState,
                    modifier = Modifier.padding(bottom = 72.dp, start = 16.dp, end = 16.dp)
                ) { data ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = GlassSheetBg.copy(alpha = 0.95f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, GlassStroke),
                        shadowElevation = 6.dp
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                                .wrapContentWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = data.visuals.message,
                                color = TextPrimary,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            data.visuals.actionLabel?.let { action ->
                                TextButton(
                                    onClick = { data.performAction() },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text(
                                        text = action,
                                        color = AccentCyan,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        containerColor = Color.Black
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .background(Color.Black)
                .then(
                    if (!isInPiPMode) {
                        Modifier
                            .pointerInput(isTouchLocked) {
                                detectTapGestures(
                                    onTap = { 
                                        if (isTouchLocked) {
                                            showLockedIcon = true
                                        } else {
                                            showControls = !showControls 
                                        }
                                    },
                                    onDoubleTap = { offset ->
                                        if (isTouchLocked) return@detectTapGestures
                                        val width = size.width
                                        val x = offset.x
                                        when {
                                            x < width * 0.35f -> {
                                                val target = (exoPlayer.currentPosition - 10000L).coerceAtLeast(0L)
                                                exoPlayer.seekTo(target)
                                                seekActionPreviewPos = target
                                                doubleTapAction = "-10s"
                                                doubleTapSide = Alignment.CenterStart
                                            }
                                            x > width * 0.65f -> {
                                                val target = (exoPlayer.currentPosition + 10000L).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L))
                                                exoPlayer.seekTo(target)
                                                seekActionPreviewPos = target
                                                doubleTapAction = "+10s"
                                                doubleTapSide = Alignment.CenterEnd
                                            }
                                            else -> {
                                                val wasPlaying = exoPlayer.isPlaying
                                                if (wasPlaying) {
                                                    exoPlayer.pause()
                                                } else {
                                                    if (exoPlayer.playbackState == Player.STATE_IDLE) {
                                                        exoPlayer.prepare()
                                                    }
                                                    exoPlayer.play()
                                                }
                                                centerTapFeedback = !wasPlaying
                                            }
                                        }
                                    }
                                )
                            }
                            .pointerInput(isTouchLocked) {
                                if (isTouchLocked) return@pointerInput
                                val topExclusionPx = with(density) { 56.dp.toPx() }
                                val bottomExclusionPx = with(density) { 56.dp.toPx() }
                                val sideExclusionPx = with(density) { 40.dp.toPx() }

                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = false)
                                    val start = down.position
                                    val w = size.width.toFloat()
                                    val h = size.height.toFloat()

                                    // Ignore drags starting in system gesture zones (notification shade, nav bar, edge back)
                                    val inSystemGestureZone =
                                        start.y < topExclusionPx ||
                                        start.y > (h - bottomExclusionPx) ||
                                        start.x < sideExclusionPx ||
                                        start.x > (w - sideExclusionPx)
                                    if (inSystemGestureZone) return@awaitEachGesture

                                    var isVerticalDrag = false
                                    var isHorizontalDrag = false
                                    var totalDx = 0f
                                    var totalDy = 0f

                                    val dragStart = awaitTouchSlopOrCancellation(down.id) { change, over ->
                                        totalDx += over.x
                                        totalDy += over.y
                                        if (abs(totalDy) > abs(totalDx)) {
                                            isVerticalDrag = true
                                        } else {
                                            isHorizontalDrag = true
                                        }
                                        change.consume()
                                    }

                                    if (dragStart != null) {
                                        try {
                                            drag(dragStart.id) { change ->
                                                val dragAmount = change.position - change.previousPosition
                                                change.consume()
                                                if (isHorizontalDrag) {
                                                    showControls = false
                                                    activeGesture = ActiveGesture.SEEK
                                                    scrubPosDelta = (scrubPosDelta ?: 0L) + (dragAmount.x * 100).toLong()
                                                } else if (isVerticalDrag) {
                                                    showControls = false
                                                    val delta = -dragAmount.y / h
                                                    if (start.x < w / 2f) {
                                                        activeGesture = ActiveGesture.BRIGHTNESS
                                                        brightnessLevel = (brightnessLevel + delta).coerceIn(0.01f, 1f)
                                                        activity?.window?.attributes = activity?.window?.attributes?.apply {
                                                            screenBrightness = brightnessLevel
                                                        }
                                                    } else {
                                                        activeGesture = ActiveGesture.VOLUME
                                                        volumeLevel = (volumeLevel + delta).coerceIn(0f, 1f)
                                                        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                                                        audioManager.setStreamVolume(
                                                            AudioManager.STREAM_MUSIC,
                                                            (volumeLevel * maxVol).toInt(),
                                                            0
                                                        )
                                                    }
                                                }
                                            }
                                            if (isHorizontalDrag) {
                                                scrubPosDelta?.let { delta ->
                                                    val target = (exoPlayer.currentPosition + delta)
                                                        .coerceIn(0L, exoPlayer.duration.coerceAtLeast(0L))
                                                    exoPlayer.seekTo(target)
                                                }
                                            }
                                        } finally {
                                            scrubPosDelta = null
                                            activeGesture = ActiveGesture.NONE
                                        }
                                    }
                                }
                            }
                    } else Modifier
                )
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .clipToBounds(),
                contentAlignment = Alignment.Center
            ) {
                val containerW = constraints.maxWidth.toFloat()
                val containerH = constraints.maxHeight.toFloat()
                val vw = videoSize.width.toFloat()
                val vh = videoSize.height.toFloat()
                val par = if (videoSize.pixelWidthHeightRatio > 0f) videoSize.pixelWidthHeightRatio else 1f

                val surfaceModifier = if (vw > 0f && vh > 0f && containerW > 0f && containerH > 0f) {
                    val displayW = vw * par
                    val videoAspect = displayW / vh
                    val containerAspect = containerW / containerH
                    val (targetW, targetH) = when (scaleMode) {
                        VideoScaleMode.FIT -> {
                            if (videoAspect > containerAspect) {
                                containerW to (containerW / videoAspect)
                            } else {
                                (containerH * videoAspect) to containerH
                            }
                        }
                        VideoScaleMode.ZOOM -> {
                            if (videoAspect > containerAspect) {
                                (containerH * videoAspect) to containerH
                            } else {
                                containerW to (containerW / videoAspect)
                            }
                        }
                        VideoScaleMode.STRETCH -> containerW to containerH
                        VideoScaleMode.ORIGINAL -> displayW to vh
                    }
                    with(density) {
                        Modifier.requiredSize(targetW.toDp(), targetH.toDp())
                    }
                } else {
                    Modifier.fillMaxSize()
                }

                PlayerSurface(
                    player = exoPlayer,
                    surfaceType = SURFACE_TYPE_SURFACE_VIEW,
                    modifier = surfaceModifier
                )

                val subtitleText = remember(activeCues) {
                    activeCues.mapNotNull { it.text?.toString() }.joinToString("\n").trim()
                }
                if (subtitleText.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(horizontal = 24.dp, vertical = if (showControls) 136.dp else 28.dp)
                            .background(
                                color = Color.Black.copy(alpha = subtitleBgOpacity),
                                shape = RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = subtitleText,
                            color = Color(subtitleTextColor),
                            fontSize = subtitleFontSizeSp.sp,
                            fontWeight = FontWeight.Medium,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }

            if (!isInPiPMode) {
                // HUDs
                AnimatedVisibility(
                    visible = aspectRatioHudText != null,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Box(modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(horizontal = 24.dp, vertical = 12.dp)) {
                        Text(text = aspectRatioHudText ?: "", color = AccentCyan, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    }
                }

                val isSeekHudVisible = activeGesture == ActiveGesture.SEEK && scrubPosDelta != null
                val seekHudAlpha by animateFloatAsState(
                    targetValue = if (isSeekHudVisible) 1f else 0f,
                    animationSpec = tween(durationMillis = if (isSeekHudVisible) 120 else 800),
                    label = "SeekHudAlpha"
                )
                if (seekHudAlpha > 0.01f) {
                    val delta = scrubPosDelta ?: 0L
                    val targetPos = (exoPlayer.currentPosition + delta).coerceIn(0L, exoPlayer.duration.coerceAtLeast(0L))
                    Surface(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .alpha(seekHudAlpha),
                        shape = RoundedCornerShape(50),
                        color = DockBg.copy(alpha = 0.90f),
                        border = BorderStroke(1.dp, DockBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = if (delta >= 0) Icons.Rounded.FastForward else Icons.Rounded.FastRewind,
                                contentDescription = null,
                                tint = DockCyan,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = formatTime(targetPos),
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                            Text(
                                text = if (delta >= 0) "+${formatTime(delta)}" else "-${formatTime(-delta)}",
                                color = DockCyan,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 13.sp,
                                style = TextStyle(fontFeatureSettings = "tnum")
                            )
                        }
                    }
                }

                // Floating Lock Icon
                AnimatedVisibility(
                    visible = showLockedIcon,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .shadow(12.dp, CircleShape, spotColor = AccentCyan)
                            .clip(CircleShape)
                            .background(GlassCardBg)
                            .clickable { 
                                isTouchLocked = false
                                showLockedIcon = false
                                showControls = true
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.Lock, contentDescription = "Unlock", tint = AccentCyan, modifier = Modifier.size(32.dp))
                    }
                }

                // Double-Tap Seek Feedback (positioned on tapped side)
                AnimatedVisibility(
                    visible = doubleTapAction != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.5f),
                    exit = fadeOut() + scaleOut(targetScale = 0.8f),
                    modifier = Modifier
                        .align(doubleTapSide ?: Alignment.Center)
                        .padding(horizontal = 56.dp)
                ) {
                    val isBackward = doubleTapSide == Alignment.CenterStart
                    Box(
                        modifier = Modifier
                            .background(
                                Color.Black.copy(alpha = 0.55f),
                                RoundedCornerShape(28.dp)
                            )
                            .padding(horizontal = 28.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (isBackward) Icons.Rounded.FastRewind else Icons.Rounded.FastForward,
                                contentDescription = null,
                                tint = AccentCyan,
                                modifier = Modifier.size(28.dp)
                            )
                            Text(
                                text = doubleTapAction ?: "",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp
                            )
                        }
                    }
                }

                // Double-Tap Center Play/Pause Feedback
                AnimatedVisibility(
                    visible = centerTapFeedback != null,
                    enter = fadeIn() + scaleIn(initialScale = 0.5f),
                    exit = fadeOut() + scaleOut(targetScale = 1.4f),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    Box(
                        modifier = Modifier
                            .size(80.dp)
                            .shadow(16.dp, CircleShape, spotColor = AccentCyan)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.55f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (centerTapFeedback == true) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            contentDescription = if (centerTapFeedback == true) "Play" else "Pause",
                            tint = AccentCyan,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }


                val isLevelHudVisible = activeGesture == ActiveGesture.BRIGHTNESS || activeGesture == ActiveGesture.VOLUME
                var lastLevelGesture by remember { mutableStateOf(ActiveGesture.NONE) }
                LaunchedEffect(activeGesture) {
                    if (activeGesture == ActiveGesture.BRIGHTNESS || activeGesture == ActiveGesture.VOLUME) {
                        lastLevelGesture = activeGesture
                    }
                }
                val levelHudAlpha by animateFloatAsState(
                    targetValue = if (isLevelHudVisible) 1f else 0f,
                    animationSpec = tween(durationMillis = if (isLevelHudVisible) 120 else 800),
                    label = "LevelHudAlpha"
                )
                if (levelHudAlpha > 0.01f && (lastLevelGesture == ActiveGesture.BRIGHTNESS || lastLevelGesture == ActiveGesture.VOLUME)) {
                    val isBrightness = lastLevelGesture == ActiveGesture.BRIGHTNESS
                    val level = if (isBrightness) brightnessLevel else volumeLevel
                    val hudIcon = when {
                        isBrightness -> Icons.Rounded.BrightnessHigh
                        volumeLevel <= 0.01f -> Icons.Rounded.VolumeOff
                        else -> Icons.AutoMirrored.Rounded.VolumeUp
                    }
                    VibeLevelHud(
                        icon = hudIcon,
                        level = level,
                        percentage = (level * 100).toInt(),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .alpha(levelHudAlpha)
                    )
                }

                AnimatedVisibility(visible = showControls && !isTouchLocked && !isAnyHudVisible, enter = fadeIn(), exit = fadeOut()) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        // Top Bar: minimal translucent bar with back, tracked uppercase title, vertical divider, and decoder status pill
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(DockBg.copy(alpha = 0.85f), DockBg.copy(alpha = 0.4f), Color.Transparent)
                                    )
                                )
                                .padding(horizontal = 20.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = handleExitPlayer,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                            }

                            Text(
                                text = (currentVideo?.displayName ?: "VIBEFLUX VIDEO").uppercase(),
                                color = Color.White,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.4.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(horizontal = 10.dp)
                            )

                            Box(
                                modifier = Modifier
                                    .width(1.dp)
                                    .height(18.dp)
                                    .background(DockBorder)
                            )

                            Spacer(modifier = Modifier.width(12.dp))

                            val decoderDotColor = when (currentDecoderMode) {
                                DecoderMode.AUTO -> DockCyan
                                DecoderMode.HW -> Color(0xFF22C55E)
                                DecoderMode.SW -> Color(0xFFF59E0B)
                            }
                            Surface(
                                onClick = { showDecoderDialog = true },
                                shape = RoundedCornerShape(50),
                                color = DockBg.copy(alpha = 0.88f),
                                border = BorderStroke(1.dp, DockBorder)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(7.dp)
                                            .clip(CircleShape)
                                            .background(decoderDotColor)
                                    )
                                    Text(
                                        text = currentDecoderMode.badge,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            IconButton(
                                onClick = { isTouchLocked = true; showControls = false },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.LockOpen,
                                    contentDescription = "Lock",
                                    tint = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        // Bottom Floating Dock
                        Surface(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 18.dp)
                                .shadow(
                                    elevation = 18.dp,
                                    shape = RoundedCornerShape(20.dp),
                                    ambientColor = DockCyan.copy(alpha = 0.35f),
                                    spotColor = DockCyan.copy(alpha = 0.45f)
                                ),
                            shape = RoundedCornerShape(20.dp),
                            color = DockBg.copy(alpha = 0.88f),
                            border = BorderStroke(1.dp, DockBorder)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 18.dp, vertical = 12.dp)
                            ) {
                                // Dock Row 1: Tabular timestamps + sleek cyan scrubber
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = formatTime(currentPosition),
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        style = TextStyle(fontFeatureSettings = "tnum")
                                    )

                                    Slider(
                                        value = currentPosition.toFloat(),
                                        onValueChange = {
                                            val pos = it.toLong()
                                            isScrubbing = true
                                            scrubPreviewPos = pos
                                            currentPosition = pos
                                            exoPlayer.seekTo(pos)
                                        },
                                        valueRange = 0f..duration.toFloat().coerceAtLeast(1f),
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(horizontal = 12.dp),
                                        colors = SliderDefaults.colors(
                                            thumbColor = DockCyan,
                                            activeTrackColor = DockCyan,
                                            inactiveTrackColor = Color.White.copy(alpha = 0.16f)
                                        ),
                                        thumb = {
                                            Box(
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .shadow(8.dp, CircleShape, spotColor = DockCyan, ambientColor = DockCyan)
                                                    .clip(CircleShape)
                                                    .background(DockCyan)
                                                    .border(2.dp, Color.White, CircleShape)
                                            )
                                        },
                                        onValueChangeFinished = {
                                            isScrubbing = false
                                            showControls = true
                                        }
                                    )

                                    AnimatedContent(targetState = showRemainingTime, label = "RemainingToggle") { isRemaining ->
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable { showRemainingTime = !showRemainingTime }
                                                .padding(horizontal = 4.dp, vertical = 2.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            val timeText = if (isRemaining) {
                                                "-${formatTime((duration - currentPosition).coerceAtLeast(0L))}"
                                            } else {
                                                formatTime(duration)
                                            }
                                            Text(
                                                text = timeText,
                                                color = if (isRemaining) DockCyan else Color.White.copy(alpha = 0.85f),
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Medium,
                                                style = TextStyle(fontFeatureSettings = "tnum")
                                            )
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // Dock Row 2: Center transport | Right controls
                                Box(
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    // Center transport: Prev, Rewind, Glowing Play/Pause, Forward, Next
                                    Row(
                                        modifier = Modifier.align(Alignment.Center),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        IconButton(
                                            onClick = { exoPlayer.seekToPreviousMediaItem() },
                                            enabled = exoPlayer.hasPreviousMediaItem(),
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.SkipPrevious,
                                                contentDescription = "Prev",
                                                tint = if (exoPlayer.hasPreviousMediaItem()) Color.White else Color.White.copy(alpha = 0.3f),
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                val target = (exoPlayer.currentPosition - 10000L).coerceAtLeast(0L)
                                                exoPlayer.seekTo(target)
                                                seekActionPreviewPos = target
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.FastRewind,
                                                contentDescription = "Rewind 10s",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }

                                        Box(
                                            modifier = Modifier
                                                .size(50.dp)
                                                .shadow(
                                                    elevation = 14.dp,
                                                    shape = CircleShape,
                                                    ambientColor = DockCyan,
                                                    spotColor = DockCyan
                                                )
                                                .clip(CircleShape)
                                                .background(DockPlayFill)
                                                .border(1.5.dp, DockCyan, CircleShape)
                                                .clickable {
                                                    if (isPlaying) {
                                                        exoPlayer.pause()
                                                    } else {
                                                        if (exoPlayer.playbackState == Player.STATE_IDLE) {
                                                            exoPlayer.prepare()
                                                        }
                                                        exoPlayer.play()
                                                    }
                                                },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                                contentDescription = "Play/Pause",
                                                tint = Color.White,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                val target = (exoPlayer.currentPosition + 10000L).coerceAtMost(exoPlayer.duration.coerceAtLeast(0L))
                                                exoPlayer.seekTo(target)
                                                seekActionPreviewPos = target
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.FastForward,
                                                contentDescription = "Forward 10s",
                                                tint = Color.White,
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = { exoPlayer.seekToNextMediaItem() },
                                            enabled = exoPlayer.hasNextMediaItem(),
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.SkipNext,
                                                contentDescription = "Next",
                                                tint = if (exoPlayer.hasNextMediaItem()) Color.White else Color.White.copy(alpha = 0.3f),
                                                modifier = Modifier.size(24.dp)
                                            )
                                        }
                                    }

                                    // Right controls: Speed badge pill, Audio Options, CC/Subtitles, PiP, Aspect/Fullscreen
                                    Row(
                                        modifier = Modifier.align(Alignment.CenterEnd),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Surface(
                                            onClick = { showSpeedDialog = true },
                                            shape = RoundedCornerShape(50),
                                            color = Color.White.copy(alpha = 0.06f),
                                            border = BorderStroke(1.dp, DockBorder)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Speed,
                                                    contentDescription = "Speed",
                                                    tint = DockCyan,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Text(
                                                    text = "${playbackSpeed}x",
                                                    color = Color.White,
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    style = TextStyle(fontFeatureSettings = "tnum")
                                                )
                                            }
                                        }

                                        Box {
                                            IconButton(
                                                onClick = { showAudioTrackSheet = true },
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.Audiotrack,
                                                    contentDescription = "Audio Track",
                                                    tint = if (audioTracks.size > 1) DockCyan else Color.White.copy(alpha = 0.85f),
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            if (audioTracks.size > 1) {
                                                Box(
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .padding(top = 6.dp, end = 6.dp)
                                                        .size(7.dp)
                                                        .clip(CircleShape)
                                                        .background(DockCyan)
                                                )
                                            }
                                        }

                                        IconButton(onClick = { showSubtitleSheet = true }, modifier = Modifier.size(36.dp)) {
                                            Icon(
                                                Icons.Rounded.ClosedCaption,
                                                contentDescription = "Subtitles",
                                                tint = Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
                                                    runCatching {
                                                        val rational = calculateSafePipAspectRatio(exoPlayer.videoSize.width, exoPlayer.videoSize.height)
                                                        val params = PictureInPictureParams.Builder()
                                                            .setAspectRatio(rational)
                                                            .build()
                                                        activity.enterPictureInPictureMode(params)
                                                    }.onFailure { e ->
                                                        Log.w("VideoPlayerScreen", "Failed to enter Picture-in-Picture mode", e)
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.PictureInPictureAlt,
                                                contentDescription = "PiP",
                                                tint = Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }

                                        IconButton(
                                            onClick = {
                                                scaleMode = when (scaleMode) {
                                                    VideoScaleMode.FIT -> VideoScaleMode.ZOOM
                                                    VideoScaleMode.ZOOM -> VideoScaleMode.STRETCH
                                                    VideoScaleMode.STRETCH -> VideoScaleMode.ORIGINAL
                                                    VideoScaleMode.ORIGINAL -> VideoScaleMode.FIT
                                                }
                                                aspectRatioHudText = scaleMode.label
                                            },
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Icon(
                                                Icons.Rounded.AspectRatio,
                                                contentDescription = "Aspect / Scale",
                                                tint = Color.White.copy(alpha = 0.85f),
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (showQueueSheet) {
                    androidx.compose.ui.window.Dialog(onDismissRequest = { showQueueSheet = false }) {
                        Surface(
                            modifier = Modifier
                                .widthIn(max = 420.dp)
                                .heightIn(max = 420.dp),
                            shape = RoundedCornerShape(20.dp),
                            color = DockBg,
                            border = BorderStroke(1.dp, DockBorder)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Up Next (${playlist.size})",
                                        color = TextPrimary,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    IconButton(onClick = { showQueueSheet = false }, modifier = Modifier.size(28.dp)) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextTertiary, modifier = Modifier.size(18.dp))
                                    }
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(playlist.size) { index ->
                                        val item = playlist[index]
                                        val isCurrent = item.id == currentVideo?.id
                                        Surface(
                                            onClick = {
                                                runCatching {
                                                    if (exoPlayer.playbackState != Player.STATE_IDLE) {
                                                        val posMs = exoPlayer.currentPosition
                                                        val durMs = exoPlayer.duration
                                                        val shouldSave = posMs > 1_000L || (durMs > 0L && posMs >= durMs - 5_000L)
                                                        if (shouldSave) {
                                                            latestCurrentVideo?.takeIf { it.id > 0L }?.let {
                                                                viewModel.saveProgress(it.id, posMs)
                                                            }
                                                        }
                                                    }
                                                }
                                                exoPlayer.seekTo(index, 0L)
                                                showQueueSheet = false
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (isCurrent) DockPlayFill else GlassCardBg,
                                            border = BorderStroke(1.dp, if (isCurrent) DockCyan else DockBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = item.displayName,
                                                color = if (isCurrent) Color.White else TextSecondary,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                
                if (showDecoderDialog) {
                    DecoderSelectionDialog(
                        currentMode = currentDecoderMode,
                        onSelectMode = { newMode ->
                            viewModel.setDecoderMode(newMode)
                            showDecoderDialog = false
                        },
                        onDismiss = { showDecoderDialog = false }
                    )
                }

                if (showAudioTrackSheet) {
                    AudioTrackSelectionSheet(
                        tracks = audioTracks,
                        isAudioDisabled = isAudioDisabled,
                        onDismiss = { showAudioTrackSheet = false },
                        onSelectTrack = { track ->
                            viewModel.selectAudioTrack(track.group, track.trackIndex)
                            showAudioTrackSheet = false
                        },
                        onDisableAudio = {
                            viewModel.disableAudio()
                            showAudioTrackSheet = false
                        },
                        onOpenAudioSettings = {
                            showAudioTrackSheet = false
                            showAudioDialog = true
                        }
                    )
                }

                if (showAudioDialog) {
                    val currentAudioOffset by viewModel.audioOffsetMs.collectAsState()
                    val currentBoostPercent by viewModel.audioBoostPercent.collectAsState()
                    val isNightMode by viewModel.nightModeEnabled.collectAsState()
                    AudioSettingsDialog(
                        tracks = audioTracks,
                        currentOffset = currentAudioOffset,
                        boostPercent = currentBoostPercent,
                        nightModeEnabled = isNightMode,
                        backgroundAudioEnabled = backgroundAudioEnabled,
                        onDismiss = { showAudioDialog = false },
                        onSelect = { viewModel.selectAudioTrack(it); showAudioDialog = false },
                        onAdjustOffset = { viewModel.adjustAudioOffset(it) },
                        onResetOffset = { viewModel.resetAudioOffset() },
                        onBoostChange = { viewModel.setAudioBoostPercent(it) },
                        onToggleNightMode = { viewModel.setNightModeEnabled(!isNightMode) },
                        onToggleBackgroundAudio = { viewModel.setBackgroundAudioEnabled(!backgroundAudioEnabled) }
                    )
                }
                
                if (showSubtitleSheet) {
                    val currentSubOffset by viewModel.subtitleOffsetMs.collectAsState()
                    SubtitleSelectorSheet(
                        tracks = subtitleTracks,
                        currentOffset = currentSubOffset,
                        fontSizeSp = subtitleFontSizeSp,
                        textColorInt = subtitleTextColor,
                        bgOpacity = subtitleBgOpacity,
                        onDismiss = { showSubtitleSheet = false },
                        onSelect = { viewModel.selectSubtitleTrack(it); showSubtitleSheet = false },
                        onDisable = { viewModel.disableSubtitles(); showSubtitleSheet = false },
                        onSearchOnline = { 
                            showSubtitleSheet = false
                            showOnlineSearch = true 
                        },
                        onLoadLocal = {
                            showSubtitleSheet = false
                            subPickerLauncher.launch(arrayOf("text/*", "application/x-subrip", "text/vtt", "*/*"))
                        },
                        onAdjustOffset = { viewModel.adjustSubtitleOffset(it) },
                        onResetOffset = { viewModel.resetSubtitleOffset() },
                        onFontSizeChange = { viewModel.setSubtitleFontSizeSp(it) },
                        onTextColorChange = { viewModel.setSubtitleTextColor(it) },
                        onBgOpacityChange = { viewModel.setSubtitleBgOpacity(it) }
                    )
                }

                if (showOnlineSearch) {
                    val sanitizedTitle = currentVideo?.displayName?.let { SubtitleQuerySanitizer.sanitize(it) } ?: ""
                    OnlineSubtitleSearchDialog(
                        initialQuery = sanitizedTitle,
                        results = viewModel.onlineSubtitles.collectAsState().value,
                        isSearching = viewModel.isSearching.collectAsState().value,
                        onDismiss = { showOnlineSearch = false },
                        onSearch = { query, lang -> viewModel.searchOnlineSubtitles(query, lang) },
                        onDownload = { sub, onSuccess ->
                            viewModel.downloadSubtitle(sub) { 
                                onSuccess()
                                scope.launch {
                                    val job = launch {
                                        snackbarHostState.showSnackbar(
                                            message = "Subtitle downloaded & applied!",
                                            duration = SnackbarDuration.Indefinite
                                        )
                                    }
                                    delay(1800L)
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    job.cancel()
                                }
                            } 
                        }
                    )
                }

                if (showSpeedDialog) {
                    PlaybackSpeedDialog(
                        currentSpeed = playbackSpeed,
                        onDismiss = { showSpeedDialog = false },
                        onSelect = { playbackSpeed = it; showSpeedDialog = false }
                    )
                }

                val activePreviewPos: Long? = when {
                    isScrubbing -> scrubPreviewPos
                    activeGesture == ActiveGesture.SEEK && scrubPosDelta != null ->
                        (exoPlayer.currentPosition + (scrubPosDelta ?: 0L)).coerceIn(0L, duration.coerceAtLeast(0L))
                    seekActionPreviewPos != null -> seekActionPreviewPos
                    else -> null
                }
                var previewThumbnail by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
                LaunchedEffect(activePreviewPos) {
                    if (activePreviewPos == null) {
                        previewThumbnail = null
                    } else {
                        previewThumbnail = viewModel.getCachedSeekThumbnail(activePreviewPos)
                        if (previewThumbnail == null) {
                            previewThumbnail = viewModel.loadSeekThumbnail(activePreviewPos)
                        }
                    }
                }

                AnimatedVisibility(
                    visible = activePreviewPos != null,
                    enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.92f, animationSpec = tween(120)),
                    exit = fadeOut(tween(150)),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 42.dp)
                        .padding(bottom = 122.dp)
                ) {
                    activePreviewPos?.let { pos ->
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                            val cardWidth = 172.dp
                            val maxOffset = (maxWidth - cardWidth).coerceAtLeast(0.dp)
                            val fraction = if (duration > 0L) (pos.toFloat() / duration.toFloat()).coerceIn(0f, 1f) else 0.5f
                            val xOffset = maxOffset * fraction
                            SeekThumbnailPreviewCard(
                                positionMs = pos,
                                thumbnail = previewThumbnail,
                                modifier = Modifier.offset(x = xOffset)
                            )
                        }
                    }
                }

                AnimatedVisibility(
                    visible = resumePos != null,
                    enter = fadeIn() + slideInVertically { it / 2 },
                    exit = fadeOut() + slideOutVertically { it / 2 },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = if (showControls) 144.dp else 32.dp)
                ) {
                    resumePos?.let { pos ->
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = Color(0xFF0D1519).copy(alpha = 0.92f),
                            border = BorderStroke(1.dp, Color(0xFF1E2C33)),
                            shadowElevation = 10.dp
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 18.dp, end = 8.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "Resumed from ${formatTime(pos)}",
                                    color = ObsidianOnSurface,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium,
                                    style = TextStyle(fontFeatureSettings = "tnum")
                                )
                                TextButton(
                                    onClick = {
                                        exoPlayer.seekTo(0L)
                                        currentVideo?.let { viewModel.saveProgress(it.id, 0L, force = true) }
                                        viewModel.clearResumeEvent()
                                    },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                    modifier = Modifier.height(30.dp)
                                ) {
                                    Text(
                                        text = "Start Over",
                                        color = Color(0xFF22D3EE),
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold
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

@Composable
fun PlaybackSpeedDialog(currentSpeed: Float, onDismiss: () -> Unit, onSelect: (Float) -> Unit) {
    val speeds = listOf(0.25f, 0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 1.75f, 2.0f)
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .widthIn(max = 360.dp)
                .heightIn(max = 440.dp),
            shape = RoundedCornerShape(20.dp),
            color = GlassSheetBg,
            border = androidx.compose.foundation.BorderStroke(1.dp, GlassStroke)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Playback Speed", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close", tint = TextTertiary, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(speeds) { speed ->
                        val isSelected = currentSpeed == speed
                        Surface(
                            onClick = { onSelect(speed) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) AccentCyanDim.copy(alpha = 0.25f) else GlassCardBg,
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) AccentCyan.copy(alpha = 0.6f) else GlassStroke.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (speed == 1.0f) "Normal (1.0x)" else "${speed}x",
                                    color = if (isSelected) TextPrimary else TextSecondary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                if (isSelected) {
                                    Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioTrackSelectionSheet(
    tracks: List<AudioTrackInfo>,
    isAudioDisabled: Boolean,
    onDismiss: () -> Unit,
    onSelectTrack: (AudioTrackInfo) -> Unit,
    onDisableAudio: () -> Unit,
    onOpenAudioSettings: () -> Unit
) {
    val sheetSurface = Color(0xFF0D1519)
    val sheetBorder = Color(0xFF1E2C33)
    val activeFill = Color(0xFF0D323A)
    val inactiveFill = Color(0xFF151D22)
    val accentCyan = Color(0xFF06B6D4)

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
                        Icons.Rounded.Audiotrack,
                        contentDescription = null,
                        tint = accentCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Audio Track",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = onOpenAudioSettings,
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Tune,
                            contentDescription = null,
                            tint = accentCyan,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Audio Settings",
                            color = accentCyan,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = TextTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            if (tracks.size <= 1) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (tracks.isEmpty()) "No audio tracks detected" else "Only 1 audio track available",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 260.dp)
            ) {
                items(tracks) { track ->
                    val isActive = !isAudioDisabled && track.isSelected
                    Surface(
                        onClick = { onSelectTrack(track) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isActive) activeFill else inactiveFill,
                        border = BorderStroke(1.dp, if (isActive) accentCyan else sheetBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isActive) Icons.Rounded.RadioButtonChecked else Icons.Rounded.RadioButtonUnchecked,
                                contentDescription = null,
                                tint = if (isActive) accentCyan else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = track.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isActive) Color.White else TextSecondary,
                                fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isActive) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = "Selected",
                                    tint = accentCyan,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }

                item {
                    Surface(
                        onClick = onDisableAudio,
                        shape = RoundedCornerShape(12.dp),
                        color = if (isAudioDisabled) activeFill else inactiveFill,
                        border = BorderStroke(1.dp, if (isAudioDisabled) accentCyan else sheetBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isAudioDisabled) Icons.Rounded.RadioButtonChecked else Icons.Rounded.VolumeOff,
                                contentDescription = null,
                                tint = if (isAudioDisabled) accentCyan else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Disable Audio",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isAudioDisabled) Color.White else TextSecondary,
                                fontWeight = if (isAudioDisabled) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AudioSettingsDialog(
    tracks: List<AudioTrackInfo>,
    currentOffset: Long,
    boostPercent: Int,
    nightModeEnabled: Boolean,
    backgroundAudioEnabled: Boolean,
    onDismiss: () -> Unit,
    onSelect: (AudioTrackInfo) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    onBoostChange: (Int) -> Unit,
    onToggleNightMode: () -> Unit,
    onToggleBackgroundAudio: () -> Unit
) {
    val sheetInactiveBg = Color(0xFF151D22)
    val sheetActiveBg = Color(0xFF0D323A)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = DockBg,
        shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
        dragHandle = null
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = DockBorder,
                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)
                )
                .padding(horizontal = 20.dp, vertical = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.Audiotrack,
                        contentDescription = null,
                        tint = DockCyan,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        "Audio Settings",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
                IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = TextTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            // Audio Boost Slider (0% - 200%, 0 - 1500 mB)
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = sheetInactiveBg,
                border = BorderStroke(1.dp, DockBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.GraphicEq,
                                contentDescription = null,
                                tint = DockCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Volume Boost",
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "$boostPercent%",
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = DockCyan
                        )
                    }

                    Slider(
                        value = boostPercent.toFloat(),
                        onValueChange = { onBoostChange(it.toInt()) },
                        valueRange = 0f..200f,
                        colors = SliderDefaults.colors(
                            thumbColor = DockCyan,
                            activeTrackColor = DockCyan,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Pill Toggle Chips: Night Mode & Background Audio
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    onClick = onToggleNightMode,
                    shape = RoundedCornerShape(50),
                    color = if (nightModeEnabled) sheetActiveBg else sheetInactiveBg,
                    border = BorderStroke(1.dp, if (nightModeEnabled) DockCyan else DockBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.NightsStay,
                            contentDescription = null,
                            tint = if (nightModeEnabled) DockCyan else TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Night Mode",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (nightModeEnabled) Color.White else TextSecondary
                        )
                    }
                }

                Surface(
                    onClick = onToggleBackgroundAudio,
                    shape = RoundedCornerShape(50),
                    color = if (backgroundAudioEnabled) sheetActiveBg else sheetInactiveBg,
                    border = BorderStroke(1.dp, if (backgroundAudioEnabled) DockCyan else DockBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            Icons.Rounded.Headphones,
                            contentDescription = null,
                            tint = if (backgroundAudioEnabled) DockCyan else TextSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Background Audio",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (backgroundAudioEnabled) Color.White else TextSecondary
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Audio Sync Timing Adjuster
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = sheetInactiveBg,
                border = BorderStroke(1.dp, DockBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Audio Sync", style = MaterialTheme.typography.labelMedium, color = DockCyan)

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            onClick = { onAdjustOffset(-50L) },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Remove, contentDescription = "-50ms", tint = TextPrimary, modifier = Modifier.size(14.dp))
                            }
                        }

                        Text(
                            text = "${if (currentOffset >= 0) "+" else ""}${currentOffset}ms",
                            style = TextStyle(fontFeatureSettings = "tnum"),
                            fontSize = 12.sp,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )

                        Surface(
                            onClick = { onAdjustOffset(50L) },
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.08f),
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Rounded.Add, contentDescription = "+50ms", tint = TextPrimary, modifier = Modifier.size(14.dp))
                            }
                        }

                        if (currentOffset != 0L) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "RESET",
                                fontSize = 10.sp,
                                color = DockCyan,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { onResetOffset() }
                                    .padding(4.dp)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Audio Tracks List
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 180.dp)
            ) {
                items(tracks) { track ->
                    val isSelected = track.isSelected
                    Surface(
                        onClick = { onSelect(track) },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) sheetActiveBg else sheetInactiveBg,
                        border = BorderStroke(1.dp, if (isSelected) DockCyan else DockBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = if (isSelected) DockCyan else TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = track.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isSelected) TextPrimary else TextSecondary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (isSelected) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = DockCyan,
                                    modifier = Modifier.size(16.dp)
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

@Composable
fun VibeLevelHud(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    level: Float,
    percentage: Int,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = DockBg.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, DockBorder),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = DockCyan,
                modifier = Modifier.size(20.dp)
            )
            Box(
                modifier = Modifier
                    .width(110.dp)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(level.coerceIn(0f, 1f))
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(DockCyan)
                )
            }
            Text(
                text = "$percentage%",
                color = TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

@Composable
private fun SeekThumbnailPreviewCard(
    positionMs: Long,
    thumbnail: android.graphics.Bitmap?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = Color(0xFF0D1519).copy(alpha = 0.92f),
        border = BorderStroke(1.dp, Color(0xFF1E2C33)),
        shadowElevation = 12.dp
    ) {
        Column(
            modifier = Modifier.padding(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .width(160.dp)
                    .height(90.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF070B0E)),
                contentAlignment = Alignment.Center
            ) {
                if (thumbnail != null && !thumbnail.isRecycled) {
                    Image(
                        bitmap = thumbnail.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    CircularProgressIndicator(
                        color = DockCyan,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = formatTime(positionMs),
                color = Color.White,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                style = TextStyle(fontFeatureSettings = "tnum")
            )
        }
    }
}

private fun formatTime(timeMs: Long): String {
    val totalSeconds = timeMs / 1000
    val seconds = totalSeconds % 60
    val minutes = (totalSeconds / 60) % 60
    val hours = totalSeconds / 3600
    return if (hours > 0) String.format(Locale.getDefault(), "%d:%02d:%02d", hours, minutes, seconds)
    else String.format(Locale.getDefault(), "%02d:%02d", minutes, seconds)
}

/**
 * Calculates a safe aspect ratio for Picture-in-Picture mode compliant with Android OS bounds.
 * Android OS enforces hard bounds on PiP aspect ratios:
 * - Minimum aspect ratio: 0.418410f (~1:2.39)
 * - Maximum aspect ratio: 2.390000f (2.39:1)
 *
 * Passing values outside this range triggers [IllegalArgumentException].
 */
fun calculateSafePipAspectRatio(width: Int, height: Int): Rational {
    if (width <= 0 || height <= 0) {
        return Rational(16, 9)
    }

    val minRatio = 0.418410f
    val maxRatio = 2.390000f
    val floatRatio = width.toFloat() / height.toFloat()
    val clampedRatio = floatRatio.coerceIn(minRatio, maxRatio)

    return when {
        floatRatio > maxRatio -> Rational(239, 100)
        floatRatio < minRatio -> Rational(100, 239)
        else -> Rational(width, height)
    }
}
