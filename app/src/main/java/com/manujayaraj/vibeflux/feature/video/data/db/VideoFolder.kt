package com.manujayaraj.vibeflux.feature.video.data.db

import java.io.File

data class VideoFolder(
    val folderPath: String,
    val videoCount: Int
) {
    fun getSanitizedName(): String {
        return File(folderPath).name.ifEmpty { "Internal Storage" }
    }
}
