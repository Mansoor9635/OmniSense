package com.omnisense.core.media

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.omnisense.core.domain.ArchiveEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.FileInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class RedactionBox(
    val normalizedLeft: Float,
    val normalizedTop: Float,
    val normalizedRight: Float,
    val normalizedBottom: Float,
    val blurMode: Boolean = false,
)

/**
 * Pure local image analysis & privacy utilities:
 * - dHash64_v1 perceptual hash (no ML model needed)
 * - Discrete Laplacian variance blur heuristic
 * - Full-file SHA-256 hash (used strictly for size-collision exact duplicate verification)
 * - Pixel-baked redaction export to a NEW MediaStore image (never overwrites original)
 * - Bounded ZIP entry tree listing with real uncompressed entry sizes
 */
object Phase2MediaTools {

    /**
     * Computes a 64-bit difference hash (dHash64_v1) on an upright Bitmap.
     * Scales to 9x8 grayscale and compares adjacent horizontal pixels.
     */
    fun computeDHash64Hex(bitmap: Bitmap): String {
        val scaled = Bitmap.createScaledBitmap(bitmap, 9, 8, true)
        var hash = 0UL
        var bit = 0
        for (y in 0 until 8) {
            for (x in 0 until 8) {
                val left = luminance(scaled.getPixel(x, y))
                val right = luminance(scaled.getPixel(x + 1, y))
                if (left > right) {
                    hash = hash or (1UL shl bit)
                }
                bit++
            }
        }
        if (scaled !== bitmap) scaled.recycle()
        return hash.toString(16).padStart(16, '0')
    }

    /**
     * Computes discrete Laplacian variance on a <= 256px grayscale bitmap.
     * Lower values indicate blurrier/softer images; not a photographic aesthetics score.
     */
    fun computeBlurScore(bitmap: Bitmap): Double {
        val maxSide = 256
        val w: Int
        val h: Int
        if (bitmap.width >= bitmap.height) {
            w = min(maxSide, bitmap.width).coerceAtLeast(3)
            h = max(3, (bitmap.height * (w.toFloat() / bitmap.width.coerceAtLeast(1))).toInt())
        } else {
            h = min(maxSide, bitmap.height).coerceAtLeast(3)
            w = max(3, (bitmap.width * (h.toFloat() / bitmap.height.coerceAtLeast(1))).toInt())
        }
        val scaled = Bitmap.createScaledBitmap(bitmap, w, h, true)
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        if (scaled !== bitmap) scaled.recycle()

        val gray = DoubleArray(pixels.size) { luminance(pixels[it]).toDouble() }
        var sum = 0.0
        var sumSq = 0.0
        var count = 0
        for (y in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val idx = y * w + x
                val lap = 4.0 * gray[idx] - gray[idx - 1] - gray[idx + 1] - gray[idx - w] - gray[idx + w]
                sum += lap
                sumSq += lap * lap
                count++
            }
        }
        if (count == 0) return 0.0
        val mean = sum / count
        return (sumSq / count) - (mean * mean)
    }

    suspend fun computeFullSha256(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                FileInputStream(pfd.fileDescriptor).use { fis ->
                    while (true) {
                        val n = fis.read(buf)
                        if (n <= 0) break
                        md.update(buf, 0, n)
                    }
                }
            } ?: return@runCatching null
            md.digest().joinToString("") { "%02x".format(it) }
        }.getOrNull()
    }

    suspend fun listZipTree(context: Context, uri: Uri, maxEntries: Int = 2_000): List<ArchiveEntry> =
        withContext(Dispatchers.IO) {
            val out = mutableListOf<ArchiveEntry>()
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { raw ->
                    ZipInputStream(BufferedInputStream(raw)).use { zis ->
                        while (out.size < maxEntries) {
                            val entry = zis.nextEntry ?: break
                            out += ArchiveEntry(
                                path = entry.name,
                                sizeBytes = entry.size.coerceAtLeast(0L),
                                isDirectory = entry.isDirectory,
                            )
                            zis.closeEntry()
                        }
                    }
                }
            }
            out.sortedWith(compareByDescending<ArchiveEntry> { it.isDirectory }.thenBy { it.path.lowercase() })
        }

    /**
     * Permanently bakes blackout or strong pixelation into a new copy of the bitmap and saves
     * it to MediaStore (Pictures/OmniSense Redacted). Original file is NEVER touched.
     */
    suspend fun exportRedactedCopy(
        context: Context,
        source: Bitmap,
        boxes: List<RedactionBox>,
        originalTitle: String,
    ): Uri? = withContext(Dispatchers.IO) {
        val copy = source.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(copy)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.BLACK }
        val w = copy.width.toFloat()
        val h = copy.height.toFloat()

        for (b in boxes) {
            val l = (min(b.normalizedLeft, b.normalizedRight) * w).coerceIn(0f, w)
            val t = (min(b.normalizedTop, b.normalizedBottom) * h).coerceIn(0f, h)
            val r = (max(b.normalizedLeft, b.normalizedRight) * w).coerceIn(l, w)
            val bt = (max(b.normalizedTop, b.normalizedBottom) * h).coerceIn(t, h)
            val rw = (r - l).toInt()
            val rh = (bt - t).toInt()
            if (rw <= 2 || rh <= 2) continue

            if (b.blurMode) {
                // Strong irreversible pixelation block-average (cannot be undone)
                val block = max(16, min(rw, rh) / 6)
                val region = Bitmap.createBitmap(copy, l.toInt(), t.toInt(), rw, rh)
                val downW = max(2, rw / block)
                val downH = max(2, rh / block)
                val tiny = Bitmap.createScaledBitmap(region, downW, downH, false)
                val pixelated = Bitmap.createScaledBitmap(tiny, rw, rh, false)
                canvas.drawBitmap(pixelated, l, t, null)
                region.recycle()
                tiny.recycle()
                pixelated.recycle()
            } else {
                canvas.drawRect(RectF(l, t, r, bt), paint)
            }
        }

        val stem = originalTitle.substringBeforeLast('.', originalTitle).replace(Regex("[^A-Za-z0-9_\\-]"), "_").take(40)
        val fileName = "${stem}_redacted_${System.currentTimeMillis() % 100_000}.png"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/OmniSense Redacted")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        if (uri == null) {
            copy.recycle()
            return@withContext null
        }
        val saved = runCatching {
            context.contentResolver.openOutputStream(uri)?.use { out ->
                copy.compress(Bitmap.CompressFormat.PNG, 100, out)
            } ?: false
        }.getOrDefault(false)
        copy.recycle()

        if (saved && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            context.contentResolver.update(
                uri,
                ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) },
                null,
                null,
            )
        } else if (!saved) {
            runCatching { context.contentResolver.delete(uri, null, null) }
            return@withContext null
        }
        uri
    }

    private fun luminance(color: Int): Int {
        val r = (color shr 16) and 0xFF
        val g = (color shr 8) and 0xFF
        val b = color and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b).toInt()
    }
}
