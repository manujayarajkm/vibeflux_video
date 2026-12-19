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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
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
        else -> null // Let ExoPlayer sniff
    }
}

data class AudioTrackInfo(
    val groupIndex: Int,
    val trackIndex: Int,
    val name: String,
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
    private var pendingPlayerAction: ((MediaController) -> Unit)? = null
    private var listenerAttachedPlayer: Player? = null

    private val _playlist = MutableStateFlow<List<VideoFile>>(emptyList())
    val playlist: StateFlow<List<VideoFile>> = _playlist.asStateFlow()

    private val _currentVideo = MutableStateFlow<VideoFile?>(null)
    val currentVideo: StateFlow<VideoFile?> = _currentVideo.asStateFlow()

    private val _decoderMode = MutableStateFlow(DecoderMode.AUTO)
    val decoderMode: StateFlow<DecoderMode> = _decoderMode.asStateFlow()

    private val _audioTracks = MutableStateFlow<List<AudioTrackInfo>>(emptyList())
    val audioTracks: StateFlow<List<AudioTrackInfo>> = _audioTracks.asStateFlow()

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
                syncAudioEnhancementToService(audioBoostPercent.value, nightModeEnabled.value)
                pendingPlayerAction?.invoke(controller)
                pendingPlayerAction = null
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun withController(action: (MediaController) -> Unit) {
        val current = _mediaController.value
        if (current != null) {
            action(current)
        } else {
            pendingPlayerAction = action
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
        val currentPos = player?.currentPosition ?: 0L
        _currentVideo.value?.let { saveProgress(it.id, currentPos) }
        if (!isInPiPMode && !backgroundAudioEnabled.value) {
            player?.pause()
        }
    }

    fun pauseAndStopPlayback() {
        val activePlayer = player ?: _mediaController.value
        val currentPos = activePlayer?.currentPosition ?: 0L
        _currentVideo.value?.let { saveProgress(it.id, currentPos) }
        activePlayer?.let {
            it.pause()
            it.stop()
        }
    }

    fun stopAndClearPlayback() {
        val activePlayer = player ?: _mediaController.value
        val currentPos = activePlayer?.currentPosition ?: 0L
        _currentVideo.value?.let { saveProgress(it.id, currentPos) }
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

    fun initExternalUri(uri: Uri) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            var displayName = uri.lastPathSegment?.substringAfterLast('/') ?: "Video"
            var filePath = ""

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

            val virtualVideo = VideoFile(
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
            seekThumbnailProvider.setDataSource(uri)

            withController { activePlayer ->
                activePlayer.setMediaItem(mediaItem, 0L)
                activePlayer.prepare()
                activePlayer.play()
            }
        }
    }

    fun initPlaylist(
        folderPath: String,
        initialVideoId: Long,
        startFromBeginning: Boolean = false
    ) {
        viewModelScope.launch {
            val initialVideo = withContext(Dispatchers.IO) {
                dao.getVideoById(initialVideoId).first()
            }

            val initialMediaItem = initialVideo?.let { video ->
                val videoFile = File(video.filePath)
                val sidecarSubs = sidecarHelper.detectSidecarSubtitles(videoFile)
                val fileUri = Uri.fromFile(videoFile)
                val builder = MediaItem.Builder()
                    .setUri(fileUri)
                    .setMediaId(video.uri)
                    .setMediaMetadata(MediaMetadata.Builder().setTitle(video.displayName).build())
                    .setSubtitleConfigurations(sidecarSubs)
                mimeTypeForExtension(video.filePath)?.let { mime ->
                    builder.setMimeType(mime)
                }
                builder.build()
            }

            var resumePosition = 0L
            if (initialVideo != null && initialMediaItem != null) {
                _currentVideo.value = initialVideo
                _playlist.value = listOf(initialVideo)
                seekThumbnailProvider.setDataSource(Uri.fromFile(File(initialVideo.filePath)))

                val isEligibleForResume = !startFromBeginning &&
                    initialVideo.durationMs > 0L &&
                    initialVideo.lastPlayedPositionMs > 5_000L &&
                    initialVideo.lastPlayedPositionMs < (initialVideo.durationMs * 95L) / 100L

                resumePosition = if (isEligibleForResume) {
                    _resumePositionEvent.value = initialVideo.lastPlayedPositionMs
                    initialVideo.lastPlayedPositionMs
                } else {
                    if (startFromBeginning) {
                        saveProgress(initialVideo.id, 0L)
                    }
                    0L
                }

                withController { activePlayer ->
                    activePlayer.setMediaItem(initialMediaItem, resumePosition)
                    activePlayer.prepare()
                    activePlayer.play()
                }
            }

            val allVideos = withContext(Dispatchers.IO) {
                dao.getVideosByFolder(folderPath).first()
            }

            if (allVideos.isNotEmpty()) {
                val startIndex = allVideos.indexOfFirst { it.id == initialVideoId }.coerceAtLeast(0)
                _playlist.value = allVideos

                val allMediaItems = withContext(Dispatchers.IO) {
                    allVideos.map { video ->
                        if (video.id == initialVideoId && initialMediaItem != null) {
                            initialMediaItem
                        } else {
                            val videoFile = File(video.filePath)
                            val sidecarSubs = sidecarHelper.detectSidecarSubtitles(videoFile)
                            val fileUri = Uri.fromFile(videoFile)
                            val builder = MediaItem.Builder()
                                .setUri(fileUri)
                                .setMediaId(video.uri)
                                .setMediaMetadata(MediaMetadata.Builder().setTitle(video.displayName).build())
                                .setSubtitleConfigurations(sidecarSubs)
                            mimeTypeForExtension(video.filePath)?.let { mime ->
                                builder.setMimeType(mime)
                            }
                            builder.build()
                        }
                    }
                }

                withController { activePlayer ->
                    if (activePlayer.mediaItemCount <= 1) {
                        val currentPos = if (activePlayer.currentPosition > 0L) activePlayer.currentPosition else resumePosition
                        val isPlaying = activePlayer.playWhenReady || activePlayer.isPlaying
                        activePlayer.setMediaItems(allMediaItems, startIndex, currentPos)
                        if (isPlaying) activePlayer.play()
                    }
                }
            }
        }
    }

    private fun setupPlayerListener(player: Player) {
        if (listenerAttachedPlayer === player) return
        listenerAttachedPlayer = player
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = player.currentMediaItemIndex
                if (index in _playlist.value.indices) {
                    val video = _playlist.value[index]
                    _currentVideo.value = video
                    viewModelScope.launch {
                        seekThumbnailProvider.setDataSource(Uri.fromFile(File(video.filePath)))
                    }
                }
            }

            override fun onTracksChanged(tracks: Tracks) {
                updateTracks(tracks)
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    _currentVideo.value?.let { video ->
                        saveProgress(video.id, 0L)
                    }
                }
            }
        })
    }

    private fun updateTracks(tracks: Tracks) {
        val audioList = mutableListOf<AudioTrackInfo>()
        val subList = mutableListOf<SubtitleTrackInfo>()

        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type == C.TRACK_TYPE_AUDIO) {
                for (i in 0 until group.length) {
                    val format = group.getTrackFormat(i)
                    val langName = format.language?.let { tag ->
                        Locale.forLanguageTag(tag).getDisplayLanguage(Locale.ENGLISH).ifBlank { tag }
                    } ?: "Unknown Language"

                    val name = buildString {
                        append(langName)
                        append(" (")
                        val codec = format.sampleMimeType?.substringAfter("/")?.uppercase() ?: "AUDIO"
                        append(codec)
                        if (format.channelCount > 0) {
                            val channels = when(format.channelCount) {
                                1 -> "Mono"
                                2 -> "Stereo"
                                6 -> "5.1 Surround"
                                8 -> "7.1 Surround"
                                else -> "${format.channelCount}ch"
                            }
                            append(", $channels")
                        }
                        append(")")
                    }
                    audioList.add(AudioTrackInfo(groupIndex, i, name, group.isTrackSelected(i)))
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
    }

    fun selectAudioTrack(track: AudioTrackInfo) {
        player?.let {
            val parameters = it.trackSelectionParameters.buildUpon()
                .setOverrideForType(
                    TrackSelectionOverride(
                        it.currentTracks.groups[track.groupIndex].mediaTrackGroup,
                        track.trackIndex
                    )
                )
                .build()
            it.trackSelectionParameters = parameters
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

    fun saveProgress(videoId: Long, position: Long) {
        if (videoId <= 0L) return
        viewModelScope.launch {
            val video = _playlist.value.find { it.id == videoId }
                ?: _currentVideo.value?.takeIf { it.id == videoId }
            val effectiveDuration = (video?.durationMs ?: 0L).takeIf { it > 0L }
                ?: (player?.duration?.takeIf { it > 0L } ?: 0L)
            val finalPosition = if (effectiveDuration > 15000L && position >= (effectiveDuration - 15000L)) {
                0L
            } else {
                position.coerceAtLeast(0L)
            }
            repository.markVideoAsOpened(videoId, finalPosition)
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
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        sidecarHelper.release()
        seekThumbnailProvider.release()
    }
}
