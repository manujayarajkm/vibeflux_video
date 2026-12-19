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
import com.manujayaraj.vibeflux.feature.video.data.db.VideoDatabase
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFolder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.io.File

class VideoViewModel(application: Application) : AndroidViewModel(application) {

    private val database = VideoDatabase.getDatabase(application)
    private val dao = database.videoFileDao()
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

    val recentlyPlayedVideos: StateFlow<List<VideoFile>> = dao.getRecentlyPlayedVideos()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val allFolders: StateFlow<List<VideoFolder>> = combine(
        dao.getUniqueFolders(),
        _searchQuery
    ) { folders, query ->
        val trimmed = query.trim()
        if (trimmed.isBlank()) folders
        else folders.filter {
            it.getSanitizedName().contains(trimmed, ignoreCase = true) ||
                it.folderPath.contains(trimmed, ignoreCase = true)
        }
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

    fun markVideoAsOpened(id: Long, position: Long) {
        viewModelScope.launch {
            repository.markVideoAsOpened(id, position)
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

    fun moveVideos(videos: List<VideoFile>, destinationFolderPath: String) {
        videos.forEach { moveVideo(it, destinationFolderPath) }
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
