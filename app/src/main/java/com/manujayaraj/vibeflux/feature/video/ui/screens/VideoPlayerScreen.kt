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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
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
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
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

enum class HudType { BRIGHTNESS, VOLUME, SEEK }

@OptIn(ExperimentalMaterial3Api::class, UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    folderPath: String,
    videoId: Long,
    directUri: Uri? = null,
    startFromBeginning: Boolean = false,
    onBack: () -> Unit,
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
        val insetsController = WindowCompat.getInsetsController(window, window.decorView)
        insetsController.hide(WindowInsetsCompat.Type.systemBars())
        insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE

        if (!isInPiPMode) {
            activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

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
            
            // Disable Auto-PiP when leaving player
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                runCatching {
                    activity.setPictureInPictureParams(
                        PictureInPictureParams.Builder().setAutoEnterEnabled(false).build()
                    )
                }.onFailure { e ->
                    Log.w("VideoPlayerScreen", "Failed to reset Auto-PiP params", e)
                }
            }
        }
    }

    // 2. Controller Initialization
    val playerController = remember { VideoPlayerController(context) }
    val currentDecoderMode by viewModel.decoderMode.collectAsState()
    var exoPlayer by remember { mutableStateOf(playerController.getPlayer(currentDecoderMode)) }
    
    val currentVideo by viewModel.currentVideo.collectAsState()
    val audioTracks by viewModel.audioTracks.collectAsState()
    val subtitleTracks by viewModel.subtitleTracks.collectAsState()

    var isPlaying by remember { mutableStateOf(true) }
    var videoSize by remember { mutableStateOf(exoPlayer.videoSize) }
    var currentPosition by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var showRemainingTime by rememberSaveable { mutableStateOf(false) }
    var showControls by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    
    // Dialog States
    var showDecoderDialog by remember { mutableStateOf(false) }
    var showAudioDialog by remember { mutableStateOf(false) }
    var showSubtitleSheet by remember { mutableStateOf(false) }
    var showOnlineSearch by remember { mutableStateOf(false) }
    var showSpeedDialog by remember { mutableStateOf(false) }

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
    var resizeMode by rememberSaveable { mutableIntStateOf(AspectRatioFrameLayout.RESIZE_MODE_FIT) }
    var playbackSpeed by rememberSaveable { mutableFloatStateOf(1.0f) }
    var isTouchLocked by rememberSaveable { mutableStateOf(false) }
    var showLockedIcon by remember { mutableStateOf(false) }
    var aspectRatioHudText by remember { mutableStateOf<String?>(null) }

    // Gesture States
    var scrubPosDelta by remember { mutableStateOf<Long?>(null) }
    var doubleTapAction by remember { mutableStateOf<String?>(null) }
    var doubleTapSide by remember { mutableStateOf<Alignment?>(null) }
    var centerTapFeedback by remember { mutableStateOf<Boolean?>(null) } // true=playing, false=paused
    
    // HUD States
    var activeHudType by remember { mutableStateOf<HudType?>(null) }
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



    // Handle Resume Notification (Auto-dismisses in 5 seconds with "Start from beginning" action)
    val resumePos by viewModel.resumePositionEvent.collectAsState()
    LaunchedEffect(resumePos) {
        resumePos?.let { pos ->
            val job = launch {
                val result = snackbarHostState.showSnackbar(
                    message = "Resumed from ${formatTime(pos)}",
                    actionLabel = "Start from beginning",
                    duration = SnackbarDuration.Indefinite
                )
                if (result == SnackbarResult.ActionPerformed) {
                    exoPlayer.seekTo(0L)
                    currentVideo?.let { viewModel.saveProgress(it.id, 0L) }
                }
            }
            delay(5000L)
            snackbarHostState.currentSnackbarData?.dismiss()
            job.cancel()
            viewModel.clearResumeEvent()
        }
    }

    // Lifecycle Observer
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) {
                currentVideo?.let { viewModel.saveProgress(it.id, exoPlayer.currentPosition) }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Player Setup
    LaunchedEffect(Unit) {
        if (directUri != null) {
            viewModel.initExternalUri(directUri, playerController)
        } else {
            viewModel.initPlaylist(folderPath, videoId, playerController, startFromBeginning)
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            playerController.release()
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
                        exoPlayer = playerController.getPlayer(DecoderMode.SW)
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
        }
        exoPlayer.addListener(listener)
        onDispose {
            currentVideo?.let { viewModel.saveProgress(it.id, exoPlayer.currentPosition) }
            exoPlayer.removeListener(listener)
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

    // 0. Auto PiP Management
    LaunchedEffect(isPlaying, videoSize) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && activity != null) {
            val rational = calculateSafePipAspectRatio(videoSize.width, videoSize.height)
            
            val builder = PictureInPictureParams.Builder()
                .setAspectRatio(rational)
            
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                builder.setAutoEnterEnabled(isPlaying)
                builder.setSeamlessResizeEnabled(true)
            }
            
            runCatching {
                activity.setPictureInPictureParams(builder.build())
            }.onFailure { e ->
                Log.w("VideoPlayerScreen", "Failed to set PictureInPictureParams", e)
            }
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
                if (exoPlayer.playbackState != Player.STATE_IDLE && exoPlayer.currentPosition > 0) {
                    currentVideo?.let {
                        if (it.id > 0) {
                            viewModel.saveProgress(it.id, exoPlayer.currentPosition)
                        }
                    }
                }
            } catch (e: Exception) {
                // Prevent crash if player is switching/released
            }
        }
    }

    BackHandler(enabled = !isInPiPMode) {
        currentVideo?.let { viewModel.saveProgress(it.id, exoPlayer.currentPosition) }
        onBack()
    }

    val isAnyHudVisible = activeHudType != null || aspectRatioHudText != null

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
                                                exoPlayer.seekTo((exoPlayer.currentPosition - 10000L).coerceAtLeast(0))
                                                doubleTapAction = "-10s"
                                                doubleTapSide = Alignment.CenterStart
                                            }
                                            x > width * 0.65f -> {
                                                exoPlayer.seekTo((exoPlayer.currentPosition + 10000L).coerceAtMost(exoPlayer.duration))
                                                doubleTapAction = "+10s"
                                                doubleTapSide = Alignment.CenterEnd
                                            }
                                            else -> {
                                                val wasPlaying = exoPlayer.isPlaying
                                                if (wasPlaying) exoPlayer.pause() else exoPlayer.play()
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
                                                    activeHudType = HudType.SEEK
                                                    scrubPosDelta = (scrubPosDelta ?: 0L) + (dragAmount.x * 100).toLong()
                                                } else if (isVerticalDrag) {
                                                    showControls = false
                                                    val delta = -dragAmount.y / h
                                                    if (start.x < w / 2f) {
                                                        activeHudType = HudType.BRIGHTNESS
                                                        brightnessLevel = (brightnessLevel + delta).coerceIn(0.01f, 1f)
                                                        activity?.window?.attributes = activity?.window?.attributes?.apply {
                                                            screenBrightness = brightnessLevel
                                                        }
                                                    } else {
                                                        activeHudType = HudType.VOLUME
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
                                            activeHudType = null
                                        }
                                    }
                                }
                            }
                    } else Modifier
                )
        ) {
            AndroidView(
                factory = { ctx -> 
                    PlayerView(ctx).apply { 
                        player = exoPlayer
                        useController = false
                        setShowBuffering(PlayerView.SHOW_BUFFERING_NEVER)
                        setBackgroundColor(android.graphics.Color.BLACK)
                        this.resizeMode = resizeMode
                    } 
                },
                update = { view ->
                    if (view.player != exoPlayer) {
                        view.player = exoPlayer
                    }
                    view.resizeMode = resizeMode
                    try {
                        exoPlayer.playbackParameters = PlaybackParameters(playbackSpeed)
                    } catch (e: Exception) {
                        // Prevent crash if player is switching
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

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

                AnimatedVisibility(
                    visible = activeHudType == HudType.SEEK && scrubPosDelta != null,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    scrubPosDelta?.let { delta ->
                        val targetPos = (exoPlayer.currentPosition + delta).coerceIn(0, exoPlayer.duration)
                        Box(modifier = Modifier.background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(12.dp)).padding(horizontal = 24.dp, vertical = 12.dp), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(text = formatTime(targetPos), color = Color.White, fontWeight = FontWeight.Black, fontSize = 24.sp)
                                Text(text = if (delta >= 0) "+${formatTime(delta)}" else "-${formatTime(-delta)}", color = AccentCyan, fontSize = 14.sp)
                            }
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
                        Icon(Icons.Default.Lock, contentDescription = "Unlock", tint = AccentCyan, modifier = Modifier.size(32.dp))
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
                                imageVector = if (isBackward) Icons.Default.FastRewind else Icons.Default.FastForward,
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
                            imageVector = if (centerTapFeedback == true) Icons.Default.PlayArrow else Icons.Default.Pause,
                            contentDescription = if (centerTapFeedback == true) "Play" else "Pause",
                            tint = AccentCyan,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }


                AnimatedVisibility(
                    visible = activeHudType != null && activeHudType != HudType.SEEK,
                    enter = fadeIn() + scaleIn(initialScale = 0.8f),
                    exit = fadeOut() + scaleOut(targetScale = 0.8f),
                    modifier = Modifier.align(Alignment.Center)
                ) {
                    val level = if (activeHudType == HudType.BRIGHTNESS) brightnessLevel else volumeLevel
                    val icon = if (activeHudType == HudType.BRIGHTNESS) "☀️" 
                               else if (volumeLevel == 0f) "🔇" else "🔊"
                    val accentColor = if (activeHudType == HudType.BRIGHTNESS) AccentCyan else AccentPurple
                    VibeLevelHud(icon = icon, level = level, percentage = (level * 100).toInt(), accentColor = accentColor)
                }

                AnimatedVisibility(visible = showControls && !isTouchLocked && !isAnyHudVisible, enter = fadeIn(), exit = fadeOut()) {
                    Box(modifier = Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent, Color.Black.copy(alpha = 0.7f))))) {
                        // Top Bar
                        Row(modifier = Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { currentVideo?.let { viewModel.saveProgress(it.id, exoPlayer.currentPosition) }; onBack() }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                            }
                            Text(text = currentVideo?.displayName ?: "", color = Color.White, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 8.dp))
                            
                            IconButton(onClick = {
                                resizeMode = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> AspectRatioFrameLayout.RESIZE_MODE_ZOOM
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> AspectRatioFrameLayout.RESIZE_MODE_FILL
                                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> AspectRatioFrameLayout.RESIZE_MODE_FIXED_WIDTH
                                    else -> AspectRatioFrameLayout.RESIZE_MODE_FIT
                                }
                                aspectRatioHudText = when (resizeMode) {
                                    AspectRatioFrameLayout.RESIZE_MODE_FIT -> "Fit to Screen"
                                    AspectRatioFrameLayout.RESIZE_MODE_ZOOM -> "Crop / Zoom"
                                    AspectRatioFrameLayout.RESIZE_MODE_FILL -> "Stretch"
                                    else -> "Original (100%)"
                                }
                            }) { Icon(Icons.Default.AspectRatio, contentDescription = "Scale", tint = Color.White) }
                            
                            IconButton(onClick = { showSpeedDialog = true }) { 
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Speed, contentDescription = "Speed", tint = Color.White)
                                    Text("${playbackSpeed}x", fontSize = 8.sp, color = AccentCyan, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 18.dp))
                                }
                            }
                            
                            // Decoder Selection Button (matches top bar icon style)
                            IconButton(onClick = { showDecoderDialog = true }) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Memory, contentDescription = "Decoder", tint = Color.White)
                                    Text(
                                        text = currentDecoderMode.badge,
                                        fontSize = 8.sp,
                                        color = when (currentDecoderMode) {
                                            DecoderMode.AUTO -> AccentCyan
                                            DecoderMode.HW -> AccentPurple
                                            DecoderMode.SW -> AccentRed
                                        },
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(top = 18.dp)
                                    )
                                }
                            }

                            IconButton(onClick = { showAudioDialog = true }) { Icon(Icons.Default.Headset, contentDescription = "Audio", tint = Color.White) }
                            IconButton(onClick = { showSubtitleSheet = true }) { Icon(Icons.Default.Subtitles, contentDescription = "Subtitles", tint = Color.White) }
                            
                            IconButton(onClick = { isTouchLocked = true; showControls = false }) {
                                Icon(Icons.Default.LockOpen, contentDescription = "Lock", tint = Color.White)
                            }

                            IconButton(onClick = {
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
                            }) {
                                Icon(Icons.Default.PictureInPicture, contentDescription = "PiP", tint = Color.White)
                            }
                        }

                        // Center Controls
                        Row(modifier = Modifier.align(Alignment.Center), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(64.dp)) {
                            IconButton(onClick = { exoPlayer.seekToPreviousMediaItem() }, enabled = exoPlayer.hasPreviousMediaItem()) {
                                Icon(Icons.Default.SkipPrevious, contentDescription = "Prev", tint = if (exoPlayer.hasPreviousMediaItem()) Color.White else Color.Gray, modifier = Modifier.size(40.dp))
                            }
                            Box(modifier = Modifier.size(72.dp).shadow(12.dp, CircleShape).clip(CircleShape).background(AccentCyan).clickable { if (isPlaying) exoPlayer.pause() else exoPlayer.play() }, contentAlignment = Alignment.Center) {
                                Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "Play/Pause", tint = Color.Black, modifier = Modifier.size(40.dp))
                            }
                            IconButton(onClick = { exoPlayer.seekToNextMediaItem() }, enabled = exoPlayer.hasNextMediaItem()) {
                                Icon(Icons.Default.SkipNext, contentDescription = "Next", tint = if (exoPlayer.hasNextMediaItem()) Color.White else Color.Gray, modifier = Modifier.size(40.dp))
                            }
                        }

                        // Bottom Bar
                        Column(modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 32.dp, vertical = 24.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Text(text = formatTime(currentPosition), color = Color.White, fontSize = 12.sp)
                                Slider(
                                    value = currentPosition.toFloat(), 
                                    onValueChange = { 
                                        currentPosition = it.toLong()
                                        exoPlayer.seekTo(it.toLong()) 
                                    }, 
                                    valueRange = 0f..duration.toFloat().coerceAtLeast(1f), 
                                    modifier = Modifier.weight(1f).padding(horizontal = 16.dp), 
                                    colors = SliderDefaults.colors(thumbColor = AccentCyan, activeTrackColor = AccentCyan, inactiveTrackColor = Color.White.copy(alpha = 0.24f)),
                                    onValueChangeFinished = { showControls = true }
                                )
                                AnimatedContent(targetState = showRemainingTime, label = "RemainingToggle") { isRemaining ->
                                    Box(modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { showRemainingTime = !showRemainingTime }.padding(horizontal = 6.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                                        val timeText = if (isRemaining) "-${formatTime((duration - currentPosition).coerceAtLeast(0L))}" else formatTime(duration)
                                        Text(text = timeText, color = if (isRemaining) AccentCyan else Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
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
                            viewModel.setDecoderMode(newMode) { newPlayer ->
                                exoPlayer = newPlayer
                            }
                            showDecoderDialog = false
                        },
                        onDismiss = { showDecoderDialog = false }
                    )
                }

                if (showAudioDialog) {
                    val currentAudioOffset by viewModel.audioOffsetMs.collectAsState()
                    AudioSettingsDialog(
                        tracks = audioTracks,
                        currentOffset = currentAudioOffset,
                        onDismiss = { showAudioDialog = false },
                        onSelect = { viewModel.selectAudioTrack(it); showAudioDialog = false },
                        onAdjustOffset = { viewModel.adjustAudioOffset(it) },
                        onResetOffset = { viewModel.resetAudioOffset() }
                    )
                }
                
                if (showSubtitleSheet) {
                    val currentSubOffset by viewModel.subtitleOffsetMs.collectAsState()
                    SubtitleSelectorSheet(
                        tracks = subtitleTracks,
                        currentOffset = currentSubOffset,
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
                        onResetOffset = { viewModel.resetSubtitleOffset() }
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
                        Icon(Icons.Default.Speed, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Playback Speed", style = MaterialTheme.typography.titleMedium, color = TextPrimary, fontWeight = FontWeight.Bold)
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextTertiary, modifier = Modifier.size(18.dp))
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
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(16.dp))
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
fun AudioSettingsDialog(
    tracks: List<AudioTrackInfo>,
    currentOffset: Long,
    onDismiss: () -> Unit,
    onSelect: (AudioTrackInfo) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit
) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .widthIn(max = 420.dp)
                .heightIn(max = 460.dp),
            shape = RoundedCornerShape(20.dp),
            color = GlassSheetBg,
            border = androidx.compose.foundation.BorderStroke(1.dp, GlassStroke)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Audiotrack, contentDescription = null, tint = AccentCyan, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            "Audio Settings",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextTertiary, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Compact Audio Sync Timing Adjuster HUD
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = GlassCardBg,
                    border = androidx.compose.foundation.BorderStroke(1.dp, GlassStroke.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Audio Sync", style = MaterialTheme.typography.labelSmall, color = AccentCyan)

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                onClick = { onAdjustOffset(-50L) },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Remove, contentDescription = "-50ms", tint = TextPrimary, modifier = Modifier.size(14.dp))
                                }
                            }

                            Text(
                                text = "${if (currentOffset >= 0) "+" else ""}${currentOffset}ms",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp)
                            )

                            Surface(
                                onClick = { onAdjustOffset(50L) },
                                shape = CircleShape,
                                color = Color.White.copy(alpha = 0.08f),
                                modifier = Modifier.size(26.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(Icons.Default.Add, contentDescription = "+50ms", tint = TextPrimary, modifier = Modifier.size(14.dp))
                                }
                            }

                            if (currentOffset != 0L) {
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "RESET",
                                    fontSize = 10.sp,
                                    color = AccentPurple,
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

                // Compact Tracks List
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    items(tracks) { track ->
                        val isSelected = track.isSelected
                        Surface(
                            onClick = { onSelect(track) },
                            shape = RoundedCornerShape(10.dp),
                            color = if (isSelected) AccentCyanDim.copy(alpha = 0.25f) else GlassCardBg,
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (isSelected) AccentCyan.copy(alpha = 0.6f) else GlassStroke.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.VolumeUp,
                                    contentDescription = null,
                                    tint = if (isSelected) AccentCyan else TextSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = track.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (isSelected) TextPrimary else TextSecondary,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    modifier = Modifier.weight(1f),
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                                if (isSelected) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = AccentCyan,
                                        modifier = Modifier.size(16.dp)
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
fun VibeLevelHud(icon: String, level: Float, percentage: Int, accentColor: Color) {
    Surface(shape = RoundedCornerShape(18.dp), color = GlassSheetBg.copy(alpha = 0.9f), border = androidx.compose.foundation.BorderStroke(1.dp, GlassStroke), modifier = Modifier.size(width = 80.dp, height = 160.dp)) {
        Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
            Text(icon, fontSize = 24.sp)
            Box(modifier = Modifier.width(6.dp).height(80.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.1f))) {
                Box(modifier = Modifier.fillMaxWidth().fillMaxHeight(level).align(Alignment.BottomCenter).background(accentColor).shadow(8.dp, CircleShape, spotColor = accentColor))
            }
            Text(text = "$percentage%", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Bold)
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
