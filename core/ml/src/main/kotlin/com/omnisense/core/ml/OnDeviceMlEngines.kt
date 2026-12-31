package com.omnisense.core.ml

import android.graphics.Bitmap
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.omnisense.core.domain.NormalizedBox
import com.omnisense.core.domain.OcrBlock
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class OcrExtractionResult(
    val fullText: String,
    val blocks: List<OcrBlock>,
)

data class BarcodeExtractionResult(
    val payloads: List<String>,
)

/**
 * Offline semantic embedding engine backed by built-in SigLIP Base Patch16 (768-dim)
 * for text-to-image / image-to-image retrieval and BGE-small-en-v1.5 (384-dim) for
 * natural-language document/PDF/note/OCR search.
 */
interface SemanticEmbeddingEngine {
    val isAvailable: Boolean
    val isPhotoSearchReady: Boolean get() = false
    val isTextSearchReady: Boolean get() = false
    val photoPackId: String? get() = null
    val textPackId: String? get() = null
    val unavailableReason: String?
    suspend fun embedPhotoQuery(query: String): FloatArray? = null
    suspend fun embedDocumentQuery(query: String): FloatArray? = null
}

@Singleton
class UnavailableSemanticEngine @Inject constructor() : SemanticEmbeddingEngine {
    override val isAvailable: Boolean = false
    override val unavailableReason: String =
        "Built-in semantic engine is still preparing. Filename, OCR text, and PDF search work immediately."
}

@Singleton
class MlKitOcrAndBarcodeEngine @Inject constructor() {

    private val textRecognizer by lazy {
        TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    }

    private val barcodeScanner by lazy {
        BarcodeScanning.getClient()
    }

    /**
     * Expects an EXIF-upright Bitmap so returned normalized bounding boxes align directly
     * with upright displayed images after zooming, panning, or scaling.
     */
    suspend fun extractText(uprightBitmap: Bitmap, itemId: String): OcrExtractionResult {
        val w = uprightBitmap.width.toFloat().coerceAtLeast(1f)
        val h = uprightBitmap.height.toFloat().coerceAtLeast(1f)
        val input = InputImage.fromBitmap(uprightBitmap, 0)
        val result = textRecognizer.process(input).awaitResult()
        val blocks = mutableListOf<OcrBlock>()
        var idx = 0
        for (block in result.textBlocks) {
            for (line in block.lines) {
                val box = line.boundingBox ?: continue
                val text = line.text.trim()
                if (text.isEmpty()) continue
                blocks += OcrBlock(
                    blockId = "${itemId}_ocr_$idx",
                    text = text,
                    normalizedBox = NormalizedBox(
                        x = (box.left / w).coerceIn(0f, 1f),
                        y = (box.top / h).coerceIn(0f, 1f),
                        w = (box.width() / w).coerceIn(0f, 1f),
                        h = (box.height() / h).coerceIn(0f, 1f),
                    ),
                )
                idx++
            }
        }
        return OcrExtractionResult(fullText = result.text.trim(), blocks = blocks)
    }

    suspend fun extractBarcodes(uprightBitmap: Bitmap): BarcodeExtractionResult {
        val input = InputImage.fromBitmap(uprightBitmap, 0)
        val codes = barcodeScanner.process(input).awaitResult()
        val payloads = codes.mapNotNull { it.rawValue?.trim() }.filter { it.isNotEmpty() }.distinct()
        return BarcodeExtractionResult(payloads)
    }
}

private suspend fun <T> Task<T>.awaitResult(): T = suspendCancellableCoroutine { cont ->
    addOnSuccessListener { result ->
        if (cont.isActive) cont.resume(result)
    }
    addOnFailureListener { exc ->
        if (cont.isActive) cont.resumeWithException(exc)
    }
    addOnCanceledListener {
        cont.cancel()
    }
}
