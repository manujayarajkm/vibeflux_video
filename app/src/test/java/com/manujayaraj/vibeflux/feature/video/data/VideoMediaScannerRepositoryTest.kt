package com.manujayaraj.vibeflux.feature.video.data

import android.content.ContentUris
import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFile
import com.manujayaraj.vibeflux.feature.video.data.db.VideoFileDao
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import kotlinx.coroutines.test.runTest
import org.junit.Before
import org.junit.Test
import java.io.File

class VideoMediaScannerRepositoryTest {

    private val context = mockk<Context>()
    private val contentResolver = mockk<ContentResolver>()
    private val videoFileDao = mockk<VideoFileDao>(relaxed = true)
    private val settingsManager = mockk<VideoSettingsManager>(relaxed = true)
    private val cursor = mockk<Cursor>(relaxed = true)

    private lateinit var repository: VideoMediaScannerRepository

    @Before
    fun setup() {
        mockkStatic(ContentUris::class)
        mockkStatic(Uri::class)
        every { ContentUris.withAppendedId(any(), any()) } returns mockk(relaxed = true)
        every { Uri.parse(any()) } returns mockk(relaxed = true)
        every { context.contentResolver } returns contentResolver
        repository = VideoMediaScannerRepository(context, videoFileDao, settingsManager)
    }

    @Test
    fun scanStorage_filtersOutHiddenFolders_whenScanHiddenIsFalse() {
        runTest {
            // Mock cursor with one hidden video and one normal video
            every { contentResolver.query(any(), any(), any(), any(), any()) } returns cursor
            every { cursor.moveToNext() } returnsMany listOf(true, true, false)
            
            val idCol = 0
            val nameCol = 1
            val durCol = 2
            val sizeCol = 3
            val dataCol = 4
            val dateCol = 5
            
            every { cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID) } returns idCol
            every { cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME) } returns nameCol
            every { cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION) } returns durCol
            every { cursor.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE) } returns sizeCol
            every { cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATA) } returns dataCol
            every { cursor.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_ADDED) } returns dateCol

            every { cursor.getLong(idCol) } returnsMany listOf(1L, 2L)
            every { cursor.getString(nameCol) } returnsMany listOf("HiddenVideo", "NormalVideo")
            every { cursor.getLong(durCol) } returnsMany listOf(1000L, 2000L)
            every { cursor.getLong(sizeCol) } returnsMany listOf(1024L, 2048L)
            every { cursor.getString(dataCol) } returnsMany listOf("/sdcard/.hidden/v1.mp4", "/sdcard/Movies/v2.mp4")
            every { cursor.getLong(dateCol) } returnsMany listOf(12345L, 67890L)

            every { settingsManager.scanHiddenAndNoMedia } returns kotlinx.coroutines.flow.flowOf(false)
            every { settingsManager.excludedFolderPaths } returns kotlinx.coroutines.flow.flowOf(emptySet<String>())

            repository.scanStorage()

            // Verify only 1 video (the normal one) was synced
            // The first row is skipped because it's hidden, so the second row's data is consumed.
            // In the repo, we call getString(dataCol) FIRST.
            // For row 1: dataCol -> "/sdcard/.hidden/v1.mp4". It matches isHidden. continue.
            // For row 2: dataCol -> "/sdcard/Movies/v2.mp4". Not hidden.
            // Then it calls idCol, nameCol, durCol, sizeCol, dateCol.
            // These will return the FIRST values in their respective returnsMany lists: 1L, "HiddenVideo", 1000L, 1024L, 12345L.
            coVerify { videoFileDao.syncVideos(match<List<VideoFile>> { it.size == 1 && it[0].displayName == "HiddenVideo" }) }
        }
    }
}
