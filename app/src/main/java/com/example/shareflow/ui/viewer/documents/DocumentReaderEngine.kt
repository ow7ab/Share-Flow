package com.example.shareflow.ui.viewer.documents

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.LruCache
import android.util.Xml
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.Charset
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import java.util.zip.InflaterInputStream
import java.util.zip.ZipInputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser

enum class DocumentKind {
    PDF,
    DOCX,
    DOC,
    XLSX,
    XLS,
    UNKNOWN
}

data class WordRun(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false
)

sealed class WordBlock {
    data class Heading(val level: Int, val text: String) : WordBlock()
    data class Paragraph(
        val runs: List<WordRun>,
        val isListItem: Boolean = false,
        val listMarker: String? = null
    ) : WordBlock()
    data class Table(val rows: List<List<String>>) : WordBlock()
}

data class ParsedWordDocument(
    val blocks: List<WordBlock>,
    val macrosIgnored: Boolean = false,
    val truncated: Boolean = false
) {
    val searchableTexts: List<String> by lazy {
        blocks.map { block ->
            when (block) {
                is WordBlock.Heading -> block.text
                is WordBlock.Paragraph -> block.runs.joinToString("") { it.text }
                is WordBlock.Table -> block.rows.joinToString(" ") { row -> row.joinToString(" ") }
            }
        }
    }
}

data class SpreadsheetCell(
    val displayValue: String,
    val isNumeric: Boolean = false
)

data class SpreadsheetSheet(
    val name: String,
    val rows: List<List<SpreadsheetCell>>,
    val columnCount: Int,
    val truncated: Boolean = false
)

data class ParsedSpreadsheetDocument(
    val sheets: List<SpreadsheetSheet>,
    val macrosIgnored: Boolean = false,
    val truncated: Boolean = false
)

sealed class DocumentLoadResult {
    data class Word(val document: ParsedWordDocument) : DocumentLoadResult()
    data class Spreadsheet(val document: ParsedSpreadsheetDocument) : DocumentLoadResult()
    data class PdfReady(val pageCount: Int, val searchablePageTexts: List<String>) : DocumentLoadResult()
    data class Error(val reason: String, val tooLarge: Boolean = false) : DocumentLoadResult()
    data object Unsupported : DocumentLoadResult()
}

/**
 * Thread-safe, strictly read-only wrapper around Android's [PdfRenderer] with bounded LRU bitmap caching
 * and automatic temp-file cleanup so source files are never mutated.
 */
class SafePdfDocumentSession internal constructor(
    private val fileDescriptor: ParcelFileDescriptor,
    private val renderer: PdfRenderer,
    private val tempFile: File?,
    val searchablePageTexts: List<String>
) : Closeable {

    private val rendererLock = Any()
    private val pageCache = object : LruCache<Int, Bitmap>(MAX_CACHED_BYTES) {
        override fun sizeOf(key: Int, value: Bitmap): Int = value.byteCount
    }

    val pageCount: Int = renderer.pageCount

    @Volatile
    private var closed = false

    suspend fun renderPage(pageIndex: Int, targetWidthPx: Int): Bitmap? = withContext(Dispatchers.IO) {
        currentCoroutineContext().ensureActive()
        if (closed || pageIndex !in 0 until pageCount) return@withContext null
        val bucketWidth = targetWidthPx.coerceIn(320, 2048)
        val cacheKey = pageIndex * 10000 + bucketWidth
        pageCache.get(cacheKey)?.let { cached ->
            if (!cached.isRecycled) return@withContext cached
        }
        synchronized(rendererLock) {
            if (closed) return@synchronized null
            pageCache.get(cacheKey)?.let { cached ->
                if (!cached.isRecycled) return@synchronized cached
            }
            renderPageLocked(pageIndex, bucketWidth, cacheKey)
        }
    }

    /**
     * Warms the bounded LRU cache for an adjacent page without throwing or blocking active UI renders.
     */
    suspend fun prefetchPage(pageIndex: Int, targetWidthPx: Int) = withContext(Dispatchers.IO) {
        if (closed || pageIndex !in 0 until pageCount) return@withContext
        val bucketWidth = targetWidthPx.coerceIn(320, 2048)
        val cacheKey = pageIndex * 10000 + bucketWidth
        if (pageCache.get(cacheKey)?.isRecycled == false) return@withContext
        runCatching {
            currentCoroutineContext().ensureActive()
            synchronized(rendererLock) {
                if (!closed && pageCache.get(cacheKey)?.isRecycled != false) {
                    renderPageLocked(pageIndex, bucketWidth, cacheKey)
                }
            }
        }
    }

    private fun renderPageLocked(pageIndex: Int, bucketWidth: Int, cacheKey: Int): Bitmap? {
        return try {
            renderer.openPage(pageIndex).use { page ->
                val ratio = if (page.width > 0) page.height.toFloat() / page.width.toFloat() else 1.414f
                val width = bucketWidth
                val height = (width * ratio).toInt().coerceIn(200, 3200)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                pageCache.put(cacheKey, bitmap)
                bitmap
            }
        } catch (_: OutOfMemoryError) {
            // Free cached pages and retry once at reduced resolution on memory-constrained devices.
            pageCache.evictAll()
            try {
                renderer.openPage(pageIndex).use { page ->
                    val ratio = if (page.width > 0) page.height.toFloat() / page.width.toFloat() else 1.414f
                    val reducedWidth = (bucketWidth / 2).coerceAtLeast(320)
                    val reducedHeight = (reducedWidth * ratio).toInt().coerceIn(200, 1600)
                    val bitmap = Bitmap.createBitmap(reducedWidth, reducedHeight, Bitmap.Config.RGB_565)
                    bitmap.eraseColor(Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap
                }
            } catch (_: Throwable) {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun close() {
        synchronized(rendererLock) {
            if (closed) return
            closed = true
            pageCache.evictAll()
            runCatching { renderer.close() }
            runCatching { fileDescriptor.close() }
            runCatching { tempFile?.delete() }
        }
    }

    companion object {
        private const val MAX_CACHED_BYTES = 24 * 1024 * 1024
    }
}

object DocumentReaderEngine {
    const val MAX_FILE_BYTES: Long = 50L * 1024L * 1024L
    const val MAX_ZIP_ENTRIES: Int = 2_000
    const val MAX_ZIP_UNCOMPRESSED_BYTES: Long = 64L * 1024L * 1024L
    const val MAX_SINGLE_ENTRY_BYTES: Int = 24 * 1024 * 1024
    const val MAX_DOC_BLOCKS: Int = 4_000
    const val MAX_SHEET_ROWS: Int = 1_500
    const val MAX_SHEET_COLS: Int = 128

    private val PDF_MAGIC = byteArrayOf(0x25, 0x50, 0x44, 0x46) // %PDF
    private val ZIP_MAGIC = byteArrayOf(0x50, 0x4B, 0x03, 0x04) // PK\x03\x04
    private val OLE2_MAGIC = byteArrayOf(
        0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
        0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()
    )

    private val OFFICE_EXTENSIONS = setOf("pdf", "doc", "docx", "docm", "xls", "xlsx", "xlsm")
    private val OFFICE_MIMES = setOf(
        "application/pdf",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.ms-word.document.macroenabled.12",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.ms-excel.sheet.macroenabled.12"
    )

    fun isCandidateDocument(mimeType: String, displayName: String): Boolean {
        val ext = displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in OFFICE_EXTENSIONS) return true
        return mimeType.lowercase(Locale.ROOT) in OFFICE_MIMES
    }

    fun detectDocumentFormat(
        bytes: ByteArray,
        fileName: String,
        mimeType: String
    ): DocumentKind {
        val ext = fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)
        val mime = mimeType.lowercase(Locale.ROOT)
        if (bytes.startsWith(PDF_MAGIC)) return DocumentKind.PDF
        if (bytes.startsWith(ZIP_MAGIC)) {
            val zipKind = peekZipOfficeKind(bytes)
            if (zipKind != DocumentKind.UNKNOWN) return zipKind
        }
        if (bytes.startsWith(OLE2_MAGIC)) {
            val oleKind = peekOle2OfficeKind(bytes)
            if (oleKind != DocumentKind.UNKNOWN) return oleKind
            return when {
                ext == "xls" || mime.contains("excel") -> DocumentKind.XLS
                ext == "doc" || mime.contains("msword") -> DocumentKind.DOC
                else -> DocumentKind.UNKNOWN
            }
        }
        return when {
            ext == "pdf" || mime == "application/pdf" -> DocumentKind.PDF
            ext == "docx" || ext == "docm" -> DocumentKind.DOCX
            ext == "doc" -> DocumentKind.DOC
            ext == "xlsx" || ext == "xlsm" -> DocumentKind.XLSX
            ext == "xls" -> DocumentKind.XLS
            else -> DocumentKind.UNKNOWN
        }
    }

    suspend fun detectFormatFromUri(
        context: Context,
        uriString: String,
        displayName: String,
        mimeType: String
    ): DocumentKind = withContext(Dispatchers.IO) {
        val prefix = runCatching {
            openReadOnlyStream(context, uriString)?.use { stream ->
                readHeaderBytes(stream, 8192)
            }
        }.getOrNull()
        if (prefix != null && prefix.isNotEmpty()) {
            val byMagic = when {
                prefix.startsWith(PDF_MAGIC) -> DocumentKind.PDF
                prefix.startsWith(ZIP_MAGIC) -> {
                    openReadOnlyStream(context, uriString)?.use { s ->
                        peekZipOfficeKindFromStream(s)
                    } ?: DocumentKind.UNKNOWN
                }
                prefix.startsWith(OLE2_MAGIC) -> {
                    val bytes = readBoundedBytes(openReadOnlyStream(context, uriString), MAX_FILE_BYTES.toInt())
                    if (bytes != null) peekOle2OfficeKind(bytes) else DocumentKind.UNKNOWN
                }
                else -> DocumentKind.UNKNOWN
            }
            if (byMagic != DocumentKind.UNKNOWN) return@withContext byMagic
        }
        detectDocumentFormat(ByteArray(0), displayName, mimeType)
    }

    suspend fun loadDocumentFromUri(
        context: Context,
        uriString: String,
        displayName: String,
        mimeType: String
    ): DocumentLoadResult = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull()
            ?: return@withContext DocumentLoadResult.Error("Invalid document URI.")
        val localFile = resolveLocalFile(uriString)
        if (localFile != null) {
            if (!localFile.exists() || !localFile.canRead()) {
                return@withContext DocumentLoadResult.Error("Document file is inaccessible.")
            }
            if (localFile.length() > MAX_FILE_BYTES) {
                return@withContext DocumentLoadResult.Error(
                    reason = "Document exceeds the 50 MB offline preview limit.",
                    tooLarge = true
                )
            }
        }

        val stream = openReadOnlyStream(context, uriString)
            ?: return@withContext DocumentLoadResult.Error("Unable to open document stream.")
        val bytes = stream.use { readBoundedBytes(it, MAX_FILE_BYTES.toInt()) }
            ?: return@withContext DocumentLoadResult.Error(
                reason = "Document exceeds the 50 MB offline preview limit.",
                tooLarge = true
            )
        if (bytes.isEmpty()) {
            return@withContext DocumentLoadResult.Error("Document file is empty.")
        }
        parseDocumentBytes(bytes, displayName, mimeType)
    }

    fun parseDocumentBytes(
        bytes: ByteArray,
        fileName: String,
        mimeType: String
    ): DocumentLoadResult {
        if (bytes.size.toLong() > MAX_FILE_BYTES) {
            return DocumentLoadResult.Error("Document exceeds the 50 MB offline preview limit.", tooLarge = true)
        }
        return try {
            when (detectDocumentFormat(bytes, fileName, mimeType)) {
                DocumentKind.PDF -> DocumentLoadResult.PdfReady(
                    pageCount = 0,
                    searchablePageTexts = extractPdfTextChunks(bytes)
                )
                DocumentKind.DOCX -> DocumentLoadResult.Word(parseDocx(bytes))
                DocumentKind.DOC -> DocumentLoadResult.Word(parseDoc(bytes))
                DocumentKind.XLSX -> DocumentLoadResult.Spreadsheet(parseXlsx(bytes))
                DocumentKind.XLS -> DocumentLoadResult.Spreadsheet(parseXls(bytes))
                DocumentKind.UNKNOWN -> DocumentLoadResult.Unsupported
            }
        } catch (e: SecurityException) {
            DocumentLoadResult.Error(e.message ?: "Document rejected by safety limits.")
        } catch (e: Exception) {
            DocumentLoadResult.Error(e.message ?: "Corrupted or unsupported document format.")
        }
    }

    suspend fun openPdfSession(
        context: Context,
        uriString: String
    ): SafePdfDocumentSession? = withContext(Dispatchers.IO) {
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return@withContext null
        var tempFile: File? = null
        var pfd: ParcelFileDescriptor? = null
        try {
            val directFile = resolveLocalFile(uriString)
            val sourceFile: File = if (directFile != null) {
                directFile.also {
                    if (!it.exists() || !it.canRead() || it.length() > MAX_FILE_BYTES) {
                        return@withContext null
                    }
                }
            } else {
                val previewDir = File(context.cacheDir, "sf_doc_preview").apply {
                    mkdirs()
                    pruneStalePreviewFiles(this)
                }
                val tmp = File.createTempFile("preview_", ".pdf", previewDir)
                tempFile = tmp
                val input = openReadOnlyStream(context, uriString) ?: run {
                    tmp.delete()
                    tempFile = null
                    return@withContext null
                }
                var total = 0L
                input.use { src ->
                    FileOutputStream(tmp).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = src.read(buf)
                            if (read <= 0) break
                            total += read
                            if (total > MAX_FILE_BYTES) {
                                tmp.delete()
                                tempFile = null
                                return@withContext null
                            }
                            out.write(buf, 0, read)
                        }
                    }
                }
                tmp
            }

            currentCoroutineContext().ensureActive()
            if (sourceFile.length() < 4L) {
                tempFile?.delete()
                return@withContext null
            }
            val header = FileInputStream(sourceFile).use { readHeaderBytes(it, 8) }
            if (!header.startsWith(PDF_MAGIC)) {
                tempFile?.delete()
                return@withContext null
            }

            val searchable = if (sourceFile.length() <= 12L * 1024L * 1024L) {
                runCatching {
                    FileInputStream(sourceFile).use { readBoundedBytes(it, 12 * 1024 * 1024) }
                        ?.let(::extractPdfTextChunks)
                        .orEmpty()
                }.getOrDefault(emptyList())
            } else {
                emptyList()
            }

            currentCoroutineContext().ensureActive()
            pfd = ParcelFileDescriptor.open(sourceFile, ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(pfd)
            SafePdfDocumentSession(
                fileDescriptor = pfd,
                renderer = renderer,
                tempFile = tempFile,
                searchablePageTexts = searchable
            )
        } catch (ce: CancellationException) {
            runCatching { pfd?.close() }
            runCatching { tempFile?.delete() }
            throw ce
        } catch (_: OutOfMemoryError) {
            runCatching { pfd?.close() }
            runCatching { tempFile?.delete() }
            null
        } catch (_: Exception) {
            runCatching { pfd?.close() }
            runCatching { tempFile?.delete() }
            null
        }
    }

    private fun pruneStalePreviewFiles(previewDir: File) {
        val cutoffMillis = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        runCatching {
            previewDir.listFiles()?.forEach { candidate ->
                if (candidate.isFile &&
                    candidate.name.startsWith("preview_") &&
                    candidate.lastModified() < cutoffMillis
                ) {
                    candidate.delete()
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // Safe ZIP / XML Helpers (XXE-hardened, ZIP-bomb bounded, Macro-ignoring)
    // -------------------------------------------------------------------------

    data class SafeZipContents(
        val entries: Map<String, ByteArray>,
        val macrosIgnored: Boolean
    )

    fun extractSafeZipEntries(
        bytes: ByteArray,
        wantedPredicate: (String) -> Boolean
    ): SafeZipContents {
        val entries = LinkedHashMap<String, ByteArray>()
        var macrosIgnored = false
        var entryCount = 0
        var totalUncompressed = 0L

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > MAX_ZIP_ENTRIES) {
                    throw SecurityException("ZIP archive exceeds safe entry limit ($MAX_ZIP_ENTRIES).")
                }
                val rawName = entry.name ?: continue
                val normalized = rawName.replace('\\', '/').lowercase(Locale.ROOT)
                if (normalized.contains("..") || normalized.startsWith("/")) {
                    throw SecurityException("Unsafe path detected inside document archive.")
                }
                if (isMacroEntry(normalized)) {
                    macrosIgnored = true
                    zis.closeEntry()
                    continue
                }
                if (!entry.isDirectory && wantedPredicate(normalized)) {
                    val out = ByteArrayOutputStream()
                    val buf = ByteArray(8192)
                    while (true) {
                        val read = zis.read(buf)
                        if (read <= 0) break
                        totalUncompressed += read
                        if (totalUncompressed > MAX_ZIP_UNCOMPRESSED_BYTES || out.size() + read > MAX_SINGLE_ENTRY_BYTES) {
                            throw SecurityException("Document expands beyond safe memory limit.")
                        }
                        out.write(buf, 0, read)
                    }
                    entries[rawName.replace('\\', '/')] = out.toByteArray()
                }
                zis.closeEntry()
            }
        }
        return SafeZipContents(entries = entries, macrosIgnored = macrosIgnored)
    }

    private fun isMacroEntry(lowerNormalizedPath: String): Boolean =
        lowerNormalizedPath.contains("vbaproject.bin") ||
            lowerNormalizedPath.contains("vbadata.xml") ||
            lowerNormalizedPath.contains("/vba/") ||
            lowerNormalizedPath.endsWith(".bin") && lowerNormalizedPath.contains("macro")

    private fun peekZipOfficeKind(bytes: ByteArray): DocumentKind =
        runCatching { peekZipOfficeKindFromStream(ByteArrayInputStream(bytes)) }
            .getOrDefault(DocumentKind.UNKNOWN)

    private fun peekZipOfficeKindFromStream(stream: InputStream): DocumentKind {
        var count = 0
        ZipInputStream(stream).use { zis ->
            while (count < 256) {
                val entry = zis.nextEntry ?: break
                count++
                val name = entry.name.replace('\\', '/').lowercase(Locale.ROOT)
                when {
                    name == "word/document.xml" -> return DocumentKind.DOCX
                    name == "xl/workbook.xml" -> return DocumentKind.XLSX
                }
                zis.closeEntry()
            }
        }
        return DocumentKind.UNKNOWN
    }

    private fun newSafeXmlParser(xmlBytes: ByteArray): XmlPullParser {
        // Defense-in-depth: reject DTD / entity declarations before invoking XmlPullParser
        val head = String(
            xmlBytes,
            0,
            minOf(xmlBytes.size, 8192),
            Charsets.UTF_8
        ).uppercase(Locale.ROOT)
        if (head.contains("<!DOCTYPE") || head.contains("<!ENTITY")) {
            throw SecurityException("XML DTD/entity declarations are forbidden in document preview.")
        }
        val parser = Xml.newPullParser()
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true) }
        runCatching { parser.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false) }
        runCatching { parser.setFeature(XmlPullParser.FEATURE_VALIDATION, false) }
        runCatching {
            parser.setFeature("http://xml.org/sax/features/external-general-entities", false)
        }
        runCatching {
            parser.setFeature("http://xml.org/sax/features/external-parameter-entities", false)
        }
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        return parser
    }

    // -------------------------------------------------------------------------
    // DOCX Parser (Headings, Paragraphs, Bold/Italic, Lists, Tables)
    // -------------------------------------------------------------------------

    fun parseDocx(bytes: ByteArray): ParsedWordDocument {
        val zip = extractSafeZipEntries(bytes) { name ->
            name == "word/document.xml"
        }
        val docXml = zip.entries.entries.firstOrNull {
            it.key.equals("word/document.xml", ignoreCase = true)
        }?.value ?: throw IllegalArgumentException("Missing word/document.xml in DOCX archive.")

        val parser = newSafeXmlParser(docXml)
        val blocks = ArrayList<WordBlock>()
        var truncated = false

        var inTable = false
        var tableDepth = 0
        val currentTableRows = ArrayList<List<String>>()
        var currentRowCells = ArrayList<String>()
        var currentCellText = StringBuilder()

        var inParagraph = false
        var inParagraphProps = false
        var inRun = false
        var inRunProps = false
        var inText = false
        var paragraphStyle: String? = null
        var isListItem = false
        var runBold = false
        var runItalic = false
        var runs = ArrayList<WordRun>()
        var listCounter = 0

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (blocks.size >= MAX_DOC_BLOCKS) {
                truncated = true
                break
            }
            val tag = parser.name
            when (event) {
                XmlPullParser.START_TAG -> when (tag) {
                    "tbl" -> {
                        tableDepth++
                        if (tableDepth == 1) {
                            inTable = true
                            currentTableRows.clear()
                        }
                    }
                    "tr" -> if (inTable && tableDepth == 1) {
                        currentRowCells = ArrayList()
                    }
                    "tc" -> if (inTable && tableDepth == 1) {
                        currentCellText = StringBuilder()
                    }
                    "p" -> {
                        inParagraph = true
                        paragraphStyle = null
                        isListItem = false
                        runs = ArrayList()
                    }
                    "pPr" -> if (inParagraph) inParagraphProps = true
                    "pStyle" -> if (inParagraphProps) {
                        paragraphStyle = parser.getAttributeValue(null, "val")
                            ?: attrValueIgnoringNs(parser, "val")
                    }
                    "numPr" -> if (inParagraphProps) {
                        isListItem = true
                    }
                    "r" -> {
                        inRun = true
                        runBold = false
                        runItalic = false
                    }
                    "rPr" -> if (inRun) inRunProps = true
                    "b" -> if (inRunProps) {
                        val v = parser.getAttributeValue(null, "val") ?: attrValueIgnoringNs(parser, "val")
                        runBold = v == null || (!v.equals("false", true) && v != "0")
                    }
                    "i" -> if (inRunProps) {
                        val v = parser.getAttributeValue(null, "val") ?: attrValueIgnoringNs(parser, "val")
                        runItalic = v == null || (!v.equals("false", true) && v != "0")
                    }
                    "t" -> if (inRun) inText = true
                    "tab" -> if (inRun) {
                        if (inTable) currentCellText.append('\t')
                        else runs.add(WordRun("\t", runBold, runItalic))
                    }
                    "br" -> if (inRun) {
                        if (inTable) currentCellText.append('\n')
                        else runs.add(WordRun("\n", runBold, runItalic))
                    }
                }
                XmlPullParser.TEXT -> if (inText) {
                    val txt = parser.text.orEmpty()
                    if (txt.isNotEmpty()) {
                        if (inTable) {
                            currentCellText.append(txt)
                        } else {
                            runs.add(WordRun(txt, runBold, runItalic))
                        }
                    }
                }
                XmlPullParser.END_TAG -> when (tag) {
                    "t" -> inText = false
                    "rPr" -> inRunProps = false
                    "r" -> inRun = false
                    "pPr" -> inParagraphProps = false
                    "p" -> {
                        inParagraph = false
                        if (inTable) {
                            if (currentCellText.isNotEmpty() && !currentCellText.endsWith("\n")) {
                                currentCellText.append('\n')
                            }
                        } else {
                            val combined = runs.joinToString("") { it.text }.trim()
                            if (combined.isNotEmpty()) {
                                val headingLevel = resolveHeadingLevel(paragraphStyle)
                                if (headingLevel != null) {
                                    listCounter = 0
                                    blocks.add(WordBlock.Heading(headingLevel, combined))
                                } else {
                                    val marker = if (isListItem) {
                                        listCounter++
                                        "•"
                                    } else {
                                        listCounter = 0
                                        null
                                    }
                                    blocks.add(
                                        WordBlock.Paragraph(
                                            runs = mergeAdjacentRuns(runs),
                                            isListItem = isListItem,
                                            listMarker = marker
                                        )
                                    )
                                }
                            }
                        }
                    }
                    "tc" -> if (inTable && tableDepth == 1) {
                        currentRowCells.add(currentCellText.toString().trim())
                    }
                    "tr" -> if (inTable && tableDepth == 1) {
                        if (currentRowCells.isNotEmpty()) {
                            currentTableRows.add(currentRowCells.toList())
                        }
                    }
                    "tbl" -> {
                        if (tableDepth == 1) {
                            inTable = false
                            if (currentTableRows.isNotEmpty()) {
                                blocks.add(WordBlock.Table(currentTableRows.toList()))
                            }
                        }
                        tableDepth = (tableDepth - 1).coerceAtLeast(0)
                    }
                }
            }
            event = parser.next()
        }

        return ParsedWordDocument(
            blocks = blocks,
            macrosIgnored = zip.macrosIgnored,
            truncated = truncated
        )
    }

    private fun resolveHeadingLevel(style: String?): Int? {
        if (style.isNullOrBlank()) return null
        val lower = style.lowercase(Locale.ROOT).replace(" ", "")
        return when {
            lower == "title" -> 1
            lower.startsWith("heading") -> lower.removePrefix("heading").toIntOrNull()?.coerceIn(1, 6)
            else -> null
        }
    }

    private fun mergeAdjacentRuns(runs: List<WordRun>): List<WordRun> {
        if (runs.size <= 1) return runs
        val merged = ArrayList<WordRun>(runs.size)
        for (run in runs) {
            if (run.text.isEmpty()) continue
            val last = merged.lastOrNull()
            if (last != null && last.bold == run.bold && last.italic == run.italic) {
                merged[merged.lastIndex] = last.copy(text = last.text + run.text)
            } else {
                merged.add(run)
            }
        }
        return merged
    }

    // -------------------------------------------------------------------------
    // XLSX Parser (Multi-sheet, Shared Strings, Dates/Numbers, Cached Formulas)
    // -------------------------------------------------------------------------

    fun parseXlsx(bytes: ByteArray): ParsedSpreadsheetDocument {
        val zip = extractSafeZipEntries(bytes) { name ->
            name == "xl/workbook.xml" ||
                name == "xl/_rels/workbook.xml.rels" ||
                name == "xl/sharedstrings.xml" ||
                name == "xl/styles.xml" ||
                (name.startsWith("xl/worksheets/") && name.endsWith(".xml"))
        }

        val workbookXml = zip.entries.entries.firstOrNull {
            it.key.equals("xl/workbook.xml", ignoreCase = true)
        }?.value ?: throw IllegalArgumentException("Missing xl/workbook.xml in XLSX archive.")

        val relsMap = zip.entries.entries.firstOrNull {
            it.key.equals("xl/_rels/workbook.xml.rels", ignoreCase = true)
        }?.value?.let(::parseWorkbookRels).orEmpty()

        val sharedStrings = zip.entries.entries.firstOrNull {
            it.key.equals("xl/sharedstrings.xml", ignoreCase = true)
        }?.value?.let(::parseSharedStrings).orEmpty()

        val styleFormats = zip.entries.entries.firstOrNull {
            it.key.equals("xl/styles.xml", ignoreCase = true)
        }?.value?.let(::parseXlsxStyles) ?: XlsxStyleInfo()

        val workbookInfo = parseWorkbookSheets(workbookXml)
        val sheets = ArrayList<SpreadsheetSheet>()
        var anyTruncated = false

        for ((index, meta) in workbookInfo.sheets.withIndex()) {
            val targetRel = relsMap[meta.rId]
            val candidatePath = when {
                targetRel == null -> "xl/worksheets/sheet${index + 1}.xml"
                targetRel.startsWith("/") -> targetRel.removePrefix("/")
                targetRel.startsWith("xl/") -> targetRel
                else -> "xl/$targetRel"
            }
            val sheetBytes = zip.entries.entries.firstOrNull {
                it.key.equals(candidatePath, ignoreCase = true)
            }?.value ?: zip.entries.entries.firstOrNull {
                it.key.equals("xl/worksheets/sheet${index + 1}.xml", ignoreCase = true)
            }?.value ?: continue

            val parsedSheet = parseWorksheetXml(
                name = meta.name,
                sheetBytes = sheetBytes,
                sharedStrings = sharedStrings,
                styles = styleFormats,
                date1904 = workbookInfo.date1904
            )
            if (parsedSheet.truncated) anyTruncated = true
            sheets.add(parsedSheet)
        }

        if (sheets.isEmpty()) {
            // Fallback: pick any worksheet xml in sorted order
            zip.entries.entries
                .filter { it.key.lowercase(Locale.ROOT).startsWith("xl/worksheets/") }
                .sortedBy { it.key }
                .forEachIndexed { idx, entry ->
                    val parsed = parseWorksheetXml(
                        name = "Sheet ${idx + 1}",
                        sheetBytes = entry.value,
                        sharedStrings = sharedStrings,
                        styles = styleFormats,
                        date1904 = workbookInfo.date1904
                    )
                    if (parsed.truncated) anyTruncated = true
                    sheets.add(parsed)
                }
        }

        return ParsedSpreadsheetDocument(
            sheets = sheets,
            macrosIgnored = zip.macrosIgnored,
            truncated = anyTruncated
        )
    }

    private data class SheetMeta(val name: String, val rId: String)
    private data class WorkbookInfo(val sheets: List<SheetMeta>, val date1904: Boolean)

    private fun parseWorkbookSheets(xml: ByteArray): WorkbookInfo {
        val parser = newSafeXmlParser(xml)
        val sheets = ArrayList<SheetMeta>()
        var date1904 = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG) {
                when (parser.name) {
                    "workbookPr" -> {
                        val d = parser.getAttributeValue(null, "date1904")
                        date1904 = d == "1" || d.equals("true", true)
                    }
                    "sheet" -> {
                        val name = parser.getAttributeValue(null, "name") ?: "Sheet ${sheets.size + 1}"
                        val rId = attrValueIgnoringNs(parser, "id").orEmpty()
                        sheets.add(SheetMeta(name = name, rId = rId))
                    }
                }
            }
            event = parser.next()
        }
        return WorkbookInfo(sheets = sheets, date1904 = date1904)
    }

    private fun parseWorkbookRels(xml: ByteArray): Map<String, String> {
        val parser = newSafeXmlParser(xml)
        val map = HashMap<String, String>()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
                val id = parser.getAttributeValue(null, "Id")
                val target = parser.getAttributeValue(null, "Target")
                if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                    map[id] = target
                }
            }
            event = parser.next()
        }
        return map
    }

    private fun parseSharedStrings(xml: ByteArray): List<String> {
        val parser = newSafeXmlParser(xml)
        val strings = ArrayList<String>()
        var inSi = false
        var inT = false
        val current = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "si" -> {
                        inSi = true
                        current.setLength(0)
                    }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inT) current.append(parser.text.orEmpty())
                XmlPullParser.END_TAG -> when (parser.name) {
                    "t" -> inT = false
                    "si" -> {
                        inSi = false
                        strings.add(current.toString())
                    }
                }
            }
            event = parser.next()
        }
        return strings
    }

    private data class XlsxStyleInfo(
        val customNumFmts: Map<Int, String> = emptyMap(),
        val cellXfNumFmtIds: List<Int> = emptyList()
    ) {
        fun numFmtIdForStyle(styleIndex: Int): Int? =
            cellXfNumFmtIds.getOrNull(styleIndex)

        fun formatCodeForId(numFmtId: Int): String? =
            customNumFmts[numFmtId]
    }

    private fun parseXlsxStyles(xml: ByteArray): XlsxStyleInfo {
        val parser = newSafeXmlParser(xml)
        val customFmts = HashMap<Int, String>()
        val cellXfs = ArrayList<Int>()
        var inCellXfs = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "numFmt" -> {
                        val id = parser.getAttributeValue(null, "numFmtId")?.toIntOrNull()
                        val code = parser.getAttributeValue(null, "formatCode")
                        if (id != null && code != null) customFmts[id] = code
                    }
                    "cellXfs" -> inCellXfs = true
                    "xf" -> if (inCellXfs) {
                        val numFmtId = parser.getAttributeValue(null, "numFmtId")?.toIntOrNull() ?: 0
                        cellXfs.add(numFmtId)
                    }
                }
                XmlPullParser.END_TAG -> if (parser.name == "cellXfs") inCellXfs = false
            }
            event = parser.next()
        }
        return XlsxStyleInfo(customNumFmts = customFmts, cellXfNumFmtIds = cellXfs)
    }

    private fun parseWorksheetXml(
        name: String,
        sheetBytes: ByteArray,
        sharedStrings: List<String>,
        styles: XlsxStyleInfo,
        date1904: Boolean
    ): SpreadsheetSheet {
        val parser = newSafeXmlParser(sheetBytes)
        val rows = ArrayList<List<SpreadsheetCell>>()
        var maxCols = 0
        var truncated = false

        var inRow = false
        var currentRow = ArrayList<SpreadsheetCell>()
        var inCell = false
        var cellType: String? = null
        var cellStyleIdx = 0
        var cellRef: String? = null
        var inValue = false
        var inInlineStr = false
        var inInlineText = false
        val valueBuf = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (rows.size >= MAX_SHEET_ROWS) {
                truncated = true
                break
            }
            when (event) {
                XmlPullParser.START_TAG -> when (parser.name) {
                    "row" -> {
                        inRow = true
                        currentRow = ArrayList()
                    }
                    "c" -> if (inRow) {
                        inCell = true
                        cellType = parser.getAttributeValue(null, "t")
                        cellStyleIdx = parser.getAttributeValue(null, "s")?.toIntOrNull() ?: 0
                        cellRef = parser.getAttributeValue(null, "r")
                        valueBuf.setLength(0)
                    }
                    "v" -> if (inCell) inValue = true
                    "is" -> if (inCell) inInlineStr = true
                    "t" -> if (inInlineStr) inInlineText = true
                }
                XmlPullParser.TEXT -> if (inValue || inInlineText) {
                    valueBuf.append(parser.text.orEmpty())
                }
                XmlPullParser.END_TAG -> when (parser.name) {
                    "v" -> inValue = false
                    "t" -> inInlineText = false
                    "is" -> inInlineStr = false
                    "c" -> if (inRow && inCell) {
                        inCell = false
                        val colIdx = parseColumnIndex(cellRef) ?: currentRow.size
                        if (colIdx >= MAX_SHEET_COLS) {
                            truncated = true
                        } else {
                            while (currentRow.size < colIdx) {
                                currentRow.add(SpreadsheetCell(""))
                            }
                            val raw = valueBuf.toString()
                            val cell = formatCellValue(raw, cellType, cellStyleIdx, sharedStrings, styles, date1904)
                            if (colIdx < currentRow.size) {
                                currentRow[colIdx] = cell
                            } else {
                                currentRow.add(cell)
                            }
                            if (currentRow.size > maxCols) maxCols = currentRow.size
                        }
                    }
                    "row" -> if (inRow) {
                        inRow = false
                        rows.add(currentRow)
                    }
                }
            }
            event = parser.next()
        }

        // Trim completely empty trailing rows
        while (rows.isNotEmpty() && rows.last().all { it.displayValue.isBlank() }) {
            rows.removeAt(rows.lastIndex)
        }
        return SpreadsheetSheet(
            name = name,
            rows = rows,
            columnCount = maxCols.coerceAtLeast(1),
            truncated = truncated
        )
    }

    private fun formatCellValue(
        raw: String,
        cellType: String?,
        styleIndex: Int,
        sharedStrings: List<String>,
        styles: XlsxStyleInfo,
        date1904: Boolean
    ): SpreadsheetCell {
        if (raw.isEmpty()) return SpreadsheetCell("")
        return when (cellType) {
            "s" -> {
                val idx = raw.toIntOrNull()
                SpreadsheetCell(idx?.let { sharedStrings.getOrNull(it) }.orEmpty())
            }
            "inlineStr", "str" -> SpreadsheetCell(raw)
            "b" -> SpreadsheetCell(if (raw == "1" || raw.equals("true", true)) "TRUE" else "FALSE")
            "e" -> SpreadsheetCell(raw)
            else -> {
                val numeric = raw.toDoubleOrNull()
                if (numeric == null) {
                    SpreadsheetCell(raw)
                } else {
                    val numFmtId = styles.numFmtIdForStyle(styleIndex) ?: 0
                    val customCode = styles.formatCodeForId(numFmtId)
                    SpreadsheetCell(
                        displayValue = formatExcelNumber(numeric, numFmtId, customCode, date1904),
                        isNumeric = true
                    )
                }
            }
        }
    }

    private fun formatExcelNumber(
        value: Double,
        numFmtId: Int,
        customCode: String?,
        date1904: Boolean
    ): String {
        if (isExcelDateFormat(numFmtId, customCode)) {
            return formatExcelSerialDate(value, date1904, includeTime = (value % 1.0) != 0.0)
        }
        val lower = customCode?.lowercase(Locale.ROOT).orEmpty()
        if (numFmtId == 9 || numFmtId == 10 || lower.contains('%')) {
            val df = if (numFmtId == 10 || lower.contains(".0")) DecimalFormat("0.00%") else DecimalFormat("0%")
            return df.format(value)
        }
        if (numFmtId == 1 || (value % 1.0 == 0.0 && kotlin.math.abs(value) < 1e12)) {
            return value.toLong().toString()
        }
        val df = DecimalFormat("#,##0.####")
        return df.format(value)
    }

    private fun isExcelDateFormat(numFmtId: Int, customCode: String?): Boolean {
        if (numFmtId in 14..22 || numFmtId in 45..47) return true
        val cleaned = customCode?.replace("\".*?\"".toRegex(), "")?.lowercase(Locale.ROOT) ?: return false
        return cleaned.contains("yy") || cleaned.contains("dd") ||
            (cleaned.contains("mm") && (cleaned.contains("/") || cleaned.contains("-") || cleaned.contains("hh")))
    }

    private fun formatExcelSerialDate(serial: Double, date1904: Boolean, includeTime: Boolean): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"), Locale.US)
        cal.clear()
        if (date1904) {
            cal.set(1904, Calendar.JANUARY, 1, 0, 0, 0)
        } else {
            cal.set(1899, Calendar.DECEMBER, 30, 0, 0, 0)
        }
        val wholeDays = serial.toInt()
        val fracDay = serial - wholeDays
        cal.add(Calendar.DAY_OF_YEAR, wholeDays)
        val millisInDay = (fracDay * 86_400_000.0).toLong()
        cal.add(Calendar.MILLISECOND, millisInDay.toInt())
        val pattern = if (includeTime) "yyyy-MM-dd HH:mm" else "yyyy-MM-dd"
        val sdf = SimpleDateFormat(pattern, Locale.US)
        sdf.timeZone = TimeZone.getTimeZone("UTC")
        return sdf.format(cal.time)
    }

    fun columnIndexToLetters(index: Int): String {
        var n = index
        val sb = StringBuilder()
        while (n >= 0) {
            sb.append(('A'.code + (n % 26)).toChar())
            n = (n / 26) - 1
        }
        return sb.reverse().toString()
    }

    private fun parseColumnIndex(cellRef: String?): Int? {
        if (cellRef.isNullOrBlank()) return null
        var col = 0
        var found = false
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
                found = true
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
                found = true
            } else {
                break
            }
        }
        return if (found) col - 1 else null
    }

    // -------------------------------------------------------------------------
    // OLE2 Compound Binary Reader (Read-only, bounded) for DOC & XLS
    // -------------------------------------------------------------------------

    private data class Ole2Entry(val name: String, val type: Int, val startSector: Int, val size: Long)

    private class Ole2CompoundReader(private val data: ByteArray) {
        private val buf = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
        private val sectorSize: Int
        private val miniSectorSize: Int
        private val miniStreamCutoff: Int
        private val firstDirSector: Int
        private val fat: IntArray
        private val miniFat: IntArray
        val entries: List<Ole2Entry>
        private val rootMiniStream: ByteArray

        val hasMacros: Boolean

        init {
            if (data.size < 512 || !data.startsWith(OLE2_MAGIC)) {
                throw IllegalArgumentException("Not a valid OLE2 compound document.")
            }
            val sectorShift = buf.getShort(30).toInt() and 0xFFFF
            val miniShift = buf.getShort(32).toInt() and 0xFFFF
            if (sectorShift !in 9..12 || miniShift !in 4..8) {
                throw IllegalArgumentException("Unsupported OLE2 sector size.")
            }
            sectorSize = 1 shl sectorShift
            miniSectorSize = 1 shl miniShift
            val numFatSectors = buf.getInt(44).coerceIn(0, 16_384)
            firstDirSector = buf.getInt(48)
            miniStreamCutoff = buf.getInt(56).coerceIn(0, 16_384)
            val firstMiniFatSector = buf.getInt(60)
            val numMiniFatSectors = buf.getInt(64).coerceIn(0, 16_384)
            var firstDifatSector = buf.getInt(68)
            val numDifatSectors = buf.getInt(72).coerceIn(0, 1024)

            val fatSectors = ArrayList<Int>(numFatSectors)
            for (i in 0 until 109) {
                val sec = buf.getInt(76 + i * 4)
                if (sec >= 0) fatSectors.add(sec)
            }
            val visitedDifat = HashSet<Int>()
            var difatSec = firstDifatSector
            var difatCount = 0
            while (difatSec >= 0 && difatCount < numDifatSectors && visitedDifat.add(difatSec)) {
                val off = sectorOffset(difatSec)
                if (off < 0 || off + sectorSize > data.size) break
                val entriesInSector = (sectorSize / 4) - 1
                for (i in 0 until entriesInSector) {
                    val sec = buf.getInt(off + i * 4)
                    if (sec >= 0) fatSectors.add(sec)
                }
                difatSec = buf.getInt(off + entriesInSector * 4)
                difatCount++
            }

            val fatList = ArrayList<Int>(fatSectors.size * (sectorSize / 4))
            for (sec in fatSectors) {
                val off = sectorOffset(sec)
                if (off < 0 || off + sectorSize > data.size) continue
                for (i in 0 until (sectorSize / 4)) {
                    fatList.add(buf.getInt(off + i * 4))
                }
            }
            fat = fatList.toIntArray()

            val dirBytes = readChain(firstDirSector, MAX_SINGLE_ENTRY_BYTES)
            val parsedEntries = ArrayList<Ole2Entry>()
            val entryCount = dirBytes.size / 128
            for (i in 0 until entryCount) {
                val base = i * 128
                val nameLen = ByteBuffer.wrap(dirBytes, base + 64, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                val type = dirBytes[base + 66].toInt() and 0xFF
                if (type == 0 || nameLen < 2 || nameLen > 64) continue
                val name = String(dirBytes, base, (nameLen - 2).coerceAtLeast(0), Charsets.UTF_16LE)
                val startSec = ByteBuffer.wrap(dirBytes, base + 116, 4).order(ByteOrder.LITTLE_ENDIAN).int
                val sizeLow = ByteBuffer.wrap(dirBytes, base + 120, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL
                parsedEntries.add(Ole2Entry(name = name, type = type, startSector = startSec, size = sizeLow))
            }
            entries = parsedEntries
            hasMacros = entries.any {
                it.name.equals("Macros", true) ||
                    it.name.equals("_VBA_PROJECT_CUR", true) ||
                    it.name.equals("VBA", true)
            }

            val miniFatBytes = if (firstMiniFatSector >= 0 && numMiniFatSectors > 0) {
                readChain(firstMiniFatSector, 4 * 1024 * 1024)
            } else ByteArray(0)
            val miniFatList = IntArray(miniFatBytes.size / 4)
            val mfBuf = ByteBuffer.wrap(miniFatBytes).order(ByteOrder.LITTLE_ENDIAN)
            for (i in miniFatList.indices) miniFatList[i] = mfBuf.getInt(i * 4)
            miniFat = miniFatList

            val rootEntry = entries.firstOrNull { it.type == 5 }
            rootMiniStream = if (rootEntry != null && rootEntry.startSector >= 0 && rootEntry.size > 0) {
                readChain(rootEntry.startSector, minOf(rootEntry.size, MAX_SINGLE_ENTRY_BYTES.toLong()).toInt())
            } else ByteArray(0)
        }

        private fun sectorOffset(sectorIndex: Int): Int {
            val off = 512L + sectorIndex.toLong() * sectorSize.toLong()
            return if (off < 0 || off >= data.size) -1 else off.toInt()
        }

        private fun readChain(startSector: Int, maxBytes: Int): ByteArray {
            if (startSector < 0) return ByteArray(0)
            val out = ByteArrayOutputStream()
            val visited = HashSet<Int>()
            var sec = startSector
            while (sec >= 0 && visited.add(sec) && out.size() < maxBytes) {
                val off = sectorOffset(sec)
                if (off < 0 || off + sectorSize > data.size) break
                val toWrite = minOf(sectorSize, maxBytes - out.size())
                out.write(data, off, toWrite)
                sec = if (sec < fat.size) fat[sec] else -2
            }
            return out.toByteArray()
        }

        private fun readMiniChain(startMiniSector: Int, size: Int): ByteArray {
            if (startMiniSector < 0 || size <= 0) return ByteArray(0)
            val out = ByteArrayOutputStream()
            val visited = HashSet<Int>()
            var sec = startMiniSector
            while (sec >= 0 && visited.add(sec) && out.size() < size) {
                val off = sec * miniSectorSize
                if (off < 0 || off + miniSectorSize > rootMiniStream.size) break
                val toWrite = minOf(miniSectorSize, size - out.size())
                out.write(rootMiniStream, off, toWrite)
                sec = if (sec < miniFat.size) miniFat[sec] else -2
            }
            return out.toByteArray()
        }

        fun readStreamByName(vararg names: String): ByteArray? {
            val entry = entries.firstOrNull { e ->
                e.type == 2 && names.any { it.equals(e.name, ignoreCase = true) }
            } ?: return null
            val targetSize = minOf(entry.size, MAX_SINGLE_ENTRY_BYTES.toLong()).toInt()
            if (targetSize <= 0) return ByteArray(0)
            val raw = if (targetSize < miniStreamCutoff && rootMiniStream.isNotEmpty()) {
                readMiniChain(entry.startSector, targetSize)
            } else {
                readChain(entry.startSector, targetSize)
            }
            return if (raw.size > targetSize) raw.copyOf(targetSize) else raw
        }
    }

    private fun peekOle2OfficeKind(bytes: ByteArray): DocumentKind {
        val reader = runCatching { Ole2CompoundReader(bytes) }.getOrNull() ?: return DocumentKind.UNKNOWN
        return when {
            reader.entries.any { it.name.equals("WordDocument", true) } -> DocumentKind.DOC
            reader.entries.any { it.name.equals("Workbook", true) || it.name.equals("Book", true) } -> DocumentKind.XLS
            else -> DocumentKind.UNKNOWN
        }
    }

    // -------------------------------------------------------------------------
    // Legacy DOC Parser (OLE2 WordDocument + Piece Table / Fallback)
    // -------------------------------------------------------------------------

    fun parseDoc(bytes: ByteArray): ParsedWordDocument {
        val reader = Ole2CompoundReader(bytes)
        val wordDoc = reader.readStreamByName("WordDocument")
            ?: throw IllegalArgumentException("Missing WordDocument stream in DOC file.")
        val extracted = extractDocTextViaPieceTable(reader, wordDoc)
            ?: extractDocFallbackText(wordDoc)

        val blocks = ArrayList<WordBlock>()
        var truncated = false
        for (rawLine in extracted.split('\r', '\n')) {
            if (blocks.size >= MAX_DOC_BLOCKS) {
                truncated = true
                break
            }
            val cleaned = rawLine
                .replace('\u0007', ' ')
                .replace('\u000B', '\n')
                .replace(Regex("[\\u0000-\\u0008\\u000E-\\u001F]"), "")
                .trim()
            if (cleaned.isNotEmpty()) {
                blocks.add(WordBlock.Paragraph(runs = listOf(WordRun(cleaned))))
            }
        }
        return ParsedWordDocument(
            blocks = blocks,
            macrosIgnored = reader.hasMacros,
            truncated = truncated
        )
    }

    private fun extractDocTextViaPieceTable(reader: Ole2CompoundReader, wordDoc: ByteArray): String? {
        if (wordDoc.size < 0x1A6) return null
        val fib = ByteBuffer.wrap(wordDoc).order(ByteOrder.LITTLE_ENDIAN)
        val flags = fib.getShort(0x000A).toInt() and 0xFFFF
        val useTable1 = (flags and 0x0200) != 0
        val tableStream = reader.readStreamByName(if (useTable1) "1Table" else "0Table") ?: return null
        val fcClx = fib.getInt(0x01A2)
        val lcbClx = fib.getInt(0x01A6)
        if (fcClx < 0 || lcbClx <= 0 || fcClx.toLong() + lcbClx.toLong() > tableStream.size) {
            return null
        }

        val cp1252 = runCatching { Charset.forName("windows-1252") }.getOrDefault(Charsets.ISO_8859_1)
        var pos = fcClx
        val end = fcClx + lcbClx
        while (pos < end) {
            val type = tableStream[pos].toInt() and 0xFF
            pos++
            if (type == 1) {
                if (pos + 2 > end) return null
                val cbGrpprl = ByteBuffer.wrap(tableStream, pos, 2).order(ByteOrder.LITTLE_ENDIAN).short.toInt() and 0xFFFF
                pos += 2 + cbGrpprl
            } else if (type == 2) {
                if (pos + 4 > end) return null
                val lcb = ByteBuffer.wrap(tableStream, pos, 4).order(ByteOrder.LITTLE_ENDIAN).int
                pos += 4
                if (lcb < 4 || pos + lcb > end) return null
                // PlcfPcd has (n + 1) uint32 CPs and n 8-byte PCDs => 4*(n+1) + 8*n = 12*n + 4
                val n = (lcb - 4) / 12
                if (n <= 0 || n > 100_000) return null
                val plcf = ByteBuffer.wrap(tableStream, pos, lcb).order(ByteOrder.LITTLE_ENDIAN)
                val cps = IntArray(n + 1) { idx -> plcf.getInt(idx * 4) }
                val sb = StringBuilder()
                val pcdBase = (n + 1) * 4
                for (i in 0 until n) {
                    val charCount = (cps[i + 1] - cps[i]).coerceAtLeast(0)
                    if (charCount == 0) continue
                    val fcRaw = plcf.getInt(pcdBase + i * 8 + 2)
                    val isCompressed = (fcRaw and 0x40000000) != 0
                    val fc = fcRaw and 0x3FFFFFFF
                    if (isCompressed) {
                        val byteOffset = fc / 2
                        val byteLen = charCount
                        if (byteOffset in 0 until wordDoc.size && byteOffset + byteLen <= wordDoc.size) {
                            sb.append(String(wordDoc, byteOffset, byteLen, cp1252))
                        }
                    } else {
                        val byteLen = charCount * 2
                        if (fc in 0 until wordDoc.size && fc + byteLen <= wordDoc.size) {
                            sb.append(String(wordDoc, fc, byteLen, Charsets.UTF_16LE))
                        }
                    }
                    if (sb.length > 500_000) break
                }
                val result = sb.toString()
                return if (result.any { !it.isISOControl() }) result else null
            } else {
                return null
            }
        }
        return null
    }

    private fun extractDocFallbackText(wordDoc: ByteArray): String {
        val sb = StringBuilder()
        var i = 0
        while (i < wordDoc.size) {
            val b = wordDoc[i].toInt() and 0xFF
            if (b in 32..126 || b == 10 || b == 13) {
                sb.append(b.toChar())
            } else if (sb.isNotEmpty() && sb.last() != '\n') {
                sb.append('\n')
            }
            i++
        }
        return sb.lines()
            .map { it.trim() }
            .filter { it.length >= 4 && it.any(Char::isLetterOrDigit) }
            .joinToString("\n")
    }

    // -------------------------------------------------------------------------
    // Legacy XLS BIFF8 Parser (BOUNDSHEET, SST, NUMBER, RK, LABELSST, FORMULA)
    // -------------------------------------------------------------------------

    fun parseXls(bytes: ByteArray): ParsedSpreadsheetDocument {
        val reader = Ole2CompoundReader(bytes)
        val book = reader.readStreamByName("Workbook", "Book")
            ?: throw IllegalArgumentException("Missing Workbook stream in XLS file.")

        val records = readBiffRecords(book)
        val sheetHeaders = ArrayList<Pair<Int, String>>() // (bofOffset, name)
        val sharedStrings = ArrayList<String>()
        var date1904 = false
        val formats = HashMap<Int, String>()
        val xfNumFmtIds = ArrayList<Int>()

        var i = 0
        while (i < records.size) {
            val rec = records[i]
            when (rec.id) {
                0x0022 -> if (rec.data.size >= 2) {
                    date1904 = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN).short.toInt() == 1
                }
                0x0085 -> if (rec.data.size >= 8) {
                    val bb = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN)
                    val bofPos = bb.getInt(0)
                    val nameLen = rec.data[6].toInt() and 0xFF
                    val flags = rec.data[7].toInt() and 0xFF
                    val isUtf16 = (flags and 0x01) != 0
                    val nameBytesLen = if (isUtf16) nameLen * 2 else nameLen
                    val name = if (8 + nameBytesLen <= rec.data.size) {
                        String(rec.data, 8, nameBytesLen, if (isUtf16) Charsets.UTF_16LE else Charsets.ISO_8859_1)
                    } else {
                        "Sheet ${sheetHeaders.size + 1}"
                    }
                    sheetHeaders.add(bofPos to name)
                }
                0x041E -> if (rec.data.size >= 5) {
                    val bb = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN)
                    val fmtId = bb.getShort(0).toInt() and 0xFFFF
                    val strLen = bb.getShort(2).toInt() and 0xFFFF
                    val flags = rec.data[4].toInt() and 0xFF
                    val isUtf16 = (flags and 0x01) != 0
                    val byteLen = if (isUtf16) strLen * 2 else strLen
                    if (5 + byteLen <= rec.data.size) {
                        formats[fmtId] = String(rec.data, 5, byteLen, if (isUtf16) Charsets.UTF_16LE else Charsets.ISO_8859_1)
                    }
                }
                0x00E0 -> if (rec.data.size >= 4) {
                    val fmtId = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN).getShort(2).toInt() and 0xFFFF
                    xfNumFmtIds.add(fmtId)
                }
                0x00FC -> {
                    val chunks = ArrayList<ByteArray>()
                    chunks.add(rec.data)
                    var j = i + 1
                    while (j < records.size && records[j].id == 0x003C) {
                        chunks.add(records[j].data)
                        j++
                    }
                    sharedStrings.addAll(parseBiffSst(chunks))
                    i = j - 1
                }
            }
            i++
        }

        val styles = XlsxStyleInfo(customNumFmts = formats, cellXfNumFmtIds = xfNumFmtIds)
        val sheets = ArrayList<SpreadsheetSheet>()
        var anyTruncated = false

        for ((sheetIdx, pair) in sheetHeaders.withIndex()) {
            val (bofPos, sheetName) = pair
            val rowMap = sortedMapOf<Int, MutableMap<Int, SpreadsheetCell>>()
            var maxCol = 0
            var truncated = false
            var lastFormulaCoords: Pair<Int, Int>? = null

            val startIdx = records.indexOfFirst { it.offset >= bofPos }
            if (startIdx >= 0) {
                for (rIdx in startIdx until records.size) {
                    val rec = records[rIdx]
                    if (rec.id == 0x000A && rIdx > startIdx) break // EOF
                    when (rec.id) {
                        0x0203 -> if (rec.data.size >= 14) { // NUMBER
                            val bb = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN)
                            val row = bb.getShort(0).toInt() and 0xFFFF
                            val col = bb.getShort(2).toInt() and 0xFFFF
                            val xf = bb.getShort(4).toInt() and 0xFFFF
                            val value = bb.getDouble(6)
                            if (recordCell(rowMap, row, col, formatXlsNum(value, xf, styles, date1904))) {
                                maxCol = maxOf(maxCol, col + 1)
                            } else truncated = true
                        }
                        0x027E -> if (rec.data.size >= 10) { // RK
                            val bb = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN)
                            val row = bb.getShort(0).toInt() and 0xFFFF
                            val col = bb.getShort(2).toInt() and 0xFFFF
                            val xf = bb.getShort(4).toInt() and 0xFFFF
                            val value = decodeRk(bb.getInt(6))
                            if (recordCell(rowMap, row, col, formatXlsNum(value, xf, styles, date1904))) {
                                maxCol = maxOf(maxCol, col + 1)
                            } else truncated = true
                        }
                        0x00BD -> if (rec.data.size >= 12) { // MULRK
                            val bb = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN)
                            val row = bb.getShort(0).toInt() and 0xFFFF
                            val firstCol = bb.getShort(2).toInt() and 0xFFFF
                            val count = (rec.data.size - 6) / 6
                            for (k in 0 until count) {
                                val off = 4 + k * 6
                                val xf = bb.getShort(off).toInt() and 0xFFFF
                                val value = decodeRk(bb.getInt(off + 2))
                                val col = firstCol + k
                                if (recordCell(rowMap, row, col, formatXlsNum(value, xf, styles, date1904))) {
                                    maxCol = maxOf(maxCol, col + 1)
                                } else truncated = true
                            }
                        }
                        0x00FD -> if (rec.data.size >= 10) { // LABELSST
                            val bb = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN)
                            val row = bb.getShort(0).toInt() and 0xFFFF
                            val col = bb.getShort(2).toInt() and 0xFFFF
                            val sstIdx = bb.getInt(6)
                            val text = sharedStrings.getOrNull(sstIdx).orEmpty()
                            if (recordCell(rowMap, row, col, SpreadsheetCell(text))) {
                                maxCol = maxOf(maxCol, col + 1)
                            } else truncated = true
                        }
                        0x0204 -> if (rec.data.size >= 9) { // LABEL
                            val bb = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN)
                            val row = bb.getShort(0).toInt() and 0xFFFF
                            val col = bb.getShort(2).toInt() and 0xFFFF
                            val len = bb.getShort(6).toInt() and 0xFFFF
                            val flags = rec.data[8].toInt() and 0xFF
                            val isUtf16 = (flags and 0x01) != 0
                            val byteLen = if (isUtf16) len * 2 else len
                            if (9 + byteLen <= rec.data.size) {
                                val text = String(rec.data, 9, byteLen, if (isUtf16) Charsets.UTF_16LE else Charsets.ISO_8859_1)
                                if (recordCell(rowMap, row, col, SpreadsheetCell(text))) {
                                    maxCol = maxOf(maxCol, col + 1)
                                } else truncated = true
                            }
                        }
                        0x0205 -> if (rec.data.size >= 8) { // BOOLERR
                            val bb = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN)
                            val row = bb.getShort(0).toInt() and 0xFFFF
                            val col = bb.getShort(2).toInt() and 0xFFFF
                            val bVal = rec.data[6].toInt() and 0xFF
                            val isErr = rec.data[7].toInt() != 0
                            val text = if (isErr) "#ERR" else if (bVal != 0) "TRUE" else "FALSE"
                            if (recordCell(rowMap, row, col, SpreadsheetCell(text))) {
                                maxCol = maxOf(maxCol, col + 1)
                            } else truncated = true
                        }
                        0x0006 -> if (rec.data.size >= 14) { // FORMULA cached value
                            val bb = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN)
                            val row = bb.getShort(0).toInt() and 0xFFFF
                            val col = bb.getShort(2).toInt() and 0xFFFF
                            val xf = bb.getShort(4).toInt() and 0xFFFF
                            val r6 = rec.data[12].toInt() and 0xFF
                            val r7 = rec.data[13].toInt() and 0xFF
                            if (r6 == 0xFF && r7 == 0xFF) {
                                when (rec.data[6].toInt() and 0xFF) {
                                    0 -> lastFormulaCoords = row to col // STRING record follows
                                    1 -> {
                                        val boolText = if (rec.data[8].toInt() != 0) "TRUE" else "FALSE"
                                        if (recordCell(rowMap, row, col, SpreadsheetCell(boolText))) {
                                            maxCol = maxOf(maxCol, col + 1)
                                        }
                                    }
                                    2 -> recordCell(rowMap, row, col, SpreadsheetCell("#ERR"))
                                }
                            } else {
                                val cachedDouble = bb.getDouble(6)
                                if (recordCell(rowMap, row, col, formatXlsNum(cachedDouble, xf, styles, date1904))) {
                                    maxCol = maxOf(maxCol, col + 1)
                                }
                            }
                        }
                        0x0207 -> if (lastFormulaCoords != null && rec.data.size >= 3) { // STRING cached formula text
                            val (r, c) = lastFormulaCoords
                            lastFormulaCoords = null
                            val bb = ByteBuffer.wrap(rec.data).order(ByteOrder.LITTLE_ENDIAN)
                            val len = bb.getShort(0).toInt() and 0xFFFF
                            val isUtf16 = (rec.data[2].toInt() and 0x01) != 0
                            val byteLen = if (isUtf16) len * 2 else len
                            if (3 + byteLen <= rec.data.size) {
                                val text = String(rec.data, 3, byteLen, if (isUtf16) Charsets.UTF_16LE else Charsets.ISO_8859_1)
                                if (recordCell(rowMap, r, c, SpreadsheetCell(text))) {
                                    maxCol = maxOf(maxCol, c + 1)
                                }
                            }
                        }
                    }
                }
            }

            val rows = if (rowMap.isEmpty()) {
                emptyList()
            } else {
                val maxRow = rowMap.lastKey().coerceAtMost(MAX_SHEET_ROWS - 1)
                (0..maxRow).map { rIdx ->
                    val sparse = rowMap[rIdx]
                    if (sparse == null) emptyList()
                    else (0 until maxCol.coerceAtMost(MAX_SHEET_COLS)).map { cIdx ->
                        sparse[cIdx] ?: SpreadsheetCell("")
                    }
                }
            }
            if (truncated) anyTruncated = true
            sheets.add(
                SpreadsheetSheet(
                    name = sheetName.ifBlank { "Sheet ${sheetIdx + 1}" },
                    rows = rows,
                    columnCount = maxCol.coerceAtLeast(1),
                    truncated = truncated
                )
            )
        }

        return ParsedSpreadsheetDocument(
            sheets = sheets,
            macrosIgnored = reader.hasMacros,
            truncated = anyTruncated
        )
    }

    private data class BiffRecord(val offset: Int, val id: Int, val data: ByteArray)

    private fun readBiffRecords(book: ByteArray): List<BiffRecord> {
        val list = ArrayList<BiffRecord>()
        val bb = ByteBuffer.wrap(book).order(ByteOrder.LITTLE_ENDIAN)
        var off = 0
        while (off + 4 <= book.size) {
            val id = bb.getShort(off).toInt() and 0xFFFF
            val len = bb.getShort(off + 2).toInt() and 0xFFFF
            if (off + 4 + len > book.size) break
            list.add(BiffRecord(off, id, book.copyOfRange(off + 4, off + 4 + len)))
            off += 4 + len
        }
        return list
    }

    private fun recordCell(
        rowMap: MutableMap<Int, MutableMap<Int, SpreadsheetCell>>,
        row: Int,
        col: Int,
        cell: SpreadsheetCell
    ): Boolean {
        if (row >= MAX_SHEET_ROWS || col >= MAX_SHEET_COLS) return false
        rowMap.getOrPut(row) { HashMap() }[col] = cell
        return true
    }

    private fun formatXlsNum(value: Double, xfIndex: Int, styles: XlsxStyleInfo, date1904: Boolean): SpreadsheetCell {
        val numFmtId = styles.numFmtIdForStyle(xfIndex) ?: 0
        val code = styles.formatCodeForId(numFmtId)
        return SpreadsheetCell(
            displayValue = formatExcelNumber(value, numFmtId, code, date1904),
            isNumeric = true
        )
    }

    private fun decodeRk(rk: Int): Double {
        val isDiv100 = (rk and 0x01) != 0
        val isInt = (rk and 0x02) != 0
        val raw = if (isInt) {
            (rk shr 2).toDouble()
        } else {
            val bits = (rk and 0xFFFFFFFC.toInt()).toLong() shl 32
            java.lang.Double.longBitsToDouble(bits)
        }
        return if (isDiv100) raw / 100.0 else raw
    }

    private fun parseBiffSst(chunks: List<ByteArray>): List<String> {
        if (chunks.isEmpty() || chunks[0].size < 8) return emptyList()
        val firstBuf = ByteBuffer.wrap(chunks[0]).order(ByteOrder.LITTLE_ENDIAN)
        val uniqueCount = firstBuf.getInt(4).coerceIn(0, 100_000)

        var chunkIdx = 0
        var pos = 8
        fun ensureByte(): Boolean {
            while (pos >= chunks[chunkIdx].size) {
                chunkIdx++
                pos = 0
                if (chunkIdx >= chunks.size) return false
            }
            return true
        }
        fun readUByte(): Int {
            if (!ensureByte()) return -1
            return chunks[chunkIdx][pos++].toInt() and 0xFF
        }
        fun readUShort(): Int {
            val lo = readUByte()
            val hi = readUByte()
            return if (lo < 0 || hi < 0) -1 else lo or (hi shl 8)
        }
        fun readInt(): Int {
            val b0 = readUByte(); val b1 = readUByte(); val b2 = readUByte(); val b3 = readUByte()
            return if (b3 < 0) -1 else b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
        }
        fun skip(n: Int) {
            var rem = n
            while (rem > 0 && chunkIdx < chunks.size) {
                val avail = chunks[chunkIdx].size - pos
                if (avail >= rem) {
                    pos += rem
                    rem = 0
                } else {
                    rem -= avail
                    chunkIdx++
                    pos = 0
                }
            }
        }

        val result = ArrayList<String>(minOf(uniqueCount, 4096))
        repeat(uniqueCount) {
            val charCount = readUShort()
            val flags = readUByte()
            if (charCount < 0 || flags < 0) return result
            var isUtf16 = (flags and 0x01) != 0
            val hasExtended = (flags and 0x04) != 0
            val hasRichText = (flags and 0x08) != 0
            val rtRuns = if (hasRichText) readUShort().coerceAtLeast(0) else 0
            val extLen = if (hasExtended) readInt().coerceAtLeast(0) else 0

            val sb = StringBuilder(charCount)
            var rem = charCount
            while (rem > 0) {
                if (pos >= chunks[chunkIdx].size) {
                    chunkIdx++
                    pos = 0
                    if (chunkIdx >= chunks.size) break
                    val contFlag = readUByte()
                    if (contFlag < 0) break
                    isUtf16 = (contFlag and 0x01) != 0
                }
                if (isUtf16) {
                    val lo = readUByte(); val hi = readUByte()
                    if (hi < 0) break
                    sb.append((lo or (hi shl 8)).toChar())
                } else {
                    val b = readUByte()
                    if (b < 0) break
                    sb.append(b.toChar())
                }
                rem--
            }
            if (rtRuns > 0) skip(rtRuns * 4)
            if (extLen > 0) skip(extLen)
            result.add(sb.toString())
        }
        return result
    }

    // -------------------------------------------------------------------------
    // Lightweight PDF Text Stream Extractor (for Search)
    // -------------------------------------------------------------------------

    fun extractPdfTextChunks(pdfBytes: ByteArray): List<String> {
        val raw = String(pdfBytes, Charsets.ISO_8859_1)
        val chunks = ArrayList<String>()
        val streamMarker = "stream"
        val endStreamMarker = "endstream"
        var searchFrom = 0
        var scannedStreams = 0

        while (searchFrom < raw.length && scannedStreams < 200) {
            val sIdx = raw.indexOf(streamMarker, searchFrom)
            if (sIdx < 0) break
            var dataStart = sIdx + streamMarker.length
            if (dataStart < raw.length && raw[dataStart] == '\r') dataStart++
            if (dataStart < raw.length && raw[dataStart] == '\n') dataStart++
            val eIdx = raw.indexOf(endStreamMarker, dataStart)
            if (eIdx < 0) break
            val headerStart = (sIdx - 256).coerceAtLeast(0)
            val dictHeader = raw.substring(headerStart, sIdx)
            val sliceEnd = eIdx.coerceAtMost(pdfBytes.size)
            val extracted = if (sliceEnd > dataStart && (sliceEnd - dataStart) <= 2 * 1024 * 1024) {
                val streamSlice = pdfBytes.copyOfRange(dataStart, sliceEnd)
                val decoded = if (dictHeader.contains("/FlateDecode")) {
                    runCatching { inflateBounded(streamSlice, 512 * 1024) }.getOrNull()
                } else {
                    streamSlice
                }
                decoded?.let { parsePdfTextOperators(String(it, Charsets.ISO_8859_1)) }
            } else {
                null
            }
            if (!extracted.isNullOrBlank()) chunks.add(extracted)
            scannedStreams++
            searchFrom = eIdx + endStreamMarker.length
        }
        return chunks
    }

    private fun inflateBounded(bytes: ByteArray, maxBytes: Int): ByteArray {
        InflaterInputStream(ByteArrayInputStream(bytes)).use { inf ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(4096)
            while (out.size() < maxBytes) {
                val read = inf.read(buf, 0, minOf(buf.size, maxBytes - out.size()))
                if (read <= 0) break
                out.write(buf, 0, read)
            }
            return out.toByteArray()
        }
    }

    private fun parsePdfTextOperators(content: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < content.length) {
            if (content[i] == '(') {
                i++
                var depth = 1
                val token = StringBuilder()
                while (i < content.length && depth > 0) {
                    val ch = content[i]
                    if (ch == '\\' && i + 1 < content.length) {
                        val next = content[i + 1]
                        when (next) {
                            'n' -> token.append('\n')
                            'r' -> token.append(' ')
                            't' -> token.append('\t')
                            else -> token.append(next)
                        }
                        i += 2
                    } else if (ch == '(') {
                        depth++; token.append(ch); i++
                    } else if (ch == ')') {
                        depth--; if (depth > 0) token.append(ch); i++
                    } else {
                        token.append(ch); i++
                    }
                }
                val part = token.toString()
                if (part.any { it.isLetterOrDigit() }) {
                    if (sb.isNotEmpty()) sb.append(' ')
                    sb.append(part)
                }
            } else {
                i++
            }
        }
        return sb.toString().trim()
    }

    // -------------------------------------------------------------------------
    // Stream & Utility Helpers
    // -------------------------------------------------------------------------

    private fun resolveLocalFile(uriString: String): File? {
        if (uriString.startsWith("/")) {
            return File(uriString)
        }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return if (uri.scheme == "file") uri.path?.let(::File) else null
    }

    private fun openReadOnlyStream(context: Context, uriString: String): InputStream? {
        val localFile = resolveLocalFile(uriString)
        if (localFile != null) {
            return runCatching {
                localFile.takeIf { it.exists() && it.canRead() }?.inputStream()
            }.getOrNull()
        }
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        return when (uri.scheme) {
            ContentResolver.SCHEME_CONTENT -> runCatching {
                context.contentResolver.openInputStream(uri)
            }.getOrNull()
            else -> null
        }
    }

    private fun readHeaderBytes(stream: InputStream, maxLen: Int): ByteArray {
        val buf = ByteArray(maxLen)
        var total = 0
        while (total < maxLen) {
            val read = stream.read(buf, total, maxLen - total)
            if (read <= 0) break
            total += read
        }
        return buf.copyOf(total)
    }

    private fun readBoundedBytes(stream: InputStream?, maxBytes: Int): ByteArray? {
        if (stream == null) return null
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > maxBytes.toLong()) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun ByteArray.startsWith(prefix: ByteArray): Boolean {
        if (this.size < prefix.size) return false
        for (i in prefix.indices) {
            if (this[i] != prefix[i]) return false
        }
        return true
    }

    private fun attrValueIgnoringNs(parser: XmlPullParser, localName: String): String? {
        for (i in 0 until parser.attributeCount) {
            if (parser.getAttributeName(i) == localName) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }
}
