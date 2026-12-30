package com.omnisense.core.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import com.omnisense.core.domain.ContentFingerprint
import com.omnisense.core.domain.DocumentPageContent
import com.omnisense.core.domain.FingerprintAlgorithm
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

data class ExtractedDocumentResult(
    val pages: List<DocumentPageContent> = emptyList(),
    val fullText: String = "",
    val isPasswordProtected: Boolean = false,
    val isCorrupt: Boolean = false,
    val isTruncated: Boolean = false,
    val pageCount: Int = 0,
)

@Singleton
class DocumentTextExtractor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val pdfBoxInitialized = AtomicBoolean(false)

    private fun ensurePdfBox() {
        if (pdfBoxInitialized.compareAndSet(false, true)) {
            PDFBoxResourceLoader.init(context)
        }
    }

    suspend fun extractPdf(uri: Uri, maxPages: Int = 120): ExtractedDocumentResult = withContext(Dispatchers.IO) {
        ensurePdfBox()
        try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                PDDocument.load(stream).use { doc ->
                    if (doc.isEncrypted) {
                        return@withContext ExtractedDocumentResult(isPasswordProtected = true)
                    }
                    val totalPages = doc.numberOfPages
                    val cap = totalPages.coerceAtMost(maxPages)
                    val stripper = PDFTextStripper()
                    val pages = mutableListOf<DocumentPageContent>()
                    val combined = StringBuilder()
                    for (p in 1..cap) {
                        stripper.startPage = p
                        stripper.endPage = p
                        val text = stripper.getText(doc)?.trim().orEmpty()
                        if (text.isNotEmpty()) {
                            pages += DocumentPageContent(p, text.take(MAX_CHARS_PER_PAGE))
                            if (combined.length < MAX_TOTAL_TEXT_CHARS) {
                                combined.appendLine(text.take(MAX_CHARS_PER_PAGE))
                            }
                        }
                    }
                    ExtractedDocumentResult(
                        pages = pages,
                        fullText = combined.toString().trim().take(MAX_TOTAL_TEXT_CHARS),
                        isTruncated = totalPages > cap,
                        pageCount = totalPages,
                    )
                }
            } ?: ExtractedDocumentResult(isCorrupt = true)
        } catch (e: com.tom_roush.pdfbox.pdmodel.encryption.InvalidPasswordException) {
            ExtractedDocumentResult(isPasswordProtected = true)
        } catch (_: Throwable) {
            ExtractedDocumentResult(isCorrupt = true)
        }
    }

    suspend fun extractPlainText(uri: Uri, maxBytes: Int = MAX_TEXT_READ_BYTES): ExtractedDocumentResult =
        withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(uri)?.use { raw ->
                    val bis = BufferedInputStream(raw)
                    val buf = ByteArray(8192)
                    val out = ByteArrayOutputStream()
                    var total = 0
                    var truncated = false
                    while (true) {
                        val read = bis.read(buf)
                        if (read <= 0) break
                        val allowed = maxBytes - total
                        if (read > allowed) {
                            out.write(buf, 0, allowed)
                            truncated = true
                            break
                        }
                        out.write(buf, 0, read)
                        total += read
                    }
                    val text = out.toString(Charsets.UTF_8.name())
                    ExtractedDocumentResult(
                        fullText = text,
                        isTruncated = truncated,
                    )
                } ?: ExtractedDocumentResult(isCorrupt = true)
            } catch (_: Throwable) {
                ExtractedDocumentResult(isCorrupt = true)
            }
        }

    /**
     * Lightweight bounded OOXML extractor (DOCX/PPTX/XLSX) using built-in ZipInputStream + XmlPullParser.
     * Avoids multi-MB Apache POI dependency.
     */
    suspend fun extractOoxmlText(uri: Uri, extension: String): ExtractedDocumentResult = withContext(Dispatchers.IO) {
        val ext = extension.lowercase()
        val interestedPrefix = when (ext) {
            "docx" -> listOf("word/document.xml")
            "pptx" -> listOf("ppt/slides/slide")
            "xlsx" -> listOf("xl/sharedStrings.xml")
            else -> emptyList()
        }
        if (interestedPrefix.isEmpty()) return@withContext ExtractedDocumentResult()
        try {
            val combined = StringBuilder()
            val pages = mutableListOf<DocumentPageContent>()
            var pageIdx = 1
            var entriesSeen = 0
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(BufferedInputStream(input)).use { zis ->
                    while (entriesSeen < MAX_ARCHIVE_ENTRIES && combined.length < MAX_TOTAL_TEXT_CHARS) {
                        val entry = zis.nextEntry ?: break
                        entriesSeen++
                        val name = entry.name
                        if (!entry.isDirectory && interestedPrefix.any { name.startsWith(it) && name.endsWith(".xml") }) {
                            val text = parseXmlText(zis)
                            if (text.isNotBlank()) {
                                val capped = text.take(MAX_CHARS_PER_PAGE)
                                pages += DocumentPageContent(pageIdx++, capped)
                                combined.appendLine(capped)
                            }
                        }
                        zis.closeEntry()
                    }
                }
            }
            ExtractedDocumentResult(
                pages = pages,
                fullText = combined.toString().trim().take(MAX_TOTAL_TEXT_CHARS),
                pageCount = pages.size,
            )
        } catch (_: Throwable) {
            ExtractedDocumentResult(isCorrupt = true)
        }
    }

    /** Safe bounded ZIP entry name listing (never extracts archive payload to disk). */
    suspend fun listZipEntries(uri: Uri, maxEntries: Int = 2_000): List<String> = withContext(Dispatchers.IO) {
        val names = mutableListOf<String>()
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                ZipInputStream(BufferedInputStream(input)).use { zis ->
                    while (names.size < maxEntries) {
                        val entry = zis.nextEntry ?: break
                        if (!entry.isDirectory) names += entry.name
                        zis.closeEntry()
                    }
                }
            }
        }
        names
    }

    /**
     * Computes versioned partial head/tail SHA-256 fingerprint per cross-platform contract.
     * NEVER populate fullSha256Hex unless reading the entire stream explicitly.
     */
    suspend fun computeFingerprint(uri: Uri, sizeBytes: Long): ContentFingerprint = withContext(Dispatchers.IO) {
        val headBytes = 65_536
        val tailBytes = 65_536
        if (sizeBytes <= 0L) {
            return@withContext ContentFingerprint(fileSizeBytes = sizeBytes)
        }
        return@withContext runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            var fullRead = false
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { fis ->
                    val ch = fis.channel
                    val headLen = sizeBytes.coerceAtMost(headBytes.toLong()).toInt()
                    val headBuf = ByteArray(headLen)
                    val readHead = fis.read(headBuf)
                    if (readHead > 0) md.update(headBuf, 0, readHead)
                    if (sizeBytes <= headBytes + tailBytes) {
                        val rest = ByteArray((sizeBytes - readHead).coerceAtLeast(0).toInt())
                        if (rest.isNotEmpty()) {
                            val readRest = fis.read(rest)
                            if (readRest > 0) md.update(rest, 0, readRest)
                        }
                        fullRead = true
                    } else {
                        ch.position(sizeBytes - tailBytes)
                        val tailBuf = ByteArray(tailBytes)
                        val readTail = fis.read(tailBuf)
                        if (readTail > 0) md.update(tailBuf, 0, readTail)
                    }
                }
            }
            val hex = md.digest().joinToString("") { "%02x".format(it) }
            ContentFingerprint(
                algorithm = if (fullRead) FingerprintAlgorithm.SHA256_FULL_V1 else FingerprintAlgorithm.PARTIAL_HEAD_TAIL_SHA256_V1,
                fileSizeBytes = sizeBytes,
                headSampleBytes = headBytes,
                tailSampleBytes = tailBytes,
                digestHex = hex,
                fullSha256Hex = if (fullRead) hex else null,
            )
        }.getOrElse {
            ContentFingerprint(fileSizeBytes = sizeBytes)
        }
    }

    /** Loads a bounded, EXIF-upright bitmap suitable for OCR/QR processing without OOM. */
    suspend fun decodeUprightBitmap(uri: Uri, maxDimPx: Int = 1600): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null

            var sample = 1
            while ((bounds.outWidth / sample) > maxDimPx || (bounds.outHeight / sample) > maxDimPx) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return@runCatching null

            val rotation = readExifRotationDegrees(uri)
            if (rotation == 0) {
                decoded
            } else {
                val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
                val rotated = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                if (rotated !== decoded) decoded.recycle()
                rotated
            }
        }.getOrNull()
    }

    fun readExifRotationDegrees(uri: Uri): Int = runCatching {
        context.contentResolver.openInputStream(uri)?.use { stream ->
            val exif = ExifInterface(stream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90
                ExifInterface.ORIENTATION_ROTATE_180 -> 180
                ExifInterface.ORIENTATION_ROTATE_270 -> 270
                else -> 0
            }
        } ?: 0
    }.getOrDefault(0)

    private fun parseXmlText(input: InputStream): String {
        val sb = StringBuilder()
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        // Prevent blocking close when ZipInputStream is active
        parser.setInput(input, Charsets.UTF_8.name())
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT && sb.length < MAX_CHARS_PER_PAGE) {
            if (event == XmlPullParser.TEXT) {
                val t = parser.text
                if (!t.isNullOrBlank()) {
                    sb.append(t).append(' ')
                }
            } else if (event == XmlPullParser.END_TAG && (parser.name.endsWith(":p") || parser.name == "p" || parser.name.endsWith(":t") || parser.name == "si")) {
                sb.append('\n')
            }
            event = parser.next()
        }
        return sb.toString().trim()
    }

    companion object {
        const val MAX_TEXT_READ_BYTES = 512 * 1024 // 512 KB bounded preview/index cap
        const val MAX_CHARS_PER_PAGE = 8_000
        const val MAX_TOTAL_TEXT_CHARS = 120_000
        const val MAX_ARCHIVE_ENTRIES = 1_000
    }
}
