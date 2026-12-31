package com.omnisense.core.ml

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.util.Log
import com.google.mediapipe.framework.image.BitmapExtractor
import com.google.mediapipe.tasks.vision.imagegenerator.ImageGenerator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Real on-device Stable Diffusion 1.5 text-to-image engine backed by
 * MediaPipe tasks-vision-image-generator:0.10.26.1 (Apache 2.0, arm64-v8a only).
 *
 * Uses iterative execute(showResult = step == steps) for real step-by-step progress
 * and safe cancellation between denoising steps. Never fakes outputs.
 */
@Singleton
class MediaPipeImageGenEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val genDispatcher = Executors.newSingleThreadExecutor { r ->
        Thread(r, "omnisense-sd-gen").apply { isDaemon = true }
    }.asCoroutineDispatcher()

    @Volatile
    private var generator: ImageGenerator? = null

    @Volatile
    private var loadedModelDir: String? = null

    val isAbiSupported: Boolean
        get() = Build.SUPPORTED_ABIS.any { it == "arm64-v8a" }

    fun resolveBinsDirectory(installRoot: File): File? {
        if (!installRoot.isDirectory) return null
        // cuesetac/sd15-mediapipe.zip extracts sd15_bins/ containing bpe_simple_vocab_16e6.txt
        if (File(installRoot, "bpe_simple_vocab_16e6.txt").isFile) return installRoot
        val nested = File(installRoot, "sd15_bins")
        if (File(nested, "bpe_simple_vocab_16e6.txt").isFile) return nested
        return installRoot.walkTopDown().maxDepth(3)
            .firstOrNull { it.isFile && it.name == "bpe_simple_vocab_16e6.txt" }
            ?.parentFile
    }

    suspend fun generate(
        installRoot: File,
        prompt: String,
        steps: Int,
        seed: Int,
        onStage: (stage: String, progress: Float?) -> Unit,
    ): Result<Bitmap> = withContext(genDispatcher) {
        if (!isAbiSupported) {
            return@withContext Result.failure(UnsupportedOperationException("Image creation requires an arm64-v8a device."))
        }
        val binsDir = resolveBinsDirectory(installRoot)
            ?: return@withContext Result.failure(IllegalStateException("Image creation files are incomplete. Please reinstall the pack."))

        try {
            val fileCount = binsDir.listFiles()?.size ?: 0
            Log.i(TAG, "Starting generation: binsDir=${binsDir.name}, files=$fileCount, steps=$steps")
            onStage("Getting everything ready", null)
            val tLoad = System.currentTimeMillis()
            val gen = ensureLoaded(binsDir)
            Log.i(TAG, "ImageGenerator ready in ${System.currentTimeMillis() - tLoad}ms")
            currentCoroutineContext().ensureActive()

            onStage("Reading your prompt", null)
            val safeSteps = steps.coerceIn(4, 40)
            gen.setInputs(prompt, safeSteps, seed)

            var finalBitmap: Bitmap? = null
            for (step in 1..safeSteps) {
                currentCoroutineContext().ensureActive()
                val isLast = step == safeSteps
                val tStep = System.currentTimeMillis()
                onStage("Creating image · step $step of $safeSteps", step.toFloat() / safeSteps.toFloat())
                val res = gen.execute(isLast)
                Log.i(TAG, "Step $step/$safeSteps finished in ${System.currentTimeMillis() - tStep}ms")
                if (isLast && res != null) {
                    val raw = BitmapExtractor.extract(res.generatedImage())
                    finalBitmap = raw.copy(Bitmap.Config.ARGB_8888, false)
                }
            }

            val bmp = finalBitmap
                ?: return@withContext Result.failure(IllegalStateException("No image was produced."))
            if (bmp.width <= 0 || bmp.height <= 0 || looksBlankBlack(bmp)) {
                bmp.recycle()
                return@withContext Result.failure(IllegalStateException("Output validation failed (blank image)."))
            }
            Result.success(bmp)
        } catch (ce: CancellationException) {
            throw ce
        } catch (oom: OutOfMemoryError) {
            Log.e(TAG, "SD generation out of memory", oom)
            release()
            Result.failure(oom)
        } catch (t: Throwable) {
            Log.e(TAG, "SD generation failed: ${t::class.java.name}: ${t.message}", t)
            release()
            Result.failure(t)
        }
    }

    companion object {
        private const val TAG = "OmniSenseImageGen"
    }

    private fun ensureLoaded(binsDir: File): ImageGenerator {
        val current = generator
        if (current != null && loadedModelDir == binsDir.absolutePath) return current
        release()
        val opts = ImageGenerator.ImageGeneratorOptions.builder()
            .setImageGeneratorModelDirectory(binsDir.absolutePath)
            .setModelType(ImageGenerator.ImageGeneratorOptions.ModelType.SD_1)
            .build()
        return ImageGenerator.createFromOptions(context, opts).also {
            generator = it
            loadedModelDir = binsDir.absolutePath
        }
    }

    private fun looksBlankBlack(bmp: Bitmap): Boolean {
        val samples = intArrayOf(
            bmp.getPixel(bmp.width / 4, bmp.height / 4),
            bmp.getPixel(bmp.width / 2, bmp.height / 2),
            bmp.getPixel((bmp.width * 3) / 4, (bmp.height * 3) / 4),
        )
        return samples.all { p ->
            val r = (p shr 16) and 0xFF
            val g = (p shr 8) and 0xFF
            val b = p and 0xFF
            r < 3 && g < 3 && b < 3
        }
    }

    fun release() {
        runCatching { generator?.close() }
        generator = null
        loadedModelDir = null
    }
}
