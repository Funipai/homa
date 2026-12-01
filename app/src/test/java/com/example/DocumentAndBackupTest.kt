package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.core.export.DataBackupManager
import com.example.core.files.DocumentProcessor
import com.example.core.model.ApiProtocol
import com.example.core.model.ChatMessage
import com.example.core.model.ConnectionConfig
import com.example.core.model.Conversation
import com.example.core.model.MessageRole
import com.example.core.security.CryptoVault
import com.example.core.security.VaultState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DocumentAndBackupTest {

    @Test
    fun `document processor extracts DOCX XLSX PPTX CSV and JSON locally`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        // 1. DOCX
        val docxBytes = buildZip(
            "word/document.xml" to """
                <w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
                  <w:body>
                    <w:p><w:r><w:t>Hello HOMA DOCX</w:t></w:r></w:p>
                    <w:p><w:r><w:t>Second paragraph</w:t></w:r></w:p>
                  </w:body>
                </w:document>
            """.trimIndent()
        )
        val docxAtt = DocumentProcessor.processBytes(context, "notes.docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document", docxBytes)
        assertTrue(docxAtt.extractedText?.contains("Hello HOMA DOCX") == true)
        assertTrue(docxAtt.extractedText?.contains("Second paragraph") == true)

        // 2. XLSX
        val xlsxBytes = buildZip(
            "xl/workbook.xml" to """<workbook><sheets><sheet name="Revenue"/></sheets></workbook>""",
            "xl/sharedStrings.xml" to """<sst><si><t>Month</t></si><si><t>Amount</t></si></sst>""",
            "xl/worksheets/sheet1.xml" to """
                <worksheet>
                  <sheetData>
                    <row r="1"><c r="A1" t="s"><v>0</v></c><c r="B1" t="s"><v>1</v></c></row>
                    <row r="2"><c r="A2" t="inlineStr"><is><t>Jan</t></is></c><c r="B2"><v>420</v></c></row>
                  </sheetData>
                </worksheet>
            """.trimIndent()
        )
        val xlsxAtt = DocumentProcessor.processBytes(context, "data.xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", xlsxBytes)
        assertTrue(xlsxAtt.extractedText?.contains("### Revenue") == true)
        assertTrue(xlsxAtt.extractedText?.contains("Month") == true)
        assertTrue(xlsxAtt.extractedText?.contains("420") == true)

        // 3. PPTX
        val pptxBytes = buildZip(
            "ppt/slides/slide1.xml" to """<p:sld xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"><p:cSld><p:spTree><p:sp><p:txBody><a:p><a:r><a:t>Architecture Slide</a:t></a:r></a:p></p:txBody></p:sp></p:spTree></p:cSld></p:sld>"""
        )
        val pptxAtt = DocumentProcessor.processBytes(context, "deck.pptx", "application/vnd.openxmlformats-officedocument.presentationml.presentation", pptxBytes)
        assertTrue(pptxAtt.extractedText?.contains("Architecture Slide") == true)

        // 4. CSV with quoted comma
        val csvAtt = DocumentProcessor.processBytes(context, "items.csv", "text/csv", "Name,Note\n\"Homa, AI\",Ready".toByteArray())
        assertTrue(csvAtt.extractedText?.contains("Homa, AI") == true)

        // 5. Invalid JSON reports extraction error
        val badJson = DocumentProcessor.processBytes(context, "broken.json", "application/json", "{invalid".toByteArray())
        assertFalse(badJson.extractionError.isNullOrBlank())
    }

    @Test
    fun `crypto vault encrypts with passphrase, locks, and rejects wrong passphrase`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = CryptoVault(context)

        val (salt, verifier) = vault.createPassphraseVerifier("my-strong-pass")
        assertEquals(VaultState.Unlocked, vault.vaultState.value)

        val cipher = vault.encryptApiKey("sk-live-secret-999")
        assertTrue(cipher.startsWith("pw1:"))
        assertFalse(cipher.contains("sk-live-secret-999"))
        assertEquals("sk-live-secret-999", vault.decryptApiKey(cipher))

        vault.lock()
        assertEquals(VaultState.Locked, vault.vaultState.value)
        assertFalse(vault.unlockWithPassphrase("wrong-pass", salt, verifier))
        assertTrue(vault.unlockWithPassphrase("my-strong-pass", salt, verifier))
        assertEquals("sk-live-secret-999", vault.decryptApiKey(cipher))
    }

    @Test
    fun `backup exports strictly exclude API keys and roundtrip conversations`() {
        val conv = Conversation(id = "conv-1", title = "Test Chat", modelId = "gpt-4o")
        val msg = ChatMessage(conversationId = "conv-1", role = MessageRole.USER, content = "Hello world")
        val exportedConvJson = DataBackupManager.exportConversationsJson(emptyList(), listOf(conv), listOf(msg))
        val imported = DataBackupManager.importConversationsJson(exportedConvJson)
        assertEquals(1, imported.conversations.size)
        assertEquals("Test Chat", imported.conversations[0].title)
        assertEquals(1, imported.messages.size)

        val conn = ConnectionConfig(
            id = "c1",
            name = "My API",
            baseUrl = "https://api.example.com",
            encryptedApiKey = "sk-should-never-be-exported",
            protocol = ApiProtocol.OPENAI_CHAT_COMPLETIONS
        )
        val settingsExport = DataBackupManager.exportSettingsAndConnectionsJson(
            settings = com.example.core.model.AppSettings(),
            connections = listOf(conn),
            models = emptyList()
        )
        assertFalse(settingsExport.contains("sk-should-never-be-exported"))
    }

    private fun buildZip(vararg files: Pair<String, String>): ByteArray {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            files.forEach { (name, content) ->
                zos.putNextEntry(ZipEntry(name))
                zos.write(content.toByteArray(Charsets.UTF_8))
                zos.closeEntry()
            }
        }
        return baos.toByteArray()
    }
}
