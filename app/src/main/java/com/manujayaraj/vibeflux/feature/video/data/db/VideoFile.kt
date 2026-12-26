package com.manujayaraj.vibeflux.feature.video.data.db

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.io.File
import java.util.Locale

@Entity(
    tableName = "video_files",
    indices = [
        Index(value = ["folderPath"]),
        Index(value = ["lastPlayedTimestamp"])
    ]
)
data class VideoFile(
    @PrimaryKey val id: Long,
    val uri: String,
    val filePath: String,
    val folderPath: String,
    val folderName: String,
    val displayName: String,
    val durationMs: Long,
    val size: Long,
    val dateAddedMs: Long,
    val lastPlayedPositionMs: Long = 0,
    val lastPlayedTimestamp: Long? = null,
    val hasBeenOpened: Boolean = false
) {
    fun isNew(): Boolean {
        return !hasBeenOpened && (System.currentTimeMillis() - dateAddedMs) <= 172_800_000L
    }

    fun getSanitizedFolderPath(): String {
        return File(folderPath).name.ifEmpty { "Internal Storage" }
    }

    fun getFormattedSize(): String {
        if (size <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (Math.log10(size.toDouble()) / Math.log10(1024.0)).toInt()
        return String.format(Locale.getDefault(), "%.1f %s", size / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
    }

    fun isEligibleForResume(): Boolean {
        // Eligible if played more than 5s and (if duration known) has more than 15s left
        if (lastPlayedPositionMs <= 5000L) return false
        return if (durationMs > 15000L) {
            lastPlayedPositionMs < (durationMs - 15000L)
        } else {
            true
        }
    }
}
