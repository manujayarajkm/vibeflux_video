package com.manujayaraj.vibeflux.feature.video.data.subtitle

import java.util.regex.Pattern

object SubtitleQuerySanitizer {

    private val RELEASE_TAGS = listOf(
        "1080p", "720p", "480p", "2160p", "4k", "8k",
        "BluRay", "BRRip", "DVDRip", "HDRip", "WEB-DL", "WEBRip", "HDTV",
        "x264", "x265", "h264", "h265", "HEVC", "AVC",
        "YIFY", "RARBG", "PSA", "10bit", "Dual-Audio", "Multi-Audio",
        "ESub", "SoftSub", "HardSub",
        "\\[eztv\\]", "\\[yts\\]", "\\(.*?\\)", "\\[.*?\\]"
    )

    private val EXTENSIONS = listOf(".mkv", ".mp4", ".avi", ".webm", ".3gp", ".flv")

    private val SEPARATORS = Pattern.compile("[._-]")

    fun sanitize(filename: String): String {
        var cleanName = filename

        // 1. Remove extensions
        EXTENSIONS.forEach { ext ->
            if (cleanName.lowercase().endsWith(ext)) {
                cleanName = cleanName.substring(0, cleanName.length - ext.length)
            }
        }

        // 2. Remove common release tags (case insensitive)
        RELEASE_TAGS.forEach { tag ->
            val pattern = Pattern.compile("(?i)\\b$tag\\b")
            cleanName = pattern.matcher(cleanName).replaceAll("")
        }

        // 3. Replace separators with spaces
        cleanName = SEPARATORS.matcher(cleanName).replaceAll(" ")

        // 4. Remove extra whitespace and trim
        cleanName = cleanName.replace("\\s+".toRegex(), " ").trim()

        return cleanName
    }
}
