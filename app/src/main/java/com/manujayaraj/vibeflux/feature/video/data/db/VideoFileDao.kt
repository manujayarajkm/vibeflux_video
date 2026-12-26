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
    val lastPlayedTimestamp: Long?,
    val hasBeenOpened: Boolean
)

@Dao
interface VideoFileDao {

    @Query("SELECT DISTINCT folderPath, folderName FROM video_files ORDER BY folderName COLLATE NOCASE ASC")
    fun getDetectedFolders(): Flow<List<DetectedFolder>>

    @Query("SELECT folderPath, COUNT(*) as videoCount FROM video_files GROUP BY folderPath ORDER BY folderName COLLATE NOCASE ASC")
    fun getUniqueFolders(): Flow<List<VideoFolder>>

    @Query("SELECT * FROM video_files WHERE folderPath = :folderPath ORDER BY dateAddedMs DESC")
    fun getVideosByFolder(folderPath: String): Flow<List<VideoFile>>

    @Query("SELECT * FROM video_files WHERE id = :id LIMIT 1")
    fun getVideoById(id: Long): Flow<VideoFile?>

    @Query("SELECT * FROM video_files WHERE id = :id LIMIT 1")
    suspend fun getVideoByIdOnce(id: Long): VideoFile?

    @Query("SELECT * FROM video_files WHERE uri = :uri OR filePath = :path LIMIT 1")
    suspend fun getVideoByUriOrPath(uri: String, path: String): VideoFile?

    @Query("SELECT * FROM video_files WHERE displayName LIKE '%' || :query || '%' ORDER BY dateAddedMs DESC")
    fun searchVideos(query: String): Flow<List<VideoFile>>

    @Query("SELECT DISTINCT folderPath FROM video_files")
    suspend fun getAllFolderPaths(): List<String>

    @Query("UPDATE video_files SET lastPlayedPositionMs = :position, lastPlayedTimestamp = :timestamp, hasBeenOpened = 1 WHERE id = :id")
    suspend fun updatePlaybackProgress(id: Long, position: Long, timestamp: Long)

    @Query("UPDATE video_files SET lastPlayedTimestamp = :timestamp, hasBeenOpened = 1 WHERE id = :id")
    suspend fun markAsOpened(id: Long, timestamp: Long)

    @Query("SELECT id, lastPlayedPositionMs, lastPlayedTimestamp, hasBeenOpened FROM video_files")
    suspend fun getAllPlaybackProgress(): List<VideoProgressSnapshot>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVideos(videos: List<VideoFile>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVideosIgnore(videos: List<VideoFile>): List<Long>

    @Query(
        """
        UPDATE video_files
        SET uri = :uri,
            filePath = :filePath,
            folderPath = :folderPath,
            folderName = :folderName,
            displayName = :displayName,
            durationMs = :durationMs,
            size = :size,
            dateAddedMs = :dateAddedMs
        WHERE id = :id
        """
    )
    suspend fun updateVideoMetadata(
        id: Long,
        uri: String,
        filePath: String,
        folderPath: String,
        folderName: String,
        displayName: String,
        durationMs: Long,
        size: Long,
        dateAddedMs: Long
    )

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
            val insertResults = insertVideosIgnore(videos)
            videos.forEachIndexed { index, video ->
                if (insertResults[index] == -1L) {
                    updateVideoMetadata(
                        id = video.id,
                        uri = video.uri,
                        filePath = video.filePath,
                        folderPath = video.folderPath,
                        folderName = video.folderName,
                        displayName = video.displayName,
                        durationMs = video.durationMs,
                        size = video.size,
                        dateAddedMs = video.dateAddedMs
                    )
                }
            }
            deleteRemovedVideos(videos.map { it.id })
        }
    }
}

@Dao
interface PlaylistDao {

    @Query("SELECT * FROM playlists ORDER BY createdAtMs DESC")
    fun getAllPlaylists(): Flow<List<Playlist>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: Playlist): Long

    suspend fun createPlaylist(name: String): Long {
        return insertPlaylist(Playlist(name = name.trim(), createdAtMs = System.currentTimeMillis()))
    }

    @Query("SELECT COALESCE(MAX(position), -1) + 1 FROM playlist_video_cross_ref WHERE playlistId = :playlistId")
    suspend fun getNextPosition(playlistId: Long): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCrossRef(crossRef: PlaylistVideoCrossRef)

    @Transaction
    suspend fun addVideoToPlaylist(playlistId: Long, videoId: Long) {
        val nextPos = getNextPosition(playlistId)
        insertCrossRef(PlaylistVideoCrossRef(playlistId = playlistId, videoId = videoId, position = nextPos))
    }

    @Query("DELETE FROM playlist_video_cross_ref WHERE playlistId = :playlistId AND videoId = :videoId")
    suspend fun removeVideoFromPlaylist(playlistId: Long, videoId: Long)

    @Query(
        """
        SELECT video_files.* FROM video_files
        INNER JOIN playlist_video_cross_ref ON video_files.id = playlist_video_cross_ref.videoId
        WHERE playlist_video_cross_ref.playlistId = :playlistId
        ORDER BY playlist_video_cross_ref.position ASC
        """
    )
    fun getVideosInPlaylist(playlistId: Long): Flow<List<VideoFile>>
}
