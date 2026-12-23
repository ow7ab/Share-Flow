package com.example.shareflow.ui

import android.app.Application
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.domain.model.FileCategory
import com.example.shareflow.domain.model.FileSource
import com.example.shareflow.domain.model.LocalFileEntry
import com.example.shareflow.ui.files.FileSharesheetHelper
import com.example.shareflow.ui.utilities.LargeFilesContent
import com.example.shareflow.ui.utilities.LargeFilesUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class LargeFilesAndLocationTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun sampleLargeFile(
        uri: String,
        name: String,
        sizeBytes: Long,
        category: FileCategory = FileCategory.VIDEOS,
        isDownload: Boolean = false
    ) = LocalFileEntry(
        uriString = uri,
        displayName = name,
        mimeType = "video/mp4",
        sizeBytes = sizeBytes,
        lastModifiedEpochMillis = 1_750_000_000_000L,
        category = category,
        isDirectory = false,
        source = FileSource.MEDIA_STORE,
        isDownload = isDownload
    )

    @Test
    fun `large files single item exposes open original file location button`() {
        val file = sampleLargeFile("file:///storage/emulated/0/Movies/holiday.mp4", "holiday.mp4", 60L * 1024L * 1024L)
        var openedUri: String? = null

        composeRule.setContent {
            ShareFlowTheme {
                LargeFilesContent(
                    uiState = LargeFilesUiState(
                        isLoading = false,
                        files = listOf(file)
                    ),
                    onNavigateBack = {},
                    onOpenFileLocation = { openedUri = it.uriString }
                )
            }
        }

        composeRule.onNodeWithTag("large_files_screen").performScrollToNode(hasTestTag("large_file_card_0"))
        composeRule.onNodeWithTag("large_file_open_location_0").assertIsDisplayed().performClick()
        assertEquals(file.uriString, openedUri)
    }

    @Test
    fun `large files multi selection bar supports select all send share open location and batch delete`() {
        val file1 = sampleLargeFile("file:///storage/emulated/0/Movies/part1.mp4", "part1.mp4", 80L * 1024L * 1024L)
        val file2 = sampleLargeFile("file:///storage/emulated/0/Movies/part2.mp4", "part2.mp4", 40L * 1024L * 1024L)

        var selectAllClicked = false
        var sentCount = 0
        var sharedCount = 0
        var openedSingleUri: String? = null
        var deletedCount = 0

        composeRule.setContent {
            ShareFlowTheme {
                LargeFilesContent(
                    uiState = LargeFilesUiState(
                        isLoading = false,
                        files = listOf(file1, file2),
                        selectedUris = setOf(file1.uriString)
                    ),
                    onNavigateBack = {},
                    onSelectAll = { selectAllClicked = true },
                    onSendFiles = { sentCount = it.size },
                    onShareSelected = { sharedCount = it.size },
                    onOpenFileLocation = { openedSingleUri = it.uriString },
                    onDeleteFiles = { deletedCount = it.size }
                )
            }
        }

        composeRule.onNodeWithTag("large_files_selection_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("large_files_select_all_button").performClick()
        assertTrue(selectAllClicked)

        composeRule.onNodeWithTag("large_files_send_selected_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("large_files_share_selected_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("large_files_open_location_selected_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("large_files_delete_selected_button").performScrollTo().performClick()
        composeRule.onNodeWithTag("large_files_confirm_delete_selected_button").performClick()

        assertEquals(1, sentCount)
        assertEquals(1, sharedCount)
        assertEquals(file1.uriString, openedSingleUri)
        assertEquals(1, deletedCount)
    }

    @Test
    fun `large files hides single open location button when multiple files are selected`() {
        val file1 = sampleLargeFile("file:///storage/emulated/0/Movies/a.mp4", "a.mp4", 50L * 1024L * 1024L)
        val file2 = sampleLargeFile("file:///storage/emulated/0/Movies/b.mp4", "b.mp4", 70L * 1024L * 1024L)

        composeRule.setContent {
            ShareFlowTheme {
                LargeFilesContent(
                    uiState = LargeFilesUiState(
                        isLoading = false,
                        files = listOf(file1, file2),
                        selectedUris = setOf(file1.uriString, file2.uriString)
                    ),
                    onNavigateBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("large_files_selection_bar").assertIsDisplayed()
        composeRule.onNodeWithTag("large_files_open_location_selected_button").assertDoesNotExist()
        composeRule.onNodeWithTag("large_file_checkbox_0", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `FileSharesheetHelper resolves primary paths includes Downloads fallback and blocks traversal`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val downloadEntry = sampleLargeFile(
            uri = "file:///storage/emulated/0/Download/archive.zip",
            name = "archive.zip",
            sizeBytes = 120L * 1024L * 1024L,
            category = FileCategory.DOWNLOADS,
            isDownload = true
        )
        val resolved = FileSharesheetHelper.resolveOriginalLocationDisplayPath(context, downloadEntry)
        assertEquals("Download", resolved)

        val intents = FileSharesheetHelper.buildOpenLocationIntents(context, downloadEntry, resolved)
        assertTrue(intents.any { it.action == Intent.ACTION_VIEW && it.type == "vnd.android.document/directory" })
        assertTrue(intents.any { it.action == DownloadManager.ACTION_VIEW_DOWNLOADS })
        assertTrue(intents.none { it.data?.scheme.equals("file", ignoreCase = true) })

        val unsafeTraversal = FileSharesheetHelper.buildOpenLocationIntents(
            context,
            sampleLargeFile("file:///data/user/0/pkg/files/secret.bin", "secret.bin", 10L),
            "../../etc"
        )
        assertFalse(unsafeTraversal.any { it.dataString?.contains("..") == true })

        val nonPrimary = FileSharesheetHelper.buildOpenLocationIntents(
            context,
            sampleLargeFile("file:///data/user/0/pkg/files/secret.bin", "secret.bin", 10L),
            "data/user/0/pkg/files"
        )
        assertFalse(nonPrimary.any { it.dataString?.contains("primary%3Adata") == true })
    }

    @Test
    fun `large files category chips sort chips and short location hint work`() {
        val file = sampleLargeFile("file:///storage/emulated/0/Movies/clip.mp4", "clip.mp4", 90L * 1024L * 1024L)
        var selectedCategory: FileCategory? = FileCategory.DOCUMENTS
        var selectedSort: com.example.shareflow.ui.utilities.LargeFileSortOrder? = null

        composeRule.setContent {
            ShareFlowTheme {
                LargeFilesContent(
                    uiState = LargeFilesUiState(
                        isLoading = false,
                        files = listOf(file)
                    ),
                    onNavigateBack = {},
                    onCategorySelected = { selectedCategory = it },
                    onSortOrderSelected = { selectedSort = it }
                )
            }
        }

        composeRule.onNodeWithTag("large_files_screen").performScrollToNode(hasTestTag("large_category_filters"))
        composeRule.onNodeWithTag("large_category_videos").performScrollTo().performClick()
        assertEquals(FileCategory.VIDEOS, selectedCategory)

        composeRule.onNodeWithTag("large_files_screen").performScrollToNode(hasTestTag("large_sort_filters"))
        composeRule.onNodeWithTag("large_sort_name_asc").performScrollTo().performClick()
        assertEquals(com.example.shareflow.ui.utilities.LargeFileSortOrder.NAME_ASC, selectedSort)

        composeRule.onNodeWithTag("large_files_screen").performScrollToNode(hasTestTag("large_file_card_0"))
        composeRule.onNodeWithTag("large_file_location_hint_0", useUnmergedTree = true).assertIsDisplayed()
    }
}
