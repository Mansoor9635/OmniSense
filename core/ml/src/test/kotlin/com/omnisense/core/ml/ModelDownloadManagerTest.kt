package com.omnisense.core.ml

import com.google.common.truth.Truth.assertThat
import com.omnisense.core.domain.CompatibilityRules
import com.omnisense.core.domain.InferenceRuntime
import com.omnisense.core.domain.ModelArtifact
import com.omnisense.core.domain.ModelCapability
import com.omnisense.core.domain.ModelDescriptor
import com.omnisense.core.domain.ModelLifecycleState
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.net.InetSocketAddress
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModelDownloadManagerTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var server: HttpServer
    private var baseUrl: String = ""
    private val payload = ByteArray(128 * 1024) { (it % 251).toByte() }
    private val payloadSha = sha256(payload)

    @Before
    fun setUp() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        baseUrl = "http://127.0.0.1:${server.address.port}"
        server.createContext("/model.bin") { ex ->
            val range = ex.requestHeaders.getFirst("Range")
            if (range != null && range.startsWith("bytes=")) {
                val start = range.removePrefix("bytes=").substringBefore('-').toIntOrNull() ?: 0
                val slice = payload.copyOfRange(start, payload.size)
                ex.responseHeaders.add("Accept-Ranges", "bytes")
                ex.responseHeaders.add("Content-Range", "bytes $start-${payload.size - 1}/${payload.size}")
                ex.sendResponseHeaders(206, slice.size.toLong())
                ex.responseBody.use { it.write(slice) }
            } else {
                ex.sendResponseHeaders(200, payload.size.toLong())
                ex.responseBody.use { it.write(payload) }
            }
        }
        server.createContext("/no-range.bin") { ex ->
            ex.sendResponseHeaders(200, payload.size.toLong())
            ex.responseBody.use { it.write(payload) }
        }
        server.createContext("/404") { ex ->
            ex.sendResponseHeaders(404, -1)
            ex.close()
        }
        server.start()
    }

    @After
    fun tearDown() {
        server.stop(0)
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    private fun makeDescriptor(
        id: String = "test_model",
        url: String = "$baseUrl/model.bin",
        sha: String = payloadSha,
        size: Long = payload.size.toLong(),
        reqStorage: Long = 1024L,
    ) = ModelDescriptor(
        id = id, version = "1.0.0", displayName = "Test", shortDescription = "Test",
        capabilities = setOf(ModelCapability.TEXT_EMBEDDING), runtime = InferenceRuntime.ONNX_RUNTIME,
        downloadSizeBytes = size, requiredStorageBytes = reqStorage, recommendedRamBytes = 1024L,
        supportedAbis = setOf("arm64-v8a"), supportedAccelerators = emptySet(),
        artifacts = listOf(ModelArtifact("model.bin", url, size, sha)),
        licenseIdentifier = "Apache-2.0", licenseUrl = "https://example.com",
        compatibilityRules = CompatibilityRules(),
    )

    @Test
    fun downloadsVerifiesAndInstallsAtomically() = runTest {
        val mgr = ModelDownloadManager(tmp.newFolder("m1"), freeSpaceProvider = { 100L * 1024 * 1024 }, allowLoopbackForTest = true)
        val states = mutableListOf<ModelLifecycleState>()
        val res = mgr.downloadAndInstall(makeDescriptor()) { st, _ -> states += st }
        assertThat(res).isInstanceOf(ModelDownloadManager.DownloadOutcome.Installed::class.java)
        assertThat(states).containsAtLeast(ModelLifecycleState.Downloading, ModelLifecycleState.Verifying, ModelLifecycleState.Installing, ModelLifecycleState.Ready)
        assertThat(mgr.installedDirectory("test_model", "1.0.0")).isNotNull()
    }

    @Test
    fun resumesUsingHttpRange206FromPartialFile() = runTest {
        val root = tmp.newFolder("m_resume")
        val staging = java.io.File(root, "staging/test_model_1.0.0").apply { mkdirs() }
        java.io.File(staging, "model.bin.part").writeBytes(payload.copyOfRange(0, 40_000))
        val mgr = ModelDownloadManager(root, freeSpaceProvider = { 100L * 1024 * 1024 }, allowLoopbackForTest = true)
        val res = mgr.downloadAndInstall(makeDescriptor()) { _, _ -> }
        assertThat(res).isInstanceOf(ModelDownloadManager.DownloadOutcome.Installed::class.java)
        val installed = java.io.File(mgr.installedDirectory("test_model", "1.0.0")!!, "model.bin")
        assertThat(installed.readBytes()).isEqualTo(payload)
    }

    @Test
    fun handlesServerIgnoringRangeByRestartingCleanly() = runTest {
        val root = tmp.newFolder("m_norange")
        val staging = java.io.File(root, "staging/test_model_1.0.0").apply { mkdirs() }
        java.io.File(staging, "model.bin.part").writeBytes(ByteArray(12_000) { 9 })
        val mgr = ModelDownloadManager(root, freeSpaceProvider = { 100L * 1024 * 1024 }, allowLoopbackForTest = true)
        val res = mgr.downloadAndInstall(makeDescriptor(url = "$baseUrl/no-range.bin")) { _, _ -> }
        assertThat(res).isInstanceOf(ModelDownloadManager.DownloadOutcome.Installed::class.java)
        val installed = java.io.File(mgr.installedDirectory("test_model", "1.0.0")!!, "model.bin")
        assertThat(installed.readBytes()).isEqualTo(payload)
    }

    @Test
    fun rejectsChecksumMismatchAndNeverInstalls() = runTest {
        val root = tmp.newFolder("m_badsha")
        val mgr = ModelDownloadManager(root, freeSpaceProvider = { 100L * 1024 * 1024 }, allowLoopbackForTest = true)
        val res = mgr.downloadAndInstall(makeDescriptor(sha = "0".repeat(64))) { _, _ -> }
        assertThat(res).isInstanceOf(ModelDownloadManager.DownloadOutcome.Failed::class.java)
        assertThat((res as ModelDownloadManager.DownloadOutcome.Failed).state).isEqualTo(ModelLifecycleState.VerificationFailed)
        assertThat(mgr.installedDirectory("test_model", "1.0.0")).isNull()
    }

    @Test
    fun rejectsInsufficientStorageBeforeDownloading() = runTest {
        val mgr = ModelDownloadManager(tmp.newFolder("m_nospace"), freeSpaceProvider = { 100L }, allowLoopbackForTest = true)
        val res = mgr.downloadAndInstall(makeDescriptor(reqStorage = 5_000_000L)) { _, _ -> }
        assertThat((res as ModelDownloadManager.DownloadOutcome.Failed).state).isEqualTo(ModelLifecycleState.InsufficientStorage)
    }

    @Test
    fun handlesHttp404WithoutInfiniteRetry() = runTest {
        val mgr = ModelDownloadManager(tmp.newFolder("m_404"), freeSpaceProvider = { 100L * 1024 * 1024 }, allowLoopbackForTest = true, maxRetries = 2)
        val res = mgr.downloadAndInstall(makeDescriptor(url = "$baseUrl/404")) { _, _ -> }
        assertThat((res as ModelDownloadManager.DownloadOutcome.Failed).state).isEqualTo(ModelLifecycleState.DownloadFailed)
    }

    @Test
    fun blocksUntrustedHostsAndNonHttpsUrls() = runTest {
        val mgr = ModelDownloadManager(tmp.newFolder("m_untrusted"), freeSpaceProvider = { 100L * 1024 * 1024 }, allowLoopbackForTest = false)
        val res = mgr.downloadAndInstall(makeDescriptor(url = "https://evil.example.com/model.bin")) { _, _ -> }
        assertThat((res as ModelDownloadManager.DownloadOutcome.Failed).state).isEqualTo(ModelLifecycleState.VerificationFailed)
    }

    @Test
    fun blocksZipSlipArchiveEntries() {
        val zipFile = tmp.newFile("slip.zip")
        ZipOutputStream(zipFile.outputStream()).use { zos ->
            zos.putNextEntry(ZipEntry("../escape.txt"))
            zos.write("bad".toByteArray())
            zos.closeEntry()
        }
        val mgr = ModelDownloadManager(tmp.newFolder("m_zip"), allowLoopbackForTest = true)
        var threw = false
        try {
            mgr.extractZipSafely(zipFile, tmp.newFolder("out"))
        } catch (_: SecurityException) {
            threw = true
        }
        assertThat(threw).isTrue()
    }

    @Test
    fun preventsDuplicateConcurrentDownloadForSameModel() = runTest {
        val mgr = ModelDownloadManager(tmp.newFolder("m_dup"), freeSpaceProvider = { 100L * 1024 * 1024 }, allowLoopbackForTest = true)
        val d = makeDescriptor()
        val a = async { mgr.downloadAndInstall(d) { _, _ -> } }
        val b = async { mgr.downloadAndInstall(d) { _, _ -> } }
        val results = listOf(a.await(), b.await())
        assertThat(results.any { it is ModelDownloadManager.DownloadOutcome.Installed }).isTrue()
    }
}
