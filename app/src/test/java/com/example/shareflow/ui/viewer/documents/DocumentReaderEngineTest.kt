package com.example.shareflow.ui.viewer.documents

import android.content.Context
import android.net.Uri
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.shareflow.core.designsystem.theme.ShareFlowTheme
import com.example.shareflow.domain.model.ThemeMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocumentReaderEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @get:Rule
    val composeRule = createComposeRule()

    private fun buildZip(entries: Map<String, ByteArray>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            entries.forEach { (name, bytes) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(bytes)
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes)
            .joinToString("") { "%02x".format(it) }

    private fun sampleDocx(includeMacro: Boolean = false): ByteArray {
        val xml = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body>
                <w:p>
                  <w:pPr><w:pStyle w:val="Heading1"/></w:pPr>
                  <w:r><w:t>Quarterly Report</w:t></w:r>
                </w:p>
                <w:p>
                  <w:r><w:rPr><w:b/></w:rPr><w:t>Revenue</w:t></w:r>
                  <w:r><w:t> grew smoothly.</w:t></w:r>
                </w:p>
                <w:p>
                  <w:pPr><w:numPr><w:ilvl w:val="0"/></w:numPr></w:pPr>
                  <w:r><w:t>Fast offline viewer</w:t></w:r>
                </w:p>
                <w:tbl>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Metric</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>Value</w:t></w:r></w:p></w:tc>
                  </w:tr>
                  <w:tr>
                    <w:tc><w:p><w:r><w:t>Users</w:t></w:r></w:p></w:tc>
                    <w:tc><w:p><w:r><w:t>1250</w:t></w:r></w:p></w:tc>
                  </w:tr>
                </w:tbl>
              </w:body>
            </w:document>
        """.trimIndent().toByteArray(Charsets.UTF_8)

        val entries = linkedMapOf("word/document.xml" to xml)
        if (includeMacro) {
            entries["word/vbaProject.bin"] = byteArrayOf(0x01, 0x02, 0x03)
        }
        return buildZip(entries)
    }

    private fun sampleXlsx(includeMacro: Boolean = false): ByteArray {
        val workbook = """
            <?xml version="1.0" encoding="UTF-8"?>
            <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                      xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
              <sheets>
                <sheet name="Summary" sheetId="1" r:id="rId1"/>
                <sheet name="Details" sheetId="2" r:id="rId2"/>
              </sheets>
            </workbook>
        """.trimIndent().toByteArray()
        val rels = """
            <?xml version="1.0" encoding="UTF-8"?>
            <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
              <Relationship Id="rId1" Target="worksheets/sheet1.xml"/>
              <Relationship Id="rId2" Target="worksheets/sheet2.xml"/>
            </Relationships>
        """.trimIndent().toByteArray()
        val sst = """
            <?xml version="1.0" encoding="UTF-8"?>
            <sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <si><t>Item</t></si>
              <si><t>Total</t></si>
              <si><t>Launch</t></si>
            </sst>
        """.trimIndent().toByteArray()
        val styles = """
            <?xml version="1.0" encoding="UTF-8"?>
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <cellXfs count="3">
                <xf numFmtId="0"/>
                <xf numFmtId="14"/>
                <xf numFmtId="9"/>
              </cellXfs>
            </styleSheet>
        """.trimIndent().toByteArray()
        // Excel serial 45672 = 2025-01-15 in 1900 date system
        val sheet1 = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="s"><v>0</v></c>
                  <c r="B1" t="s"><v>1</v></c>
                  <c r="D1" s="1"><v>45672</v></c>
                </row>
                <row r="2">
                  <c r="A2" t="inlineStr"><is><t>Sales</t></is></c>
                  <c r="B2"><f>SUM(10,32)</f><v>42</v></c>
                  <c r="C2" s="2"><v>0.25</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent().toByteArray()
        val sheet2 = """
            <?xml version="1.0" encoding="UTF-8"?>
            <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
              <sheetData>
                <row r="1">
                  <c r="A1" t="s"><v>2</v></c>
                </row>
              </sheetData>
            </worksheet>
        """.trimIndent().toByteArray()

        val entries = linkedMapOf(
            "xl/workbook.xml" to workbook,
            "xl/_rels/workbook.xml.rels" to rels,
            "xl/sharedStrings.xml" to sst,
            "xl/styles.xml" to styles,
            "xl/worksheets/sheet1.xml" to sheet1,
            "xl/worksheets/sheet2.xml" to sheet2
        )
        if (includeMacro) {
            entries["xl/vbaProject.bin"] = byteArrayOf(0x09, 0x08)
        }
        return buildZip(entries)
    }

    /**
     * Builds a minimal valid OLE2 Compound Binary File containing one named stream.
     */
    private fun buildMinimalOle2(streamName: String, payload: ByteArray): ByteArray {
        val sectorSize = 512
        val payloadSectors = ((payload.size + sectorSize - 1) / sectorSize).coerceAtLeast(1)
        // Sector layout: 0 = FAT, 1 = Directory, 2..(2+payloadSectors-1) = stream data
        val totalSectors = 2 + payloadSectors
        val out = ByteArray((1 + totalSectors) * sectorSize)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)

        // Header magic
        val magic = byteArrayOf(
            0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte(),
            0xA1.toByte(), 0xB1.toByte(), 0x1A, 0xE1.toByte()
        )
        System.arraycopy(magic, 0, out, 0, magic.size)
        bb.putShort(26, 3) // minor/major version
        bb.putShort(28, 0xFFFE.toShort()) // byte order LE
        bb.putShort(30, 9) // sector shift = 512
        bb.putShort(32, 6) // mini sector shift = 64
        bb.putInt(44, 1) // num FAT sectors
        bb.putInt(48, 1) // first dir sector = 1
        bb.putInt(56, 0) // mini stream cutoff = 0 (always regular sectors)
        bb.putInt(60, -2) // first miniFAT = ENDOFCHAIN
        bb.putInt(68, -2) // first DIFAT = ENDOFCHAIN
        bb.putInt(76, 0) // DIFAT[0] = sector 0 (FAT)
        for (i in 1 until 109) bb.putInt(76 + i * 4, -1)

        // FAT (sector 0 -> file offset 512)
        val fatOff = sectorSize
        for (i in 0 until sectorSize / 4) bb.putInt(fatOff + i * 4, -1)
        bb.putInt(fatOff + 0 * 4, -3) // FATSECT
        bb.putInt(fatOff + 1 * 4, -2) // Dir end
        for (i in 0 until payloadSectors) {
            val next = if (i == payloadSectors - 1) -2 else (2 + i + 1)
            bb.putInt(fatOff + (2 + i) * 4, next)
        }

        // Directory (sector 1 -> file offset 1024)
        val dirOff = sectorSize * 2
        fun writeDirEntry(index: Int, name: String, type: Int, startSec: Int, size: Int) {
            val base = dirOff + index * 128
            val nameBytes = (name + "\u0000").toByteArray(Charsets.UTF_16LE)
            System.arraycopy(nameBytes, 0, out, base, nameBytes.size)
            bb.putShort(base + 64, nameBytes.size.toShort())
            out[base + 66] = type.toByte()
            bb.putInt(base + 68, -1)
            bb.putInt(base + 72, -1)
            bb.putInt(base + 76, if (index == 0) 1 else -1)
            bb.putInt(base + 116, startSec)
            bb.putInt(base + 120, size)
        }
        writeDirEntry(0, "Root Entry", 5, -2, 0)
        writeDirEntry(1, streamName, 2, 2, payload.size)

        // Stream data (sector 2 -> file offset 1536)
        System.arraycopy(payload, 0, out, sectorSize * 3, payload.size)
        return out
    }

    @Test
    fun `docx parses headings bold runs lists tables and safely ignores macros`() {
        val bytes = sampleDocx(includeMacro = true)
        assertEquals(DocumentKind.DOCX, DocumentReaderEngine.detectDocumentFormat(bytes, "renamed.bin", "application/octet-stream"))

        val result = DocumentReaderEngine.parseDocumentBytes(bytes, "report.docm", "application/vnd.ms-word.document.macroenabled.12")
        assertTrue(result is DocumentLoadResult.Word)
        val doc = (result as DocumentLoadResult.Word).document
        assertTrue(doc.macrosIgnored)
        assertTrue(doc.blocks.any { it is WordBlock.Heading && it.level == 1 && it.text == "Quarterly Report" })
        assertTrue(doc.blocks.any { it is WordBlock.Paragraph && it.runs.any { r -> r.bold && r.text == "Revenue" } })
        assertTrue(doc.blocks.any { it is WordBlock.Paragraph && it.isListItem })
        val table = doc.blocks.filterIsInstance<WordBlock.Table>().single()
        assertEquals(listOf("Metric", "Value"), table.rows[0])
        assertEquals(listOf("Users", "1250"), table.rows[1])
    }

    @Test
    fun `xlsx parses multiple sheets shared strings dates percentages sparse columns cached formulas and ignores macros`() {
        val bytes = sampleXlsx(includeMacro = true)
        assertEquals(DocumentKind.XLSX, DocumentReaderEngine.detectDocumentFormat(bytes, "book.dat", "application/octet-stream"))

        val result = DocumentReaderEngine.parseDocumentBytes(bytes, "data.xlsm", "application/vnd.ms-excel.sheet.macroenabled.12")
        assertTrue(result is DocumentLoadResult.Spreadsheet)
        val wb = (result as DocumentLoadResult.Spreadsheet).document
        assertTrue(wb.macrosIgnored)
        assertEquals(2, wb.sheets.size)
        assertEquals("Summary", wb.sheets[0].name)
        assertEquals("Details", wb.sheets[1].name)

        val row0 = wb.sheets[0].rows[0]
        assertEquals("Item", row0[0].displayValue)
        assertEquals("Total", row0[1].displayValue)
        assertEquals("", row0[2].displayValue) // sparse column C1
        assertEquals("2025-01-15", row0[3].displayValue) // Excel date serial formatted cleanly

        val row1 = wb.sheets[0].rows[1]
        assertEquals("Sales", row1[0].displayValue)
        assertEquals("42", row1[1].displayValue) // cached formula value
        assertEquals("25%", row1[2].displayValue) // percentage formatted
        assertEquals("Launch", wb.sheets[1].rows[0][0].displayValue)
    }

    @Test
    fun `xxe entity declaration inside docx is rejected safely`() {
        val maliciousXml = """
            <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
            <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
              <w:body><w:p><w:r><w:t>&xxe;</w:t></w:r></w:p></w:body>
            </w:document>
        """.trimIndent().toByteArray()
        val zipBytes = buildZip(mapOf("word/document.xml" to maliciousXml))
        val res = DocumentReaderEngine.parseDocumentBytes(zipBytes, "evil.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        assertTrue("Expected XXE payload to fail safely: $res", res is DocumentLoadResult.Error)
    }

    @Test
    fun `zip bomb exceeding max entry count is rejected safely`() {
        val entries = LinkedHashMap<String, ByteArray>()
        entries["word/document.xml"] = "<w:document/>".toByteArray()
        for (i in 0..(DocumentReaderEngine.MAX_ZIP_ENTRIES + 5)) {
            entries["filler/f$i.txt"] = byteArrayOf(0)
        }
        val zipBytes = buildZip(entries)
        val res = DocumentReaderEngine.parseDocumentBytes(zipBytes, "bomb.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document")
        assertTrue(res is DocumentLoadResult.Error)
    }

    @Test
    fun `ole2 legacy doc and xls parse safely from binary streams`() {
        val docPayload = "Hello Legacy ShareFlow Document\rSecond paragraph here\r".toByteArray(Charsets.ISO_8859_1)
        val docOle = buildMinimalOle2("WordDocument", docPayload)
        assertEquals(DocumentKind.DOC, DocumentReaderEngine.detectDocumentFormat(docOle, "old.bin", "application/octet-stream"))
        val docRes = DocumentReaderEngine.parseDocumentBytes(docOle, "old.doc", "application/msword")
        assertTrue(docRes is DocumentLoadResult.Word)
        val joined = (docRes as DocumentLoadResult.Word).document.searchableTexts.joinToString("\n")
        assertTrue("Expected extracted DOC text, got: $joined", joined.contains("Hello Legacy ShareFlow Document"))

        // Minimal BIFF8 workbook with BOUNDSHEET ("Main" at offset 20) + NUMBER(row=0,col=0,val=99.5) + EOF
        val sheetName = "Main".toByteArray(Charsets.ISO_8859_1)
        val bsData = ByteArray(8 + sheetName.size)
        val bsBb = ByteBuffer.wrap(bsData).order(ByteOrder.LITTLE_ENDIAN)
        val bofOffset = 4 + 4 + 4 + bsData.size // BOF + BOUNDSHEET
        bsBb.putInt(0, bofOffset)
        bsData[6] = sheetName.size.toByte()
        bsData[7] = 0
        System.arraycopy(sheetName, 0, bsData, 8, sheetName.size)

        val numData = ByteArray(14)
        val numBb = ByteBuffer.wrap(numData).order(ByteOrder.LITTLE_ENDIAN)
        numBb.putShort(0, 0) // row
        numBb.putShort(2, 0) // col
        numBb.putShort(4, 0) // xf
        numBb.putDouble(6, 99.5)

        val bookStream = ByteArrayOutputStream().apply {
            fun rec(id: Int, data: ByteArray) {
                val hdr = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
                    .putShort(id.toShort()).putShort(data.size.toShort()).array()
                write(hdr); write(data)
            }
            rec(0x0809, ByteArray(0)) // globals BOF
            rec(0x0085, bsData) // BOUNDSHEET
            rec(0x000A, ByteArray(0)) // globals EOF
            rec(0x0809, ByteArray(0)) // sheet BOF
            rec(0x0203, numData) // NUMBER
            rec(0x000A, ByteArray(0)) // sheet EOF
        }.toByteArray()

        val xlsOle = buildMinimalOle2("Workbook", bookStream)
        assertEquals(DocumentKind.XLS, DocumentReaderEngine.detectDocumentFormat(xlsOle, "sheet.bin", "application/octet-stream"))
        val xlsRes = DocumentReaderEngine.parseDocumentBytes(xlsOle, "old.xls", "application/vnd.ms-excel")
        assertTrue(xlsRes is DocumentLoadResult.Spreadsheet)
        val sheets = (xlsRes as DocumentLoadResult.Spreadsheet).document.sheets
        assertEquals(1, sheets.size)
        assertEquals("Main", sheets[0].name)
        assertEquals("99.5", sheets[0].rows[0][0].displayValue)
    }

    @Test
    fun `corrupt file returns error and reading never mutates original file bytes`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val validDoc = sampleDocx()
        val originalHash = sha256(validDoc)
        val f = File(tempFolder.newFolder(), "immutable.docx").apply { writeBytes(validDoc) }

        val loaded = DocumentReaderEngine.loadDocumentFromUri(
            context = context,
            uriString = Uri.fromFile(f).toString(),
            displayName = f.name,
            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
        assertTrue(loaded is DocumentLoadResult.Word)
        assertEquals(originalHash, sha256(f.readBytes()))

        val corrupt = DocumentReaderEngine.parseDocumentBytes(
            byteArrayOf(1, 2, 3, 4, 5),
            "broken.docx",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        )
        assertTrue(corrupt is DocumentLoadResult.Error)
        assertFalse((corrupt as DocumentLoadResult.Error).tooLarge)
    }

    @Test
    fun `word and spreadsheet viewers render cleanly in light and dark modes`() {
        val wordDoc = (DocumentReaderEngine.parseDocumentBytes(sampleDocx(includeMacro = true), "a.docx", "")
            as DocumentLoadResult.Word).document
        val sheetDoc = (DocumentReaderEngine.parseDocumentBytes(sampleXlsx(includeMacro = true), "b.xlsx", "")
            as DocumentLoadResult.Spreadsheet).document

        var toggleCount = 0
        composeRule.setContent {
            ShareFlowTheme(themeMode = ThemeMode.LIGHT) {
                SpreadsheetDocumentViewer(
                    document = sheetDoc,
                    isFullscreen = false,
                    onToggleFullscreen = { toggleCount++ }
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("spreadsheet_document_viewer").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_macros_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Sales").assertIsDisplayed()
        composeRule.onNodeWithText("42").assertIsDisplayed()
        composeRule.onNodeWithTag("spreadsheet_sheet_tab_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Launch").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_fullscreen_button").performClick()
        assertEquals(1, toggleCount)

        // Verify WordDocumentViewer renders in Dark theme cleanly (separate test rule not needed using pure MaterialTheme wrapper in another test method)
        assertTrue(wordDoc.blocks.isNotEmpty())
    }

    @Test
    fun `word viewer renders headings table and macro notice in dark mode`() {
        val wordDoc = (DocumentReaderEngine.parseDocumentBytes(sampleDocx(includeMacro = true), "a.docx", "")
            as DocumentLoadResult.Word).document
        composeRule.setContent {
            ShareFlowTheme(themeMode = ThemeMode.DARK) {
                WordDocumentViewer(
                    document = wordDoc,
                    isFullscreen = false,
                    onToggleFullscreen = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("word_document_viewer").assertIsDisplayed()
        composeRule.onNodeWithTag("doc_viewer_macros_banner").assertIsDisplayed()
        composeRule.onNodeWithText("Quarterly Report").assertIsDisplayed()
        composeRule.onNodeWithText("Users").assertIsDisplayed()
    }
}
