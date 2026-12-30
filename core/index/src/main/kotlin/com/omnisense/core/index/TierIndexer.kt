package com.omnisense.core.index

import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.provider.Settings
import com.omnisense.core.common.SafeLogger
import com.omnisense.core.domain.AccessState
import com.omnisense.core.domain.ContentSource
import com.omnisense.core.domain.ContentSourceType
import com.omnisense.core.domain.DuplicateClassifier
import com.omnisense.core.domain.EntityHit
import com.omnisense.core.domain.EvidenceType
import com.omnisense.core.domain.IndexRunState
import com.omnisense.core.domain.IndexedItem
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.OcrBlock
import com.omnisense.core.domain.SkippedItem
import com.omnisense.core.media.DocumentTextExtractor
import com.omnisense.core.media.Phase2MediaTools
import com.omnisense.core.ml.MlKitOcrAndBarcodeEngine
import com.omnisense.core.parser.EntityDetector
import com.omnisense.core.permissions.PermissionChecker
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

data class IndexChunkRecord(
    val itemId: String,
    val sourceId: String,
    val evidenceType: EvidenceType,
    val evidenceLabel: String,
    val pageNumber: Int? = null,
    val lineNumber: Int? = null,
    val timestampMs: Long? = null,
    val title: String,
    val body: String,
    val ocrBlocks: List<OcrBlock> = emptyList(),
)

interface IndexPersistence {
    suspend fun getAllSources(): List<ContentSource>
    suspend fun upsertSource(source: ContentSource)
    suspend fun refreshSourceStats(sourceId: String, completedMs: Long)
    suspend fun upsertItems(items: List<IndexedItem>)
    suspend fun replaceChunksForItem(itemId: String, chunks: List<IndexChunkRecord>)
    suspend fun replaceEntitiesForItem(itemId: String, entities: List<EntityHit>)
    suspend fun updateItemTier(itemId: String, tier: Int, hasText: Boolean, hasBarcode: Boolean, hasSensitive: Boolean)
    suspend fun updateItemVisualMetrics(itemId: String, dHashHex: String, blurScore: Double, isBlurry: Boolean)
    suspend fun updateItemFullSha(itemId: String, fullShaHex: String)
    suspend fun getAllItemsSnapshot(): List<IndexedItem>
    suspend fun getItemsNeedingTier1(limit: Int): List<IndexedItem>
    suspend fun getItemById(itemId: String): IndexedItem?
    suspend fun recordSkipped(item: SkippedItem)
    suspend fun setIndexState(state: IndexRunState, tier: Int, stageLabel: String, pauseReason: String? = null, completedMs: Long? = null)
    suspend fun getExistingModifiedMap(sourceId: String): Map<String, Long>
}

@Singleton
class TierIndexer @Inject constructor(
    @ApplicationContext private val context: Context,
    private val permissions: PermissionChecker,
    private val extractor: DocumentTextExtractor,
    private val mlEngine: MlKitOcrAndBarcodeEngine,
) {
    @Volatile
    var isPaused: Boolean = false

    suspend fun runTier0(store: IndexPersistence) = withContext(Dispatchers.IO) {
        if (isPaused) return@withContext
        store.setIndexState(IndexRunState.INDEXING, tier = 0, stageLabel = "Indexing apps, settings & accessible media")
        val now = System.currentTimeMillis()
        val snap = permissions.snapshot()

        // Ensure core built-in source rows exist
        val existingById = store.getAllSources().associateBy { it.sourceId }
        fun ensureSource(id: String, type: ContentSourceType, name: String, access: AccessState, defaultEnabled: Boolean, handle: String? = null): ContentSource {
            val prev = existingById[id]
            val newlyGranted = prev != null && prev.accessState == AccessState.DENIED && access != AccessState.DENIED
            return ContentSource(
                sourceId = id,
                type = type,
                displayName = name,
                accessState = access,
                enabled = if (newlyGranted) true else (prev?.enabled ?: defaultEnabled),
                itemCount = prev?.itemCount ?: 0,
                lastCompletedEpochMs = prev?.lastCompletedEpochMs,
                excludedRelativePaths = prev?.excludedRelativePaths ?: emptyList(),
                localHandle = handle ?: prev?.localHandle,
            )
        }

        val appsSrc = ensureSource("src_apps", ContentSourceType.APPS, "Installed apps", AccessState.GRANTED, true)
        val settingsSrc = ensureSource("src_settings", ContentSourceType.SETTINGS, "Android settings", AccessState.GRANTED, true)
        val photosSrc = ensureSource("src_photos", ContentSourceType.PHOTOS, "Photos & screenshots", snap.photos, snap.photos != AccessState.DENIED)
        val videosSrc = ensureSource("src_videos", ContentSourceType.VIDEOS, "Videos", snap.videos, snap.videos != AccessState.DENIED)
        val audioSrc = ensureSource("src_audio", ContentSourceType.AUDIO, "Audio recordings", snap.audio, snap.audio != AccessState.DENIED)

        listOf(appsSrc, settingsSrc, photosSrc, videosSrc, audioSrc).forEach { store.upsertSource(it) }

        if (appsSrc.enabled) {
            currentCoroutineContext().ensureActive()
            val apps = indexInstalledApps(appsSrc.sourceId, now)
            store.upsertItems(apps)
            store.refreshSourceStats(appsSrc.sourceId, now)
        }

        if (settingsSrc.enabled) {
            currentCoroutineContext().ensureActive()
            val settings = indexSettingsShortcuts(settingsSrc.sourceId, now)
            store.upsertItems(settings)
            store.refreshSourceStats(settingsSrc.sourceId, now)
        }

        if (photosSrc.enabled && snap.photos != AccessState.DENIED) {
            currentCoroutineContext().ensureActive()
            val items = indexMediaStoreImages(photosSrc.sourceId, now)
            if (items.isNotEmpty()) store.upsertItems(items)
            store.refreshSourceStats(photosSrc.sourceId, now)
        }

        if (videosSrc.enabled && snap.videos != AccessState.DENIED) {
            currentCoroutineContext().ensureActive()
            val items = indexMediaStoreVideos(videosSrc.sourceId, now)
            if (items.isNotEmpty()) store.upsertItems(items)
            store.refreshSourceStats(videosSrc.sourceId, now)
        }

        if (audioSrc.enabled && snap.audio != AccessState.DENIED) {
            currentCoroutineContext().ensureActive()
            val items = indexMediaStoreAudio(audioSrc.sourceId, now)
            if (items.isNotEmpty()) store.upsertItems(items)
            store.refreshSourceStats(audioSrc.sourceId, now)
        }

        // Index user-picked SAF folders (shallow bounded Tier 0 listing)
        val safSources = store.getAllSources().filter {
            it.type == ContentSourceType.DOCUMENT_FOLDER && it.enabled && !it.localHandle.isNullOrBlank()
        }
        for (src in safSources) {
            currentCoroutineContext().ensureActive()
            val treeUri = Uri.parse(src.localHandle)
            val existingMod = store.getExistingModifiedMap(src.sourceId)
            val found = crawlSafFolder(src.sourceId, treeUri, src.displayName, existingMod, now)
            if (found.isNotEmpty()) {
                found.chunked(200).forEach { store.upsertItems(it) }
            }
            store.refreshSourceStats(src.sourceId, now)
        }

        store.setIndexState(IndexRunState.IDLE, tier = 0, stageLabel = "Instant search ready", completedMs = System.currentTimeMillis())
        SafeLogger.info("TierIndexer", "Tier 0 completed")
    }

    suspend fun runTier1(store: IndexPersistence, batchLimit: Int = 60) = withContext(Dispatchers.IO) {
        if (isPaused) {
            store.setIndexState(IndexRunState.PAUSED, tier = 1, stageLabel = "Deep search paused", pauseReason = "Paused by user")
            return@withContext
        }
        val candidates = store.getItemsNeedingTier1(batchLimit)
        if (candidates.isEmpty()) {
            store.setIndexState(IndexRunState.IDLE, tier = 1, stageLabel = "Up to date", completedMs = System.currentTimeMillis())
            return@withContext
        }

        store.setIndexState(IndexRunState.INDEXING, tier = 1, stageLabel = "Reading recent documents & screenshots")
        for (item in candidates) {
            currentCoroutineContext().ensureActive()
            if (isPaused) {
                store.setIndexState(IndexRunState.PAUSED, tier = 1, stageLabel = "Paused", pauseReason = "Paused by user")
                return@withContext
            }
            val uriStr = item.localUri ?: continue
            val uri = Uri.parse(uriStr)
            try {
                when (item.kind) {
                    ItemKind.PDF -> processPdf(store, item, uri)
                    ItemKind.TEXT, ItemKind.CODE -> processPlainText(store, item, uri)
                    ItemKind.OFFICE_DOC -> processOoxml(store, item, uri)
                    ItemKind.ARCHIVE -> processArchive(store, item, uri)
                    ItemKind.SCREENSHOT, ItemKind.IMAGE -> processImageOcrAndQr(store, item, uri)
                    else -> store.updateItemTier(item.itemId, tier = 1, hasText = false, hasBarcode = false, hasSensitive = false)
                }
            } catch (t: Throwable) {
                SafeLogger.warn("TierIndexer", "Item skipped", t.javaClass.simpleName)
                store.recordSkipped(
                    SkippedItem(
                        itemKey = item.itemId,
                        displayName = item.title,
                        sourceId = item.sourceId,
                        reason = t.message?.take(120) ?: "Couldn’t read this file",
                        retryCount = 1,
                        lastAttemptEpochMs = System.currentTimeMillis(),
                    )
                )
                store.updateItemTier(item.itemId, tier = 1, hasText = false, hasBarcode = false, hasSensitive = false)
            }
        }
        store.setIndexState(IndexRunState.IDLE, tier = 1, stageLabel = "Recent content indexed", completedMs = System.currentTimeMillis())
    }

    private suspend fun processPdf(store: IndexPersistence, item: IndexedItem, uri: Uri) {
        val extracted = extractor.extractPdf(uri)
        if (extracted.isPasswordProtected) {
            store.recordSkipped(
                SkippedItem(item.itemId, item.title, item.sourceId, "Password-protected PDF (not indexed)", 1, System.currentTimeMillis())
            )
            store.updateItemTier(item.itemId, tier = 1, hasText = false, hasBarcode = false, hasSensitive = false)
            return
        }
        if (extracted.isCorrupt) {
            store.recordSkipped(
                SkippedItem(item.itemId, item.title, item.sourceId, "File appears damaged or unreadable", 1, System.currentTimeMillis())
            )
            store.updateItemTier(item.itemId, tier = 1, hasText = false, hasBarcode = false, hasSensitive = false)
            return
        }
        val chunks = extracted.pages.map { page ->
            IndexChunkRecord(
                itemId = item.itemId,
                sourceId = item.sourceId,
                evidenceType = EvidenceType.PDF_PAGE,
                evidenceLabel = "PDF · Page ${page.pageNumber}",
                pageNumber = page.pageNumber,
                title = item.title,
                body = page.text,
            )
        }
        store.replaceChunksForItem(item.itemId, chunks)
        val entities = EntityDetector.detect(item.itemId, extracted.fullText, "PDF")
        store.replaceEntitiesForItem(item.itemId, entities)
        store.updateItemTier(item.itemId, tier = 1, hasText = chunks.isNotEmpty(), hasBarcode = false, hasSensitive = entities.any { it.isSensitive })
    }

    private suspend fun processPlainText(store: IndexPersistence, item: IndexedItem, uri: Uri) {
        val extracted = extractor.extractPlainText(uri)
        if (extracted.isCorrupt || extracted.fullText.isBlank()) {
            store.updateItemTier(item.itemId, tier = 1, hasText = false, hasBarcode = false, hasSensitive = false)
            return
        }
        val lines = extracted.fullText.lines()
        val chunks = mutableListOf<IndexChunkRecord>()
        val windowSize = 40
        var start = 0
        while (start < lines.size && chunks.size < 80) {
            val end = (start + windowSize).coerceAtMost(lines.size)
            val slice = lines.subList(start, end).joinToString("\n").trim()
            if (slice.isNotEmpty()) {
                val firstLine = start + 1
                val evType = if (item.kind == ItemKind.CODE) EvidenceType.CODE_LINE else EvidenceType.DOC_SECTION
                val label = if (item.kind == ItemKind.CODE) "Code · Line $firstLine" else "Lines $firstLine–$end"
                chunks += IndexChunkRecord(
                    itemId = item.itemId,
                    sourceId = item.sourceId,
                    evidenceType = evType,
                    evidenceLabel = label,
                    lineNumber = firstLine,
                    title = item.title,
                    body = slice,
                )
            }
            start = end
        }
        store.replaceChunksForItem(item.itemId, chunks)
        val entities = EntityDetector.detect(item.itemId, extracted.fullText, item.kind.name)
        store.replaceEntitiesForItem(item.itemId, entities)
        store.updateItemTier(item.itemId, tier = 1, hasText = chunks.isNotEmpty(), hasBarcode = false, hasSensitive = entities.any { it.isSensitive })
    }

    private suspend fun processOoxml(store: IndexPersistence, item: IndexedItem, uri: Uri) {
        val extracted = extractor.extractOoxmlText(uri, item.extension.orEmpty())
        val chunks = extracted.pages.map { page ->
            IndexChunkRecord(
                itemId = item.itemId,
                sourceId = item.sourceId,
                evidenceType = EvidenceType.DOC_SECTION,
                evidenceLabel = "Section ${page.pageNumber}",
                pageNumber = page.pageNumber,
                title = item.title,
                body = page.text,
            )
        }
        store.replaceChunksForItem(item.itemId, chunks)
        val entities = EntityDetector.detect(item.itemId, extracted.fullText, "Document")
        store.replaceEntitiesForItem(item.itemId, entities)
        store.updateItemTier(item.itemId, tier = 1, hasText = chunks.isNotEmpty(), hasBarcode = false, hasSensitive = entities.any { it.isSensitive })
    }

    private suspend fun processArchive(store: IndexPersistence, item: IndexedItem, uri: Uri) {
        if (item.extension?.lowercase() != "zip") {
            store.updateItemTier(item.itemId, tier = 1, hasText = false, hasBarcode = false, hasSensitive = false)
            return
        }
        val entries = extractor.listZipEntries(uri)
        if (entries.isEmpty()) {
            store.updateItemTier(item.itemId, tier = 1, hasText = false, hasBarcode = false, hasSensitive = false)
            return
        }
        val chunk = IndexChunkRecord(
            itemId = item.itemId,
            sourceId = item.sourceId,
            evidenceType = EvidenceType.ARCHIVE_ENTRY,
            evidenceLabel = "Inside ZIP",
            title = item.title,
            body = entries.joinToString("\n").take(16_000),
        )
        store.replaceChunksForItem(item.itemId, listOf(chunk))
        store.updateItemTier(item.itemId, tier = 1, hasText = true, hasBarcode = false, hasSensitive = false)
    }

    private suspend fun processImageOcrAndQr(store: IndexPersistence, item: IndexedItem, uri: Uri) {
        val bitmap = extractor.decodeUprightBitmap(uri, maxDimPx = 1400)
        if (bitmap == null) {
            store.updateItemTier(item.itemId, tier = 1, hasText = false, hasBarcode = false, hasSensitive = false)
            return
        }
        try {
            val ocr = mlEngine.extractText(bitmap, item.itemId)
            val qr = mlEngine.extractBarcodes(bitmap)
            val chunks = mutableListOf<IndexChunkRecord>()
            if (ocr.fullText.isNotBlank()) {
                val isShot = item.kind == ItemKind.SCREENSHOT
                chunks += IndexChunkRecord(
                    itemId = item.itemId,
                    sourceId = item.sourceId,
                    evidenceType = if (isShot) EvidenceType.SCREENSHOT_TEXT else EvidenceType.OCR_TEXT,
                    evidenceLabel = if (isShot) "Text in screenshot" else "Text in image",
                    title = item.title,
                    body = ocr.fullText.take(12_000),
                    ocrBlocks = ocr.blocks,
                )
            }
            if (qr.payloads.isNotEmpty()) {
                chunks += IndexChunkRecord(
                    itemId = item.itemId,
                    sourceId = item.sourceId,
                    evidenceType = EvidenceType.QR_PAYLOAD,
                    evidenceLabel = "QR payload",
                    title = item.title,
                    body = qr.payloads.joinToString("\n"),
                )
            }
            store.replaceChunksForItem(item.itemId, chunks)
            val locLabel = if (item.kind == ItemKind.SCREENSHOT) "Screenshot" else "Image"
            val entities = EntityDetector.detect(item.itemId, ocr.fullText, locLabel)
            store.replaceEntitiesForItem(item.itemId, entities)
            val dHash = Phase2MediaTools.computeDHash64Hex(bitmap)
            val blur = Phase2MediaTools.computeBlurScore(bitmap)
            store.updateItemVisualMetrics(
                itemId = item.itemId,
                dHashHex = dHash,
                blurScore = blur,
                isBlurry = blur < DuplicateClassifier.BLUR_LAPLACIAN_THRESHOLD,
            )
            store.updateItemTier(
                itemId = item.itemId,
                tier = 2,
                hasText = ocr.fullText.isNotBlank(),
                hasBarcode = qr.payloads.isNotEmpty(),
                hasSensitive = entities.any { it.isSensitive },
            )
        } finally {
            bitmap.recycle()
        }
    }

    /**
     * Tier 2 duplicate verification:
     * - Computes dHash64 + Laplacian blur score on any image missing a perceptual hash.
     * - Computes full SHA-256 ONLY for sizeBytes > 0 collision groups (zero wasted hashing).
     */
    suspend fun runTier2VisualAndExactHashes(store: IndexPersistence) = withContext(Dispatchers.IO) {
        if (isPaused) return@withContext
        store.setIndexState(IndexRunState.INDEXING, tier = 2, stageLabel = "Checking duplicates & image sharpness")
        val all = store.getAllItemsSnapshot()

        val imagesMissingHash = all.filter {
            (it.kind == ItemKind.IMAGE || it.kind == ItemKind.SCREENSHOT) &&
                it.fingerprint.perceptualHashHex.isNullOrBlank() &&
                !it.localUri.isNullOrBlank()
        }
        for (img in imagesMissingHash) {
            currentCoroutineContext().ensureActive()
            if (isPaused) return@withContext
            val bmp = extractor.decodeUprightBitmap(Uri.parse(img.localUri!!), maxDimPx = 512) ?: continue
            try {
                val dHash = Phase2MediaTools.computeDHash64Hex(bmp)
                val blur = Phase2MediaTools.computeBlurScore(bmp)
                store.updateItemVisualMetrics(
                    itemId = img.itemId,
                    dHashHex = dHash,
                    blurScore = blur,
                    isBlurry = blur < DuplicateClassifier.BLUR_LAPLACIAN_THRESHOLD,
                )
            } finally {
                bmp.recycle()
            }
        }

        // Exact duplicates: hash ONLY items sharing identical sizeBytes > 0
        val sizeCollisionBuckets = all
            .filter { it.sizeBytes > 0L && !it.localUri.isNullOrBlank() && it.kind != ItemKind.APP && it.kind != ItemKind.SETTING }
            .groupBy { it.sizeBytes }
            .filter { it.value.size >= 2 }

        for ((_, bucket) in sizeCollisionBuckets) {
            for (item in bucket) {
                currentCoroutineContext().ensureActive()
                if (!item.fingerprint.fullSha256Hex.isNullOrBlank()) continue
                val sha = Phase2MediaTools.computeFullSha256(context, Uri.parse(item.localUri!!)) ?: continue
                store.updateItemFullSha(item.itemId, sha)
            }
        }
        store.setIndexState(IndexRunState.IDLE, tier = 2, stageLabel = "Up to date", completedMs = System.currentTimeMillis())
    }

    private fun indexInstalledApps(sourceId: String, nowMs: Long): List<IndexedItem> {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val activities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, 0)
        }
        return activities.mapNotNull { info ->
            val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
            val label = info.loadLabel(pm).toString().trim().takeUnless { it.isBlank() } ?: return@mapNotNull null
            IndexedItem(
                itemId = stableId("app_$pkg"),
                sourceId = sourceId,
                kind = ItemKind.APP,
                title = label,
                displayPath = pkg,
                modifiedEpochMs = nowMs,
                indexedEpochMs = nowMs,
                tierCompleted = 1,
                localUri = "app://$pkg",
                metadata = mapOf("packageName" to pkg),
            )
        }.distinctBy { it.itemId }
    }

    private fun indexSettingsShortcuts(sourceId: String, nowMs: Long): List<IndexedItem> {
        val candidates = listOf(
            Triple("Wi-Fi & Internet", Settings.ACTION_WIFI_SETTINGS, "Network & wireless"),
            Triple("Bluetooth", Settings.ACTION_BLUETOOTH_SETTINGS, "Connected devices"),
            Triple("Display & Brightness", Settings.ACTION_DISPLAY_SETTINGS, "Screen, dark theme, font size"),
            Triple("Sound & Vibration", Settings.ACTION_SOUND_SETTINGS, "Volume and ringtones"),
            Triple("Battery", Intent.ACTION_POWER_USAGE_SUMMARY, "Usage and battery saver"),
            Triple("Storage", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, "Device storage overview"),
            Triple("Apps", Settings.ACTION_APPLICATION_SETTINGS, "Installed apps and permissions"),
            Triple("Notifications", Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS, "App notification rules"),
            Triple("Privacy", Settings.ACTION_PRIVACY_SETTINGS, "Permissions and privacy dashboard"),
            Triple("Security", Settings.ACTION_SECURITY_SETTINGS, "Screen lock and device security"),
            Triple("Accessibility", Settings.ACTION_ACCESSIBILITY_SETTINGS, "TalkBack, contrast, motion"),
            Triple("Location", Settings.ACTION_LOCATION_SOURCE_SETTINGS, "Location access"),
            Triple("Date & Time", Settings.ACTION_DATE_SETTINGS, "Time zone and format"),
            Triple("Languages & Input", Settings.ACTION_LOCALE_SETTINGS, "Language and keyboards"),
            Triple("About Phone", Settings.ACTION_DEVICE_INFO_SETTINGS, "Android version and hardware"),
        )
        val pm = context.packageManager
        return candidates.mapNotNull { (title, action, desc) ->
            val intent = Intent(action)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.resolveActivity(intent, PackageManager.ResolveInfoFlags.of(0L))
            } else {
                @Suppress("DEPRECATION")
                pm.resolveActivity(intent, 0)
            }
            if (resolved == null) return@mapNotNull null
            IndexedItem(
                itemId = stableId("setting_$action"),
                sourceId = sourceId,
                kind = ItemKind.SETTING,
                title = title,
                displayPath = desc,
                modifiedEpochMs = nowMs,
                indexedEpochMs = nowMs,
                tierCompleted = 1,
                localUri = "setting://$action",
                metadata = mapOf("action" to action),
            )
        }
    }

    private fun indexMediaStoreImages(sourceId: String, nowMs: Long): List<IndexedItem> {
        val out = mutableListOf<IndexedItem>()
        val projection = arrayOf(
            MediaStore.Images.Media._ID,
            MediaStore.Images.Media.DISPLAY_NAME,
            MediaStore.Images.Media.RELATIVE_PATH,
            MediaStore.Images.Media.MIME_TYPE,
            MediaStore.Images.Media.SIZE,
            MediaStore.Images.Media.DATE_ADDED,
            MediaStore.Images.Media.DATE_MODIFIED,
            MediaStore.Images.Media.WIDTH,
            MediaStore.Images.Media.HEIGHT,
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Images.Media.DATE_MODIFIED} DESC",
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
                val pathCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.RELATIVE_PATH)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.MIME_TYPE)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.SIZE)
                val addCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_ADDED)
                val modCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.DATE_MODIFIED)
                val wCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.WIDTH)
                val hCol = c.getColumnIndexOrThrow(MediaStore.Images.Media.HEIGHT)
                while (c.moveToNext() && out.size < 4_000) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: "image_$id"
                    val rel = c.getString(pathCol).orEmpty()
                    val isScreenshot = rel.contains("screenshot", ignoreCase = true) || name.contains("screenshot", ignoreCase = true)
                    val uri = ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id)
                    out += IndexedItem(
                        itemId = stableId("img_$id"),
                        sourceId = sourceId,
                        kind = if (isScreenshot) ItemKind.SCREENSHOT else ItemKind.IMAGE,
                        title = name,
                        displayPath = "$rel$name",
                        mimeType = c.getString(mimeCol),
                        extension = name.substringAfterLast('.', "").lowercase().ifBlank { null },
                        sizeBytes = c.getLong(sizeCol),
                        createdEpochMs = c.getLong(addCol) * 1000L,
                        modifiedEpochMs = c.getLong(modCol) * 1000L,
                        indexedEpochMs = nowMs,
                        tierCompleted = 0,
                        localUri = uri.toString(),
                        metadata = mapOf("widthPx" to c.getInt(wCol).toString(), "heightPx" to c.getInt(hCol).toString()),
                    )
                }
            }
        }
        return out
    }

    private fun indexMediaStoreVideos(sourceId: String, nowMs: Long): List<IndexedItem> {
        val out = mutableListOf<IndexedItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.RELATIVE_PATH,
            MediaStore.Video.Media.MIME_TYPE,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DATE_MODIFIED,
            MediaStore.Video.Media.DURATION,
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DATE_MODIFIED} DESC",
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val pathCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.RELATIVE_PATH)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.MIME_TYPE)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val modCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DATE_MODIFIED)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)
                while (c.moveToNext() && out.size < 1_500) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: "video_$id"
                    val rel = c.getString(pathCol).orEmpty()
                    val uri = ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                    out += IndexedItem(
                        itemId = stableId("vid_$id"),
                        sourceId = sourceId,
                        kind = ItemKind.VIDEO,
                        title = name,
                        displayPath = "$rel$name",
                        mimeType = c.getString(mimeCol),
                        extension = name.substringAfterLast('.', "").lowercase().ifBlank { null },
                        sizeBytes = c.getLong(sizeCol),
                        modifiedEpochMs = c.getLong(modCol) * 1000L,
                        indexedEpochMs = nowMs,
                        tierCompleted = 0,
                        localUri = uri.toString(),
                        metadata = mapOf("durationMs" to c.getLong(durCol).toString()),
                    )
                }
            }
        }
        return out
    }

    private fun indexMediaStoreAudio(sourceId: String, nowMs: Long): List<IndexedItem> {
        val out = mutableListOf<IndexedItem>()
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.DISPLAY_NAME,
            MediaStore.Audio.Media.RELATIVE_PATH,
            MediaStore.Audio.Media.MIME_TYPE,
            MediaStore.Audio.Media.SIZE,
            MediaStore.Audio.Media.DATE_MODIFIED,
            MediaStore.Audio.Media.DURATION,
        )
        runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                null,
                null,
                "${MediaStore.Audio.Media.DATE_MODIFIED} DESC",
            )?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val nameCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DISPLAY_NAME)
                val pathCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.RELATIVE_PATH)
                val mimeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.MIME_TYPE)
                val sizeCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.SIZE)
                val modCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_MODIFIED)
                val durCol = c.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                while (c.moveToNext() && out.size < 1_500) {
                    val id = c.getLong(idCol)
                    val name = c.getString(nameCol) ?: "audio_$id"
                    val rel = c.getString(pathCol).orEmpty()
                    val uri = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
                    out += IndexedItem(
                        itemId = stableId("aud_$id"),
                        sourceId = sourceId,
                        kind = ItemKind.AUDIO,
                        title = name,
                        displayPath = "$rel$name",
                        mimeType = c.getString(mimeCol),
                        extension = name.substringAfterLast('.', "").lowercase().ifBlank { null },
                        sizeBytes = c.getLong(sizeCol),
                        modifiedEpochMs = c.getLong(modCol) * 1000L,
                        indexedEpochMs = nowMs,
                        tierCompleted = 0,
                        localUri = uri.toString(),
                        metadata = mapOf("durationMs" to c.getLong(durCol).toString()),
                    )
                }
            }
        }
        return out
    }

    private fun crawlSafFolder(
        sourceId: String,
        treeUri: Uri,
        rootName: String,
        existingModified: Map<String, Long>,
        nowMs: Long,
        maxFiles: Int = 2_000,
    ): List<IndexedItem> {
        val out = mutableListOf<IndexedItem>()
        val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrNull() ?: return emptyList()
        val stack = ArrayDeque<Pair<String, String>>()
        stack.addLast(rootDocId to rootName)

        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )

        var depthGuard = 0
        while (stack.isNotEmpty() && out.size < maxFiles && depthGuard < 200) {
            depthGuard++
            val (docId, prefix) = stack.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            runCatching {
                context.contentResolver.query(childrenUri, projection, null, null, null)?.use { c ->
                    while (c.moveToNext() && out.size < maxFiles) {
                        val id = c.getString(0) ?: continue
                        val name = c.getString(1) ?: continue
                        if (name.startsWith(".") || name == "node_modules" || name == "build") continue
                        val mime = c.getString(2).orEmpty()
                        val size = if (c.isNull(3)) 0L else c.getLong(3)
                        val mod = if (c.isNull(4)) nowMs else c.getLong(4)
                        val displayPath = "$prefix/$name"
                        if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            stack.addLast(id to displayPath)
                        } else {
                            val itemId = stableId("saf_${sourceId}_$id")
                            if (existingModified[itemId] == mod) continue
                            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id)
                            val ext = name.substringAfterLast('.', "").lowercase().ifBlank { null }
                            out += IndexedItem(
                                itemId = itemId,
                                sourceId = sourceId,
                                kind = classifyKind(ext, mime, name),
                                title = name,
                                displayPath = displayPath,
                                mimeType = mime.ifBlank { null },
                                extension = ext,
                                sizeBytes = size,
                                modifiedEpochMs = mod,
                                indexedEpochMs = nowMs,
                                tierCompleted = 0,
                                localUri = docUri.toString(),
                            )
                        }
                    }
                }
            }
        }
        return out
    }

    private fun classifyKind(ext: String?, mime: String, name: String): ItemKind = when {
        ext == "pdf" || mime == "application/pdf" -> ItemKind.PDF
        ext in setOf("png", "jpg", "jpeg", "webp", "heic", "gif", "bmp") || mime.startsWith("image/") -> {
            if (name.contains("screenshot", ignoreCase = true)) ItemKind.SCREENSHOT else ItemKind.IMAGE
        }
        ext in setOf("mp4", "mkv", "mov", "webm", "avi") || mime.startsWith("video/") -> ItemKind.VIDEO
        ext in setOf("mp3", "m4a", "wav", "ogg", "flac", "opus", "aac") || mime.startsWith("audio/") -> ItemKind.AUDIO
        ext in setOf("zip", "7z", "tar", "gz", "xz", "rar") -> ItemKind.ARCHIVE
        ext in setOf("docx", "pptx", "xlsx", "odt", "odp", "ods") -> ItemKind.OFFICE_DOC
        ext in setOf("kt", "kts", "java", "py", "js", "ts", "tsx", "jsx", "cs", "cpp", "c", "h", "rs", "go", "json", "xml", "yaml", "yml", "toml", "sql", "sh", "ps1", "html", "css", "gradle") -> ItemKind.CODE
        ext in setOf("txt", "md", "csv", "log", "srt", "vtt") || mime.startsWith("text/") -> ItemKind.TEXT
        else -> ItemKind.OTHER
    }

    private fun stableId(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray())
        return "itm_" + digest.take(12).joinToString("") { "%02x".format(it) }
    }
}
