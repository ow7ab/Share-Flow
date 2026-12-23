package com.example.shareflow.ui.viewer.documents

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Lightweight, bounded persistence for PDF reading progress (last page index per document URI hash).
 * Uses SHA-256 hashed keys so raw file paths and user document names are never stored in plain prefs.
 */
object PdfReaderPreferences {
    private const val PREFS_NAME = "shareflow_pdf_reader_prefs"
    private const val KEY_PREFIX = "last_page_"
    private const val MAX_STORED_ENTRIES = 100

    private fun keyForUri(uriString: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(uriString.toByteArray(Charsets.UTF_8))
        val hex = buildString(24) {
            for (i in 0 until 12) {
                append("%02x".format(digest[i]))
            }
        }
        return KEY_PREFIX + hex
    }

    fun getLastPage(context: Context, uriString: String): Int {
        if (uriString.isBlank()) return 0
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getInt(keyForUri(uriString), 0).coerceAtLeast(0)
        }.getOrDefault(0)
    }

    fun saveLastPage(context: Context, uriString: String, pageIndex: Int) {
        if (uriString.isBlank() || pageIndex < 0) return
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val key = keyForUri(uriString)
            val editor = prefs.edit()
            if (pageIndex == 0) {
                editor.remove(key)
            } else {
                // Keep preferences bounded by evicting an older entry when exceeding MAX_STORED_ENTRIES
                val allKeys = prefs.all.keys
                if (key !in allKeys && allKeys.size >= MAX_STORED_ENTRIES) {
                    val toRemove = allKeys.firstOrNull { it != key }
                    if (toRemove != null) editor.remove(toRemove)
                }
                editor.putInt(key, pageIndex)
            }
            editor.apply()
        }
    }

    private const val BOOKMARK_PREFIX = "bookmarks_"

    private fun bookmarkKeyForUri(uriString: String): String =
        BOOKMARK_PREFIX + keyForUri(uriString).removePrefix(KEY_PREFIX)

    fun getBookmarks(context: Context, uriString: String): Set<Int> {
        if (uriString.isBlank()) return emptySet()
        return runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(bookmarkKeyForUri(uriString), null).orEmpty()
            if (raw.isBlank()) emptySet()
            else raw.split(',')
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it >= 0 }
                .toSortedSet()
        }.getOrDefault(emptySet())
    }

    fun toggleBookmark(context: Context, uriString: String, pageIndex: Int): Set<Int> {
        if (uriString.isBlank() || pageIndex < 0) return emptySet()
        val current = getBookmarks(context, uriString).toSortedSet()
        if (!current.add(pageIndex)) {
            current.remove(pageIndex)
        }
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val key = bookmarkKeyForUri(uriString)
            val editor = prefs.edit()
            if (current.isEmpty()) {
                editor.remove(key)
            } else {
                val allKeys = prefs.all.keys
                if (key !in allKeys && allKeys.size >= MAX_STORED_ENTRIES) {
                    val toRemove = allKeys.firstOrNull { it != key }
                    if (toRemove != null) editor.remove(toRemove)
                }
                editor.putString(key, current.take(100).joinToString(","))
            }
            editor.apply()
        }
        return current
    }
}

/**
 * Exports a rendered PDF page bitmap as PNG into app cache and shares it via FileProvider.
 */
object PdfPageShareHelper {
    private const val CACHE_SUBDIR = "pdf_page_exports"

    fun sharePageBitmap(
        context: Context,
        bitmap: Bitmap,
        pageNumberOneBased: Int,
        chooserTitle: String
    ): Boolean {
        return runCatching {
            val dir = File(context.cacheDir, CACHE_SUBDIR).apply {
                mkdirs()
                // Keep export cache tidy
                listFiles()?.forEach { old ->
                    if (System.currentTimeMillis() - old.lastModified() > 24L * 60L * 60L * 1000L) {
                        old.delete()
                    }
                }
            }
            val outFile = File(dir, "pdf_page_${pageNumberOneBased}.png")
            FileOutputStream(outFile).use { stream ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, stream)
                stream.flush()
            }
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                outFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri("Page $pageNumberOneBased", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(intent, chooserTitle).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}

/**
 * Streams a read-only PDF URI directly to Android's [PrintManager] using a safe [PrintDocumentAdapter].
 */
object PdfPrintHelper {
    fun printPdf(context: Context, uriString: String, jobName: String): Boolean {
        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val parsedUri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return false
        val safeJobName = jobName.ifBlank { "ShareFlow PDF" }.take(80)

        val adapter = object : PrintDocumentAdapter() {
            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes?,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder(safeJobName)
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>?,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                try {
                    val input = when {
                        parsedUri.scheme.equals("content", ignoreCase = true) ->
                            context.contentResolver.openInputStream(parsedUri)
                        parsedUri.scheme.equals("file", ignoreCase = true) ->
                            parsedUri.path?.let { FileInputStream(File(it)) }
                        !uriString.contains("://") -> FileInputStream(File(uriString))
                        else -> null
                    }
                    if (input == null) {
                        callback.onWriteFailed("Unable to open PDF stream for printing.")
                        return
                    }
                    input.use { inStream ->
                        FileOutputStream(destination.fileDescriptor).use { outStream ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                if (cancellationSignal?.isCanceled == true) {
                                    callback.onWriteCancelled()
                                    return
                                }
                                val read = inStream.read(buffer)
                                if (read <= 0) break
                                outStream.write(buffer, 0, read)
                            }
                            outStream.flush()
                        }
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.message ?: "Failed to print PDF.")
                }
            }
        }

        return runCatching {
            printManager.print(safeJobName, adapter, null)
            true
        }.getOrDefault(false)
    }
}
