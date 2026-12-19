package com.manujayaraj.vibeflux.feature.video.controller

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

class SeekThumbnailProvider(private val context: Context) {

    companion object {
        private const val THUMB_WIDTH = 160
        private const val THUMB_HEIGHT = 90
        private const val BUCKET_MS = 2000L
        private const val CACHE_SIZE = 24
        private const val DEBOUNCE_MS = 120L
        private val REMOTE_SCHEMES = setOf("http", "https", "rtsp", "rtmp", "mms")
    }

    private val mutex = Mutex()
    private val cache = object : LruCache<Long, Bitmap>(CACHE_SIZE) {}
    private var retriever: MediaMetadataRetriever? = null
    private var currentSourceKey: String? = null
    private var isRemoteStream: Boolean = false

    fun bucketKey(positionMs: Long): Long {
        val clamped = positionMs.coerceAtLeast(0L)
        return ((clamped + BUCKET_MS / 2L) / BUCKET_MS) * BUCKET_MS
    }

    fun getCachedThumbnail(positionMs: Long): Bitmap? {
        if (isRemoteStream) return null
        return cache.get(bucketKey(positionMs))
    }

    suspend fun setDataSource(uri: Uri?) {
        val newKey = uri?.toString()
        if (newKey == currentSourceKey && (retriever != null || isRemoteStream)) return

        mutex.withLock {
            withContext(Dispatchers.IO) {
                releaseInternal()
                currentSourceKey = newKey
                if (uri == null) {
                    isRemoteStream = false
                    return@withContext
                }
                val scheme = uri.scheme?.lowercase(Locale.ROOT)
                if (scheme != null && scheme in REMOTE_SCHEMES) {
                    isRemoteStream = true
                    return@withContext
                }
                isRemoteStream = false
                val mmr = MediaMetadataRetriever()
                val configured = runCatching {
                    when (scheme) {
                        "content" -> mmr.setDataSource(context, uri)
                        "file" -> {
                            val path = uri.path
                            if (!path.isNullOrBlank()) mmr.setDataSource(path)
                            else mmr.setDataSource(context, uri)
                        }
                        null -> mmr.setDataSource(uri.toString())
                        else -> mmr.setDataSource(context, uri)
                    }
                }.isSuccess
                if (configured) {
                    retriever = mmr
                } else {
                    runCatching { mmr.release() }
                }
            }
        }
    }

    suspend fun getThumbnail(positionMs: Long): Bitmap? {
        if (isRemoteStream) return null
        val key = bucketKey(positionMs)
        cache.get(key)?.let { return it }

        // Debounce rapid scrubber dragging before invoking MediaMetadataRetriever
        delay(DEBOUNCE_MS)
        cache.get(key)?.let { return it }

        return mutex.withLock {
            cache.get(key)?.let { return@withLock it }
            val mmr = retriever ?: return@withLock null
            withContext(Dispatchers.IO) {
                runCatching {
                    val frame = mmr.getFrameAtTime(
                        key * 1000L,
                        MediaMetadataRetriever.OPTION_CLOSEST_SYNC
                    ) ?: return@runCatching null
                    val scaled = if (frame.width == THUMB_WIDTH && frame.height == THUMB_HEIGHT) {
                        frame
                    } else {
                        Bitmap.createScaledBitmap(frame, THUMB_WIDTH, THUMB_HEIGHT, true).also {
                            if (it !== frame) frame.recycle()
                        }
                    }
                    cache.put(key, scaled)
                    scaled
                }.getOrNull()
            }
        }
    }

    fun release() {
        releaseInternal()
    }

    private fun releaseInternal() {
        runCatching { retriever?.release() }
        retriever = null
        currentSourceKey = null
        isRemoteStream = false
        cache.evictAll()
    }
}
