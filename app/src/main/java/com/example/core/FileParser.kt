package com.example.core

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream

const val MAX_UPLOAD_SIZE_BYTES = 15L * 1024L * 1024L // 15 MB

data class ParsedAttachment(
    val fileName: String,
    val mimeType: String,
    val sizeBytes: Long,
    val bitmap: Bitmap? = null,
    val pdfBytes: ByteArray? = null,
    val extractedText: String? = null
)

object FileParser {
    private val ALLOWED_EXTENSIONS = setOf("pdf", "docx", "txt", "jpg", "jpeg", "png")

    fun parseFromUri(context: Context, uri: Uri): Result<ParsedAttachment> {
        return try {
            val resolver = context.contentResolver
            val meta = queryFileMeta(context, uri)
            val fileName = meta.first.ifBlank { "ملف_تعليمي" }
            val extension = fileName.substringAfterLast('.', "").lowercase()
            val detectedMime = resolver.getType(uri) ?: guessMimeFromExtension(extension)

            if (extension.isNotBlank() && extension !in ALLOWED_EXTENSIONS) {
                return Result.failure(
                    IllegalArgumentException("صيغة الملف غير مدعومة. الصيغ المسموحة: PDF, DOCX, TXT, JPG, PNG.")
                )
            }
            if (isExecutableOrUnsafe(detectedMime, extension)) {
                return Result.failure(
                    IllegalArgumentException("لا يُسمح برفع الملفات التنفيذية أو الضارة.")
                )
            }
            if (meta.second > MAX_UPLOAD_SIZE_BYTES) {
                return Result.failure(
                    IllegalArgumentException("حجم الملف أكبر من الحد المسموح به (15 ميجابايت).")
                )
            }

            val rawBytes = resolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                var total = 0L
                while (true) {
                    val read = input.read(buf)
                    if (read <= 0) break
                    total += read
                    if (total > MAX_UPLOAD_SIZE_BYTES) {
                        return Result.failure(
                            IllegalArgumentException("حجم الملف يتجاوز 15 ميجابايت.")
                        )
                    }
                    out.write(buf, 0, read)
                }
                out.toByteArray()
            } ?: return Result.failure(IllegalStateException("تعذر قراءة الملف المحدد."))

            val sizeBytes = rawBytes.size.toLong()
            when {
                detectedMime.startsWith("image/") || extension in setOf("jpg", "jpeg", "png") -> {
                    val bitmap = decodeScaledBitmap(rawBytes, 1280)
                        ?: return Result.failure(IllegalArgumentException("تعذر فك تشفير الصورة."))
                    Result.success(
                        ParsedAttachment(
                            fileName = fileName,
                            mimeType = if (detectedMime.startsWith("image/")) detectedMime else "image/jpeg",
                            sizeBytes = sizeBytes,
                            bitmap = bitmap
                        )
                    )
                }
                detectedMime == "application/pdf" || extension == "pdf" -> {
                    Result.success(
                        ParsedAttachment(
                            fileName = fileName,
                            mimeType = "application/pdf",
                            sizeBytes = sizeBytes,
                            pdfBytes = rawBytes
                        )
                    )
                }
                extension == "docx" ||
                    detectedMime == "application/vnd.openxmlformats-officedocument.wordprocessingml.document" -> {
                    val text = extractDocxText(rawBytes)
                    if (text.isBlank()) {
                        return Result.failure(IllegalArgumentException("لم يتم العثور على نص داخل ملف DOCX."))
                    }
                    Result.success(
                        ParsedAttachment(
                            fileName = fileName,
                            mimeType = "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
                            sizeBytes = sizeBytes,
                            extractedText = text.take(18000)
                        )
                    )
                }
                detectedMime.startsWith("text/") || extension == "txt" -> {
                    val text = rawBytes.toString(Charsets.UTF_8).trim()
                    Result.success(
                        ParsedAttachment(
                            fileName = fileName,
                            mimeType = "text/plain",
                            sizeBytes = sizeBytes,
                            extractedText = text.take(18000)
                        )
                    )
                }
                else -> Result.failure(
                    IllegalArgumentException("صيغة الملف غير مدعومة. اختر PDF أو DOCX أو TXT أو صورة.")
                )
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun formatSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes بايت"
            bytes < 1024 * 1024 -> "${String.format("%.1f", bytes / 1024.0)} ك.ب"
            else -> "${String.format("%.2f", bytes / (1024.0 * 1024.0))} م.ب"
        }
    }

    private fun queryFileMeta(context: Context, uri: Uri): Pair<String, Long> {
        var name = ""
        var size = 0L
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0) name = cursor.getString(nameIdx).orEmpty()
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
        return name to size
    }

    private fun guessMimeFromExtension(ext: String): String = when (ext) {
        "pdf" -> "application/pdf"
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "txt" -> "text/plain"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        else -> "application/octet-stream"
    }

    private fun isExecutableOrUnsafe(mime: String, ext: String): Boolean {
        val badExt = setOf("apk", "exe", "bat", "sh", "dex", "jar", "so", "msi", "js")
        return ext in badExt || mime.contains("executable") || mime.contains("android.package")
    }

    private fun decodeScaledBitmap(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (bounds.outWidth / sample > maxDim || bounds.outHeight / sample > maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun extractDocxText(bytes: ByteArray): String {
        val sb = StringBuilder()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (entry.name == "word/document.xml") {
                    val xml = zis.bufferedReader(Charsets.UTF_8).readText()
                    val normalized = xml
                        .replace(Regex("</w:p>"), "\n")
                        .replace(Regex("<[^>]+>"), " ")
                        .replace("&amp;", "&")
                        .replace("&lt;", "<")
                        .replace("&gt;", ">")
                        .replace(Regex("[ \\t]+"), " ")
                        .replace(Regex("\\n\\s+"), "\n")
                    sb.append(normalized.trim())
                    break
                }
                entry = zis.nextEntry
            }
        }
        return sb.toString()
    }
}
