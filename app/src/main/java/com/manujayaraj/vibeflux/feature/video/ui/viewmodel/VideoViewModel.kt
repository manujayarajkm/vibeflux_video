package com.manujayaraj.vibeflux.feature.video.ui.viewmodel

import android.app.Application
import android.app.RecoverableSecurityException
import android.content.ContentValues
import android.content.IntentSender
import android.os.Build
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.manujayaraj.vibeflux.feature.video.data.VideoMediaScannerRepository
import com.manujayaraj.vibeflux.feature.video.data.VideoSettingsManager
import com.manujayaraj.vibeflux.feature.video.data.db.Playlist
import com.manujayaraj.vibeflux.feature.video.data.db.VideoDatabase
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class VideoViewModel(application: Application) : AndroidViewModel(application) {

    private val database = VideoDatabase.getDatabase(application)
    private val dao = database.videoFileDao()
    private val playlistDao = database.playlistDao()
    private val settingsManager = VideoSettingsManager(application)
    private val repository = VideoMediaScannerRepository(application, dao, settingsManager)

    val scanHiddenAndNoMedia = settingsManager.scanHiddenAndNoMedia
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val excludedFolderPaths = settingsManager.excludedFolderPaths
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    val doubleTapSeekSeconds = settingsManager.doubleTapSeekSeconds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 5)

    val isGridView = settingsManager.isGridView
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val amoledBlack = settingsManager.amoledBlack
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val recentStreamUrls: StateFlow<List<String>> = settingsManager.recentStreamUrls
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentlyPlayedVideos: StateFlow<List<VideoFile>> = dao.getRecentlyPlayedVideos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val allPlaylists: StateFlow<List<Playlist>> = playlistDao.getAllPlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val allFolders: StateFlow<List<VideoFolder>> = combine(
        dao.getUniqueFolders(),
        _searchQuery,
        excludedFolderPaths
    ) { folders, query, excluded ->
        val trimmed = query.trim()
        val filtered = folders.filter { folder ->
            folder.folderPath !in excluded &&
                (trimmed.isBlank() ||
                    folder.getSanitizedName().contains(trimmed, ignoreCase = true) ||
                    folder.folderPath.contains(trimmed, ignoreCase = true))
        }
        filtered.sortedBy { it.getSanitizedName().lowercase() }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val searchResults: StateFlow<List<VideoFile>> = _searchQuery
        .flatMapLatest { query ->
            val trimmed = query.trim()
            if (trimmed.isBlank()) flowOf(emptyList())
            else dao.searchVideos(trimmed)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val detectedFolders = dao.getDetectedFolders()
        .map { folders -> folders.sortedBy { it.folderName.lowercase() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val isScanning: StateFlow<Boolean> = repository.isScanning

    private val _pendingIntentSender = MutableSharedFlow<IntentSender>()
    val pendingIntentSender = _pendingIntentSender.asSharedFlow()

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun rescanStorage() {
        startStartupScan(forceRefresh = true)
    }

    fun startStartupScan(forceRefresh: Boolean = false) {
        viewModelScope.launch {
            repository.scanStorage(forceRefresh)
        }
    }

    fun excludeFolderPath(path: String) {
        viewModelScope.launch {
            settingsManager.excludeFolderPath(path)
            startStartupScan()
        }
    }

    fun removeExcludedPath(path: String) {
        viewModelScope.launch {
            settingsManager.removeExcludedPath(path)
            startStartupScan()
        }
    }

    fun setScanHidden(enabled: Boolean) {
        viewModelScope.launch {
            settingsManager.setScanHidden(enabled)
            startStartupScan()
        }
    }

    fun setDoubleTapSeek(seconds: Int) {
        viewModelScope.launch {
            settingsManager.setDoubleTapSeek(seconds)
        }
    }

    fun toggleGridView() {
        viewModelScope.launch {
            settingsManager.setGridView(!isGridView.value)
        }
    }

    fun addRecentStreamUrl(url: String) {
        viewModelScope.launch {
            settingsManager.addRecentStreamUrl(url)
        }
    }

    fun clearRecentStreamUrls() {
        viewModelScope.launch {
            settingsManager.clearRecentStreamUrls()
        }
    }

    fun getVideosInFolder(folderPath: String): Flow<List<VideoFile>> {
        return combine(
            dao.getVideosByFolder(folderPath),
            _searchQuery
        ) { videos, query ->
            val trimmed = query.trim()
            if (trimmed.isBlank()) videos
            else videos.filter {
                it.displayName.contains(trimmed, ignoreCase = true) ||
                    it.folderName.contains(trimmed, ignoreCase = true)
            }
        }
    }

    fun getVideoById(id: Long): Flow<VideoFile?> {
        return dao.getVideoById(id)
    }

    fun updatePlaybackProgress(id: Long, position: Long) {
        viewModelScope.launch {
            dao.updatePlaybackProgress(id, position, System.currentTimeMillis())
        }
    }

    fun removeFromContinueWatching(video: VideoFile) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.clearFromContinueWatching(video.id)
        }
    }

    fun restoreContinueWatching(videoId: Long, positionMs: Long, timestampMs: Long?) {
        viewModelScope.launch(Dispatchers.IO) {
            dao.restoreContinueWatching(videoId, positionMs, timestampMs)
        }
    }

    fun clearAllContinueWatching() {
        viewModelScope.launch(Dispatchers.IO) {
            dao.clearAllContinueWatching()
        }
    }

    fun markVideoAsOpened(id: Long, position: Long) {
        viewModelScope.launch {
            repository.markVideoAsOpened(id, position)
        }
    }

    fun createPlaylistAndAddVideo(name: String, videoId: Long, onDone: (String) -> Unit = {}) {
        val trimmed = name.trim()
        if (trimmed.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val playlistId = playlistDao.createPlaylist(trimmed)
            playlistDao.addVideoToPlaylist(playlistId, videoId)
            withContext(Dispatchers.Main) {
                onDone(trimmed)
            }
        }
    }

    fun addVideoToPlaylist(playlist: Playlist, videoId: Long, onDone: (String) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            playlistDao.addVideoToPlaylist(playlist.id, videoId)
            withContext(Dispatchers.Main) {
                onDone(playlist.name)
            }
        }
    }

    fun deleteVideo(video: VideoFile) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val uri = android.net.Uri.parse(video.uri)
                val pendingIntent = MediaStore.createDeleteRequest(getApplication<Application>().contentResolver, listOf(uri))
                _pendingIntentSender.emit(pendingIntent.intentSender)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun onIntentSenderResult(success: Boolean, videoId: Long) {
        if (success) {
            viewModelScope.launch(Dispatchers.IO) {
                dao.deleteVideo(videoId)
            }
        }
    }

    fun deleteVideos(videos: List<VideoFile>) {
        if (videos.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val uris = videos.map { android.net.Uri.parse(it.uri) }
                val pendingIntent = MediaStore.createDeleteRequest(
                    getApplication<Application>().contentResolver,
                    uris
                )
                _pendingIntentSender.emit(pendingIntent.intentSender)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun onBatchIntentSenderResult(success: Boolean, videoIds: List<Long>) {
        if (success && videoIds.isNotEmpty()) {
            viewModelScope.launch(Dispatchers.IO) {
                dao.deleteVideos(videoIds)
            }
        }
    }

    fun moveVideos(
        videos: List<VideoFile>,
        destinationFolderPath: String,
        onDone: (Int) -> Unit = {}
    ) {
        if (videos.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var movedCount = 0
            val destFolder = File(destinationFolderPath)
            if (!destFolder.exists()) destFolder.mkdirs()
            videos.forEach { video ->
                try {
                    val sourceFile = File(video.filePath)
                    val destFile = File(destFolder, sourceFile.name)
                    if (sourceFile.renameTo(destFile)) {
                        dao.updateVideo(
                            video.copy(
                                filePath = destFile.absolutePath,
                                folderPath = destinationFolderPath,
                                folderName = destFolder.name
                            )
                        )
                        movedCount++
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            withContext(Dispatchers.Main) {
                onDone(movedCount)
            }
        }
    }

    fun copyVideos(
        videos: List<VideoFile>,
        destinationFolderPath: String,
        onDone: (Int) -> Unit = {}
    ) {
        if (videos.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            var copiedCount = 0
            val destFolder = File(destinationFolderPath)
            if (!destFolder.exists()) destFolder.mkdirs()
            val resolver = getApplication<Application>().contentResolver
            val inserted = mutableListOf<VideoFile>()

            videos.forEach { video ->
                try {
                    val sourceFile = File(video.filePath)
                    val originalName = sourceFile.name.ifBlank { video.displayName }
                    val dotIndex = originalName.lastIndexOf('.')
                    val baseName = if (dotIndex > 0) originalName.substring(0, dotIndex) else originalName
                    val ext = if (dotIndex > 0) originalName.substring(dotIndex) else ""

                    var destFile = File(destFolder, originalName)
                    var copyIndex = 1
                    while (destFile.exists()) {
                        val suffix = if (copyIndex == 1) " (copy)" else " (copy $copyIndex)"
                        destFile = File(destFolder, "$baseName$suffix$ext")
                        copyIndex++
                    }

                    val sourceUri = android.net.Uri.parse(video.uri)
                    val ok = resolver.openInputStream(sourceUri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                        true
                    } ?: false

                    if (ok) {
                        inserted.add(
                            video.copy(
                                id = 0L,
                                uri = android.net.Uri.fromFile(destFile).toString(),
                                filePath = destFile.absolutePath,
                                folderPath = destinationFolderPath,
                                folderName = destFolder.name,
                                displayName = destFile.name,
                                dateAddedMs = System.currentTimeMillis(),
                                lastPlayedPositionMs = 0L,
                                lastPlayedTimestamp = null
                            )
                        )
                        copiedCount++
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
            if (inserted.isNotEmpty()) {
                dao.insertVideos(inserted)
                startStartupScan(forceRefresh = true)
            }
            withContext(Dispatchers.Main) {
                onDone(copiedCount)
            }
        }
    }

    fun createPlaylistAndAddVideos(
        name: String,
        videos: List<VideoFile>,
        onDone: (String, Int) -> Unit = { _, _ -> }
    ) {
        val trimmed = name.trim()
        if (trimmed.isBlank() || videos.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val playlistId = playlistDao.createPlaylist(trimmed)
            videos.forEach { playlistDao.addVideoToPlaylist(playlistId, it.id) }
            withContext(Dispatchers.Main) {
                onDone(trimmed, videos.size)
            }
        }
    }

    fun addVideosToPlaylist(
        playlist: Playlist,
        videos: List<VideoFile>,
        onDone: (String, Int) -> Unit = { _, _ -> }
    ) {
        if (videos.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            videos.forEach { playlistDao.addVideoToPlaylist(playlist.id, it.id) }
            withContext(Dispatchers.Main) {
                onDone(playlist.name, videos.size)
            }
        }
    }

    fun getVideosInFolders(
        folderPaths: List<String>,
        onLoaded: (List<VideoFile>) -> Unit
    ) {
        if (folderPaths.isEmpty()) {
            onLoaded(emptyList())
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val videos = folderPaths.flatMap { path ->
                dao.getVideosByFolder(path).first()
            }.distinctBy { it.id }
            withContext(Dispatchers.Main) {
                onLoaded(videos)
            }
        }
    }

    fun excludeFolderPaths(paths: List<String>) {
        if (paths.isEmpty()) return
        viewModelScope.launch {
            paths.distinct().forEach { settingsManager.excludeFolderPath(it) }
            startStartupScan()
        }
    }

    fun markVideosWatched(videos: List<VideoFile>, watched: Boolean) {
        if (videos.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            val timestamp = if (watched) System.currentTimeMillis() else null
            dao.updateBatchPlaybackProgress(
                ids = videos.map { it.id },
                position = 0L,
                timestamp = timestamp
            )
        }
    }

    fun renameVideo(video: VideoFile, newName: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val uri = android.net.Uri.parse(video.uri)
                val values = ContentValues().apply {
                    put(MediaStore.Video.Media.DISPLAY_NAME, newName)
                }
                
                // For Android 13+, we usually need to request write permission if it's not our own file
                try {
                    getApplication<Application>().contentResolver.update(uri, values, null, null)
                    dao.updateVideo(video.copy(displayName = newName))
                } catch (securityException: SecurityException) {
                    val pendingIntent = MediaStore.createWriteRequest(getApplication<Application>().contentResolver, listOf(uri))
                    _pendingIntentSender.emit(pendingIntent.intentSender)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    fun copyVideo(video: VideoFile, destinationFolderPath: String, onResult: (Boolean) -> Unit = {}) {
        viewModelScope.launch(Dispatchers.IO) {
            val success = try {
                val destFolder = File(destinationFolderPath)
                if (!destFolder.exists()) destFolder.mkdirs()

                val sourceFile = File(video.filePath)
                val originalName = sourceFile.name.ifBlank { video.displayName }
                val dotIndex = originalName.lastIndexOf('.')
                val baseName = if (dotIndex > 0) originalName.substring(0, dotIndex) else originalName
                val ext = if (dotIndex > 0) originalName.substring(dotIndex) else ""

                var destFile = File(destFolder, originalName)
                var copyIndex = 1
                while (destFile.exists()) {
                    val suffix = if (copyIndex == 1) " (copy)" else " (copy $copyIndex)"
                    destFile = File(destFolder, "$baseName$suffix$ext")
                    copyIndex++
                }

                val resolver = getApplication<Application>().contentResolver
                val sourceUri = android.net.Uri.parse(video.uri)
                val copied = resolver.openInputStream(sourceUri)?.use { input ->
                    destFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                    true
                } ?: false

                if (copied) {
                    val newVideo = video.copy(
                        id = 0L,
                        uri = android.net.Uri.fromFile(destFile).toString(),
                        filePath = destFile.absolutePath,
                        folderPath = destinationFolderPath,
                        folderName = destFolder.name,
                        displayName = destFile.name,
                        dateAddedMs = System.currentTimeMillis(),
                        lastPlayedPositionMs = 0L,
                        lastPlayedTimestamp = null
                    )
                    dao.insertVideos(listOf(newVideo))
                    startStartupScan(forceRefresh = true)
                }
                copied
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
            withContext(Dispatchers.Main) {
                onResult(success)
            }
        }
    }

    fun moveVideo(video: VideoFile, destinationFolderPath: String) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val sourceFile = File(video.filePath)
                val destFolder = File(destinationFolderPath)
                if (!destFolder.exists()) destFolder.mkdirs()
                
                val destFile = File(destFolder, sourceFile.name)
                if (sourceFile.renameTo(destFile)) {
                    val updatedVideo = video.copy(
                        filePath = destFile.absolutePath,
                        folderPath = destinationFolderPath,
                        folderName = destFolder.name
                    )
                    dao.updateVideo(updatedVideo)
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
