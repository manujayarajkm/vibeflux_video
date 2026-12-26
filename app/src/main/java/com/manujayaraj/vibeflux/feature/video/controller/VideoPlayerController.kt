package com.manujayaraj.vibeflux.feature.video.controller

import android.content.Context
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.exoplayer.upstream.DefaultAllocator
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.mkv.MatroskaExtractor
import androidx.media3.extractor.mp4.Mp4Extractor
import androidx.media3.extractor.ts.DefaultTsPayloadReaderFactory
import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory
import java.io.File
import java.util.Locale

enum class DecoderMode(val displayName: String, val badge: String, val description: String) {
    AUTO(
        displayName = "Auto (Hardware + SW Fallback)",
        badge = "AUTO",
        description = "Uses fast GPU hardware decoding; automatically falls back to FFmpeg software decoding if format is unsupported."
    ),
    HW(
        displayName = "Hardware (HW)",
        badge = "HW",
        description = "Forces device SoC hardware decoders only. Maximum battery efficiency, but may fail on exotic codecs or MKV formats."
    ),
    SW(
        displayName = "Software (SW / FFmpeg)",
        badge = "SW",
        description = "Prefers native FFmpeg software decoders. Maximum compatibility for 10-bit HEVC/AVC, VP9, AV1, DTS, AC3, and all MKV files."
    )
}

/**
 * Isolated Controller for Video Studio.
 * Powered by NextRenderersFactory for universal hardware + FFmpeg decoding
 * (10-bit HEVC, VP9, AV1, H.264, DTS, TrueHD, EAC3, AC3, FLAC, SSA/ASS subtitles).
 */
@OptIn(UnstableApi::class)
class VideoPlayerController(private val context: Context) {

    private var exoPlayer: ExoPlayer? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var currentAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    var audioBoostPercent: Int = 0
        private set
    var nightModeEnabled: Boolean = false
        private set
    var currentDecoderMode: DecoderMode = DecoderMode.AUTO
        private set

    /**
     * Initializes a fresh instance of ExoPlayer with universal decoding configurations.
     */
    fun getPlayer(mode: DecoderMode = currentDecoderMode): ExoPlayer {
        if (exoPlayer == null || currentDecoderMode != mode) {
            currentDecoderMode = mode
            exoPlayer = buildPlayer(mode)
        }
        return exoPlayer!!
    }

    private fun buildPlayer(mode: DecoderMode): ExoPlayer {
        // 1. Optimized LoadControl for sub-second cold starts & stable throughput (avoids buffer underruns)
        val loadControl = DefaultLoadControl.Builder()
            .setAllocator(DefaultAllocator(true, 64 * 1024))
            .setBufferDurationsMs(
                DefaultLoadControl.DEFAULT_MIN_BUFFER_MS, // 50_000 ms
                DefaultLoadControl.DEFAULT_MAX_BUFFER_MS, // 50_000 ms
                1500, // bufferForPlaybackMs – 1.5s healthy initial buffer prevents stalls
                2000  // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        // 2. FileDataSource-backed DataSource for direct file I/O
        //    When file:// URIs are used, this bypasses ContentResolver IPC entirely
        //    giving ~3-5x faster header parsing and reliable random-access seeking (critical for MKVs with end-cluster tracks).
        val fileDataSourceFactory = androidx.media3.datasource.FileDataSource.Factory()
        val dataSourceFactory = DefaultDataSource.Factory(context, fileDataSourceFactory)

        // 3. NextRenderersFactory (from NextLib):
        //    - AUTO: Uses hardware first, falls back to FFmpeg software
        //    - HW: Hardware only (EXTENSION_RENDERER_MODE_OFF)
        //    - SW: FFmpeg software preferred (EXTENSION_RENDERER_MODE_PREFER)
        val extensionMode = when (mode) {
            DecoderMode.AUTO -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON
            DecoderMode.HW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF
            DecoderMode.SW -> DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER
        }

        val renderersFactory = NextRenderersFactory(context)
            .setExtensionRendererMode(extensionMode)
            .setEnableDecoderFallback(mode != DecoderMode.HW)

        // 4. TrackSelector allowing bitmap subtitles (PGS / VobSub), multi-codec audio, and forcing playback of high-profile tracks
        val trackSelector = DefaultTrackSelector(context).apply {
            parameters = buildUponParameters()
                .setAllowMultipleAdaptiveSelections(true)
                .setIgnoredTextSelectionFlags(0)
                .setExceedRendererCapabilitiesIfNecessary(true)
                .setExceedVideoConstraintsIfNecessary(true)
                .setExceedAudioConstraintsIfNecessary(true)
                .setAllowVideoMixedMimeTypeAdaptiveness(true)
                .setAllowAudioMixedMimeTypeAdaptiveness(true)
                .build()
        }

        // 5. Configure Extractors for robustness in MKV/HEVC/AVI/TS containers
        val extractorsFactory = DefaultExtractorsFactory()
            .setConstantBitrateSeekingEnabled(true)
            .setConstantBitrateSeekingAlwaysEnabled(true) // Seek even without duration metadata
            .setTextTrackTranscodingEnabled(true)
            .setMp4ExtractorFlags(Mp4Extractor.FLAG_WORKAROUND_IGNORE_EDIT_LISTS)
            .setTsExtractorFlags(
                DefaultTsPayloadReaderFactory.FLAG_ALLOW_NON_IDR_KEYFRAMES
                    or DefaultTsPayloadReaderFactory.FLAG_DETECT_ACCESS_UNITS
                    or DefaultTsPayloadReaderFactory.FLAG_ENABLE_HDMV_DTS_AUDIO_STREAMS
            )
        
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory, extractorsFactory)

        // 6. Audio Focus & Routing (Intelligent mutual pause between audio/video + headset unplug handling)
        val audioAttributes = androidx.media3.common.AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .setUsage(C.USAGE_MEDIA)
            .build()

        return ExoPlayer.Builder(context)
            .setRenderersFactory(renderersFactory)
            .setTrackSelector(trackSelector)
            .setMediaSourceFactory(mediaSourceFactory)
            .setLoadControl(loadControl)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
            .apply {
                playWhenReady = true
                // Snap to nearest I-frame instead of falling back to pos 0
                setSeekParameters(SeekParameters.CLOSEST_SYNC)
                addListener(object : Player.Listener {
                    override fun onAudioSessionIdChanged(audioSessionId: Int) {
                        attachLoudnessEnhancer(audioSessionId)
                    }
                })
                attachLoudnessEnhancer(audioSessionId)
            }
    }

    private fun attachLoudnessEnhancer(audioSessionId: Int) {
        if (audioSessionId == C.AUDIO_SESSION_ID_UNSET || audioSessionId == 0) return
        if (currentAudioSessionId == audioSessionId && loudnessEnhancer != null) {
            updateLoudnessGain()
            return
        }
        releaseLoudnessEnhancer()
        currentAudioSessionId = audioSessionId
        runCatching {
            loudnessEnhancer = LoudnessEnhancer(audioSessionId)
            updateLoudnessGain()
        }
    }

    private fun updateLoudnessGain() {
        val enhancer = loudnessEnhancer ?: return
        runCatching {
            val boostGainMb = ((audioBoostPercent.coerceIn(0, 200) / 200f) * 1500f).toInt()
            val effectiveGainMb = if (nightModeEnabled) {
                // Night mode caps peak boost and adds gentle dialogue lift
                maxOf(boostGainMb, 450).coerceAtMost(750)
            } else {
                boostGainMb
            }
            val shouldEnable = audioBoostPercent > 0 || nightModeEnabled
            enhancer.setTargetGain(effectiveGainMb)
            enhancer.enabled = shouldEnable
        }
    }

    fun setAudioEnhancement(boostPercent: Int, nightMode: Boolean) {
        audioBoostPercent = boostPercent.coerceIn(0, 200)
        nightModeEnabled = nightMode
        val sessionId = exoPlayer?.audioSessionId ?: C.AUDIO_SESSION_ID_UNSET
        if (loudnessEnhancer == null && sessionId != C.AUDIO_SESSION_ID_UNSET && sessionId != 0) {
            attachLoudnessEnhancer(sessionId)
        } else {
            updateLoudnessGain()
        }
    }

    private fun releaseLoudnessEnhancer() {
        runCatching {
            loudnessEnhancer?.enabled = false
            loudnessEnhancer?.release()
        }
        loudnessEnhancer = null
        currentAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    /**
     * Seamlessly rebuilds the ExoPlayer instance with a new DecoderMode,
     * preserving media items, playback index, current position, and playback state.
     */
    fun switchDecoderMode(newMode: DecoderMode, onPlayerRecreated: (ExoPlayer) -> Unit): ExoPlayer {
        val oldPlayer = exoPlayer
        val currentItems = oldPlayer?.let { p ->
            (0 until p.mediaItemCount).map { p.getMediaItemAt(it) }
        } ?: emptyList()
        val currentIndex = oldPlayer?.currentMediaItemIndex ?: 0
        val currentPosition = oldPlayer?.currentPosition ?: 0L
        val isPlaying = oldPlayer?.isPlaying ?: true
        val trackParams = oldPlayer?.trackSelectionParameters
        val playbackParams = oldPlayer?.playbackParameters

        releaseLoudnessEnhancer()
        oldPlayer?.stop()
        oldPlayer?.release()

        currentDecoderMode = newMode
        val newPlayer = buildPlayer(newMode)
        exoPlayer = newPlayer

        if (trackParams != null) {
            newPlayer.trackSelectionParameters = trackParams
        }
        if (playbackParams != null) {
            newPlayer.playbackParameters = playbackParams
        }

        if (currentItems.isNotEmpty()) {
            val safeIndex = currentIndex.coerceIn(0, currentItems.size - 1)
            newPlayer.setMediaItems(currentItems, safeIndex, currentPosition)
            newPlayer.prepare()
            if (isPlaying) {
                newPlayer.play()
            }
        }

        onPlayerRecreated(newPlayer)
        return newPlayer
    }

    /**
     * Releases the player resources.
     */
    fun release() {
        releaseLoudnessEnhancer()
        exoPlayer?.release()
        exoPlayer = null
    }

    fun playMergedStream(videoUri: Uri, audioUri: Uri, title: String?) {
        val activePlayer = exoPlayer ?: return
        val dataSourceFactory = DefaultDataSource.Factory(context)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        val videoItem = MediaItem.Builder()
            .setUri(videoUri)
            .setMediaId(videoUri.toString())
            .apply {
                if (!title.isNullOrBlank()) {
                    setMediaMetadata(MediaMetadata.Builder().setTitle(title).build())
                }
            }
            .build()
        val audioItem = MediaItem.Builder()
            .setUri(audioUri)
            .setMediaId(audioUri.toString())
            .build()
        val mergedSource = MergingMediaSource(
            mediaSourceFactory.createMediaSource(videoItem),
            mediaSourceFactory.createMediaSource(audioItem)
        )
        activePlayer.setMediaSource(mergedSource)
        activePlayer.prepare()
        activePlayer.play()
    }

    /**
     * Scans for sidecar subtitle files (.srt, .vtt, .ass, .ssa) in the same directory as the video.
     * Labels each track with its exact disk file name and language.
     */
    /**
     * Scans for sidecar subtitle files (.srt, .vtt, .ass, .ssa) in the same directory as the video.
     * Labels each track with its exact disk file name and language, scanning both matching and standalone files.
     */
    fun detectSidecarSubtitles(videoFile: File): List<MediaItem.SubtitleConfiguration> {
        val parentDir = videoFile.parentFile ?: return emptyList()
        val baseName = videoFile.nameWithoutExtension.lowercase()
        
        val allSubFiles = parentDir.listFiles { _, name ->
            val lowerName = name.lowercase()
            lowerName.endsWith(".srt") || lowerName.endsWith(".vtt") || lowerName.endsWith(".ass") || lowerName.endsWith(".ssa")
        } ?: return emptyList()

        // Sort so exact matches come first, then baseName contains, then other subtitle files
        val sortedFiles = allSubFiles.sortedWith(
            compareBy<File> { file ->
                val lower = file.name.lowercase()
                when {
                    lower.startsWith(baseName) -> 0
                    lower.contains(baseName) -> 1
                    else -> 2
                }
            }.thenBy { it.name.lowercase() }
        )

        return sortedFiles.mapIndexed { index, file ->
            val langTag = file.name.substringAfter(videoFile.nameWithoutExtension, "").substringBeforeLast(".").trim('.', '_', '-', ' ')
            val displayLang = when {
                langTag.equals("en", ignoreCase = true) || langTag.equals("eng", ignoreCase = true) -> "English"
                langTag.equals("es", ignoreCase = true) || langTag.equals("spa", ignoreCase = true) -> "Spanish"
                langTag.equals("fr", ignoreCase = true) || langTag.equals("fra", ignoreCase = true) -> "French"
                langTag.equals("hi", ignoreCase = true) || langTag.equals("hin", ignoreCase = true) -> "Hindi"
                langTag.equals("de", ignoreCase = true) || langTag.equals("ger", ignoreCase = true) -> "German"
                langTag.equals("it", ignoreCase = true) || langTag.equals("ita", ignoreCase = true) -> "Italian"
                langTag.equals("pt", ignoreCase = true) || langTag.equals("por", ignoreCase = true) -> "Portuguese"
                langTag.isNotBlank() -> Locale.forLanguageTag(langTag).getDisplayLanguage(Locale.ENGLISH).ifBlank { langTag }
                else -> "Local"
            }

            val mimeType = when (file.extension.lowercase(Locale.ROOT)) {
                "vtt" -> MimeTypes.TEXT_VTT
                "ass", "ssa" -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }

            MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(file))
                .setMimeType(mimeType)
                .setLanguage(langTag.ifBlank { "und" })
                .setLabel("${file.name} ($displayLang)")
                .setId("sidecar_$index")
                .setSelectionFlags(if (index == 0) C.SELECTION_FLAG_DEFAULT else 0)
                .build()
        }
    }

    /**
     * Seamlessly injects a new subtitle track into the active playback session.
     */
    fun injectSubtitleTrack(newSrtFile: File, languageCode: String) {
        exoPlayer?.let { player ->
            val currentItem = player.currentMediaItem ?: return
            
            val langName = Locale.forLanguageTag(languageCode).getDisplayLanguage(Locale.ENGLISH).ifBlank { languageCode }
            val mimeType = when (newSrtFile.extension.lowercase(Locale.ROOT)) {
                "vtt" -> MimeTypes.TEXT_VTT
                "ass", "ssa" -> MimeTypes.TEXT_SSA
                else -> MimeTypes.APPLICATION_SUBRIP
            }

            val newSub = MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(newSrtFile))
                .setMimeType(mimeType)
                .setLanguage(languageCode)
                .setLabel("${newSrtFile.name} ($langName)")
                .setId("sidecar_injected_${System.currentTimeMillis()}")
                .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                .build()

            val existingSubs = currentItem.localConfiguration?.subtitleConfigurations.orEmpty().filterNot { 
                it.uri == Uri.fromFile(newSrtFile) 
            }
            val updatedSubs = existingSubs + newSub

            val updatedItem = currentItem.buildUpon()
                .setSubtitleConfigurations(updatedSubs)
                .build()

            val currentPos = player.currentPosition
            val playWhenReady = player.playWhenReady
            player.replaceMediaItem(player.currentMediaItemIndex, updatedItem)
            if (currentPos > 0L) {
                player.seekTo(currentPos)
            }
            player.playWhenReady = playWhenReady
            
            // Prefer the new language to auto-select it immediately
            player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
                .setPreferredTextLanguage(languageCode)
                .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                .build()
        }
    }
}
