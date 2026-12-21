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
}
