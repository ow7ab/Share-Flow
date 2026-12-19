package com.example.shareflow.media

import android.content.ComponentCallbacks2
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.common.AppResult
import com.example.shareflow.core.common.Clock
import com.example.shareflow.core.security.Sha256ChecksumVerifier
import com.example.shareflow.data.local.database.ShareFlowDatabase
import com.example.shareflow.data.repository.AndroidFileManagerRepository
import com.example.shareflow.domain.model.FileCapabilities
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileSource
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.domain.model.MediaImageItem
import com.example.shareflow.testutil.TestDispatcherProvider
import com.example.shareflow.ui.files.FilesScreen
import com.example.shareflow.ui.media.GallerySortOrder
import com.example.shareflow.ui.media.ImageGalleryViewModel
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.core.di.LocalAppContainer
import com.example.shareflow.core.di.AppContainer
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-xhdpi")
class GalleryUpgradeAndFilesDedupTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val testDispatcher = StandardTestDispatcher()
    private lateinit var context: Context
    private lateinit var db: ShareFlowDatabase
    private lateinit var tempDir: File
    private lateinit var repo: MediaCenterRepository

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, ShareFlowDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        tempDir = File(context.cacheDir, "gal_test_${UUID.randomUUID()}").apply { mkdirs() }
        val dispatchers = TestDispatcherProvider(testDispatcher)
        val fileRepo = AndroidFileManagerRepository(context, Sha256ChecksumVerifier(), dispatchers)
        repo = MediaCenterRepository(
            context = context,
            fileManagerRepository = fileRepo,
            mediaPlaybackDao = db.mediaPlaybackDao(),
            musicPlaylistDao = db.musicPlaylistDao(),
            dispatchers = dispatchers,
            clock = object : Clock { override fun nowEpochMillis() = 1_750_000_000_000L }
        )
    }

    @After
    fun tearDown() {
        db.close()
        tempDir.deleteRecursively()
        Dispatchers.resetMain()
    }

    @Test
    fun `hydrateImageDetails lazily fills dimensions and clearMemoryCaches runs safely`() = runTest {
        val imgFile = File(tempDir, "sample.png")
        val bmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Color.CYAN)
        FileOutputStream(imgFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        val initial = MediaImageItem(
            uriString = Uri.fromFile(imgFile).toString(),
            displayName = "sample.png",
            albumName = "Test",
            mimeType = "image/png",
            sizeBytes = imgFile.length(),
            widthPx = 0,
            heightPx = 0,
            dateModifiedEpochMillis = imgFile.lastModified()
        )
        val hydrated = repo.hydrateImageDetails(initial)
        assertEquals(64, hydrated.widthPx)
        assertEquals(48, hydrated.heightPx)

        // Memory pressure trim should execute cleanly without throwing
        repo.clearMemoryCaches(ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW)
        repo.clearMemoryCaches(ComponentCallbacks2.TRIM_MEMORY_BACKGROUND)
    }

    @Test
    fun `image gallery view model sorts multi-selects and cleans selection accurately`() = runTest {
        val imgA = File(tempDir, "b_small.png")
        val imgB = File(tempDir, "a_large.png")
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)
        FileOutputStream(imgA).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileOutputStream(imgB).use {
            bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            it.write(ByteArray(2048)) // make imgB larger
        }
        bmp.recycle()
        imgA.setLastModified(1_000_000L)
        imgB.setLastModified(2_000_000L)

        val vm = ImageGalleryViewModel(repo)
        vm.addPickedUris(listOf(Uri.fromFile(imgA).toString(), Uri.fromFile(imgB).toString()))
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.allImages.size)
        vm.setSortOrder(GallerySortOrder.NAME_ASC)
        assertEquals("a_large.png", vm.uiState.value.visibleImages.first().displayName)
        vm.setSortOrder(GallerySortOrder.LARGEST_FIRST)
        assertEquals("a_large.png", vm.uiState.value.visibleImages.first().displayName)

        // Multi-select
        val uriA = Uri.fromFile(imgA).toString()
        vm.toggleSelection(uriA)
        assertTrue(vm.uiState.value.isSelectionMode)
        assertEquals(1, vm.uiState.value.selectedUris.size)
        vm.selectAllVisible()
        assertEquals(2, vm.uiState.value.selectedUris.size)
        vm.clearSelection()
        assertFalse(vm.uiState.value.isSelectionMode)
    }

    @Test
    fun `files screen omits duplicate media filter chips while keeping file categories`() {
        val app = context.applicationContext as com.example.ShareFlowApplication
        composeRule.setContent {
            ShareFlowTheme {
                androidx.compose.runtime.CompositionLocalProvider(LocalAppContainer provides app.container) {
                    FilesScreen(onOpenCategory = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("files_unified_media_players").assertExists()
        composeRule.onNodeWithTag("files_inline_category_filters").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("files_filter_chip_all").assertIsDisplayed()
        composeRule.onNodeWithTag("files_filter_chip_documents").assertIsDisplayed()
        composeRule.onNodeWithTag("files_filter_chip_archives").assertIsDisplayed()
        composeRule.onNodeWithTag("files_filter_chip_images").assertDoesNotExist()
        composeRule.onNodeWithTag("files_filter_chip_videos").assertDoesNotExist()
        composeRule.onNodeWithTag("files_filter_chip_audio").assertDoesNotExist()
    }
}
