package com.manujayaraj.vibeflux.feature.video.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFileDao
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.resume

class VideoMediaScannerRepository(
    private val context: Context,
    private val videoFileDao: VideoFileDao,
    private val settingsManager: VideoSettingsManager
) {

    private companion object {
        val VIDEO_EXTENSIONS = setOf("mp4", "mkv", "avi", "mov", "webm", "flv", "wmv", "m4v", "ts")
        const val MEDIA_SCAN_TIMEOUT_MS = 15_000L
    }

    private val _isScanning = MutableStateFlow(false)
    val isScanning: StateFlow<Boolean> = _isScanning.asStateFlow()

    suspend fun scanStorage(forceRefresh: Boolean = false) = withContext(Dispatchers.IO) {
        _isScanning.value = true
        try {
            val scanHiddenAndNoMedia = settingsManager.scanHiddenAndNoMedia.first()
            val excludedPaths = settingsManager.excludedFolderPaths.first()

            if (forceRefresh) {
                val candidatePaths = collectVideoPathsForRescan(
                    scanHiddenAndNoMedia = scanHiddenAndNoMedia,
                    excludedPaths = excludedPaths
                )
                if (candidatePaths.isNotEmpty()) {
                    scanPathsWithMediaScanner(candidatePaths)
                }
            }

            val existingProgress = videoFileDao.getAllPlaybackProgress().associateBy { it.id }

            val videoList = mutableListOf<VideoFile>()
            
            val collection = MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DURATION,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.DATE_ADDED
            )
            val selection = "${MediaStore.Video.Media.SIZE} > 0"
            val sortOrder = "${MediaStore.Video.Media.DATE_ADDED} DESC"

            context.contentResolver.query(collection, projection, selection, null, sortOrder)?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                val sizeCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val dataCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED)

                while (cursor.moveToNext()) {
                    val data = cursor.getString(dataCol) ?: continue
                    val file = File(data)
                    
                    val folderPath = file.parent ?: ""
                    
                    // 1. Excluded folders filter
                    if (excludedPaths.any { path -> path.isNotEmpty() && folderPath.startsWith(path) }) continue

                    // 2. Hidden and .nomedia filter
                    if (!scanHiddenAndNoMedia) {
                        if (isHidden(file) || hasNoMedia(file)) continue
                    }

                    val id = cursor.getLong(idCol)
                    val contentUri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    
                    var durationMs = cursor.getLong(durCol)
                    if (durationMs <= 0) {
                        durationMs = extractDurationFallback(context, id)
                    }

                    val savedProgress = existingProgress[id]
                    videoList.add(VideoFile(
                        id = id,
                        uri = contentUri.toString(),
                        filePath = data,
                        folderPath = folderPath,
                        folderName = file.parentFile?.name ?: "Internal Storage",
                        displayName = cursor.getString(nameCol) ?: file.name,
                        durationMs = durationMs,
                        size = cursor.getLong(sizeCol),
                        dateAddedMs = cursor.getLong(dateCol) * 1000L,
                        lastPlayedPositionMs = savedProgress?.lastPlayedPositionMs ?: 0L,
                        lastPlayedTimestamp = savedProgress?.lastPlayedTimestamp,
                        hasBeenOpened = savedProgress?.hasBeenOpened ?: false
                    ))
                }
            }
            // Sync with Room DB
            videoFileDao.syncVideos(videoList)
        } catch (e: Exception) {
            e.printStackTrace()
        } finally {
            _isScanning.value = false
        }
    }

    suspend fun markVideoAsOpened(videoId: Long, position: Long) = withContext(NonCancellable + Dispatchers.IO) {
        videoFileDao.updatePlaybackProgress(videoId, position, System.currentTimeMillis())
    }

    suspend fun markVideoTimestamp(videoId: Long) = withContext(NonCancellable + Dispatchers.IO) {
        videoFileDao.markAsOpened(videoId, System.currentTimeMillis())
    }

    private suspend fun collectVideoPathsForRescan(
        scanHiddenAndNoMedia: Boolean,
        excludedPaths: Set<String>
    ): List<String> {
        val standardDirs = listOfNotNull(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM),
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            File(Environment.getExternalStorageDirectory(), "Videos")
        )
        val roomDirs = videoFileDao.getAllFolderPaths()
            .filter { it.isNotBlank() }
            .map { File(it) }

        val rootDirs = (standardDirs + roomDirs)
            .filter { it.exists() && it.isDirectory }
            .distinctBy { it.absolutePath }

        val collectedPaths = LinkedHashSet<String>()
        rootDirs.forEach { dir ->
            runCatching {
                dir.walkTopDown()
                    .onEnter { subDir ->
                        val path = subDir.absolutePath
                        val isExcluded = excludedPaths.any { it.isNotEmpty() && path.startsWith(it) }
                        if (isExcluded) return@onEnter false
                        if (!scanHiddenAndNoMedia && (subDir.name.startsWith(".") || File(subDir, ".nomedia").exists())) {
                            return@onEnter false
                        }
                        true
                    }
                    .filter { file ->
                        file.isFile &&
                            file.length() > 0L &&
                            file.extension.lowercase(Locale.ROOT) in VIDEO_EXTENSIONS &&
                            (scanHiddenAndNoMedia || !isHidden(file))
                    }
                    .forEach { file ->
                        collectedPaths.add(file.absolutePath)
                    }
            }
        }
        return collectedPaths.toList()
    }

    private suspend fun scanPathsWithMediaScanner(paths: List<String>) {
        if (paths.isEmpty()) return
        withTimeoutOrNull(MEDIA_SCAN_TIMEOUT_MS) {
            suspendCancellableCoroutine { continuation ->
                val remaining = AtomicInteger(paths.size)
                MediaScannerConnection.scanFile(
                    context,
                    paths.toTypedArray(),
                    null
                ) { _, _ ->
                    if (remaining.decrementAndGet() <= 0 && continuation.isActive) {
                        continuation.resume(Unit)
                    }
                }
            }
        }
    }

    private fun extractDurationFallback(context: Context, id: Long): Long {
        val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val durationStr = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
            durationStr?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L
        } finally {
            try {
                retriever.release()
            } catch (e: Exception) {
                // Ignore
            }
        }
    }

    private fun isHidden(file: File): Boolean = file.absolutePath.split(File.separator).any { it.startsWith(".") }

    private fun hasNoMedia(file: File): Boolean {
        var current = file.parentFile
        while (current != null) {
            if (File(current, ".nomedia").exists()) return true
            current = current.parentFile
        }
        return false
    }
}
