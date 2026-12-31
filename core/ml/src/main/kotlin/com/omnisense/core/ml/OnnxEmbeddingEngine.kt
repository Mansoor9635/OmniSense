package com.omnisense.core.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import android.util.Log
import com.omnisense.core.domain.QuantizedVectorMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline ONNX Runtime Android (1.32.0, MIT) engine.
 * - Vision: SigLIP 2-style 224x224 RGB [-1, 1] embedding via vision_model_uint8.onnx.
 * - Text: Real pure-Kotlin WordPiece tokenization (vocab.txt) + ONNX Runtime inference
 *   with masked mean pooling & L2 normalization (all-MiniLM-L6-v2).
 * Never fabricates embeddings.
 */
@Singleton
class OnnxEmbeddingEngine @Inject constructor() : SemanticEmbeddingEngine {

    @Volatile
    private var visionSession: OrtSession? = null

    @Volatile
    private var textSession: OrtSession? = null

    @Volatile
    private var wordPieceTokenizer: WordPieceTokenizer? = null

    @Volatile
    private var clipVisionSession: OrtSession? = null

    @Volatile
    private var clipTextSession: OrtSession? = null

    @Volatile
    private var clipTokenizer: ClipBpeTokenizer? = null

    @Volatile
    private var clipPackDir: String? = null

    @Volatile
    private var visionPackPath: String? = null

    @Volatile
    private var textPackPath: String? = null

    @Volatile
    private var textVocabPath: String? = null

    override val isAvailable: Boolean
        get() = isClipReady || visionPackPath != null || (textPackPath != null && textVocabPath != null)

    override val isClipReady: Boolean
        get() = clipPackDir != null

    override val activeClipPackId: String?
        get() = if (clipPackDir != null) CLIP_PACK_ID else null

    val isTextReady: Boolean
        get() = textPackPath != null && textVocabPath != null

    val isVisionReady: Boolean
        get() = visionPackPath != null || isClipReady

    override val unavailableReason: String
        get() = "Set up Photo Search by Description (147 MB) in Settings → AI models & storage to find photos by describing them."

    fun registerInstalledPack(packId: String, localPath: String, isVision: Boolean) {
        if (packId == CLIP_PACK_ID) {
            val dir = File(localPath)
            val ok = File(dir, "vision_model.onnx").isFile &&
                File(dir, "text_model.onnx").isFile &&
                File(dir, "vocab.json").isFile &&
                File(dir, "merges.txt").isFile
            if (ok && clipPackDir != dir.absolutePath) {
                clipPackDir = dir.absolutePath
                closeClipSessions()
                clipTokenizer = null
            }
            return
        }
        if (isVision) {
            if (visionPackPath != localPath) {
                visionPackPath = localPath
                closeVisionSession()
            }
        } else {
            val file = File(localPath)
            val modelFile = if (file.isDirectory) File(file, "model.onnx") else file
            val vocabFile = if (file.isDirectory) File(file, "vocab.txt") else File(file.parentFile, "vocab.txt")
            if (modelFile.isFile && (textPackPath != modelFile.absolutePath)) {
                textPackPath = modelFile.absolutePath
                closeTextSession()
            }
            if (vocabFile.isFile && textVocabPath != vocabFile.absolutePath) {
                textVocabPath = vocabFile.absolutePath
                wordPieceTokenizer = null
            }
        }
    }

    fun unregisterPack(packId: String) {
        when {
            packId == CLIP_PACK_ID -> {
                clipPackDir = null
                clipTokenizer = null
                closeClipSessions()
            }
            packId.contains("siglip") -> {
                visionPackPath = null
                closeVisionSession()
            }
            else -> {
                textPackPath = null
                textVocabPath = null
                wordPieceTokenizer = null
                closeTextSession()
            }
        }
    }

    fun releaseAll() {
        closeVisionSession()
        closeTextSession()
        closeClipSessions()
    }

    /** Validates that a candidate local file can be parsed cleanly by ONNX Runtime without crashing. */
    suspend fun validateOnnxFile(file: File): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val env = OrtEnvironment.getEnvironment()
            val opts = OrtSession.SessionOptions().apply {
                setIntraOpNumThreads(2)
            }
            val session = env.createSession(file.absolutePath, opts)
            val inputs = session.inputNames.joinToString(", ")
            session.close()
            opts.close()
            "Verified ONNX graph (inputs: $inputs)"
        }
    }

    /** Computes a real L2-normalized text embedding via WordPiece + ONNX masked mean pooling. */
    suspend fun embedText(text: String): FloatArray? = withContext(Dispatchers.Default) {
        val modelPath = textPackPath ?: return@withContext null
        val vocabPath = textVocabPath ?: return@withContext null
        if (text.isBlank()) return@withContext null
        runCatching {
            val env = OrtEnvironment.getEnvironment()
            val tok = wordPieceTokenizer ?: synchronized(this) {
                wordPieceTokenizer ?: WordPieceTokenizer.fromVocabFile(File(vocabPath), maxLength = 128)
                    .also { wordPieceTokenizer = it }
            }
            val session = textSession ?: synchronized(this) {
                textSession ?: run {
                    val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
                    env.createSession(modelPath, opts).also { textSession = it }
                }
            }
            val enc = tok.encode(text)
            val seqLen = enc.inputIds.size
            val shape = longArrayOf(1, seqLen.toLong())
            val inputs = mutableMapOf<String, OnnxTensor>()
            try {
                if ("input_ids" in session.inputNames) {
                    inputs["input_ids"] = OnnxTensor.createTensor(env, LongBuffer.wrap(enc.inputIds), shape)
                }
                if ("attention_mask" in session.inputNames) {
                    inputs["attention_mask"] = OnnxTensor.createTensor(env, LongBuffer.wrap(enc.attentionMask), shape)
                }
                if ("token_type_ids" in session.inputNames) {
                    inputs["token_type_ids"] = OnnxTensor.createTensor(env, LongBuffer.wrap(enc.tokenTypeIds), shape)
                }
                session.run(inputs).use { result ->
                    val raw = result.get(0)?.value ?: return@runCatching null
                    // last_hidden_state is typically float[1][seqLen][hiddenDim]
                    val pooled: FloatArray = when (raw) {
                        is Array<*> -> {
                            val firstBatch = raw.firstOrNull()
                            when (firstBatch) {
                                is Array<*> -> {
                                    // Mean-pool over unmasked tokens
                                    val firstVec = firstBatch.firstOrNull() as? FloatArray ?: return@runCatching null
                                    val dim = firstVec.size
                                    val sum = FloatArray(dim)
                                    var count = 0f
                                    for (t in firstBatch.indices) {
                                        if (t < enc.attentionMask.size && enc.attentionMask[t] == 1L) {
                                            val row = firstBatch[t] as? FloatArray ?: continue
                                            for (d in 0 until dim) sum[d] += row[d]
                                            count += 1f
                                        }
                                    }
                                    if (count > 0f) {
                                        for (d in 0 until dim) sum[d] /= count
                                    }
                                    sum
                                }
                                is FloatArray -> firstBatch
                                else -> return@runCatching null
                            }
                        }
                        is FloatArray -> raw
                        else -> return@runCatching null
                    }
                    QuantizedVectorMath.l2Normalize(pooled)
                }
            } finally {
                inputs.values.forEach { runCatching { it.close() } }
            }
        }.getOrNull()
    }

    /** Computes a real L2-normalized image embedding from an EXIF-upright bitmap using SigLIP 2-style 224x224 normalization. */
    suspend fun embedImage(uprightBitmap: Bitmap): FloatArray? = withContext(Dispatchers.Default) {
        val modelPath = visionPackPath ?: return@withContext null
        runCatching {
            val env = OrtEnvironment.getEnvironment()
            val session = visionSession ?: synchronized(this) {
                visionSession ?: run {
                    val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
                    env.createSession(modelPath, opts).also { visionSession = it }
                }
            }
            val scaled = Bitmap.createScaledBitmap(uprightBitmap, 224, 224, true)
            val pixels = IntArray(224 * 224)
            scaled.getPixels(pixels, 0, 224, 0, 0, 224, 224)
            if (scaled !== uprightBitmap) scaled.recycle()

            val chw = FloatBuffer.allocate(3 * 224 * 224)
            val channelSize = 224 * 224
            val arr = FloatArray(3 * channelSize)
            for (i in 0 until channelSize) {
                val p = pixels[i]
                arr[i] = (((p shr 16) and 0xFF) / 255f - 0.5f) / 0.5f
                arr[channelSize + i] = (((p shr 8) and 0xFF) / 255f - 0.5f) / 0.5f
                arr[2 * channelSize + i] = ((p and 0xFF) / 255f - 0.5f) / 0.5f
            }
            chw.put(arr)
            chw.rewind()

            val inputName = session.inputNames.firstOrNull() ?: return@runCatching null
            OnnxTensor.createTensor(env, chw, longArrayOf(1, 3, 224, 224)).use { tensor ->
                session.run(mapOf(inputName to tensor)).use { result ->
                    val rawOut = result.get(0)?.value
                    val vec: FloatArray? = when (rawOut) {
                        is Array<*> -> (rawOut.firstOrNull() as? FloatArray)
                        is FloatArray -> rawOut
                        else -> null
                    }
                    vec?.let { QuantizedVectorMath.l2Normalize(it) }
                }
            }
        }.getOrNull()
    }

    /**
     * Computes a real L2-normalized 512-dim CLIP ViT-B/32 text embedding for natural-language
     * photo retrieval (e.g., "dog on beach", "sunset mountains").
     */
    override suspend fun embedClipText(query: String): FloatArray? = withContext(Dispatchers.Default) {
        val dir = clipPackDir ?: return@withContext null
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext null
        runCatching {
            val t0 = System.currentTimeMillis()
            val env = OrtEnvironment.getEnvironment()
            val tok = clipTokenizer ?: synchronized(this) {
                clipTokenizer ?: ClipBpeTokenizer.fromFiles(
                    vocabJsonFile = File(dir, "vocab.json"),
                    mergesFile = File(dir, "merges.txt"),
                ).also { clipTokenizer = it }
            }
            val session = clipTextSession ?: synchronized(this) {
                clipTextSession ?: run {
                    val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
                    env.createSession(File(dir, "text_model.onnx").absolutePath, opts).also { clipTextSession = it }
                }
            }
            // Zero-shot photo retrieval prompt framing improves alignment with natural photo queries.
            val prompt = if (trimmed.startsWith("a photo of ", ignoreCase = true) || trimmed.startsWith("photo of ", ignoreCase = true)) {
                trimmed
            } else {
                "a photo of $trimmed"
            }
            val ids = tok.encode(prompt)
            val shape = longArrayOf(1, ids.size.toLong())
            OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { tensor ->
                session.run(mapOf("input_ids" to tensor)).use { result ->
                    val raw = result.get(0)?.value
                    val vec = when (raw) {
                        is Array<*> -> raw.firstOrNull() as? FloatArray
                        is FloatArray -> raw
                        else -> null
                    } ?: return@runCatching null
                    val norm = QuantizedVectorMath.l2Normalize(vec)
                    Log.i(TAG, "CLIP text embed finished in ${System.currentTimeMillis() - t0}ms (dim=${norm.size})")
                    norm
                }
            }
        }.onFailure {
            Log.e(TAG, "CLIP text embed failed: ${it::class.java.simpleName}: ${it.message}")
        }.getOrNull()
    }

    /**
     * Computes a real L2-normalized 512-dim CLIP ViT-B/32 image embedding from an EXIF-upright bitmap.
     * Matches OpenAI / Xenova preprocessor_config.json: center-crop -> 224x224 -> CLIP mean/std.
     */
    suspend fun embedClipImage(uprightBitmap: Bitmap): FloatArray? = withContext(Dispatchers.Default) {
        val dir = clipPackDir ?: return@withContext null
        runCatching {
            val env = OrtEnvironment.getEnvironment()
            val session = clipVisionSession ?: synchronized(this) {
                clipVisionSession ?: run {
                    val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
                    env.createSession(File(dir, "vision_model.onnx").absolutePath, opts).also { clipVisionSession = it }
                }
            }
            val side = minOf(uprightBitmap.width, uprightBitmap.height)
            val xOff = (uprightBitmap.width - side) / 2
            val yOff = (uprightBitmap.height - side) / 2
            val cropped = if (uprightBitmap.width == uprightBitmap.height) {
                uprightBitmap
            } else {
                Bitmap.createBitmap(uprightBitmap, xOff, yOff, side, side)
            }
            val scaled = if (cropped.width == 224 && cropped.height == 224) {
                cropped
            } else {
                Bitmap.createScaledBitmap(cropped, 224, 224, true)
            }
            val pixels = IntArray(224 * 224)
            scaled.getPixels(pixels, 0, 224, 0, 0, 224, 224)
            if (scaled !== cropped && scaled !== uprightBitmap) scaled.recycle()
            if (cropped !== uprightBitmap) cropped.recycle()

            val channelSize = 224 * 224
            val arr = FloatArray(3 * channelSize)
            for (i in 0 until channelSize) {
                val p = pixels[i]
                arr[i] = (((p shr 16) and 0xFF) / 255f - CLIP_MEAN_R) / CLIP_STD_R
                arr[channelSize + i] = (((p shr 8) and 0xFF) / 255f - CLIP_MEAN_G) / CLIP_STD_G
                arr[2 * channelSize + i] = ((p and 0xFF) / 255f - CLIP_MEAN_B) / CLIP_STD_B
            }
            val chw = FloatBuffer.wrap(arr)
            OnnxTensor.createTensor(env, chw, longArrayOf(1, 3, 224, 224)).use { tensor ->
                session.run(mapOf("pixel_values" to tensor)).use { result ->
                    val raw = result.get(0)?.value
                    val vec = when (raw) {
                        is Array<*> -> raw.firstOrNull() as? FloatArray
                        is FloatArray -> raw
                        else -> null
                    } ?: return@runCatching null
                    QuantizedVectorMath.l2Normalize(vec)
                }
            }
        }.onFailure {
            Log.e(TAG, "CLIP vision embed failed: ${it::class.java.simpleName}: ${it.message}")
        }.getOrNull()
    }

    private fun closeVisionSession() {
        runCatching { visionSession?.close() }
        visionSession = null
    }

    private fun closeTextSession() {
        runCatching { textSession?.close() }
        textSession = null
    }

    private fun closeClipSessions() {
        runCatching { clipVisionSession?.close() }
        clipVisionSession = null
        runCatching { clipTextSession?.close() }
        clipTextSession = null
    }

    companion object {
        const val CLIP_PACK_ID = "clip_vit_b32_uint8"
        private const val TAG = "OmniSenseClip"
        private const val CLIP_MEAN_R = 0.48145466f
        private const val CLIP_MEAN_G = 0.4578275f
        private const val CLIP_MEAN_B = 0.40821073f
        private const val CLIP_STD_R = 0.26862954f
        private const val CLIP_STD_G = 0.26130258f
        private const val CLIP_STD_B = 0.27577711f

        fun computeFileSha256Hex(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buf = ByteArray(64 * 1024)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
