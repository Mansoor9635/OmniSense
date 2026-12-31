package com.omnisense.core.ml

import com.omnisense.core.domain.DownloadProgress
import com.omnisense.core.domain.ErrorCode
import com.omnisense.core.domain.ModelArtifact
import com.omnisense.core.domain.ModelDescriptor
import com.omnisense.core.domain.ModelLifecycleState
import com.omnisense.core.domain.UserFacingError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.ZipInputStream

/**
 * Hardened, resumable HTTPS model downloader & atomic installer.
 * - Strictly allowlists HTTPS hosts (no arbitrary URLs, no cleartext traffic).
 * - Supports HTTP Range (206 Partial Content) resume and clean 200 restart.
 * - Streams SHA-256 verification before atomic staging -> installed commit.
 * - Protects zip extraction against zip-slip and zip-bomb amplification.
 * - Pure JVM (no Android Context dependency) for full local-server unit testing.
 */
class ModelDownloadManager(
    private val modelsRoot: File,
    private val freeSpaceProvider: (File) -> Long = { it.usableSpace },
    private val allowLoopbackForTest: Boolean = false,
    private val maxRetries: Int = 3,
    private val connectTimeoutMs: Int = 15_000,
    private val readTimeoutMs: Int = 30_000,
    private val maxZipEntries: Int = 2_000,
    private val maxZipExtractedBytes: Long = 6L * 1024 * 1024 * 1024,
) {
    private val activePacks = ConcurrentHashMap.newKeySet<String>()
    private val pauseFlags = ConcurrentHashMap<String, Boolean>()
    private val cancelFlags = ConcurrentHashMap<String, Boolean>()

    data class InstallReceipt(
        val modelId: String,
        val version: String,
        val installDir: File,
        val totalInstalledBytes: Long,
        val primarySha256Hex: String,
    )

    sealed class DownloadOutcome {
        data class Installed(val receipt: InstallReceipt) : DownloadOutcome()
        data class Paused(val progress: DownloadProgress) : DownloadOutcome()
        data object Cancelled : DownloadOutcome()
        data class Failed(val state: ModelLifecycleState, val error: UserFacingError) : DownloadOutcome()
    }

    fun requestPause(modelId: String) {
        pauseFlags[modelId] = true
    }

    fun requestCancel(modelId: String) {
        cancelFlags[modelId] = true
    }

    fun installedDirectory(modelId: String, version: String): File? {
        val dir = File(modelsRoot, "installed/$modelId/$version")
        val marker = File(dir, ".verified")
        return if (dir.isDirectory && marker.isFile) dir else null
    }

    fun removeInstalled(modelId: String) {
        requestCancel(modelId)
        File(modelsRoot, "installed/$modelId").deleteRecursively()
        File(modelsRoot, "staging").listFiles { f -> f.name.startsWith("${modelId}_") }?.forEach { it.deleteRecursively() }
    }

    suspend fun downloadAndInstall(
        descriptor: ModelDescriptor,
        onState: (ModelLifecycleState, DownloadProgress) -> Unit,
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        if (!activePacks.add(descriptor.id)) {
            return@withContext DownloadOutcome.Failed(
                ModelLifecycleState.DownloadFailed,
                UserFacingError.fromCode(ErrorCode.UNKNOWN, "This download is already running."),
            )
        }
        pauseFlags.remove(descriptor.id)
        cancelFlags.remove(descriptor.id)

        val stagingDir = File(modelsRoot, "staging/${descriptor.id}_${descriptor.version}").apply { mkdirs() }
        val installedBase = File(modelsRoot, "installed/${descriptor.id}").apply { mkdirs() }
        val targetDir = File(installedBase, descriptor.version)
        val backupDir = File(installedBase, "${descriptor.version}.bak")

        try {
            // 1. Preflight storage check
            val free = freeSpaceProvider(modelsRoot)
            if (free < descriptor.requiredStorageBytes) {
                return@withContext DownloadOutcome.Failed(
                    ModelLifecycleState.InsufficientStorage,
                    UserFacingError.fromCode(ErrorCode.INSUFFICIENT_STORAGE),
                )
            }

            // 2. Download each artifact sequentially with resume support
            val totalExpected = descriptor.artifacts.sumOf { it.sizeBytes }
            var completedPrevBytes = 0L

            for (artifact in descriptor.artifacts) {
                val partFile = File(stagingDir, "${artifact.fileName}.part")
                val doneFile = File(stagingDir, artifact.fileName)
                if (doneFile.isFile && doneFile.length() == artifact.sizeBytes &&
                    sha256Hex(doneFile).equals(artifact.sha256Hex, ignoreCase = true)
                ) {
                    completedPrevBytes += artifact.sizeBytes
                    continue
                }

                val outcome = downloadSingleArtifactWithRetry(
                    modelId = descriptor.id,
                    artifact = artifact,
                    partFile = partFile,
                    completedPrevBytes = completedPrevBytes,
                    totalExpectedBytes = totalExpected,
                    onState = onState,
                )
                if (outcome != null) return@withContext outcome

                // 3. Verify streaming SHA-256 BEFORE unpacking or installing
                onState(
                    ModelLifecycleState.Verifying,
                    DownloadProgress(completedPrevBytes + artifact.sizeBytes, totalExpected, activeFileName = artifact.fileName),
                )
                if (partFile.length() != artifact.sizeBytes) {
                    partFile.delete()
                    return@withContext DownloadOutcome.Failed(
                        ModelLifecycleState.VerificationFailed,
                        UserFacingError.fromCode(ErrorCode.INTEGRITY_FAILED, "Downloaded size did not match expected size."),
                    )
                }
                val digest = sha256Hex(partFile)
                if (!digest.equals(artifact.sha256Hex, ignoreCase = true)) {
                    partFile.delete()
                    return@withContext DownloadOutcome.Failed(
                        ModelLifecycleState.VerificationFailed,
                        UserFacingError.fromCode(ErrorCode.INTEGRITY_FAILED),
                    )
                }
                if (doneFile.exists()) doneFile.delete()
                if (!partFile.renameTo(doneFile)) {
                    partFile.copyTo(doneFile, overwrite = true)
                    partFile.delete()
                }
                completedPrevBytes += artifact.sizeBytes
            }

            // 4. Atomic install (with safe zip extraction & rollback if previous version exists)
            onState(ModelLifecycleState.Installing, DownloadProgress(totalExpected, totalExpected))
            val unpackedDir = File(stagingDir, "unpacked").apply {
                if (exists()) deleteRecursively()
                mkdirs()
            }
            for (artifact in descriptor.artifacts) {
                val src = File(stagingDir, artifact.fileName)
                if (artifact.isArchiveZip) {
                    extractZipSafely(src, unpackedDir)
                    src.delete()
                } else {
                    val dest = File(unpackedDir, artifact.fileName)
                    if (!src.renameTo(dest)) {
                        src.copyTo(dest, overwrite = true)
                        src.delete()
                    }
                }
            }
            val primarySha = descriptor.artifacts.first().sha256Hex
            File(unpackedDir, ".verified").writeText("${descriptor.id}:${descriptor.version}:$primarySha")

            // Swap atomically with rollback safety
            if (backupDir.exists()) backupDir.deleteRecursively()
            val hadPrevious = targetDir.exists()
            if (hadPrevious) {
                if (!targetDir.renameTo(backupDir)) {
                    return@withContext DownloadOutcome.Failed(
                        ModelLifecycleState.InitializationFailed,
                        UserFacingError.fromCode(ErrorCode.MODEL_INIT_FAILED, "Couldn't replace previous version."),
                    )
                }
            }
            val installedOk = unpackedDir.renameTo(targetDir)
            if (!installedOk) {
                if (hadPrevious) backupDir.renameTo(targetDir)
                return@withContext DownloadOutcome.Failed(
                    ModelLifecycleState.InitializationFailed,
                    UserFacingError.fromCode(ErrorCode.MODEL_INIT_FAILED, "Couldn't finalize installation."),
                )
            }
            if (backupDir.exists()) backupDir.deleteRecursively()
            stagingDir.deleteRecursively()

            val totalBytes = targetDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
            onState(ModelLifecycleState.Ready, DownloadProgress(totalExpected, totalExpected))
            DownloadOutcome.Installed(
                InstallReceipt(descriptor.id, descriptor.version, targetDir, totalBytes, primarySha)
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: SecurityException) {
            DownloadOutcome.Failed(
                ModelLifecycleState.VerificationFailed,
                UserFacingError.fromCode(ErrorCode.INTEGRITY_FAILED, e.message),
            )
        } catch (e: Exception) {
            val isStorage = e.message?.contains("space", ignoreCase = true) == true
            DownloadOutcome.Failed(
                if (isStorage) ModelLifecycleState.InsufficientStorage else ModelLifecycleState.DownloadFailed,
                UserFacingError.fromCode(if (isStorage) ErrorCode.INSUFFICIENT_STORAGE else ErrorCode.DOWNLOAD_INTERRUPTED),
            )
        } finally {
            activePacks.remove(descriptor.id)
            pauseFlags.remove(descriptor.id)
            cancelFlags.remove(descriptor.id)
        }
    }

    private suspend fun downloadSingleArtifactWithRetry(
        modelId: String,
        artifact: ModelArtifact,
        partFile: File,
        completedPrevBytes: Long,
        totalExpectedBytes: Long,
        onState: (ModelLifecycleState, DownloadProgress) -> Unit,
    ): DownloadOutcome? {
        var attempt = 0
        while (true) {
            if (cancelFlags[modelId] == true) {
                partFile.delete()
                return DownloadOutcome.Cancelled
            }
            if (pauseFlags[modelId] == true) {
                val cur = completedPrevBytes + if (partFile.exists()) partFile.length() else 0L
                return DownloadOutcome.Paused(DownloadProgress(cur, totalExpectedBytes, activeFileName = artifact.fileName))
            }
            try {
                val pausedOrCancelled = streamArtifact(modelId, artifact, partFile, completedPrevBytes, totalExpectedBytes, onState)
                if (pausedOrCancelled != null) return pausedOrCancelled
                return null // success
            } catch (ce: CancellationException) {
                throw ce
            } catch (se: SecurityException) {
                partFile.delete()
                return DownloadOutcome.Failed(
                    ModelLifecycleState.VerificationFailed,
                    UserFacingError.fromCode(ErrorCode.INTEGRITY_FAILED, se.message),
                )
            } catch (e: Exception) {
                attempt++
                if (e.message == "HTTP_NON_RETRYABLE") {
                    return DownloadOutcome.Failed(
                        ModelLifecycleState.DownloadFailed,
                        UserFacingError.fromCode(ErrorCode.DOWNLOAD_INTERRUPTED, "The download source returned an unavailable response."),
                    )
                }
                if (attempt >= maxRetries) {
                    return DownloadOutcome.Failed(
                        ModelLifecycleState.DownloadFailed,
                        UserFacingError.fromCode(ErrorCode.DOWNLOAD_INTERRUPTED),
                    )
                }
                delay((500L * (1L shl attempt.coerceAtMost(4))))
            }
        }
    }

    private fun streamArtifact(
        modelId: String,
        artifact: ModelArtifact,
        partFile: File,
        completedPrevBytes: Long,
        totalExpectedBytes: Long,
        onState: (ModelLifecycleState, DownloadProgress) -> Unit,
    ): DownloadOutcome? {
        var existingBytes = if (partFile.exists()) partFile.length() else 0L
        if (existingBytes > artifact.sizeBytes) {
            partFile.delete()
            existingBytes = 0L
        }

        val conn = openValidatedConnection(artifact.url, existingBytes)
        try {
            val code = conn.responseCode
            val append = when (code) {
                HttpURLConnection.HTTP_PARTIAL -> existingBytes > 0L
                HttpURLConnection.HTTP_OK -> {
                    existingBytes = 0L
                    false
                }
                416 -> {
                    // Range not satisfiable: reset and retry cleanly once
                    partFile.delete()
                    error("Range reset required")
                }
                in 400..499 -> throw IllegalStateException("HTTP_NON_RETRYABLE")
                else -> error("HTTP $code")
            }

            var writtenThisFile = existingBytes
            val startTimeMs = System.currentTimeMillis()
            var bytesSinceStart = 0L
            var lastEmitMs = 0L
            val buf = ByteArray(64 * 1024)

            conn.inputStream.use { input: InputStream ->
                FileOutputStream(partFile, append).use { out ->
                    while (true) {
                        if (cancelFlags[modelId] == true) {
                            out.flush()
                            partFile.delete()
                            return DownloadOutcome.Cancelled
                        }
                        if (pauseFlags[modelId] == true) {
                            out.flush()
                            return DownloadOutcome.Paused(
                                DownloadProgress(completedPrevBytes + writtenThisFile, totalExpectedBytes, activeFileName = artifact.fileName)
                            )
                        }
                        val n = input.read(buf)
                        if (n <= 0) break
                        if (freeSpaceProvider(modelsRoot) < 16L * 1024 * 1024) {
                            error("Insufficient free space during download")
                        }
                        out.write(buf, 0, n)
                        writtenThisFile += n
                        bytesSinceStart += n

                        val now = System.currentTimeMillis()
                        if (now - lastEmitMs >= 180L || writtenThisFile == artifact.sizeBytes) {
                            lastEmitMs = now
                            val elapsedSec = ((now - startTimeMs) / 1000.0).coerceAtLeast(0.1)
                            val speed = (bytesSinceStart / elapsedSec).toLong()
                            val remBytes = (totalExpectedBytes - (completedPrevBytes + writtenThisFile)).coerceAtLeast(0L)
                            val eta = if (speed > 20_000L && remBytes > 0L) remBytes / speed else null
                            onState(
                                ModelLifecycleState.Downloading,
                                DownloadProgress(
                                    downloadedBytes = completedPrevBytes + writtenThisFile,
                                    totalBytes = totalExpectedBytes,
                                    speedBytesPerSec = speed,
                                    etaSeconds = eta,
                                    activeFileName = artifact.fileName,
                                ),
                            )
                        }
                    }
                    out.flush()
                }
            }
            return null
        } finally {
            conn.disconnect()
        }
    }

    private fun openValidatedConnection(rawUrl: String, rangeStart: Long): HttpURLConnection {
        var currentUrl = rawUrl
        repeat(6) {
            validateEndpoint(currentUrl)
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = connectTimeoutMs
                readTimeout = readTimeoutMs
                requestMethod = "GET"
                setRequestProperty("User-Agent", "OmniSense-Android/0.2")
                if (rangeStart > 0L) setRequestProperty("Range", "bytes=$rangeStart-")
            }
            val code = conn.responseCode
            if (code in listOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location") ?: error("Redirect missing Location")
                val resolved = URI(currentUrl).resolve(loc).toString()
                conn.disconnect()
                currentUrl = resolved
            } else {
                return conn
            }
        }
        error("Too many redirects")
    }

    private fun validateEndpoint(rawUrl: String) {
        val uri = URI(rawUrl)
        val scheme = uri.scheme?.lowercase().orEmpty()
        val host = uri.host?.lowercase().orEmpty()
        val isLoopback = allowLoopbackForTest && (host == "127.0.0.1" || host == "localhost")
        if (isLoopback && scheme == "http") return
        if (scheme != "https") throw SecurityException("Blocked non-HTTPS model URL")
        val allowed = ALLOWED_HOST_SUFFIXES.any { host == it || host.endsWith(".$it") }
        if (!allowed) throw SecurityException("Blocked untrusted model host: $host")
    }

    internal fun extractZipSafely(zipFile: File, targetDir: File) {
        val canonicalTarget = targetDir.canonicalPath + File.separator
        var entryCount = 0
        var totalBytes = 0L
        val buf = ByteArray(64 * 1024)
        ZipInputStream(zipFile.inputStream().buffered()).use { zis ->
            while (true) {
                val entry = zis.nextEntry ?: break
                entryCount++
                if (entryCount > maxZipEntries) throw SecurityException("Archive exceeded safe entry limit")
                val outFile = File(targetDir, entry.name)
                if (!outFile.canonicalPath.startsWith(canonicalTarget)) {
                    throw SecurityException("Blocked unsafe archive path entry")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { fos ->
                        while (true) {
                            val n = zis.read(buf)
                            if (n <= 0) break
                            totalBytes += n
                            if (totalBytes > maxZipExtractedBytes) {
                                throw SecurityException("Archive exceeded safe extracted size limit")
                            }
                            fos.write(buf, 0, n)
                        }
                    }
                }
                zis.closeEntry()
            }
        }
    }

    companion object {
        private val ALLOWED_HOST_SUFFIXES = setOf(
            "huggingface.co",
            "hf.co",
            "cdn-lfs.huggingface.co",
            "cdn-lfs-us-1.huggingface.co",
            "cdn-lfs-eu-1.huggingface.co",
            "xethub.hf.co",
        )

        fun sha256Hex(file: File): String {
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
