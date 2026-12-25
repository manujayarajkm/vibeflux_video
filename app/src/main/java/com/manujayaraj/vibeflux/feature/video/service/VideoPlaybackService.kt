package com.manujayaraj.vibeflux.feature.video.service

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.core.app.ServiceCompat
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.manujayaraj.vibeflux.feature.video.controller.DecoderMode
import com.manujayaraj.vibeflux.feature.video.controller.VideoPlayerController
import java.io.File

/**
 * Foreground MediaSessionService that owns ExoPlayer + NextLib FFmpeg RenderersFactory
 * so video audio continues playing when the screen is turned off or the app is backgrounded.
 */
@OptIn(UnstableApi::class)
class VideoPlaybackService : MediaSessionService() {

    companion object {
        const val ACTION_SWITCH_DECODER = "com.manujayaraj.vibeflux.ACTION_SWITCH_DECODER"
        const val EXTRA_DECODER_MODE = "decoder_mode"
        const val ACTION_INJECT_SUBTITLE = "com.manujayaraj.vibeflux.ACTION_INJECT_SUBTITLE"
        const val EXTRA_SUBTITLE_PATH = "subtitle_path"
        const val EXTRA_SUBTITLE_LANG = "subtitle_lang"
        const val ACTION_SET_AUDIO_ENHANCEMENT = "com.manujayaraj.vibeflux.ACTION_SET_AUDIO_ENHANCEMENT"
        const val EXTRA_BOOST_PERCENT = "boost_percent"
        const val EXTRA_NIGHT_MODE = "night_mode"
        const val ACTION_PLAY_MERGED_STREAM = "com.manujayaraj.vibeflux.ACTION_PLAY_MERGED_STREAM"
        const val EXTRA_VIDEO_URI = "video_uri"
        const val EXTRA_AUDIO_URI = "audio_uri"
        const val EXTRA_STREAM_TITLE = "stream_title"
    }

    private lateinit var playerController: VideoPlayerController
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        playerController = VideoPlayerController(this)
        val player = playerController.getPlayer(DecoderMode.AUTO)

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(SessionCallback())
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? {
        return mediaSession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        mediaSession?.player?.let { player ->
            player.pause()
            player.stop()
            player.clearMediaItems()
        }
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        mediaSession?.let { session ->
            session.player.release()
            session.release()
        }
        mediaSession = null
        playerController.release()
        super.onDestroy()
    }

    private inner class SessionCallback : MediaSession.Callback {
        override fun onConnect(
            session: MediaSession,
            controller: MediaSession.ControllerInfo
        ): MediaSession.ConnectionResult {
            val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS.buildUpon()
                .add(SessionCommand(ACTION_SWITCH_DECODER, Bundle.EMPTY))
                .add(SessionCommand(ACTION_INJECT_SUBTITLE, Bundle.EMPTY))
                .add(SessionCommand(ACTION_SET_AUDIO_ENHANCEMENT, Bundle.EMPTY))
                .add(SessionCommand(ACTION_PLAY_MERGED_STREAM, Bundle.EMPTY))
                .build()
            return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                .setAvailableSessionCommands(sessionCommands)
                .build()
        }

        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: SessionCommand,
            args: Bundle
        ): ListenableFuture<SessionResult> {
            when (customCommand.customAction) {
                ACTION_SWITCH_DECODER -> {
                    val modeName = args.getString(EXTRA_DECODER_MODE)
                    val mode = runCatching { DecoderMode.valueOf(modeName ?: "") }
                        .getOrDefault(DecoderMode.AUTO)
                    playerController.switchDecoderMode(mode) { newPlayer ->
                        session.player = newPlayer
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_INJECT_SUBTITLE -> {
                    val path = args.getString(EXTRA_SUBTITLE_PATH)
                    val lang = args.getString(EXTRA_SUBTITLE_LANG) ?: "und"
                    if (!path.isNullOrBlank()) {
                        val file = if (path.startsWith("file://")) File(Uri.parse(path).path ?: path) else File(path)
                        playerController.injectSubtitleTrack(file, lang)
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_SET_AUDIO_ENHANCEMENT -> {
                    val boostPercent = args.getInt(EXTRA_BOOST_PERCENT, 0)
                    val nightMode = args.getBoolean(EXTRA_NIGHT_MODE, false)
                    playerController.setAudioEnhancement(boostPercent, nightMode)
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
                ACTION_PLAY_MERGED_STREAM -> {
                    val videoUriStr = args.getString(EXTRA_VIDEO_URI)
                    val audioUriStr = args.getString(EXTRA_AUDIO_URI)
                    val title = args.getString(EXTRA_STREAM_TITLE)
                    if (!videoUriStr.isNullOrBlank() && !audioUriStr.isNullOrBlank()) {
                        playerController.playMergedStream(
                            Uri.parse(videoUriStr),
                            Uri.parse(audioUriStr),
                            title
                        )
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }
}
