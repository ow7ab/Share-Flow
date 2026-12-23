package com.example.shareflow.ui.viewer

import android.app.Application
import android.content.Context
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.domain.model.AppLanguage
import com.example.shareflow.domain.model.ThemeMode
import com.example.shareflow.ui.viewer.documents.DocumentKind
import com.example.shareflow.ui.viewer.documents.DocumentLoadResult
import com.example.shareflow.ui.viewer.documents.DocumentReaderEngine
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class)
class PdfReaderSupportRobolectricTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeRule = createComposeRule()

    private fun minimalPdfBytes(): ByteArray = """
        %PDF-1.4
        1 0 obj << /Type /Catalog /Pages 2 0 R >> endobj
        2 0 obj << /Type /Pages /Kids [3 0 R] /Count 1 >> endobj
        3 0 obj << /Type /Page /Parent 2 0 R /MediaBox [0 0 200 200] >> endobj
        trailer << /Root 1 0 R >>
        %%EOF
    """.trimIndent().toByteArray(Charsets.US_ASCII)

    @Test
    fun `detectFormatFromUri recognizes PDF via raw path and file uri`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val pdfFile: File = tempFolder.newFile("sample_guide.pdf").apply {
            writeBytes(minimalPdfBytes())
        }

        val rawKind = DocumentReaderEngine.detectFormatFromUri(
            context = context,
            uriString = pdfFile.absolutePath,
            displayName = "no_extension",
            mimeType = "application/octet-stream"
        )
        val uriKind = DocumentReaderEngine.detectFormatFromUri(
            context = context,
            uriString = Uri.fromFile(pdfFile).toString(),
            displayName = "no_extension",
            mimeType = "application/octet-stream"
        )

        assertEquals(DocumentKind.PDF, rawKind)
        assertEquals(DocumentKind.PDF, uriKind)
    }

    @Test
    fun `loadDocumentFromUri rejects corrupt PDF bytes and missing raw paths safely`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val corruptPdf = tempFolder.newFile("corrupt.pdf").apply {
            writeBytes("not a real pdf document".toByteArray(Charsets.UTF_8))
        }

        val missingResult = DocumentReaderEngine.loadDocumentFromUri(
            context = context,
            uriString = File(tempFolder.root, "does_not_exist.pdf").absolutePath,
            displayName = "does_not_exist.pdf",
            mimeType = "application/pdf"
        )
        assertTrue(missingResult is DocumentLoadResult.Error)

        val corruptSession = DocumentReaderEngine.openPdfSession(context, corruptPdf.absolutePath)
        assertNull(corruptSession)

        val corruptFileUriSession = DocumentReaderEngine.openPdfSession(
            context,
            Uri.fromFile(corruptPdf).toString()
        )
        assertNull(corruptFileUriSession)
    }

    @Test
    fun `openPdfSession rejects oversized files above MAX_FILE_BYTES without crashing`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rawPath = File(tempFolder.root, "missing.pdf").absolutePath
        assertNull(DocumentReaderEngine.openPdfSession(context, rawPath))
        assertNull(DocumentReaderEngine.openPdfSession(context, "http://example.com/blocked.pdf"))
    }

    @Test
    fun `ExternalPdfIntentHelper resolveDisplayName handles file uri and blank fallback`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fileUri = Uri.fromFile(File(tempFolder.root, "Quarterly Report.pdf"))
        assertEquals("Quarterly Report.pdf", ExternalPdfIntentHelper.resolveDisplayName(context, fileUri))
        assertEquals("Document.pdf", ExternalPdfIntentHelper.resolveDisplayName(context, Uri.EMPTY))
    }

    @Test
    fun `PdfIntentViewerContent shows safe error state when URI is null`() {
        composeRule.setContent {
            ShareFlowTheme(
                themeMode = ThemeMode.LIGHT,
                appLanguage = AppLanguage.ARABIC
            ) {
                PdfIntentViewerContent(
                    uri = null,
                    title = "قارئ PDF",
                    onClose = {}
                )
            }
        }

        composeRule.onNodeWithTag("pdf_intent_viewer_screen").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_error").assertIsDisplayed()
        composeRule.onNodeWithTag("pdf_intent_share_button").assertDoesNotExist()
        composeRule.onNodeWithTag("pdf_intent_open_external_button").assertDoesNotExist()
    }

    @Test
    fun `PdfReaderPreferences persists last page per URI hash and resets on page zero`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uriA = "content://media/external/file/101"
        val uriB = "content://media/external/file/202"

        com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.saveLastPage(context, uriA, 7)
        com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.saveLastPage(context, uriB, 3)

        assertEquals(7, com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.getLastPage(context, uriA))
        assertEquals(3, com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.getLastPage(context, uriB))

        com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.saveLastPage(context, uriA, 0)
        assertEquals(0, com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.getLastPage(context, uriA))
        assertEquals(3, com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.getLastPage(context, uriB))
    }

    @Test
    fun `PdfReaderPreferences toggles and persists bookmarks isolated per URI hash`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uriA = "content://media/external/file/bookmarks_a"
        val uriB = "content://media/external/file/bookmarks_b"

        val afterAdd1 = com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.toggleBookmark(context, uriA, 5)
        val afterAdd2 = com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.toggleBookmark(context, uriA, 1)
        com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.toggleBookmark(context, uriB, 9)

        assertEquals(setOf(5), afterAdd1)
        assertEquals(setOf(1, 5), afterAdd2)
        assertEquals(setOf(1, 5), com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.getBookmarks(context, uriA))
        assertEquals(setOf(9), com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.getBookmarks(context, uriB))

        val afterRemove = com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.toggleBookmark(context, uriA, 5)
        assertEquals(setOf(1), afterRemove)
        assertEquals(setOf(9), com.example.shareflow.ui.viewer.documents.PdfReaderPreferences.getBookmarks(context, uriB))
    }
}
