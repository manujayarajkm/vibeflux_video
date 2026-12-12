package com.manujayaraj.vibeflux.feature.video.data.subtitle

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.ZipInputStream

class SubtitleDownloader(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .followRedirects(true)
        .build()
) {

    suspend fun downloadAndSaveSubtitle(
        subtitle: OnlineSubtitle,
        downloadUrl: String,
        videoFile: File
    ): Result<File> = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(downloadUrl)
                .addHeader("User-Agent", "Mozilla/5.0 (Android; Mobile; rv:120.0) Gecko/120.0 Firefox/120.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext Result.failure(Exception("Download failed: HTTP ${response.code}"))

                val parentDir = videoFile.parentFile ?: return@withContext Result.failure(Exception("Invalid video directory"))
                val targetFile = File(parentDir, "${videoFile.nameWithoutExtension}.${subtitle.langCode}.srt")

                val bytes = response.body?.bytes() ?: return@withContext Result.failure(Exception("No content received"))
                if (bytes.isEmpty()) return@withContext Result.failure(Exception("Empty payload"))

                // Check if payload is a ZIP archive (starts with PK\x03\x04 = 0x50, 0x4B, 0x03, 0x04)
                val isZip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() && bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()

                // Check if payload is GZIP (starts with 0x1F, 0x8B)
                val isGzip = bytes.size >= 2 && bytes[0] == 0x1F.toByte() && bytes[1] == 0x8B.toByte()

                var extracted = false

                if (isZip) {
                    ZipInputStream(ByteArrayInputStream(bytes)).use { zipIn ->
                        var entry = zipIn.nextEntry
                        while (entry != null) {
                            val lowerName = entry.name.lowercase()
                            if (!entry.isDirectory && (lowerName.endsWith(".srt") || lowerName.endsWith(".vtt") || lowerName.endsWith(".ass") || lowerName.endsWith(".ssa"))) {
                                FileOutputStream(targetFile).use { out ->
                                    zipIn.copyTo(out)
                                }
                                extracted = true
                                break
                            }
                            entry = zipIn.nextEntry
                        }
                    }
                } else if (isGzip) {
                    GZIPInputStream(ByteArrayInputStream(bytes)).use { gzipIn ->
                        FileOutputStream(targetFile).use { out ->
                            gzipIn.copyTo(out)
                        }
                        extracted = true
                    }
                } else {
                    FileOutputStream(targetFile).use { out ->
                        out.write(bytes)
                    }
                    extracted = true
                }

                if (extracted && targetFile.exists() && targetFile.length() > 0) {
                    Result.success(targetFile)
                } else {
                    targetFile.delete()
                    Result.failure(Exception("Could not extract a valid subtitle from archive"))
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
