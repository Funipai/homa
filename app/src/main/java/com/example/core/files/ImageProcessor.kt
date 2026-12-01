package com.example.core.files

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Base64
import com.example.core.model.AttachmentKind
import com.example.core.model.MessageAttachment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID

object ImageProcessor {

    private const val MAX_EDGE_PX = 1600
    private const val MAX_RAW_IMAGE_BYTES = 12L * 1024L * 1024L

    suspend fun processImageUri(context: Context, uri: Uri): MessageAttachment = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        var fileName = "image_${System.currentTimeMillis()}.jpg"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) fileName = cursor.getString(idx) ?: fileName
            }
        }
        val rawMime = resolver.getType(uri) ?: "image/jpeg"
        val rawBytes = resolver.openInputStream(uri)?.use { it.readBytes() }
            ?: return@withContext MessageAttachment(
                name = fileName,
                mimeType = rawMime,
                sizeBytes = 0L,
                kind = AttachmentKind.IMAGE,
                extractionError = "Unable to read image stream"
            )

        if (rawBytes.size.toLong() > MAX_RAW_IMAGE_BYTES) {
            return@withContext MessageAttachment(
                name = fileName,
                mimeType = rawMime,
                sizeBytes = rawBytes.size.toLong(),
                kind = AttachmentKind.IMAGE,
                extractionError = "Image exceeds 12 MB limit"
            )
        }

        return@withContext processImageBytes(context, fileName, rawMime, rawBytes)
    }

    fun processImageBytes(
        context: Context,
        fileName: String,
        rawMime: String,
        rawBytes: ByteArray
    ): MessageAttachment {
        // Keep animated/small GIF or WebP/PNG directly if already compact, otherwise resize cleanly
        val decoded = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
        val (finalBytes, finalMime) = if (decoded != null && (decoded.width > MAX_EDGE_PX || decoded.height > MAX_EDGE_PX || rawBytes.size > 1_800_000)) {
            val scale = minOf(MAX_EDGE_PX.toFloat() / decoded.width, MAX_EDGE_PX.toFloat() / decoded.height, 1f)
            val targetW = (decoded.width * scale).toInt().coerceAtLeast(1)
            val targetH = (decoded.height * scale).toInt().coerceAtLeast(1)
            val scaled = if (scale < 1f) Bitmap.createScaledBitmap(decoded, targetW, targetH, true) else decoded
            val out = ByteArrayOutputStream()
            val format = when {
                rawMime.contains("png") -> Bitmap.CompressFormat.PNG
                rawMime.contains("webp") -> Bitmap.CompressFormat.WEBP_LOSSY
                else -> Bitmap.CompressFormat.JPEG
            }
            val mimeOut = when (format) {
                Bitmap.CompressFormat.PNG -> "image/png"
                Bitmap.CompressFormat.WEBP_LOSSY -> "image/webp"
                else -> "image/jpeg"
            }
            scaled.compress(format, 86, out)
            if (scaled !== decoded) scaled.recycle()
            decoded.recycle()
            out.toByteArray() to mimeOut
        } else {
            decoded?.recycle()
            val safeMime = when {
                rawMime.contains("png") -> "image/png"
                rawMime.contains("webp") -> "image/webp"
                rawMime.contains("gif") -> "image/gif"
                else -> "image/jpeg"
            }
            rawBytes to safeMime
        }

        val dir = File(context.filesDir, "homa_attachments").apply { mkdirs() }
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
        val file = File(dir, "${UUID.randomUUID()}_$safeName")
        file.writeBytes(finalBytes)

        val b64 = Base64.encodeToString(finalBytes, Base64.NO_WRAP)
        return MessageAttachment(
            name = fileName,
            mimeType = finalMime,
            sizeBytes = finalBytes.size.toLong(),
            kind = AttachmentKind.IMAGE,
            localFilePath = file.absolutePath,
            base64Data = b64
        )
    }
}
