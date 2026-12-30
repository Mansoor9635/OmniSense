package com.omnisense.core.ml

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.graphics.Bitmap
import com.omnisense.core.domain.QuantizedVectorMath
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.FloatBuffer
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline ONNX Runtime Android (1.32.0, MIT) engine.
 * Never downloads models silently and never fabricates embeddings.
 * Only activates after a user imports a valid, locally verified .onnx model file.
 */
@Singleton
class OnnxEmbeddingEngine @Inject constructor() : SemanticEmbeddingEngine {

    @Volatile
    private var visionSession: OrtSession? = null

    @Volatile
    private var visionPackPath: String? = null

    @Volatile
    private var textPackPath: String? = null

    override val isAvailable: Boolean
        get() = visionPackPath != null || textPackPath != null

    override val unavailableReason: String
        get() = "Install a local model pack (SigLIP 2 or e5-small) in Settings → Model packs to enable meaning search. Filename, OCR text, PDF, and exact/resized search work offline now."

    fun registerInstalledPack(packId: String, localPath: String, isVision: Boolean) {
        if (isVision) {
            visionPackPath = localPath
            closeVisionSession()
        } else {
            textPackPath = localPath
        }
    }

    fun unregisterPack(packId: String) {
        if (packId.contains("siglip")) {
            visionPackPath = null
            closeVisionSession()
        } else {
            textPackPath = null
        }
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
                // SigLIP normalization: mean=0.5, std=0.5 -> [-1, 1]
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

    private fun closeVisionSession() {
        runCatching { visionSession?.close() }
        visionSession = null
    }

    companion object {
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
