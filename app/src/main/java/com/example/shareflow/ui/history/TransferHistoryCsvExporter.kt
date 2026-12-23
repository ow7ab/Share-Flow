package com.example.shareflow.ui.history

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.shareflow.domain.model.TransferRecord
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Exports transfer history records to a formula-safe UTF-8 CSV file in app cache and shares via FileProvider.
 */
object TransferHistoryCsvExporter {
    private const val EXPORT_SUBDIR = "history_exports"
    private const val FILE_NAME = "shareflow_transfer_history.csv"

    fun buildCsvContent(records: List<TransferRecord>): String {
        val formatter = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return buildString {
            appendLine("FileName,Direction,Status,SizeBytes,MimeType,PeerDevice,StartedAtUtc,CompletedAtUtc,ChecksumVerified")
            records.forEach { record ->
                val startedUtc = formatter.format(Date(record.startedAtEpochMillis))
                val completedUtc = record.completedAtEpochMillis?.let { formatter.format(Date(it)) }.orEmpty()
                append(csvCell(record.resolvedDisplayName)).append(',')
                append(csvCell(record.direction.name)).append(',')
                append(csvCell(record.status.name)).append(',')
                append(record.fileSizeBytes).append(',')
                append(csvCell(record.mimeType)).append(',')
                append(csvCell(record.peerDeviceName)).append(',')
                append(csvCell(startedUtc)).append(',')
                append(csvCell(completedUtc)).append(',')
                append(record.isChecksumVerified)
                append('\n')
            }
        }
    }

    /**
     * Neutralizes spreadsheet formula injection (CWE-1236) and applies RFC 4180 CSV quoting.
     */
    internal fun csvCell(raw: String): String {
        val neutralized = if (raw.isNotEmpty() && raw[0] in charArrayOf('=', '+', '-', '@', '\t', '\r')) {
            "'$raw"
        } else {
            raw
        }
        val escaped = neutralized.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun exportAndShare(
        context: Context,
        records: List<TransferRecord>,
        chooserTitle: String
    ): Boolean {
        if (records.isEmpty()) return false
        return runCatching {
            val dir = File(context.cacheDir, EXPORT_SUBDIR).apply { mkdirs() }
            val csvFile = File(dir, FILE_NAME)
            csvFile.writeText(buildCsvContent(records), Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                csvFile
            )
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(FILE_NAME, uri)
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
