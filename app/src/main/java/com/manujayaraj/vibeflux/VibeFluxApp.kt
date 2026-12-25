package com.manujayaraj.vibeflux

import android.app.Application
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.util.Size
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.Options

class VibeFluxApp : Application(), ImageLoaderFactory {

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("video_thumb_cache"))
                    .maxSizeBytes(100L * 1024L * 1024L) // 100 MB
                    .build()
            }
            .components {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    add(MediaStoreThumbnailFetcherFactory(this@VibeFluxApp))
                }
                add(VideoFrameDecoder.Factory())
            }
            .crossfade(false)
            .build()
    }

    private class MediaStoreThumbnailFetcherFactory(
        private val app: Application
    ) : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            if (data.scheme != "content") return null
            val mime = app.contentResolver.getType(data)?.lowercase().orEmpty()
            val isMp4OrWebm = mime.contains("mp4") || mime.contains("webm") ||
                data.toString().endsWith(".mp4", ignoreCase = true) ||
                data.toString().endsWith(".webm", ignoreCase = true)
            if (!isMp4OrWebm) return null

            return Fetcher {
                val bitmap = runCatching {
                    app.contentResolver.loadThumbnail(data, Size(480, 270), null)
                }.getOrNull() ?: return@Fetcher null

                DrawableResult(
                    drawable = BitmapDrawable(app.resources, bitmap),
                    isSampled = true,
                    dataSource = DataSource.DISK
                )
            }
        }
    }
}
