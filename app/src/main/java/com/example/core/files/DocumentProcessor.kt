package com.example.core.files

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.example.core.model.AttachmentKind
import com.example.core.model.MessageAttachment
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.UUID
import java.util.zip.ZipInputStream

object DocumentProcessor {

    const val MAX_FILE_BYTES = 15L * 1024L * 1024L
    const val MAX_EXTRACTED_CHARS = 100_000

    @Volatile
    private var pdfBoxInitialized = false

    private fun ensurePdfBox(context: Context) {
        if (!pdfBoxInitialized) {
            try {
                PDFBoxResourceLoader.init(context.applicationContext)
                pdfBoxInitialized = true
            } catch (_: Exception) {
                // Safe in Robolectric JVM tests if assets loader differs
            }
        }
    }

    suspend fun processUri(context: Context, uri: Uri): MessageAttachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var fileName = "document"
        var sizeBytes = 0L

        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) sizeBytes = cursor.getLong(sizeIdx)
            }
        }

        val mimeType = resolver.getType(uri) ?: guessMimeFromName(fileName)
        if (sizeBytes > MAX_FILE_BYTES) {
            return@withContext MessageAttachment(
                name = fileName,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                kind = AttachmentKind.DOCUMENT,
                extractionError = "File exceeds 15 MB limit (${formatSize(sizeBytes)})"
            )
        }

        val bytes = resolver.openInputStream(uri)?.use { stream ->
            readBytesLimited(stream, MAX_FILE_BYTES + 1)
        } ?: return@withContext MessageAttachment(
            name = fileName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            kind = AttachmentKind.DOCUMENT,
            extractionError = "Unable to open file stream"
        )

        if (bytes.size.toLong() > MAX_FILE_BYTES) {
            return@withContext MessageAttachment(
                name = fileName,
                mimeType = mimeType,
                sizeBytes = bytes.size.toLong(),
                kind = AttachmentKind.DOCUMENT,
                extractionError = "File exceeds 15 MB limit"
            )
        }

        val savedFile = saveLocalCopy(context, fileName, bytes)
        return@withContext processBytes(
            context = context,
            fileName = fileName,
            mimeType = mimeType,
            bytes = bytes,
            localFilePath = savedFile.absolutePath
        )
    }

    fun processBytes(
        context: Context?,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        localFilePath: String? = null
    ): MessageAttachment {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val actualSize = bytes.size.toLong()

        return try {
            when {
                ext == "pdf" || mimeType == "application/pdf" -> {
                    if (context != null) ensurePdfBox(context)
                    extractPdf(fileName, mimeType, actualSize, bytes, localFilePath)
                }
                ext == "docx" || mimeType.contains("wordprocessingml") -> {
                    val text = extractDocx(bytes)
                    buildResult(fileName, mimeType, actualSize, localFilePath, text)
                }
                ext == "xlsx" || mimeType.contains("spreadsheetml") -> {
                    val text = extractXlsx(bytes)
                    buildResult(fileName, mimeType, actualSize, localFilePath, text)
                }
                ext == "pptx" || mimeType.contains("presentationml") -> {
                    val text = extractPptx(bytes)
                    buildResult(fileName, mimeType, actualSize, localFilePath, text)
                }
                ext == "csv" || mimeType == "text/csv" || mimeType == "text/comma-separated-values" -> {
                    val text = formatCsv(bytes.toString(Charsets.UTF_8))
                    buildResult(fileName, mimeType, actualSize, localFilePath, text)
                }
                ext == "json" || mimeType == "application/json" -> {
                    val text = formatAndValidateJson(bytes.toString(Charsets.UTF_8))
                    buildResult(fileName, mimeType, actualSize, localFilePath, text)
                }
                isTextOrCodeFile(ext, mimeType) -> {
                    val text = bytes.toString(Charsets.UTF_8)
                    buildResult(fileName, mimeType, actualSize, localFilePath, text)
                }
                else -> {
                    MessageAttachment(
                        name = fileName,
                        mimeType = mimeType,
                        sizeBytes = actualSize,
                        kind = AttachmentKind.DOCUMENT,
                        localFilePath = localFilePath,
                        extractionError = "Unsupported binary format (.$ext). Supported: PDF, DOCX, XLSX, PPTX, CSV, JSON, TXT, MD, and code files."
                    )
                }
            }
        } catch (e: Exception) {
            MessageAttachment(
                name = fileName,
                mimeType = mimeType,
                sizeBytes = actualSize,
                kind = AttachmentKind.DOCUMENT,
                localFilePath = localFilePath,
                extractionError = e.message ?: "Extraction failed"
            )
        }
    }

    private fun buildResult(
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        localFilePath: String?,
        rawText: String,
        pageCount: Int? = null,
        needsOcr: Boolean = false
    ): MessageAttachment {
        val truncated = rawText.length > MAX_EXTRACTED_CHARS
        val finalText = if (truncated) rawText.take(MAX_EXTRACTED_CHARS) else rawText
        return MessageAttachment(
            name = fileName,
            mimeType = mimeType,
            sizeBytes = sizeBytes,
            kind = AttachmentKind.DOCUMENT,
            localFilePath = localFilePath,
            extractedText = finalText,
            pageCount = pageCount,
            needsOcr = needsOcr,
            truncated = truncated
        )
    }

    private fun extractPdf(
        fileName: String,
        mimeType: String,
        sizeBytes: Long,
        bytes: ByteArray,
        localFilePath: String?
    ): MessageAttachment {
        PDDocument.load(ByteArrayInputStream(bytes)).use { document ->
            val pages = document.numberOfPages
            val stripper = PDFTextStripper()
            val text = stripper.getText(document)?.trim().orEmpty()
            val needsOcr = pages > 0 && text.isBlank()
            return buildResult(
                fileName = fileName,
                mimeType = mimeType,
                sizeBytes = sizeBytes,
                localFilePath = localFilePath,
                rawText = text,
                pageCount = pages,
                needsOcr = needsOcr
            )
        }
    }

    internal fun extractDocx(bytes: ByteArray): String {
        val entries = readZipEntries(bytes)
        val docXml = entries["word/document.xml"]
            ?: throw IllegalArgumentException("Invalid DOCX: missing word/document.xml")

        val sb = StringBuilder()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(docXml), "UTF-8")

        var event = parser.eventType
        var inTableCell = false
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (localTagName(parser.name)) {
                        "tc" -> inTableCell = true
                        "t" -> sb.append(parser.nextText())
                        "tab" -> sb.append('\t')
                        "br" -> sb.append('\n')
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (localTagName(parser.name)) {
                        "tc" -> {
                            inTableCell = false
                            sb.append(" | ")
                        }
                        "tr" -> sb.append('\n')
                        "p" -> if (!inTableCell) sb.append('\n')
                    }
                }
            }
            event = parser.next()
        }
        return sb.toString().replace(Regex("\n{3,}"), "\n\n").trim()
    }

    internal fun extractXlsx(bytes: ByteArray): String {
        val entries = readZipEntries(bytes)
        val sharedStrings = entries["xl/sharedStrings.xml"]?.let { parseSharedStrings(it) } ?: emptyList()
        val sheetNames = entries["xl/workbook.xml"]?.let { parseWorkbookSheetNames(it) } ?: emptyList()

        val sheetEntries = entries.entries
            .filter { it.key.startsWith("xl/worksheets/sheet") && it.key.endsWith(".xml") }
            .sortedBy { extractTrailingNumber(it.key) }

        if (sheetEntries.isEmpty()) {
            throw IllegalArgumentException("Invalid XLSX: no worksheets found")
        }

        val out = StringBuilder()
        sheetEntries.forEachIndexed { idx, entry ->
            val sheetTitle = sheetNames.getOrNull(idx) ?: "Sheet ${idx + 1}"
            out.append("### ").append(sheetTitle).append("\n")
            val rows = parseWorksheetRows(entry.value, sharedStrings)
            if (rows.isEmpty()) {
                out.append("(empty sheet)\n\n")
            } else {
                val maxCols = rows.maxOf { it.size }.coerceAtLeast(1)
                rows.forEachIndexed { rIdx, row ->
                    val padded = (0 until maxCols).map { c -> row.getOrElse(c) { "" }.replace("|", "\\|") }
                    out.append("| ").append(padded.joinToString(" | ")).append(" |\n")
                    if (rIdx == 0) {
                        out.append("| ").append((0 until maxCols).joinToString(" | ") { "---" }).append(" |\n")
                    }
                }
                out.append("\n")
            }
        }
        return out.toString().trim()
    }

    private fun parseSharedStrings(xmlBytes: ByteArray): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var current = StringBuilder()
        var inSi = false
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (localTagName(parser.name)) {
                        "si" -> {
                            inSi = true
                            current = StringBuilder()
                        }
                        "t" -> if (inSi) current.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (localTagName(parser.name) == "si") {
                        list.add(current.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorkbookSheetNames(xmlBytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && localTagName(parser.name) == "sheet") {
                val name = parser.getAttributeValue(null, "name")
                if (!name.isNullOrBlank()) names.add(name)
            }
            event = parser.next()
        }
        return names
    }

    private fun parseWorksheetRows(xmlBytes: ByteArray, sharedStrings: List<String>): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        var currentRow = mutableListOf<String>()
        var cellType: String? = null
        var cellRef: String? = null
        var cellValue = ""
        var inRow = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (localTagName(parser.name)) {
                        "row" -> {
                            inRow = true
                            currentRow = mutableListOf()
                        }
                        "c" -> {
                            cellType = parser.getAttributeValue(null, "t")
                            cellRef = parser.getAttributeValue(null, "r")
                            cellValue = ""
                        }
                        "v" -> {
                            val raw = parser.nextText()
                            cellValue = if (cellType == "s") {
                                raw.toIntOrNull()?.let { sharedStrings.getOrNull(it) } ?: raw
                            } else {
                                raw
                            }
                        }
                        "t" -> {
                            if (cellType == "inlineStr") {
                                cellValue += parser.nextText()
                            }
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (localTagName(parser.name)) {
                        "c" -> {
                            if (inRow) {
                                val targetCol = columnIndexFromRef(cellRef)
                                while (targetCol != null && currentRow.size < targetCol) {
                                    currentRow.add("")
                                }
                                currentRow.add(cellValue.trim())
                            }
                        }
                        "row" -> {
                            inRow = false
                            if (currentRow.any { it.isNotEmpty() }) {
                                rows.add(currentRow)
                            }
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnIndexFromRef(ref: String?): Int? {
        if (ref.isNullOrBlank()) return null
        val letters = ref.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return null
        var col = 0
        for (ch in letters) {
            col = col * 26 + (ch - 'A' + 1)
        }
        return (col - 1).coerceAtLeast(0)
    }

    internal fun extractPptx(bytes: ByteArray): String {
        val entries = readZipEntries(bytes)
        val slides = entries.entries
            .filter { it.key.startsWith("ppt/slides/slide") && it.key.endsWith(".xml") }
            .sortedBy { extractTrailingNumber(it.key) }

        if (slides.isEmpty()) {
            throw IllegalArgumentException("Invalid PPTX: no slides found")
        }

        val sb = StringBuilder()
        slides.forEachIndexed { idx, entry ->
            val slideNum = extractTrailingNumber(entry.key)
            sb.append("### Slide ").append(if (slideNum > 0) slideNum else idx + 1).append("\n")
            sb.append(extractXmlTextNodes(entry.value, "t")).append("\n")
            val notesKey = "ppt/notesSlides/notesSlide$slideNum.xml"
            entries[notesKey]?.let { notesBytes ->
                val notes = extractXmlTextNodes(notesBytes, "t").trim()
                if (notes.isNotEmpty()) {
                    sb.append("[Speaker Notes]: ").append(notes).append("\n")
                }
            }
            sb.append("\n")
        }
        return sb.toString().trim()
    }

    private fun extractXmlTextNodes(xmlBytes: ByteArray, targetTag: String): String {
        val sb = StringBuilder()
        val parser = Xml.newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    if (localTagName(parser.name) == targetTag) {
                        sb.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (localTagName(parser.name) == "p") {
                        sb.append('\n')
                    }
                }
            }
            event = parser.next()
        }
        return sb.toString().replace(Regex("\n{2,}"), "\n").trim()
    }

    internal fun formatCsv(rawCsv: String): String {
        val rows = parseCsvRows(rawCsv)
        if (rows.isEmpty()) return rawCsv
        val maxCols = rows.maxOf { it.size }.coerceAtLeast(1)
        val sb = StringBuilder()
        rows.forEachIndexed { idx, row ->
            val padded = (0 until maxCols).map { c -> row.getOrElse(c) { "" }.replace("|", "\\|") }
            sb.append("| ").append(padded.joinToString(" | ")).append(" |\n")
            if (idx == 0) {
                sb.append("| ").append((0 until maxCols).joinToString(" | ") { "---" }).append(" |\n")
            }
        }
        return sb.toString().trim()
    }

    internal fun parseCsvRows(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < text.length && text[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        currentRow.add(currentField.toString().trim())
                        currentField = StringBuilder()
                    }
                    '\r' -> Unit
                    '\n' -> {
                        currentRow.add(currentField.toString().trim())
                        if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow)
                        currentRow = mutableListOf()
                        currentField = StringBuilder()
                    }
                    else -> currentField.append(c)
                }
            }
            i++
        }
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString().trim())
            if (currentRow.any { it.isNotEmpty() }) rows.add(currentRow)
        }
        return rows
    }

    internal fun formatAndValidateJson(rawJson: String): String {
        val parsed = JSONTokener(rawJson).nextValue()
        return when (parsed) {
            is JSONObject -> parsed.toString(2)
            is JSONArray -> parsed.toString(2)
            else -> rawJson
        }
    }

    private fun readZipEntries(bytes: ByteArray): Map<String, ByteArray> {
        val map = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name
                    if (name.endsWith(".xml")) {
                        map[name] = zis.readBytes()
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return map
    }

    private fun localTagName(raw: String?): String =
        raw?.substringAfter(':') ?: ""

    private fun extractTrailingNumber(name: String): Int =
        Regex("(\\d+)\\.xml$").find(name)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

    private fun isTextOrCodeFile(ext: String, mimeType: String): Boolean {
        if (mimeType.startsWith("text/")) return true
        val supportedExts = setOf(
            "txt", "md", "markdown", "csv", "tsv", "json", "jsonl", "xml", "html", "htm",
            "css", "scss", "js", "jsx", "ts", "tsx", "kt", "kts", "java", "py", "rb",
            "go", "rs", "c", "h", "cpp", "hpp", "cs", "swift", "php", "sh", "bash",
            "zsh", "sql", "yaml", "yml", "toml", "ini", "conf", "env", "log", "gradle", "tex"
        )
        return ext in supportedExts
    }

    private fun guessMimeFromName(fileName: String): String = when (fileName.substringAfterLast('.', "").lowercase()) {
        "pdf" -> "application/pdf"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        "csv" -> "text/csv"
        "json" -> "application/json"
        "md" -> "text/markdown"
        else -> "text/plain"
    }

    private fun saveLocalCopy(context: Context, fileName: String, bytes: ByteArray): File {
        val dir = File(context.filesDir, "homa_attachments").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(dir, "${UUID.randomUUID()}_$safeName")
        file.writeBytes(bytes)
        return file
    }

    private fun readBytesLimited(input: InputStream, limit: Long): ByteArray {
        val buffer = ByteArrayOutputStream()
        val chunk = ByteArray(8192)
        var total = 0L
        while (true) {
            val read = input.read(chunk)
            if (read <= 0) break
            total += read
            buffer.write(chunk, 0, read)
            if (total >= limit) break
        }
        return buffer.toByteArray()
    }

    fun formatSize(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> "${bytes / 1024} KB"
        else -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
    }
}
