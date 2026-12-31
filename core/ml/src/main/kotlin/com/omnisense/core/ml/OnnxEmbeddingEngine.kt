package com.omnisense.core.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.omnisense.core.domain.CentralModelRegistry
import com.omnisense.core.domain.ModelDescriptor
import com.omnisense.core.domain.QuantizedVectorMath
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.nio.LongBuffer
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 100% built-in offline ONNX Runtime Android (1.32.0, MIT) engine.
 * Models live in APK assets (`noCompress`) and are extracted once into app-private
 * `filesDir/models/bundled_v1/` so ONNX Runtime memory-maps cleanly with zero downloads
 * and zero INTERNET permission.
 *
 * - Photo Search (`siglip_base_p16_224`, Apache-2.0):
 *     * Vision: center-crop 224x224, normalize [-1, 1], output `pooler_output` (768-dim)
 *     * Text: SentencePiece Unigram (`siglip_vocab.tsv`), pad with </s>(1) to 64, output `pooler_output` (768-dim)
 * - Smart Document Search (`bge_small_en_v15`, MIT):
 *     * WordPiece (`vocab.txt`), CLS pooling `last_hidden_state[0][0]` (384-dim)
 *     * Official retrieval prefix for queries: "Represent this sentence for searching relevant passages: "
 */
@Singleton
class OnnxEmbeddingEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : SemanticEmbeddingEngine {

    private val unpackMutex = Mutex()
    private val siglipSessionLock = Any()
    private val bgeSessionLock = Any()

    @Volatile
    private var siglipVisionSession: OrtSession? = null

    @Volatile
    private var siglipTextSession: OrtSession? = null

    @Volatile
    private var siglipTokenizer: SiglipUnigramTokenizer? = null

    @Volatile
    private var siglipDir: File? = null

    @Volatile
    private var bgeSession: OrtSession? = null

    @Volatile
    private var bgeTokenizer: WordPieceTokenizer? = null

    @Volatile
    private var bgeDir: File? = null

    @Volatile
    var lastInitError: String? = null
        private set

    override val isAvailable: Boolean
        get() = isPhotoSearchReady || isTextSearchReady

    override val isPhotoSearchReady: Boolean
        get() = siglipDir != null

    override val isTextSearchReady: Boolean
        get() = bgeDir != null

    override val photoPackId: String?
        get() = if (siglipDir != null) SIGLIP_PACK_ID else null

    override val textPackId: String?
        get() = if (bgeDir != null) BGE_PACK_ID else null

    override val unavailableReason: String?
        get() = if (isAvailable) null else "Preparing built-in offline AI engine…"

    /**
     * Thread-safe one-time extraction of bundled models from APK assets into app-private filesDir.
     * Skips already-extracted files verified by exact byte size + `.ready` marker.
     */
    suspend fun ensureBundledModelsReady(): Boolean = withContext(Dispatchers.IO) {
        if (isPhotoSearchReady && isTextSearchReady) return@withContext true
        unpackMutex.withLock {
            if (isPhotoSearchReady && isTextSearchReady) return@withLock true
            val t0 = System.currentTimeMillis()
            val root = File(context.filesDir, BUNDLED_ROOT_NAME).apply { mkdirs() }
            try {
                val sDir = extractDescriptor(root, CentralModelRegistry.SIGLIP_BASE_P16_224)
                val bDir = extractDescriptor(root, CentralModelRegistry.BGE_SMALL_EN_V15)
                siglipDir = sDir
                bgeDir = bDir
                lastInitError = null
                Log.i(TAG, "Built-in models ready in ${System.currentTimeMillis() - t0}ms")
                true
            } catch (t: Throwable) {
                lastInitError = "${t::class.java.simpleName}: ${t.message}"
                Log.e(TAG, "Failed preparing built-in models: $lastInitError", t)
                false
            }
        }
    }

    private fun extractDescriptor(root: File, desc: ModelDescriptor): File {
        val dir = File(root, "${desc.id}_${desc.version}").apply { mkdirs() }
        val marker = File(dir, ".ready")
        val allPresent = desc.artifacts.all { art ->
            val f = File(dir, art.fileName)
            f.isFile && f.length() == art.sizeBytes
        }
        if (marker.isFile && allPresent) return dir

        for (art in desc.artifacts) {
            val dest = File(dir, art.fileName)
            if (dest.isFile && dest.length() == art.sizeBytes) continue
            val tmp = File(dir, "${art.fileName}.tmp")
            context.assets.open(art.assetPath).use { input ->
                tmp.outputStream().buffered(128 * 1024).use { output ->
                    input.copyTo(output, bufferSize = 128 * 1024)
                }
            }
            check(tmp.length() == art.sizeBytes) {
                "Bundled asset ${art.fileName} size mismatch: expected ${art.sizeBytes}, got ${tmp.length()}"
            }
            if (dest.exists()) dest.delete()
            if (!tmp.renameTo(dest)) {
                tmp.copyTo(dest, overwrite = true)
                tmp.delete()
            }
        }
        marker.writeText("${desc.id}:${desc.version}")
        return dir
    }

    /**
     * Computes a real L2-normalized 768-dim SigLIP Base Patch16 embedding for a natural-language query.
     * Calibrated in Python onnxruntime: `pad_id=1 (</s>)`, fixed length 64, raw lowercase query
     * (matches both real photos AND screenshots/receipts/documents cleanly).
     */
    override suspend fun embedPhotoQuery(query: String): FloatArray? = withContext(Dispatchers.Default) {
        val dir = siglipDir ?: run {
            if (!ensureBundledModelsReady()) return@withContext null
            siglipDir ?: return@withContext null
        }
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext null
        runCatching {
            val t0 = System.currentTimeMillis()
            val env = OrtEnvironment.getEnvironment()
            val tok = siglipTokenizer ?: synchronized(siglipSessionLock) {
                siglipTokenizer ?: SiglipUnigramTokenizer.fromTsvFile(File(dir, "siglip_vocab.tsv"))
                    .also { siglipTokenizer = it }
            }
            val session = siglipTextSession ?: synchronized(siglipSessionLock) {
                siglipTextSession ?: run {
                    val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
                    env.createSession(File(dir, "text_model.onnx").absolutePath, opts).also { siglipTextSession = it }
                }
            }
            val ids = tok.encode(trimmed)
            val shape = longArrayOf(1, ids.size.toLong())
            OnnxTensor.createTensor(env, LongBuffer.wrap(ids), shape).use { tensor ->
                session.run(mapOf("input_ids" to tensor), setOf("pooler_output")).use { result ->
                    val raw = result.get("pooler_output").orElse(null)?.value ?: return@runCatching null
                    val vec = extractFirstRow(raw) ?: return@runCatching null
                    val norm = QuantizedVectorMath.l2Normalize(vec)
                    Log.i(TAG, "SigLIP text embed finished in ${System.currentTimeMillis() - t0}ms (dim=${norm.size})")
                    norm
                }
            }
        }.onFailure {
            Log.e(TAG, "SigLIP text embed failed: ${it::class.java.simpleName}: ${it.message}")
        }.getOrNull()
    }

    /**
     * Computes a real L2-normalized 768-dim SigLIP Base Patch16 image embedding from an EXIF-upright bitmap.
     * Matches preprocessor_config.json: center-crop -> 224x224 -> rescale [0,1] -> mean=0.5, std=0.5.
     */
    suspend fun embedPhotoImage(uprightBitmap: Bitmap): FloatArray? = withContext(Dispatchers.Default) {
        val dir = siglipDir ?: run {
            if (!ensureBundledModelsReady()) return@withContext null
            siglipDir ?: return@withContext null
        }
        runCatching {
            val env = OrtEnvironment.getEnvironment()
            val session = siglipVisionSession ?: synchronized(siglipSessionLock) {
                siglipVisionSession ?: run {
                    val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
                    env.createSession(File(dir, "vision_model.onnx").absolutePath, opts).also { siglipVisionSession = it }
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
                arr[i] = (((p shr 16) and 0xFF) / 127.5f) - 1.0f
                arr[channelSize + i] = (((p shr 8) and 0xFF) / 127.5f) - 1.0f
                arr[2 * channelSize + i] = ((p and 0xFF) / 127.5f) - 1.0f
            }
            OnnxTensor.createTensor(env, FloatBuffer.wrap(arr), longArrayOf(1, 3, 224, 224)).use { tensor ->
                session.run(mapOf("pixel_values" to tensor), setOf("pooler_output")).use { result ->
                    val raw = result.get("pooler_output").orElse(null)?.value ?: return@runCatching null
                    val vec = extractFirstRow(raw) ?: return@runCatching null
                    QuantizedVectorMath.l2Normalize(vec)
                }
            }
        }.onFailure {
            Log.e(TAG, "SigLIP vision embed failed: ${it::class.java.simpleName}: ${it.message}")
        }.getOrNull()
    }

    /** Computes a real L2-normalized 384-dim BGE-small-en-v1.5 query embedding (CLS pooling + official query prefix). */
    override suspend fun embedDocumentQuery(query: String): FloatArray? = embedBgeText(query, isQuery = true)

    /**
     * Computes a real L2-normalized 384-dim BGE-small-en-v1.5 embedding using official CLS pooling (`[0][0]`).
     * Pass `isQuery = true` for search queries and `false` for document/OCR/note indexing.
     */
    suspend fun embedBgeText(text: String, isQuery: Boolean): FloatArray? = withContext(Dispatchers.Default) {
        val dir = bgeDir ?: run {
            if (!ensureBundledModelsReady()) return@withContext null
            bgeDir ?: return@withContext null
        }
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return@withContext null
        val prepared = if (isQuery) BGE_QUERY_PREFIX + trimmed else trimmed.take(1_600)
        runCatching {
            val env = OrtEnvironment.getEnvironment()
            val tok = bgeTokenizer ?: synchronized(bgeSessionLock) {
                bgeTokenizer ?: WordPieceTokenizer.fromVocabFile(File(dir, "vocab.txt"), maxLength = 128)
                    .also { bgeTokenizer = it }
            }
            val session = bgeSession ?: synchronized(bgeSessionLock) {
                bgeSession ?: run {
                    val opts = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
                    env.createSession(File(dir, "model.onnx").absolutePath, opts).also { bgeSession = it }
                }
            }
            val enc = tok.encode(prepared)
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
                session.run(inputs, setOf("last_hidden_state")).use { result ->
                    val raw = result.get("last_hidden_state").orElse(null)?.value ?: return@runCatching null
                    // BGE official retrieval pooling: CLS token vector at index [0][0]
                    val cls = when (raw) {
                        is Array<*> -> {
                            val batch0 = raw.firstOrNull()
                            when (batch0) {
                                is Array<*> -> batch0.firstOrNull() as? FloatArray
                                is FloatArray -> batch0
                                else -> null
                            }
                        }
                        is FloatArray -> raw
                        else -> null
                    } ?: return@runCatching null
                    QuantizedVectorMath.l2Normalize(cls)
                }
            } finally {
                inputs.values.forEach { runCatching { it.close() } }
            }
        }.onFailure {
            Log.e(TAG, "BGE text embed failed: ${it::class.java.simpleName}: ${it.message}")
        }.getOrNull()
    }

    fun releaseAll() {
        runCatching { siglipVisionSession?.close() }
        siglipVisionSession = null
        runCatching { siglipTextSession?.close() }
        siglipTextSession = null
        runCatching { bgeSession?.close() }
        bgeSession = null
    }

    private fun extractFirstRow(raw: Any): FloatArray? = when (raw) {
        is Array<*> -> raw.firstOrNull() as? FloatArray
        is FloatArray -> raw
        else -> null
    }

    companion object {
        const val SIGLIP_PACK_ID = "siglip_base_p16_224"
        const val BGE_PACK_ID = "bge_small_en_v15"
        private const val BUNDLED_ROOT_NAME = "models/bundled_v1"
        private const val BGE_QUERY_PREFIX = "Represent this sentence for searching relevant passages: "
        private const val TAG = "OmniSenseAI"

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
