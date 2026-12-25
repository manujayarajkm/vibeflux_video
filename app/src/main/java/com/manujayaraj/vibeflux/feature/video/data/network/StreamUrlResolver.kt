package com.manujayaraj.vibeflux.feature.video.data.network

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.exceptions.ExtractionException
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.StreamInfoItem
import org.schabi.newpipe.extractor.stream.StreamType
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

sealed class ResolvedStream {
    data class Direct(val url: String, val title: String?) : ResolvedStream()
    data class Single(val videoUrl: String, val title: String?, val durationMs: Long) : ResolvedStream()
    data class Merged(
        val videoUrl: String,
        val audioUrl: String,
        val title: String?,
        val durationMs: Long
    ) : ResolvedStream()
}

class StreamUrlResolver(
    private val okHttpClient: OkHttpClient = defaultOkHttpClient()
) {

    suspend fun resolve(rawUrl: String): Result<ResolvedStream> = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (url.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Please enter a stream URL."))
        }

        if (isDirectStreamUrl(url)) {
            val title = Uri.parse(url).lastPathSegment?.takeIf { it.isNotBlank() }
            return@withContext Result.success(ResolvedStream.Direct(url, title))
        }

        ensureInitialized()

        try {
            val service = NewPipe.getServiceByUrl(url)
            val extractor = service.getStreamExtractor(url)
            extractor.fetchPage()

            val title = extractor.name.takeIf { it.isNotBlank() }
            val durationMs = if (extractor.length > 0L) extractor.length * 1000L else 0L
            val hlsUrl = runCatching { extractor.hlsUrl }.getOrNull()?.takeIf { it.isNotBlank() }

            if ((extractor.streamType == StreamType.LIVE_STREAM ||
                    extractor.streamType == StreamType.AUDIO_LIVE_STREAM) &&
                hlsUrl != null
            ) {
                return@withContext Result.success(ResolvedStream.Direct(hlsUrl, title))
            }

            val muxedStreams = runCatching { extractor.videoStreams }.getOrDefault(emptyList())
                .filter { !it.isVideoOnly() && !it.content.isNullOrBlank() }

            val goodMuxed = muxedStreams
                .filter { parseResolutionHeight(it.getResolution()) >= 720 }
                .maxWithOrNull(
                    compareBy<VideoStream> { parseResolutionHeight(it.getResolution()) <= 1080 }
                        .thenBy { parseResolutionHeight(it.getResolution()) }
                        .thenBy { it.format == MediaFormat.MPEG_4 }
                )

            if (goodMuxed != null) {
                return@withContext Result.success(
                    ResolvedStream.Single(goodMuxed.content, title, durationMs)
                )
            }

            val videoOnlyStreams = runCatching { extractor.videoOnlyStreams }.getOrDefault(emptyList())
                .filter {
                    !it.content.isNullOrBlank() &&
                        (it.format == MediaFormat.MPEG_4 || it.format == MediaFormat.WEBM)
                }

            val bestVideoOnly = videoOnlyStreams
                .filter { parseResolutionHeight(it.getResolution()) <= 1080 }
                .maxWithOrNull(
                    compareBy<VideoStream> { parseResolutionHeight(it.getResolution()) }
                        .thenBy { it.format == MediaFormat.MPEG_4 }
                )
                ?: videoOnlyStreams.minByOrNull { parseResolutionHeight(it.getResolution()) }

            val bestAudio = runCatching { extractor.audioStreams }.getOrDefault(emptyList())
                .filter { !it.content.isNullOrBlank() }
                .maxByOrNull(AudioStream::getAverageBitrate)

            if (bestVideoOnly != null && bestAudio != null) {
                return@withContext Result.success(
                    ResolvedStream.Merged(
                        videoUrl = bestVideoOnly.content,
                        audioUrl = bestAudio.content,
                        title = title,
                        durationMs = durationMs
                    )
                )
            }

            val fallbackMuxed = muxedStreams.maxByOrNull { parseResolutionHeight(it.getResolution()) }
            if (fallbackMuxed != null) {
                return@withContext Result.success(
                    ResolvedStream.Single(fallbackMuxed.content, title, durationMs)
                )
            }

            if (hlsUrl != null) {
                return@withContext Result.success(ResolvedStream.Direct(hlsUrl, title))
            }

            Result.failure(IllegalStateException("No playable video streams found for this URL."))
        } catch (e: ReCaptchaException) {
            Result.failure(IllegalStateException("Verification required by the site (CAPTCHA). Please try again later.", e))
        } catch (e: ExtractionException) {
            val message = e.message?.takeIf { it.isNotBlank() }
                ?: "This site isn't supported or the video could not be extracted."
            Result.failure(IllegalStateException(message, e))
        } catch (e: IOException) {
            Result.failure(IllegalStateException("Network error while resolving stream URL.", e))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Unable to open this stream URL.", e))
        }
    }

    private fun ensureInitialized() {
        if (!isNewPipeInitialized) {
            synchronized(initLock) {
                if (!isNewPipeInitialized) {
                    NewPipe.init(OkHttpNewPipeDownloader(okHttpClient))
                    isNewPipeInitialized = true
                }
            }
        }
    }

    private fun isDirectStreamUrl(url: String): Boolean {
        val lower = url.lowercase(Locale.ROOT)
        if (lower.startsWith("rtsp://")) return true
        val path = Uri.parse(url).path?.lowercase(Locale.ROOT) ?: lower.substringBefore('?')
        return DIRECT_EXTENSIONS.any { ext -> path.endsWith(ext) }
    }

    private fun parseResolutionHeight(resolution: String?): Int {
        if (resolution.isNullOrBlank()) return 0
        return RESOLUTION_REGEX.find(resolution)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    }

    private companion object {
        @Volatile
        private var isNewPipeInitialized = false
        private val initLock = Any()
        private val DIRECT_EXTENSIONS = listOf(".mp4", ".mkv", ".webm", ".m3u8", ".mpd")
        private val RESOLUTION_REGEX = Regex("(\\d+)")

        fun defaultOkHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }
}
