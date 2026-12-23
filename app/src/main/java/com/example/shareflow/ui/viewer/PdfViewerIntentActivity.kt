package com.example.shareflow.ui.viewer

import android.content.ClipData
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.ShareFlowApplication
import com.example.shareflow.core.designsystem.components.ShareFlowTopBar
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.core.di.LocalAppContainer
import com.example.shareflow.domain.model.AppSettings
import com.example.shareflow.ui.viewer.documents.DocumentErrorState
import com.example.shareflow.ui.viewer.documents.PdfDocumentViewer

/**
 * Helper to open a PDF in another installed PDF app without looping back into [PdfViewerIntentActivity].
 */
object ExternalPdfIntentHelper {

    fun openInExternalApp(context: Context, uri: Uri): Boolean {
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/pdf")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (uri.scheme == "content") {
                clipData = ClipData.newRawUri("PDF", uri)
            }
        }
        val pm = context.packageManager
        val candidates = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(viewIntent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(viewIntent, 0)
        }.filterNot { it.activityInfo.packageName == context.packageName }

        val target = candidates.firstOrNull() ?: return false
        val targeted = Intent(viewIntent).apply {
            component = ComponentName(target.activityInfo.packageName, target.activityInfo.name)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            context.startActivity(targeted)
            true
        }.getOrDefault(false)
    }

    fun sharePdf(context: Context, uri: Uri, title: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TITLE, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (uri.scheme == "content") {
                clipData = ClipData.newRawUri(title, uri)
            }
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, title))
        }
    }

    fun resolveDisplayName(context: Context, uri: Uri): String {
        if (uri.scheme == "content") {
            runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(OpenableColumns.DISPLAY_NAME),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) {
                            val name = cursor.getString(idx)
                            if (!name.isNullOrBlank()) return name
                        }
                    }
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "Document.pdf"
    }
}

/**
 * Dedicated edge-to-edge offline PDF Reader activity invoked via Android's `ACTION_VIEW` intent
 * for `application/pdf` (`content://` and `file://` URIs) in strict read-only mode.
 */
class PdfViewerIntentActivity : FragmentActivity() {

    private var activePdfUri by mutableStateOf<Uri?>(null)
    private var activePdfTitle by mutableStateOf("Document.pdf")

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        consumeIntent(intent)

        val appContainer = (application as? ShareFlowApplication)?.container

        val initialSettings = appContainer?.settingsRepository?.peekInitialSettings()

        setContent {
            val settings = if (appContainer != null) {
                appContainer.settingsRepository.settings
                    .collectAsStateWithLifecycle(initialValue = initialSettings ?: AppSettings())
                    .value
            } else {
                AppSettings()
            }

            val content: @Composable () -> Unit = {
                ShareFlowTheme(
                    themeMode = settings.themeMode,
                    useDynamicColor = settings.useDynamicColor,
                    accentColor = settings.accentColor,
                    appLanguage = settings.appLanguage
                ) {
                    PdfIntentViewerContent(
                        uri = activePdfUri,
                        title = activePdfTitle,
                        onClose = { finish() }
                    )
                }
            }

            if (appContainer != null) {
                CompositionLocalProvider(LocalAppContainer provides appContainer) {
                    content()
                }
            } else {
                content()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntent(intent)
    }

    private fun consumeIntent(intent: Intent?) {
        val uri = intent?.data?.takeIf { it.scheme == "content" || it.scheme == "file" }
        activePdfUri = uri
        activePdfTitle = if (uri != null) {
            ExternalPdfIntentHelper.resolveDisplayName(this, uri)
        } else {
            getString(R.string.pdf_reader_title)
        }
    }
}

@Composable
internal fun PdfIntentViewerContent(
    uri: Uri?,
    title: String,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    var isFullscreen by remember { mutableStateOf(false) }

    val openExternalAction: (() -> Unit)? = if (uri != null) {
        { ExternalPdfIntentHelper.openInExternalApp(context, uri) }
    } else {
        null
    }

    val safeInsets = WindowInsets.statusBars
        .union(WindowInsets.navigationBars)
        .union(WindowInsets.displayCutout)

    Scaffold(
        containerColor = androidx.compose.material3.MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxSize()
            .testTag("pdf_intent_viewer_screen"),
        topBar = {
            if (!isFullscreen) {
                ShareFlowTopBar(
                    title = title,
                    onNavigateBack = onClose,
                    actions = {
                        if (uri != null) {
                            IconButton(
                                onClick = { ExternalPdfIntentHelper.sharePdf(context, uri, title) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("pdf_intent_share_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Share,
                                    contentDescription = stringResource(R.string.files_action_share)
                                )
                            }
                            IconButton(
                                onClick = { ExternalPdfIntentHelper.openInExternalApp(context, uri) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("pdf_intent_open_external_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = stringResource(R.string.doc_viewer_open_externally)
                                )
                            }
                        }
                    }
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (isFullscreen) {
                        Modifier.windowInsetsPadding(safeInsets.only(WindowInsetsSides.Top + WindowInsetsSides.Bottom))
                    } else {
                        Modifier.padding(innerPadding)
                    }
                ),
            contentAlignment = Alignment.Center
        ) {
            if (uri == null) {
                DocumentErrorState(
                    message = stringResource(R.string.doc_viewer_error_corrupt),
                    onOpenExternal = null
                )
            } else {
                PdfDocumentViewer(
                    uriString = uri.toString(),
                    isFullscreen = isFullscreen,
                    onToggleFullscreen = { isFullscreen = !isFullscreen },
                    onOpenExternal = openExternalAction,
                    applyBottomNavInset = false,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }
}
