package com.manujayaraj.vibeflux.feature.video.data.db

import androidx.room.*
import kotlinx.coroutines.flow.Flow

data class DetectedFolder(
    val folderPath: String,
    val folderName: String
)

data class VideoProgressSnapshot(
    val id: Long,
    val lastPlayedPositionMs: Long,
    val lastPlayedTimestamp: Long?
)

@Dao
interface VideoFileDao {

    @Query("SELECT DISTINCT folderPath, folderName FROM video_files ORDER BY folderName ASC")
    fun getDetectedFolders(): Flow<List<DetectedFolder>>

    @Query("SELECT folderPath, COUNT(*) as videoCount FROM video_files GROUP BY folderPath ORDER BY folderPath ASC")
    fun getUniqueFolders(): Flow<List<VideoFolder>>

    @Query("SELECT * FROM video_files WHERE folderPath = :folderPath ORDER BY dateAddedMs DESC")
    fun getVideosByFolder(folderPath: String): Flow<List<VideoFile>>

    @Query("SELECT * FROM video_files WHERE lastPlayedTimestamp IS NOT NULL ORDER BY lastPlayedTimestamp DESC LIMIT 10")
    fun getRecentlyPlayedVideos(): Flow<List<VideoFile>>

    @Query("SELECT * FROM video_files WHERE id = :id LIMIT 1")
    fun getVideoById(id: Long): Flow<VideoFile?>

    @Query("SELECT * FROM video_files WHERE displayName LIKE '%' || :query || '%' ORDER BY dateAddedMs DESC")
    fun searchVideos(query: String): Flow<List<VideoFile>>

    @Query("UPDATE video_files SET lastPlayedPositionMs = :position, lastPlayedTimestamp = :timestamp WHERE id = :id")
    suspend fun updatePlaybackProgress(id: Long, position: Long, timestamp: Long)

    @Query("SELECT id, lastPlayedPositionMs, lastPlayedTimestamp FROM video_files")
    suspend fun getAllPlaybackProgress(): List<VideoProgressSnapshot>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideos(videos: List<VideoFile>)

    @Query("DELETE FROM video_files")
    suspend fun clearAll()

    @Query("DELETE FROM video_files WHERE id NOT IN (:ids)")
    suspend fun deleteRemovedVideos(ids: List<Long>)

    @Query("DELETE FROM video_files WHERE id = :id")
    suspend fun deleteVideo(id: Long)

    @Query("DELETE FROM video_files WHERE id IN (:ids)")
    suspend fun deleteVideos(ids: List<Long>)

    @Query("UPDATE video_files SET lastPlayedPositionMs = :position, lastPlayedTimestamp = :timestamp WHERE id IN (:ids)")
    suspend fun updateBatchPlaybackProgress(ids: List<Long>, position: Long, timestamp: Long?)

    @Update
    suspend fun updateVideo(video: VideoFile)

    @Transaction
    suspend fun syncVideos(videos: List<VideoFile>) {
        if (videos.isEmpty()) {
            clearAll()
        } else {
            insertVideos(videos)
            deleteRemovedVideos(videos.map { it.id })
        }
    }
}
