package com.manujayaraj.vibeflux.feature.video.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaItem.SubtitleConfiguration
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.exoplayer.ExoPlayer
import com.manujayaraj.vibeflux.feature.video.controller.DecoderMode
import com.manujayaraj.vibeflux.feature.video.controller.VideoPlayerController
import com.manujayaraj.vibeflux.feature.video.data.VideoMediaScannerRepository
import com.manujayaraj.vibeflux.feature.video.data.subtitle.OnlineSubtitle
import com.manujayaraj.vibeflux.feature.video.data.subtitle.OnlineSubtitleRepository
import com.manujayaraj.vibeflux.feature.video.data.subtitle.SubtitleDownloader
import com.manujayaraj.vibeflux.feature.video.data.db.VideoDatabase
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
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
    private val repository = VideoMediaScannerRepository(application, dao, com.manujayaraj.vibeflux.feature.video.data.VideoSettingsManager(application))
    private val subtitleRepository = OnlineSubtitleRepository()
    private val subtitleDownloader = SubtitleDownloader()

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

    private var player: ExoPlayer? = null
    private var controller: VideoPlayerController? = null

    fun initExternalUri(uri: Uri, controller: VideoPlayerController) {
        this.controller = controller
        val player = controller.getPlayer(_decoderMode.value)
        this.player = player

        setupPlayerListener(player)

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
                controller.detectSidecarSubtitles(videoFileOnDisk)
            } else emptyList()

            val mimeType = mimeTypeForExtension(displayName) ?: context.contentResolver.getType(uri)

            val mediaItem = MediaItem.Builder()
                .setUri(uri)
                .setMediaId(uri.toString())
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

            player.setMediaItem(mediaItem, 0L)
            player.prepare()
            player.play()
        }
    }

    fun initPlaylist(
        folderPath: String,
        initialVideoId: Long,
        controller: VideoPlayerController,
        startFromBeginning: Boolean = false
    ) {
        this.controller = controller
        val player = controller.getPlayer(_decoderMode.value)
        this.player = player

        // Register listener BEFORE prepare() so initial onTracksChanged is not missed
        setupPlayerListener(player)

        viewModelScope.launch {
            // =========================================================================
            // STAGE 1: Instant Single-Item Preparation (< 2ms)
            // Starts decoding and playing the targeted video immediately without
            // waiting for folder-wide disk scans or playlist queries.
            // =========================================================================
            val initialVideo = withContext(Dispatchers.IO) {
                dao.getVideoById(initialVideoId).first()
            }

            val initialMediaItem = initialVideo?.let { video ->
                val videoFile = File(video.filePath)
                val sidecarSubs = controller.detectSidecarSubtitles(videoFile)
                val fileUri = Uri.fromFile(videoFile)
                val builder = MediaItem.Builder()
                    .setUri(fileUri)
                    .setMediaId(video.uri)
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

                resumePosition = if (!startFromBeginning && initialVideo.isEligibleForResume()) {
                    _resumePositionEvent.value = initialVideo.lastPlayedPositionMs
                    initialVideo.lastPlayedPositionMs
                } else {
                    if (startFromBeginning) {
                        saveProgress(initialVideo.id, 0L)
                    }
                    0L
                }

                player.setMediaItem(initialMediaItem, resumePosition)
                player.prepare()
                player.play()
            }

            // =========================================================================
            // STAGE 2: Background Playlist & Sidecar Subtitle Population
            // Runs asynchronously in background to build the full folder playlist
            // without introducing any cold start lag for the active video.
            // =========================================================================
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
                            val sidecarSubs = controller.detectSidecarSubtitles(videoFile)
                            val fileUri = Uri.fromFile(videoFile)
                            val builder = MediaItem.Builder()
                                .setUri(fileUri)
                                .setMediaId(video.uri)
                                .setSubtitleConfigurations(sidecarSubs)
                            mimeTypeForExtension(video.filePath)?.let { mime ->
                                builder.setMimeType(mime)
                            }
                            builder.build()
                        }
                    }
                }

                withContext(Dispatchers.Main) {
                    // Seamlessly replace single-item queue with full playlist
                    // preserving current playing position (or pending resumePosition) and playback state
                    if (player.mediaItemCount <= 1) {
                        val currentPos = if (player.currentPosition > 0L) player.currentPosition else resumePosition
                        val isPlaying = player.playWhenReady || player.isPlaying
                        player.setMediaItems(allMediaItems, startIndex, currentPos)
                        if (isPlaying) player.play()
                    }
                }
            }
        }
    }

    private fun setupPlayerListener(player: ExoPlayer) {
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                val index = player.currentMediaItemIndex
                if (index in _playlist.value.indices) {
                    _currentVideo.value = _playlist.value[index]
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
            val result = subtitleRepository.searchSubtitles(query, language)
            result.onSuccess {
                _onlineSubtitles.value = it
            }.onFailure {
                it.printStackTrace()
                _onlineSubtitles.value = emptyList()
            }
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
                        controller?.injectSubtitleTrack(file, sub.langCode)
                        player?.currentTracks?.let { updateTracks(it) }
                        onDownloaded(Uri.fromFile(file))
                    }
                }.onFailure { it.printStackTrace() }
            }.onFailure { it.printStackTrace() }
        }
    }

    fun applyManualSubtitle(uri: Uri) {
        val path = uri.path ?: return
        controller?.injectSubtitleTrack(File(path), "und")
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

    fun setDecoderMode(mode: DecoderMode, onRecreated: ((ExoPlayer) -> Unit)? = null) {
        if (_decoderMode.value == mode) return
        _decoderMode.value = mode
        controller?.let { ctrl ->
            val newPlayer = ctrl.switchDecoderMode(mode) { p ->
                this.player = p
                setupPlayerListener(p)
                onRecreated?.invoke(p)
            }
            this.player = newPlayer
        }
    }

    fun fallbackToSoftwareDecoder(onFallbackCompleted: (DecoderMode) -> Unit) {
        if (_decoderMode.value == DecoderMode.SW) return
        _decoderMode.value = DecoderMode.SW
        controller?.let { ctrl ->
            val newPlayer = ctrl.switchDecoderMode(DecoderMode.SW) { p ->
                this.player = p
                setupPlayerListener(p)
                onFallbackCompleted(DecoderMode.SW)
            }
            this.player = newPlayer
        }
    }

    fun clearResumeEvent() {
        _resumePositionEvent.value = null
    }
}
