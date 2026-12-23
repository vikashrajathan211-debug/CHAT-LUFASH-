package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.example.data.model.AttachmentItem
import com.example.data.model.AttachmentType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader

private const val TAG = "ImageUnderstandingMgr"

/**
 * Handles multimodal image decoding and document/PDF ingestion for Gemini models.
 * Enforces safe size bounds (< 20MB inline media) and validates supported file formats.
 */
open class ImageUnderstandingManager(
    private val appContext: Context,
    private val maxImageDimension: Int = 1280,
    private val maxPdfBytes: Int = 12 * 1024 * 1024,
    private val maxTextChars: Int = 24_000
) {
    private val supportedTextMimePrefixes = listOf(
        "text/",
        "application/json",
        "application/xml",
        "application/javascript",
        "application/x-javascript",
        "application/x-kotlin",
        "application/x-python",
        "application/x-sh",
        "application/csv"
    )

    private val supportedTextExtensions = setOf(
        "txt", "md", "kt", "kts", "java", "py", "js", "ts", "tsx", "jsx",
        "json", "xml", "yaml", "yml", "toml", "gradle", "properties",
        "csv", "sql", "html", "css", "c", "cpp", "h", "hpp", "rs", "go",
        "sh", "bat", "log", "ini"
    )

    open suspend fun prepareMediaPayload(attachments: List<AttachmentItem>): MediaPayload =
        withContext(Dispatchers.IO) {
            if (attachments.isEmpty()) return@withContext MediaPayload()

            val images = mutableListOf<DecodedImagePayload>()
            val documents = mutableListOf<DocumentPayload>()
            val textSnippets = mutableListOf<String>()
            val warnings = mutableListOf<String>()

            for (item in attachments) {
                try {
                    val uri = Uri.parse(item.uriString)
                    when (item.type) {
                        AttachmentType.IMAGE -> {
                            val bmp = decodeScaledBitmap(uri)
                            if (bmp != null) {
                                images.add(
                                    DecodedImagePayload(
                                        name = item.name,
                                        bitmap = bmp,
                                        mimeType = item.mimeType.ifBlank { "image/jpeg" }
                                    )
                                )
                            } else {
                                warnings.add("Could not decode image \"${item.name}\"")
                            }
                        }
                        AttachmentType.FILE -> {
                            val resolvedMime = resolveMimeType(item)
                            when {
                                resolvedMime == "application/pdf" || item.name.endsWith(".pdf", ignoreCase = true) -> {
                                    val bytes = readBoundedBytes(uri, maxPdfBytes)
                                    if (bytes != null) {
                                        documents.add(
                                            DocumentPayload(
                                                name = item.name,
                                                bytes = bytes,
                                                mimeType = "application/pdf"
                                            )
                                        )
                                    } else {
                                        throw AiBrainException(
                                            type = AiErrorType.UNSUPPORTED_FILE,
                                            message = "PDF \"${item.name}\" exceeds the 12 MB inline analysis limit or could not be read."
                                        )
                                    }
                                }
                                resolvedMime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" ||
                                    item.name.endsWith(".docx", ignoreCase = true) -> {
                                    val extracted = extractDocxText(uri, item.name)
                                    if (extracted != null) {
                                        textSnippets.add(extracted)
                                    } else {
                                        throw AiBrainException(
                                            type = AiErrorType.UNSUPPORTED_FILE,
                                            message = "Could not read DOCX file \"${item.name}\". Please ensure it is a valid, unencrypted Word document."
                                        )
                                    }
                                }
                                isSupportedTextFile(resolvedMime, item.name) -> {
                                    readTextSnippet(uri, item.name)?.let { textSnippets.add(it) }
                                }
                                else -> {
                                    throw AiBrainException(
                                        type = AiErrorType.UNSUPPORTED_FILE,
                                        message = "Unsupported file format for \"${item.name}\" ($resolvedMime). Supported: images, PDF, DOCX, and text/code documents."
                                    )
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: AiBrainException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to process attachment ${item.name}", e)
                    warnings.add("Failed to read \"${item.name}\"")
                }
            }

            MediaPayload(
                images = images,
                documents = documents,
                textSnippets = textSnippets,
                warnings = warnings
            )
        }

    fun isSupportedTextFile(mimeType: String, fileName: String): Boolean {
        val lowerMime = mimeType.lowercase()
        if (supportedTextMimePrefixes.any { lowerMime.startsWith(it) }) return true
        val ext = fileName.substringAfterLast('.', "").lowercase()
        return ext in supportedTextExtensions
    }

    private fun resolveMimeType(item: AttachmentItem): String {
        val raw = item.mimeType.trim()
        if (raw.isNotBlank() && raw != "*/*" && raw != "application/octet-stream") {
            return raw
        }
        val ext = item.name.substringAfterLast('.', "").lowercase()
        return when (ext) {
            "pdf" -> "application/pdf"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "jpg", "jpeg" -> "image/jpeg"
            "png" -> "image/png"
            "webp" -> "image/webp"
            "json" -> "application/json"
            "xml" -> "application/xml"
            "csv" -> "text/csv"
            else -> "text/plain"
        }
    }

    private fun extractDocxText(uri: Uri, name: String): String? {
        val resolver = appContext.contentResolver
        return try {
            resolver.openInputStream(uri)?.use { input ->
                java.util.zip.ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null) {
                        if (entry.name == "word/document.xml") {
                            val parser = android.util.Xml.newPullParser()
                            parser.setInput(zip, "UTF-8")
                            val builder = StringBuilder()
                            var eventType = parser.eventType
                            var insideTextTag = false
                            while (eventType != org.xmlpull.v1.XmlPullParser.END_DOCUMENT && builder.length < maxTextChars) {
                                when (eventType) {
                                    org.xmlpull.v1.XmlPullParser.START_TAG -> {
                                        val tagName = parser.name
                                        if (tagName == "t" || tagName == "w:t") {
                                            insideTextTag = true
                                        }
                                    }
                                    org.xmlpull.v1.XmlPullParser.TEXT -> {
                                        if (insideTextTag && !parser.text.isNullOrEmpty()) {
                                            builder.append(parser.text)
                                        }
                                    }
                                    org.xmlpull.v1.XmlPullParser.END_TAG -> {
                                        val tagName = parser.name
                                        if (tagName == "t" || tagName == "w:t") {
                                            insideTextTag = false
                                        } else if (tagName == "p" || tagName == "w:p") {
                                            if (builder.isNotEmpty() && !builder.endsWith("\n")) {
                                                builder.append('\n')
                                            }
                                        } else if (tagName == "tab" || tagName == "w:tab") {
                                            builder.append('\t')
                                        }
                                    }
                                }
                                eventType = parser.next()
                            }
                            val text = builder.toString().trim()
                            return if (text.isBlank()) {
                                "[Attached DOCX: $name (no readable text found)]"
                            } else {
                                val truncatedNote = if (text.length >= maxTextChars) "\n...[truncated at $maxTextChars chars]" else ""
                                "[Attached DOCX: $name]\n$text$truncatedNote"
                            }
                        }
                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                    null
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "DOCX extraction failed for $name", e)
            null
        }
    }

    private fun readBoundedBytes(uri: Uri, maxBytes: Int): ByteArray? {
        val resolver = appContext.contentResolver
        return resolver.openInputStream(uri)?.use { input ->
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    return null
                }
                out.write(buffer, 0, read)
            }
            if (total == 0) null else out.toByteArray()
        }
    }

    private fun decodeScaledBitmap(uri: Uri): Bitmap? {
        val resolver = appContext.contentResolver
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val origW = boundsOpts.outWidth
        val origH = boundsOpts.outHeight
        if (origW <= 0 || origH <= 0) return null

        var sampleSize = 1
        while (origW / sampleSize > maxImageDimension * 2 || origH / sampleSize > maxImageDimension * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val raw = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val maxSide = maxOf(raw.width, raw.height)
        if (maxSide <= maxImageDimension) return raw

        val scale = maxImageDimension.toFloat() / maxSide.toFloat()
        val targetW = (raw.width * scale).toInt().coerceAtLeast(1)
        val targetH = (raw.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(raw, targetW, targetH, true)
        if (scaled != raw) raw.recycle()
        return scaled
    }

    private fun readTextSnippet(uri: Uri, name: String): String? {
        val resolver = appContext.contentResolver
        return resolver.openInputStream(uri)?.use { input ->
            val reader = BufferedReader(InputStreamReader(input, Charsets.UTF_8))
            val builder = StringBuilder()
            var total = 0
            val buffer = CharArray(2048)
            while (total < maxTextChars) {
                val read = reader.read(buffer, 0, minOf(buffer.size, maxTextChars - total))
                if (read <= 0) break
                builder.append(buffer, 0, read)
                total += read
            }
            val text = builder.toString()
            if (text.isBlank()) {
                "[Attached file: $name (empty)]"
            } else {
                val truncatedNote = if (total >= maxTextChars) "\n...[truncated at $maxTextChars chars]" else ""
                "[Attached file: $name]\n```\n$text$truncatedNote\n```"
            }
        }
    }
}
