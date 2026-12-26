package com.manujayaraj.vibeflux.feature.video.ui.viewmodel

import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.ListenableFuture
import com.manujayaraj.vibeflux.feature.video.controller.DecoderMode
import com.manujayaraj.vibeflux.feature.video.controller.SeekThumbnailProvider
import com.manujayaraj.vibeflux.feature.video.controller.VideoPlayerController
import com.manujayaraj.vibeflux.feature.video.data.VideoMediaScannerRepository
import com.manujayaraj.vibeflux.feature.video.data.VideoSettingsManager
import com.manujayaraj.vibeflux.feature.video.data.db.VideoDatabase
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.feature.video.data.subtitle.OnlineSubtitle
import com.manujayaraj.vibeflux.feature.video.data.subtitle.OnlineSubtitleRepository
import com.manujayaraj.vibeflux.feature.video.data.subtitle.ProviderStatus
import com.manujayaraj.vibeflux.feature.video.data.subtitle.SubtitleDownloader
import com.manujayaraj.vibeflux.feature.video.service.VideoPlaybackService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/**
 * Maps common video file extensions to their MIME types so ExoPlayer
 * can skip container sniffing — critical for MKV/WebM/AVI via content:// URIs.
 */
private fun mimeTypeForExtension(filePath: String): String? {
    return when (filePath.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
        "mkv" -> MimeTypes.VIDEO_MATROSKA
        "webm" -> MimeTypes.VIDEO_WEBM
        "mp4", "m4v" -> MimeTypes.VIDEO_MP4
        "avi" -> "video/x-msvideo"
        "3gp" -> "video/3gpp"
        "3g2" -> "video/3gpp2"
        "flv" -> MimeTypes.VIDEO_FLV
        "ts", "mts", "m2ts" -> MimeTypes.VIDEO_MP2T
        "mov" -> MimeTypes.VIDEO_MP4 // MOV shares container structure with MP4
        "m3u8" -> MimeTypes.APPLICATION_M3U8
        "mpd" -> MimeTypes.APPLICATION_MPD
        else -> null // Let ExoPlayer sniff
    }
}

data class AudioTrackInfo(
    val group: Tracks.Group,
    val groupIndex: Int,
    val trackIndex: Int,
    val label: String,
    val language: String?,
    val channelCount: Int,
    val mimeType: String?,
    val isSelected: Boolean
)

data class SubtitleTrackInfo(
    val type: SubtitleType,
    val uri: Uri? = null,
    val groupIndex: Int = -1,
    val trackIndex: Int = -1,
    val label: String,
    val language: String? = null,
    val mimeType: String? = null,
    val isSelected: Boolean = false
)

enum class SubtitleType { EMBEDDED, SIDECAR, MANUAL, ONLINE }

class VideoPlayerViewModel(application: Application) : AndroidViewModel(application) {

    private val database = VideoDatabase.getDatabase(application)
    private val dao = database.videoFileDao()
    private val settingsManager = VideoSettingsManager(application)
    private val repository = VideoMediaScannerRepository(application, dao, settingsManager)
    private val subtitleRepository = OnlineSubtitleRepository()
    private val subtitleDownloader = SubtitleDownloader()
    private val sidecarHelper = VideoPlayerController(application)
    private val seekThumbnailProvider = SeekThumbnailProvider(application)

    val backgroundAudioEnabled: StateFlow<Boolean> = settingsManager.backgroundAudioEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val audioBoostPercent: StateFlow<Int> = settingsManager.audioBoostPercent
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    val nightModeEnabled: StateFlow<Boolean> = settingsManager.nightModeEnabled
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    val subtitleFontSizeSp: StateFlow<Float> = settingsManager.subtitleFontSizeSp
        .stateIn(viewModelScope, SharingStarted.Eagerly, 18f)

    val subtitleTextColor: StateFlow<Int> = settingsManager.subtitleTextColor
        .stateIn(viewModelScope, SharingStarted.Eagerly, android.graphics.Color.WHITE)

    val subtitleBgOpacity: StateFlow<Float> = settingsManager.subtitleBgOpacity
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0.6f)

    private val _providerStatuses = MutableStateFlow<List<ProviderStatus>>(emptyList())
    val providerStatuses: StateFlow<List<ProviderStatus>> = _providerStatuses.asStateFlow()

    private val _mediaController = MutableStateFlow<MediaController?>(null)
    val mediaController: StateFlow<MediaController?> = _mediaController.asStateFlow()

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private val pendingControllerActions = ArrayDeque<(MediaController) -> Unit>()
    private var listenerAttachedPlayer: Player? = null

    private val _playlist = MutableStateFlow<List<VideoFile>>(emptyList())
    val playlist: StateFlow<List<VideoFile>> = _playlist.asStateFlow()

    private val _currentVideo = MutableStateFlow<VideoFile?>(null)
    val currentVideo: StateFlow<VideoFile?> = _currentVideo.asStateFlow()

    private val _decoderMode = MutableStateFlow(DecoderMode.AUTO)
    val decoderMode: StateFlow<DecoderMode> = _decoderMode.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<AudioTrackInfo>>(emptyList())
    val audioTracks: StateFlow<List<AudioTrackInfo>> = _audioTracks.asStateFlow()

    private val _isAudioDisabled = MutableStateFlow(false)
    val isAudioDisabled: StateFlow<Boolean> = _isAudioDisabled.asStateFlow()

    private val _subtitleTracks = MutableStateFlow<List<SubtitleTrackInfo>>(emptyList())
    val subtitleTracks: StateFlow<List<SubtitleTrackInfo>> = _subtitleTracks.asStateFlow()

    private val _onlineSubtitles = MutableStateFlow<List<OnlineSubtitle>>(emptyList())
    val onlineSubtitles: StateFlow<List<OnlineSubtitle>> = _onlineSubtitles.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _subtitleOffsetMs = MutableStateFlow(0L)
    val subtitleOffsetMs: StateFlow<Long> = _subtitleOffsetMs.asStateFlow()

    private val _audioOffsetMs = MutableStateFlow(0L)
    val audioOffsetMs: StateFlow<Long> = _audioOffsetMs.asStateFlow()

    private val _resumePositionEvent = MutableStateFlow<Long?>(null)
    val resumePositionEvent: StateFlow<Long?> = _resumePositionEvent.asStateFlow()

    private var player: Player? = null
    private var hasPlaybackStarted: Boolean = false
    private var expectedStartPositionMs: Long = 0L
    private var hasReleasedPlayback: Boolean = false
    private var lastKnownValidPositionMs: Long = 0L
    private var progressSyncJob: Job? = null
    private val persistenceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        connectToService()
    }

    private fun connectToService() {
        val context = getApplication<Application>()
        val sessionToken = SessionToken(context, ComponentName(context, VideoPlaybackService::class.java))
        val future = MediaController.Builder(context, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching { future.get() }.onSuccess { controller ->
                _mediaController.value = controller
                player = controller
                setupPlayerListener(controller)
                updateTracks(controller.currentTracks)
                syncAudioEnhancementToService(audioBoostPercent.value, nightModeEnabled.value)
                while (pendingControllerActions.isNotEmpty()) {
                    pendingControllerActions.removeFirst().invoke(controller)
                }
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun withController(action: (MediaController) -> Unit) {
        val current = _mediaController.value
        if (current != null) {
            action(current)
        } else {
            pendingControllerActions.addLast(action)
        }
    }

    fun setBackgroundAudioEnabled(enabled: Boolean) {
        viewModelScope.launch {
            settingsManager.setBackgroundAudioEnabled(enabled)
        }
    }

    fun setAudioBoostPercent(percent: Int) {
        val clamped = percent.coerceIn(0, 200)
        syncAudioEnhancementToService(clamped, nightModeEnabled.value)
        viewModelScope.launch {
            settingsManager.setAudioBoostPercent(clamped)
        }
    }

    fun setNightModeEnabled(enabled: Boolean) {
        syncAudioEnhancementToService(audioBoostPercent.value, enabled)
        viewModelScope.launch {
            settingsManager.setNightModeEnabled(enabled)
        }
    }

    fun setSubtitleFontSizeSp(sizeSp: Float) {
        viewModelScope.launch { settingsManager.setSubtitleFontSizeSp(sizeSp) }
    }

    fun setSubtitleTextColor(color: Int) {
        viewModelScope.launch { settingsManager.setSubtitleTextColor(color) }
    }

    fun setSubtitleBgOpacity(opacity: Float) {
        viewModelScope.launch { settingsManager.setSubtitleBgOpacity(opacity) }
    }

    private fun syncAudioEnhancementToService(boostPercent: Int, nightMode: Boolean) {
        _mediaController.value?.sendCustomCommand(
            SessionCommand(VideoPlaybackService.ACTION_SET_AUDIO_ENHANCEMENT, Bundle.EMPTY),
            Bundle().apply {
                putInt(VideoPlaybackService.EXTRA_BOOST_PERCENT, boostPercent)
                putBoolean(VideoPlaybackService.EXTRA_NIGHT_MODE, nightMode)
            }
        )
    }

    fun onLifecyclePause(isInPiPMode: Boolean) {
        val activePlayer = player ?: _mediaController.value
        val state = activePlayer?.playbackState ?: Player.STATE_IDLE
        val pos = activePlayer?.currentPosition ?: 0L
        if (state != Player.STATE_IDLE && pos > 0L) {
            lastKnownValidPositionMs = pos
        }
        val effectivePos = if (pos > 0L) pos else lastKnownValidPositionMs
        if (state != Player.STATE_IDLE && effectivePos > 0L) {
            _currentVideo.value?.let { saveProgress(it.id, effectivePos, force = false) }
        }
        if (!isInPiPMode && !backgroundAudioEnabled.value) {
            stopPeriodicProgressSync()
            player?.pause()
        }
    }

    fun pauseAndStopPlayback() {
        stopPeriodicProgressSync()
        val activePlayer = player ?: _mediaController.value
        val state = activePlayer?.playbackState ?: Player.STATE_IDLE
        val pos = activePlayer?.currentPosition ?: 0L
        if (state != Player.STATE_IDLE && pos > 0L) {
            lastKnownValidPositionMs = pos
        }
        val effectivePos = if (pos > 0L) pos else lastKnownValidPositionMs
        if (state != Player.STATE_IDLE && effectivePos > 0L) {
            _currentVideo.value?.let { saveProgress(it.id, effectivePos, force = false) }
        }
        activePlayer?.let {
            it.pause()
            it.stop()
        }
    }

    fun stopAndClearPlayback() {
        if (hasReleasedPlayback) return
        hasReleasedPlayback = true
        stopPeriodicProgressSync()
        val activePlayer = player ?: _mediaController.value
        val state = activePlayer?.playbackState
        val pos = activePlayer?.currentPosition ?: 0L
        if (state != Player.STATE_IDLE && pos > 0L) {
            lastKnownValidPositionMs = pos
        }
        val effectivePos = if (pos > 0L) pos else lastKnownValidPositionMs
        if (state != Player.STATE_IDLE && effectivePos > 0L) {
            _currentVideo.value?.let { saveProgress(it.id, effectivePos, force = false) }
        }
        activePlayer?.let {
            it.pause()
            it.stop()
            it.clearMediaItems()
        }
        val context = getApplication<Application>()
        context.stopService(Intent(context, VideoPlaybackService::class.java))
        seekThumbnailProvider.release()
    }

    fun getCachedSeekThumbnail(positionMs: Long): Bitmap? =
        seekThumbnailProvider.getCachedThumbnail(positionMs)

    suspend fun loadSeekThumbnail(positionMs: Long): Bitmap? =
        seekThumbnailProvider.getThumbnail(positionMs)

    fun initExternalUri(uri: Uri, audioUri: Uri? = null, title: String? = null) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            var displayName = title?.takeIf { it.isNotBlank() }
                ?: uri.lastPathSegment?.substringAfterLast('/')
                ?: "Video"
            var filePath = ""

            if (title.isNullOrBlank()) {
                if (uri.scheme == "file") {
                    filePath = uri.path ?: ""
                    displayName = File(filePath).name
                } else if (uri.scheme == "content") {
                    try {
                        context.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            if (cursor.moveToFirst()) {
                                val nameIndex = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                                if (nameIndex != -1) {
                                    val name = cursor.getString(nameIndex)
                                    if (!name.isNullOrBlank()) displayName = name
                                }
                            }
                        }
                    } catch (e: Exception) {
                        // Ignore and fallback to uri segment
                    }
                }
            }

            val videoFileOnDisk = if (filePath.isNotBlank()) File(filePath) else null
            val sidecarSubs = if (videoFileOnDisk != null && videoFileOnDisk.exists()) {
                sidecarHelper.detectSidecarSubtitles(videoFileOnDisk)
            } else emptyList()

            val mimeType = mimeTypeForExtension(displayName) ?: context.contentResolver.getType(uri)

            val mediaItem = MediaItem.Builder()
                .setUri(uri)
                .setMediaId(uri.toString())
                .setMediaMetadata(MediaMetadata.Builder().setTitle(displayName).build())
                .setSubtitleConfigurations(sidecarSubs)
                .apply {
                    if (mimeType != null) setMimeType(mimeType)
                }
                .build()

            val existingDbVideo = withContext(Dispatchers.IO) {
                dao.getVideoByUriOrPath(uri.toString(), filePath.ifBlank { uri.toString() })
            }

            val virtualVideo = existingDbVideo ?: VideoFile(
                id = -1L,
                uri = uri.toString(),
                filePath = filePath.ifBlank { uri.toString() },
                folderPath = videoFileOnDisk?.parent ?: "External",
                folderName = videoFileOnDisk?.parentFile?.name ?: "External",
                displayName = displayName,
                durationMs = 0L,
                size = 0L,
                dateAddedMs = System.currentTimeMillis(),
                lastPlayedPositionMs = 0L
            )

            _currentVideo.value = virtualVideo
            _playlist.value = listOf(virtualVideo)
            if (existingDbVideo != null) {
                markVideoOpened(existingDbVideo.id)
            }
            val savedPos = existingDbVideo?.lastPlayedPositionMs ?: 0L
            val dur = existingDbVideo?.durationMs ?: 0L
            val isNearEnd = dur > 5_000L && savedPos >= (dur - 5_000L)
            val startPos = if (existingDbVideo != null && savedPos > 0L && !isNearEnd) {
                _resumePositionEvent.value = savedPos
                savedPos
            } else {
                0L
            }
            hasReleasedPlayback = false
            lastKnownValidPositionMs = 0L
            hasPlaybackStarted = false
            expectedStartPositionMs = startPos
            seekThumbnailProvider.setDataSource(uri)

            withController { activePlayer ->
                if (audioUri != null) {
                    activePlayer.sendCustomCommand(
                        SessionCommand(VideoPlaybackService.ACTION_PLAY_MERGED_STREAM, Bundle.EMPTY),
                        Bundle().apply {
                            putString(VideoPlaybackService.EXTRA_VIDEO_URI, uri.toString())
                            putString(VideoPlaybackService.EXTRA_AUDIO_URI, audioUri.toString())
                            putString(VideoPlaybackService.EXTRA_STREAM_TITLE, displayName)
                        }
                    )
                } else {
                    activePlayer.setMediaItem(mediaItem, startPos)
                    activePlayer.prepare()
                    activePlayer.play()
                }
            }
        }
    }

    fun initPlaylist(
        folderPath: String,
        initialVideoId: Long,
        startFromBeginning: Boolean = false
    ) {
        viewModelScope.launch {
            hasReleasedPlayback = false
            lastKnownValidPositionMs = 0L

            val initialVideo = withContext(Dispatchers.IO) {
                if (initialVideoId > 0L) {
                    dao.getVideoByIdOnce(initialVideoId)
                } else {
                    null
                }
            }

            val allVideos = withContext(Dispatchers.IO) {
                dao.getVideosByFolder(folderPath).first()
            }

            val targetVideo = initialVideo
                ?: allVideos.find { it.id == initialVideoId }
                ?: allVideos.firstOrNull()

            val initialMediaItem = targetVideo?.let { video ->
                val videoFile = File(video.filePath)
                val sidecarSubs = sidecarHelper.detectSidecarSubtitles(videoFile)
                val fileUri = Uri.fromFile(videoFile)
                val builder = MediaItem.Builder()
                    .setUri(fileUri)
                    .setMediaId(video.id.toString())
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(video.displayName).build())
                    .setSubtitleConfigurations(sidecarSubs)
                mimeTypeForExtension(video.filePath)?.let { mime ->
                    builder.setMimeType(mime)
                }
                builder.build()
            }

            var resumePosition = 0L
            if (targetVideo != null) {
                _currentVideo.value = targetVideo
                _playlist.value = if (allVideos.isNotEmpty()) allVideos else listOf(targetVideo)
                markVideoOpened(targetVideo.id)
                seekThumbnailProvider.setDataSource(Uri.fromFile(File(targetVideo.filePath)))

                val savedPos = targetVideo.lastPlayedPositionMs
                val dur = targetVideo.durationMs
                val isNearEnd = dur > 5_000L && savedPos >= (dur - 5_000L)

                resumePosition = if (!startFromBeginning && savedPos > 0L && !isNearEnd) {
                    _resumePositionEvent.value = savedPos
                    savedPos
                } else {
                    if (startFromBeginning) {
                        lastKnownValidPositionMs = 0L
                        saveProgress(targetVideo.id, 0L, force = true)
                    }
                    0L
                }

                hasPlaybackStarted = false
                expectedStartPositionMs = resumePosition
            }

            val allMediaItems = if (allVideos.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    allVideos.map { video ->
                        if (targetVideo != null && video.id == targetVideo.id && initialMediaItem != null) {
                            initialMediaItem
                        } else {
                            val videoFile = File(video.filePath)
                            val sidecarSubs = sidecarHelper.detectSidecarSubtitles(videoFile)
                            val fileUri = Uri.fromFile(videoFile)
                            val builder = MediaItem.Builder()
                                .setUri(fileUri)
                                .setMediaId(video.id.toString())
                                .setMediaMetadata(MediaMetadata.Builder().setTitle(video.displayName).build())
                                .setSubtitleConfigurations(sidecarSubs)
                            mimeTypeForExtension(video.filePath)?.let { mime ->
                                builder.setMimeType(mime)
                            }
                            builder.build()
                        }
                    }
                }
            } else {
                emptyList()
            }

            val targetIndex = allVideos.indexOfFirst { it.id == initialVideoId }.coerceAtLeast(0)

            withController { activePlayer ->
                if (allMediaItems.isNotEmpty()) {
                    activePlayer.setMediaItems(allMediaItems, targetIndex, resumePosition)
                    activePlayer.prepare()
                    activePlayer.play()
                } else if (initialMediaItem != null) {
                    activePlayer.setMediaItem(initialMediaItem, resumePosition)
                    activePlayer.prepare()
                    activePlayer.play()
                }
            }
        }
    }

    private fun setupPlayerListener(player: Player) {
        if (listenerAttachedPlayer === player) return
        listenerAttachedPlayer = player
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val mediaId = mediaItem?.mediaId ?: return
                val video = _playlist.value.find { it.id.toString() == mediaId || it.uri == mediaId } ?: return
                _currentVideo.value = video
                lastKnownValidPositionMs = 0L
                if (reason != Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) {
                    if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_AUTO ||
                        reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK
                    ) {
                        markVideoOpened(video.id)
                    }
                }
                viewModelScope.launch {
                    seekThumbnailProvider.setDataSource(Uri.fromFile(File(video.filePath)))
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                updateTracks(tracks)
            }

            override fun onIsPlayingChanged(isPlaying: Boolean) {
                if (isPlaying) {
                    if (player.playbackState == Player.STATE_READY &&
                        (expectedStartPositionMs <= 0L || player.currentPosition > 0L)
                    ) {
                        hasPlaybackStarted = true
                    }
                    _currentVideo.value?.let { markVideoOpened(it.id) }
                    startPeriodicProgressSync()
                } else {
                    stopPeriodicProgressSync()
                    val state = player.playbackState
                    val pos = player.currentPosition
                    if (state != Player.STATE_IDLE && pos > 0L) {
                        lastKnownValidPositionMs = pos
                    }
                    val effectivePos = if (pos > 0L) pos else lastKnownValidPositionMs
                    _currentVideo.value?.let { video ->
                        if (state != Player.STATE_IDLE && effectivePos > 0L) {
                            saveProgress(video.id, effectivePos, force = false)
                        }
                    }
                }
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                if (reason == Player.DISCONTINUITY_REASON_SEEK && newPosition.positionMs > 0L) {
                    hasPlaybackStarted = true
                    if (player.playbackState != Player.STATE_IDLE) {
                        lastKnownValidPositionMs = newPosition.positionMs
                    }
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_READY && player.playWhenReady) {
                    if (expectedStartPositionMs <= 0L || player.currentPosition > 0L) {
                        hasPlaybackStarted = true
                    }
                }
                if (playbackState == Player.STATE_ENDED) {
                    lastKnownValidPositionMs = 0L
                    _currentVideo.value?.let { video ->
                        saveProgress(video.id, 0L, force = true)
                    }
                }
            }
        })
    }

    private fun updateTracks(tracks: Tracks) {
        val audioList = mutableListOf<AudioTrackInfo>()
        val subList = mutableListOf<SubtitleTrackInfo>()

        var audioTrackCounter = 0
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type == C.TRACK_TYPE_AUDIO) {
                for (i in 0 until group.length) {
                    audioTrackCounter++
                    val format = group.getTrackFormat(i)
                    val langPart = format.language
                        ?.takeIf { it.isNotBlank() && it != "und" }
                        ?.let { tag ->
                            Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH).ifBlank { tag }
                        }
                        ?: format.label?.takeIf { it.isNotBlank() }
                        ?: "Track $audioTrackCounter"

                    val channelPart = when (format.channelCount) {
                        1 -> "Mono"
                        2 -> "Stereo"
                        6 -> "5.1"
                        8 -> "7.1"
                        in 1..Int.MAX_VALUE -> "${format.channelCount}ch"
                        else -> null
                    }

                    val codecPart = format.sampleMimeType
                        ?.substringAfter("/")
                        ?.uppercase(Locale.ROOT)
                        ?.let { mime ->
                            when {
                                mime.contains("EAC3") || mime == "E-AC3" -> "EAC3"
                                mime.contains("AC3") -> "AC3"
                                mime.contains("DTS") -> "DTS"
                                mime.contains("AAC") || mime == "MP4A-LATM" -> "AAC"
                                mime.contains("OPUS") -> "OPUS"
                                mime.contains("VORBIS") -> "VORBIS"
                                mime.contains("FLAC") -> "FLAC"
                                else -> mime
                            }
                        }

                    val label = listOfNotNull(langPart, channelPart, codecPart).joinToString(" • ")
                    audioList.add(
                        AudioTrackInfo(
                            group = group,
                            groupIndex = groupIndex,
                            trackIndex = i,
                            label = label,
                            language = format.language,
                            channelCount = format.channelCount,
                            mimeType = format.sampleMimeType,
                            isSelected = group.isTrackSelected(i)
                        )
                    )
                }
            } else if (group.type == C.TRACK_TYPE_TEXT) {
                for (i in 0 until group.length) {
                    val format = group.getTrackFormat(i)
                    val isSidecar = format.id?.startsWith("sidecar") == true
                    val langName = format.language?.let { tag ->
                        Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH).ifBlank { tag }
                    } ?: "Undetermined"

                    val displayLabel = when {
                        !format.label.isNullOrBlank() -> format.label!!
                        else -> "$langName Track ${i + 1}"
                    }

                    subList.add(
                        SubtitleTrackInfo(
                            type = if (isSidecar) SubtitleType.SIDECAR else SubtitleType.EMBEDDED,
                            groupIndex = groupIndex,
                            trackIndex = i,
                            label = displayLabel,
                            language = format.language,
                            mimeType = format.sampleMimeType,
                            isSelected = group.isTrackSelected(i)
                        )
                    )
                }
            }
        }
        _audioTracks.value = audioList
        _subtitleTracks.value = subList
        _isAudioDisabled.value = player?.trackSelectionParameters?.disabledTrackTypes?.contains(C.TRACK_TYPE_AUDIO) == true
    }

    fun selectAudioTrack(group: Tracks.Group, trackIndex: Int) {
        player?.let { p ->
            val parameters = p.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, false)
                .setOverrideForType(
                    TrackSelectionOverride(
                        group.mediaTrackGroup,
                        listOf(trackIndex)
                    )
                )
                .build()
            p.trackSelectionParameters = parameters
            _isAudioDisabled.value = false
        }
    }

    fun selectAudioTrack(track: AudioTrackInfo) {
        selectAudioTrack(track.group, track.trackIndex)
    }

    fun disableAudio() {
        player?.let { p ->
            p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
            _isAudioDisabled.value = true
        }
    }

    fun selectSubtitleTrack(track: SubtitleTrackInfo) {
        player?.let { p ->
            val parameters = p.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .setOverrideForType(
                    TrackSelectionOverride(
                        p.currentTracks.groups[track.groupIndex].mediaTrackGroup,
                        track.trackIndex
                    )
                )
                .build()
            p.trackSelectionParameters = parameters
        }
    }

    fun disableSubtitles() {
        player?.let {
            it.trackSelectionParameters = it.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                .build()
        }
    }

    private fun markVideoOpened(videoId: Long) {
        if (videoId <= 0L) return
        persistenceScope.launch {
            withContext(NonCancellable) {
                dao.markAsOpened(videoId, System.currentTimeMillis())
            }
        }
    }

    private fun startPeriodicProgressSync() {
        if (progressSyncJob?.isActive == true) return
        progressSyncJob = viewModelScope.launch {
            while (isActive) {
                delay(5_000L)
                val activePlayer = player ?: _mediaController.value
                val video = _currentVideo.value
                if (activePlayer != null && video != null && video.id > 0L && activePlayer.isPlaying && activePlayer.playbackState != Player.STATE_IDLE) {
                    val pos = activePlayer.currentPosition
                    if (pos > 0L) {
                        lastKnownValidPositionMs = pos
                        saveProgress(video.id, pos, force = false)
                    }
                }
            }
        }
    }

    private fun stopPeriodicProgressSync() {
        progressSyncJob?.cancel()
        progressSyncJob = null
    }

    fun saveProgress(videoId: Long, position: Long, force: Boolean = false) {
        if (videoId <= 0L) return
        val video = _playlist.value.find { it.id == videoId }
            ?: _currentVideo.value?.takeIf { it.id == videoId }
        val effectiveDuration = (video?.durationMs ?: 0L).takeIf { it > 0L }
            ?: (player?.duration?.takeIf { it > 0L } ?: 0L)
        if (!force) {
            if (position <= 0L) return
            val isNearEnd = effectiveDuration > 5_000L && position >= (effectiveDuration - 5_000L)
            if (position <= 1_000L && !isNearEnd) return
            lastKnownValidPositionMs = position
        }
        val finalPosition = if (effectiveDuration > 5_000L && position >= (effectiveDuration - 5_000L)) {
            lastKnownValidPositionMs = 0L
            0L
        } else {
            position.coerceAtLeast(0L)
        }
        if (finalPosition == 0L && force) {
            lastKnownValidPositionMs = 0L
        }
        persistenceScope.launch {
            withContext(NonCancellable) {
                dao.updatePlaybackProgress(videoId, finalPosition, System.currentTimeMillis())
            }
        }
    }

    fun searchOnlineSubtitles(query: String, language: String = "en") {
        viewModelScope.launch {
            _isSearching.value = true
            val outcome = subtitleRepository.searchSubtitlesWithStatus(query, language)
            _onlineSubtitles.value = outcome.subtitles
            _providerStatuses.value = outcome.providerStatuses
            _isSearching.value = false
        }
    }

    fun downloadSubtitle(sub: OnlineSubtitle, onDownloaded: (Uri) -> Unit) {
        viewModelScope.launch {
            val video = _currentVideo.value ?: return@launch
            val videoFile = File(video.filePath)

            val downloadUrlResult = subtitleRepository.getDownloadUrl(sub)
            downloadUrlResult.onSuccess { url ->
                val downloadResult = subtitleDownloader.downloadAndSaveSubtitle(sub, url, videoFile)
                downloadResult.onSuccess { file ->
                    withContext(Dispatchers.Main) {
                        _mediaController.value?.sendCustomCommand(
                            SessionCommand(VideoPlaybackService.ACTION_INJECT_SUBTITLE, Bundle.EMPTY),
                            Bundle().apply {
                                putString(VideoPlaybackService.EXTRA_SUBTITLE_PATH, file.absolutePath)
                                putString(VideoPlaybackService.EXTRA_SUBTITLE_LANG, sub.langCode)
                            }
                        )
                        player?.currentTracks?.let { updateTracks(it) }
                        onDownloaded(Uri.fromFile(file))
                    }
                }.onFailure { it.printStackTrace() }
            }.onFailure { it.printStackTrace() }
        }
    }

    fun applyManualSubtitle(uri: Uri) {
        val path = uri.path ?: return
        _mediaController.value?.sendCustomCommand(
            SessionCommand(VideoPlaybackService.ACTION_INJECT_SUBTITLE, Bundle.EMPTY),
            Bundle().apply {
                putString(VideoPlaybackService.EXTRA_SUBTITLE_PATH, path)
                putString(VideoPlaybackService.EXTRA_SUBTITLE_LANG, "und")
            }
        )
    }

    fun adjustSubtitleOffset(delta: Long) {
        _subtitleOffsetMs.value += delta
    }

    fun resetSubtitleOffset() {
        _subtitleOffsetMs.value = 0L
    }

    fun adjustAudioOffset(delta: Long) {
        _audioOffsetMs.value += delta
    }

    fun resetAudioOffset() {
        _audioOffsetMs.value = 0L
    }

    fun setDecoderMode(mode: DecoderMode, onRecreated: ((Player) -> Unit)? = null) {
        if (_decoderMode.value == mode) return
        _decoderMode.value = mode
        _mediaController.value?.let { mc ->
            mc.sendCustomCommand(
                SessionCommand(VideoPlaybackService.ACTION_SWITCH_DECODER, Bundle.EMPTY),
                Bundle().apply {
                    putString(VideoPlaybackService.EXTRA_DECODER_MODE, mode.name)
                }
            )
            onRecreated?.invoke(mc)
        }
    }

    fun fallbackToSoftwareDecoder(onFallbackCompleted: (DecoderMode) -> Unit) {
        if (_decoderMode.value == DecoderMode.SW) return
        _decoderMode.value = DecoderMode.SW
        _mediaController.value?.sendCustomCommand(
            SessionCommand(VideoPlaybackService.ACTION_SWITCH_DECODER, Bundle.EMPTY),
            Bundle().apply {
                putString(VideoPlaybackService.EXTRA_DECODER_MODE, DecoderMode.SW.name)
            }
        )
        onFallbackCompleted(DecoderMode.SW)
    }

    fun clearResumeEvent() {
        _resumePositionEvent.value = null
    }

    override fun onCleared() {
        super.onCleared()
        stopPeriodicProgressSync()
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        sidecarHelper.release()
        seekThumbnailProvider.release()
    }
}
