package com.omnisense.feature.peek

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.OpenInNew
import androidx.compose.material.icons.automirrored.outlined.WrapText
import androidx.compose.material.icons.outlined.BookmarkAdd
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniHaptics
import com.omnisense.core.designsystem.OmniMonoStyle
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.designsystem.itemKindBadge
import com.omnisense.core.domain.IndexRepository
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.PeekPayload
import com.omnisense.core.domain.SavedRepository
import com.omnisense.core.domain.SearchRepository
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniHairlineDivider
import com.omnisense.core.ui.OmniLoadingIndicator
import com.omnisense.core.ui.OmniPrimaryButton
import com.omnisense.core.ui.OmniTopBar
import com.omnisense.core.ui.SearchScopeChip
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

sealed interface PeekUiState {
    data object Loading : PeekUiState
    data class Ready(val payload: PeekPayload, val queryTerms: List<String>) : PeekUiState
    data object Missing : PeekUiState
}

@HiltViewModel
class PeekViewModel @Inject constructor(
    private val searchRepository: SearchRepository,
    private val savedRepository: SavedRepository,
    private val indexRepository: IndexRepository,
) : ViewModel() {

    private val _state = MutableStateFlow<PeekUiState>(PeekUiState.Loading)
    val state: StateFlow<PeekUiState> = _state.asStateFlow()

    fun load(itemId: String, rawQuery: String) {
        _state.value = PeekUiState.Loading
        viewModelScope.launch {
            val payload = searchRepository.getPeekPayload(itemId)
            val terms = rawQuery.split(Regex("\\s+")).map { it.trim('"', ',', '.') }.filter { it.length >= 2 }
            _state.value = if (payload != null) PeekUiState.Ready(payload, terms) else PeekUiState.Missing
        }
    }

    fun togglePin(itemId: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            val pinned = savedRepository.togglePin(itemId)
            val cur = _state.value
            if (cur is PeekUiState.Ready) {
                _state.value = cur.copy(payload = cur.payload.copy(item = cur.payload.item.copy(isPinned = pinned)))
            }
            onDone(pinned)
        }
    }

    fun saveSnippet(payload: PeekPayload, excerpt: String, evidenceLabel: String, onDone: () -> Unit) {
        viewModelScope.launch {
            savedRepository.saveSnippet(payload.item.itemId, payload.item.title, excerpt, evidenceLabel)
            onDone()
        }
    }

    fun removeStale(itemId: String, onRemoved: () -> Unit) {
        viewModelScope.launch {
            indexRepository.removeStaleItem(itemId)
            onRemoved()
        }
    }
}

@Composable
fun PeekScreen(
    itemId: String,
    rawQuery: String,
    onBack: () -> Unit,
    onRedactImage: ((itemId: String) -> Unit)? = null,
    modifier: Modifier = Modifier,
    showBackButton: Boolean = true,
    viewModel: PeekViewModel = hiltViewModel(),
) {
    LaunchedEffect(itemId, rawQuery) {
        viewModel.load(itemId, rawQuery)
    }

    val state by viewModel.state.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val reduceMotion = OmniTheme.reduceMotion
    val dismissOffsetY = remember { Animatable(0f) }
    val dismissThresholdPx = with(LocalDensity.current) { 140.dp.toPx() }
    var imageZoomed by remember(itemId) { mutableStateOf(false) }
    var justCopied by remember(itemId) { mutableStateOf(false) }

    fun showToast(msg: String) {
        scope.launch { snackbarHostState.showSnackbar(msg) }
    }

    fun copyToClipboard(label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
        OmniHaptics.selection(haptic)
        justCopied = true
        showToast("Copied to clipboard")
        scope.launch {
            delay(1_400L)
            justCopied = false
        }
    }

    fun openExternal(payload: PeekPayload) {
        val item = payload.item
        runCatching {
            when (item.kind) {
                ItemKind.APP -> {
                    val pkg = item.metadata["packageName"] ?: return
                    val launch = context.packageManager.getLaunchIntentForPackage(pkg) ?: return
                    context.startActivity(launch)
                }
                ItemKind.SETTING -> {
                    val action = item.metadata["action"] ?: return
                    context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
                else -> {
                    val uri = Uri.parse(item.localUri ?: return)
                    val intent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, item.mimeType ?: "*/*")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Open with"))
                }
            }
        }.onFailure { showToast("No app available to open this item") }
    }

    fun shareItem(payload: PeekPayload) {
        val uriStr = payload.item.localUri ?: return
        if (uriStr.startsWith("app://") || uriStr.startsWith("setting://")) return
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = payload.item.mimeType ?: "*/*"
                putExtra(Intent.EXTRA_STREAM, Uri.parse(uriStr))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, "Share"))
        }.onFailure { showToast("Couldn’t share this file") }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = c.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            if (state is PeekUiState.Ready) {
                val payload = (state as PeekUiState.Ready).payload
                val peekMeta = buildString {
                    append(itemKindBadge(payload.item.kind, payload.item.extension))
                    if (payload.item.sizeBytes > 0L) {
                        append(" · ")
                        append(OmniFormatters.formatBytes(payload.item.sizeBytes))
                    }
                }
                OmniTopBar(
                    title = payload.item.title,
                    subtitle = peekMeta,
                    onBack = if (showBackButton) onBack else null,
                    trailingContent = {
                        IconButton(
                            onClick = {
                                viewModel.togglePin(payload.item.itemId) { pinned ->
                                    OmniHaptics.confirm(haptic)
                                    showToast(if (pinned) "Pinned to Saved" else "Removed from Saved")
                                }
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            AnimatedContent(
                                targetState = payload.item.isPinned,
                                transitionSpec = {
                                    if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                    else (fadeIn(tween(OmniMotion.Duration.Quick)) + scaleIn(initialScale = 0.72f, animationSpec = OmniSpring.emphasis())) togetherWith
                                        fadeOut(tween(OmniMotion.Duration.Micro))
                                },
                                label = "peek_pin_icon",
                            ) { pinned ->
                                Icon(
                                    imageVector = if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = if (pinned) "Unpin" else "Pin",
                                    tint = if (pinned) c.accent else c.textSecondary,
                                )
                            }
                        }
                    },
                )
            }
        },
        bottomBar = {
            if (state is PeekUiState.Ready) {
                val payload = (state as PeekUiState.Ready).payload
                val isActionOnly = payload.item.kind == ItemKind.APP || payload.item.kind == ItemKind.SETTING
                val snippetText = payload.fullOcrText ?: payload.textContent?.take(500) ?: payload.pages.firstOrNull()?.text?.take(500) ?: payload.qrPayloads.joinToString("\n").ifBlank { null }
                if (!isActionOnly) {
                    Surface(color = c.primarySurface) {
                        Column {
                            OmniHairlineDivider()
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (snippetText != null) {
                                    PeekActionButton(
                                        icon = if (justCopied) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                        label = if (justCopied) "Copied" else "Copy",
                                        onClick = { copyToClipboard(payload.item.title, snippetText) },
                                        emphasized = justCopied,
                                    )
                                    PeekActionButton(
                                        icon = Icons.Outlined.BookmarkAdd,
                                        label = "Save",
                                        onClick = {
                                            viewModel.saveSnippet(payload, snippetText, itemKindBadge(payload.item.kind, payload.item.extension)) {
                                                OmniHaptics.confirm(haptic)
                                                showToast("Snippet saved")
                                            }
                                        },
                                    )
                                }
                                if ((payload.item.kind == ItemKind.IMAGE || payload.item.kind == ItemKind.SCREENSHOT) && onRedactImage != null) {
                                    PeekActionButton(
                                        icon = Icons.Outlined.Edit,
                                        label = "Redact",
                                        onClick = { onRedactImage(payload.item.itemId) },
                                    )
                                }
                                PeekActionButton(
                                    icon = Icons.Outlined.Share,
                                    label = "Share",
                                    onClick = { shareItem(payload) },
                                )
                                PeekActionButton(
                                    icon = Icons.AutoMirrored.Outlined.OpenInNew,
                                    label = "Open in…",
                                    onClick = { openExternal(payload) },
                                    emphasized = true,
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        val readyKind = (state as? PeekUiState.Ready)?.payload?.item?.kind
        val allowSwipeDismiss = showBackButton && !imageZoomed && readyKind in setOf(
            ItemKind.IMAGE, ItemKind.SCREENSHOT, ItemKind.AUDIO, ItemKind.APP, ItemKind.SETTING, ItemKind.OTHER,
        )
        val dragFraction = (dismissOffsetY.value / (dismissThresholdPx * 2.2f)).coerceIn(0f, 1f)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .graphicsLayer {
                    translationY = dismissOffsetY.value
                    val s = 1f - (dragFraction * 0.06f)
                    scaleX = s
                    scaleY = s
                    alpha = 1f - (dragFraction * 0.35f)
                }
                .then(
                    if (allowSwipeDismiss) {
                        Modifier.pointerInput(itemId, allowSwipeDismiss) {
                            detectVerticalDragGestures(
                                onDragEnd = {
                                    if (dismissOffsetY.value > dismissThresholdPx) {
                                        onBack()
                                    } else {
                                        scope.launch {
                                            dismissOffsetY.animateTo(0f, if (reduceMotion) tween(0) else OmniSpring.soft())
                                        }
                                    }
                                },
                                onDragCancel = {
                                    scope.launch {
                                        dismissOffsetY.animateTo(0f, if (reduceMotion) tween(0) else OmniSpring.soft())
                                    }
                                },
                                onVerticalDrag = { _, dragAmount ->
                                    val next = (dismissOffsetY.value + dragAmount).coerceAtLeast(0f)
                                    scope.launch { dismissOffsetY.snapTo(next) }
                                },
                            )
                        }
                    } else Modifier
                ),
        ) {
            when (val s = state) {
                PeekUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    OmniLoadingIndicator("Opening preview…")
                }
                PeekUiState.Missing -> OmniEmptyState(
                    icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
                    title = "File isn’t at its saved location",
                    message = "It may have been moved or deleted since it was indexed.",
                    actionLabel = "Remove entry",
                    onAction = { viewModel.removeStale(itemId, onBack) },
                )
                is PeekUiState.Ready -> {
                    val p = s.payload
                    when (p.item.kind) {
                        ItemKind.IMAGE, ItemKind.SCREENSHOT -> ImagePeekContent(
                            payload = p,
                            queryTerms = s.queryTerms,
                            onZoomStateChanged = { imageZoomed = it },
                        )
                        ItemKind.PDF -> PdfPeekContent(p, s.queryTerms)
                        ItemKind.ARCHIVE -> ArchiveTreePeekContent(p, s.queryTerms)
                        ItemKind.CODE, ItemKind.TEXT -> CodeOrTextPeekContent(p, s.queryTerms)
                        ItemKind.VIDEO -> VideoPeekContent(p)
                        ItemKind.AUDIO -> AudioPeekContent(p)
                        ItemKind.APP, ItemKind.SETTING -> ActionItemPeekContent(p, onLaunch = { openExternal(p) })
                        else -> GenericItemPeekContent(p)
                    }
                }
            }
        }
    }
}

@Composable
private fun PeekActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    emphasized: Boolean = false,
) {
    val c = OmniTheme.colors
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(horizontal = 4.dp),
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(if (emphasized) c.accentContainer else androidx.compose.ui.graphics.Color.Transparent, OmniTheme.radii.sm),
            contentAlignment = Alignment.Center,
        ) {
            IconButton(onClick = onClick, modifier = Modifier.size(48.dp)) {
                Icon(icon, contentDescription = label, tint = if (emphasized) (if (c.isDark) c.accentHighlight else c.accent) else c.textPrimary, modifier = Modifier.size(21.dp))
            }
        }
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.labelSmall, color = if (emphasized) (if (c.isDark) c.accentHighlight else c.accent) else c.textSecondary)
    }
}

@Composable
private fun ImagePeekContent(
    payload: PeekPayload,
    queryTerms: List<String>,
    onZoomStateChanged: (Boolean) -> Unit = {},
) {
    val c = OmniTheme.colors
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var showOcrOverlay by remember { mutableStateOf(payload.ocrBlocks.isNotEmpty()) }

    LaunchedEffect(scale) {
        onZoomStateChanged(scale > 1.02f)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        if (payload.ocrBlocks.isNotEmpty() || payload.qrPayloads.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (payload.ocrBlocks.isNotEmpty()) {
                    SearchScopeChip(
                        label = if (showOcrOverlay) "OCR highlights on" else "Show OCR text",
                        isSelected = showOcrOverlay,
                        onClick = { showOcrOverlay = !showOcrOverlay },
                    )
                }
                IconButton(onClick = { scale = (scale - 0.5f).coerceAtLeast(1f); if (scale == 1f) offset = Offset.Zero }) {
                    Icon(Icons.Outlined.ZoomOut, contentDescription = "Zoom out", tint = c.textSecondary)
                }
                IconButton(onClick = { scale = (scale + 0.5f).coerceAtMost(4f) }) {
                    Icon(Icons.Outlined.ZoomIn, contentDescription = "Zoom in", tint = c.textSecondary)
                }
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(Unit) {
                    detectTapGestures(onDoubleTap = {
                        if (scale > 1f) { scale = 1f; offset = Offset.Zero } else { scale = 2.2f }
                    })
                }
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        offset = if (nextScale > 1f) offset + pan else Offset.Zero
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offset.x,
                        translationY = offset.y,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(payload.item.localUri)
                        .build(),
                    contentDescription = payload.item.title,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
                if (showOcrOverlay && payload.ocrBlocks.isNotEmpty()) {
                    val widthPx = payload.item.metadata["widthPx"]?.toFloatOrNull() ?: 1f
                    val heightPx = payload.item.metadata["heightPx"]?.toFloatOrNull() ?: 1f
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val imgRatio = widthPx / heightPx.coerceAtLeast(1f)
                        val boxRatio = size.width / size.height.coerceAtLeast(1f)
                        val drawW: Float
                        val drawH: Float
                        if (imgRatio > boxRatio) {
                            drawW = size.width
                            drawH = size.width / imgRatio
                        } else {
                            drawH = size.height
                            drawW = size.height * imgRatio
                        }
                        val leftPad = (size.width - drawW) / 2f
                        val topPad = (size.height - drawH) / 2f
                        payload.ocrBlocks.forEach { block ->
                            val matches = queryTerms.isNotEmpty() && queryTerms.any { block.text.contains(it, ignoreCase = true) }
                            val b = block.normalizedBox
                            val rTopLeft = Offset(leftPad + b.x * drawW, topPad + b.y * drawH)
                            val rSize = Size(b.w * drawW, b.h * drawH)
                            drawRect(
                                color = if (matches) c.accent.copy(alpha = 0.34f) else c.textPrimary.copy(alpha = 0.10f),
                                topLeft = rTopLeft,
                                size = rSize,
                            )
                            drawRect(
                                color = if (matches) c.accent else c.textSecondary.copy(alpha = 0.55f),
                                topLeft = rTopLeft,
                                size = rSize,
                                style = Stroke(width = if (matches) 2.5f else 1f),
                            )
                        }
                    }
                }
            }
        }

        if (payload.qrPayloads.isNotEmpty()) {
            OmniCard(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("QR / barcode payload", style = MaterialTheme.typography.labelMedium, color = c.accent)
                    Text(payload.qrPayloads.joinToString("\n"), style = OmniMonoStyle, color = c.textPrimary)
                }
            }
        }
    }
}

@Composable
private fun PdfPeekContent(payload: PeekPayload, queryTerms: List<String>) {
    val c = OmniTheme.colors
    val context = LocalContext.current
    val initialPage = remember(payload.pages, queryTerms) {
        val hit = if (queryTerms.isNotEmpty()) {
            payload.pages.firstOrNull { pg -> queryTerms.any { pg.text.contains(it, ignoreCase = true) } }
        } else null
        (hit?.pageNumber ?: 1) - 1
    }
    var pageIdx by remember(initialPage) { mutableIntStateOf(initialPage.coerceAtLeast(0)) }
    var pageCount by remember { mutableIntStateOf(payload.pages.size) }
    var rendered by remember { mutableStateOf<ImageBitmap?>(null) }
    var showExtractedText by remember { mutableStateOf(false) }

    val renderer = remember(payload.item.localUri) {
        runCatching {
            val uri = Uri.parse(payload.item.localUri ?: return@runCatching null)
            val pfd = context.contentResolver.openFileDescriptor(uri, "r") ?: return@runCatching null
            PdfRenderer(pfd)
        }.getOrNull()
    }
    DisposableEffect(renderer) {
        onDispose { runCatching { renderer?.close() } }
    }

    LaunchedEffect(renderer, pageIdx) {
        if (renderer == null) return@LaunchedEffect
        pageCount = renderer.pageCount
        val safeIdx = pageIdx.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
        rendered = withContext(Dispatchers.IO) {
            runCatching {
                renderer.openPage(safeIdx).use { pg ->
                    val w = 1080
                    val h = (pg.height * (w.toFloat() / pg.width.coerceAtLeast(1))).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    pg.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bmp.asImageBitmap()
                }
            }.getOrNull()
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = pageIdx > 0, onClick = { pageIdx-- }) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "Previous page", tint = if (pageIdx > 0) c.textPrimary else c.textTertiary)
                }
                Text(
                    "Page ${pageIdx + 1} of ${pageCount.coerceAtLeast(1)}",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = c.textPrimary,
                )
                IconButton(enabled = pageIdx < pageCount - 1, onClick = { pageIdx++ }) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "Next page", tint = if (pageIdx < pageCount - 1) c.textPrimary else c.textTertiary)
                }
            }
            if (payload.pages.isNotEmpty()) {
                SearchScopeChip(
                    label = if (showExtractedText) "Page view" else "Text view",
                    isSelected = showExtractedText,
                    onClick = { showExtractedText = !showExtractedText },
                )
            }
        }
        // In-PDF search bar jumping directly to matching indexed pages
        if (payload.pages.isNotEmpty()) {
            var docQuery by remember { mutableStateOf(queryTerms.joinToString(" ")) }
            val hitPages = remember(docQuery, payload.pages) {
                val q = docQuery.trim()
                if (q.length < 2) emptyList()
                else payload.pages.filter { it.text.contains(q, ignoreCase = true) }.map { it.pageNumber }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = docQuery,
                    onValueChange = { docQuery = it },
                    placeholder = { Text("Search inside PDF", color = c.textTertiary) },
                    singleLine = true,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = c.accent,
                        unfocusedBorderColor = c.divider,
                        focusedTextColor = c.textPrimary,
                        unfocusedTextColor = c.textPrimary,
                    ),
                    modifier = Modifier.weight(1f),
                )
            }
            AnimatedVisibility(visible = hitPages.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text("Matches:", style = MaterialTheme.typography.labelSmall, color = c.textTertiary, modifier = Modifier.align(Alignment.CenterVertically))
                    hitPages.take(12).forEach { pn ->
                        SearchScopeChip(
                            label = "p. $pn",
                            isSelected = pageIdx == pn - 1,
                            onClick = { pageIdx = pn - 1 },
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = c.divider)

        val reduceMotion = OmniTheme.reduceMotion
        AnimatedContent(
            targetState = showExtractedText,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            transitionSpec = {
                val dur = if (reduceMotion) 0 else OmniMotion.Duration.Quick
                fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
            },
            label = "pdf_view_mode",
        ) { textMode ->
            if (textMode) {
                val pageText = payload.pages.firstOrNull { it.pageNumber == pageIdx + 1 }?.text ?: "No embedded text extracted for this page."
                Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Text(pageText, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                }
            } else if (rendered != null) {
                Box(
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    androidx.compose.foundation.Image(
                        bitmap = rendered!!,
                        contentDescription = "PDF page ${pageIdx + 1}",
                        contentScale = ContentScale.FillWidth,
                        modifier = Modifier.fillMaxWidth().border(1.dp, c.divider),
                    )
                }
            } else {
                OmniEmptyState(
                    icon = Icons.Outlined.Description,
                    title = "Preview unavailable",
                    message = "This PDF may be password-protected or unreadable. Use Open in… to view it externally.",
                )
            }
        }
    }
}

@Composable
private fun ArchiveTreePeekContent(payload: PeekPayload, queryTerms: List<String>) {
    val c = OmniTheme.colors
    var filterText by remember { mutableStateOf(queryTerms.joinToString(" ")) }
    val expandedFolders = remember { mutableStateMapOf<String, Boolean>() }
    val entries = remember(payload.archiveEntries, filterText) {
        val q = filterText.trim()
        if (q.isEmpty()) payload.archiveEntries
        else payload.archiveEntries.filter { it.path.contains(q, ignoreCase = true) }
    }
    val folders = remember(entries) {
        entries.groupBy { e ->
            val clean = e.path.trimEnd('/')
            val slash = clean.lastIndexOf('/')
            if (slash > 0) clean.substring(0, slash) else "/"
        }.toSortedMap()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        OutlinedTextField(
            value = filterText,
            onValueChange = { filterText = it },
            placeholder = { Text("Filter entries inside archive", color = c.textTertiary) },
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = c.accent,
                unfocusedBorderColor = c.divider,
                focusedTextColor = c.textPrimary,
                unfocusedTextColor = c.textPrimary,
            ),
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        )
        HorizontalDivider(color = c.divider)
        if (folders.isEmpty()) {
            OmniEmptyState(
                icon = Icons.Outlined.Folder,
                title = "No matching entries",
                message = "Try a different filter or open externally for non-ZIP archive formats.",
            )
        } else {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                folders.forEach { (dir, items) ->
                    val isExpanded = expandedFolders[dir] ?: (folders.size <= 5 || filterText.isNotBlank())
                    OmniCard(modifier = Modifier.fillMaxWidth(), onClick = { expandedFolders[dir] = !isExpanded }) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Outlined.Folder, contentDescription = null, tint = c.typeArchive, modifier = Modifier.size(18.dp))
                                Text(dir, style = OmniMonoStyle, color = c.textPrimary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${items.size}", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                                Icon(
                                    imageVector = if (isExpanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = null,
                                    tint = c.textTertiary,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            if (isExpanded) {
                                items.filter { !it.isDirectory }.forEach { entry ->
                                    val name = entry.path.substringAfterLast('/')
                                    val hit = filterText.isNotBlank() && entry.path.contains(filterText.trim(), ignoreCase = true)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(if (hit) c.highlightContainer else androidx.compose.ui.graphics.Color.Transparent, OmniTheme.radii.sm)
                                            .padding(horizontal = 10.dp, vertical = 5.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(name, style = OmniMonoStyle, color = if (hit) c.accent else c.textSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        if (entry.sizeBytes > 0L) {
                                            Text(OmniFormatters.formatBytes(entry.sizeBytes), style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = c.textTertiary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CodeOrTextPeekContent(payload: PeekPayload, queryTerms: List<String>) {
    val c = OmniTheme.colors
    var wrap by remember { mutableStateOf(true) }
    val text = payload.textContent.orEmpty()
    val lines = remember(text) { text.lines().take(500) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "${lines.size} lines shown",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = c.textTertiary,
            )
            IconButton(onClick = { wrap = !wrap }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.AutoMirrored.Outlined.WrapText, contentDescription = "Toggle line wrap", tint = if (wrap) c.accent else c.textSecondary)
            }
        }
        HorizontalDivider(color = c.divider)
        if (lines.isEmpty()) {
            OmniEmptyState(
                icon = Icons.Outlined.TextFields,
                title = "No readable text found",
                message = "This file may be empty or uses an unsupported encoding.",
            )
        } else {
            val hScroll = if (wrap) Modifier else Modifier.horizontalScroll(rememberScrollState())
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .then(hScroll)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                lines.forEachIndexed { idx, line ->
                    val isHit = queryTerms.isNotEmpty() && queryTerms.any { line.contains(it, ignoreCase = true) }
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isHit) c.highlightContainer else androidx.compose.ui.graphics.Color.Transparent, OmniTheme.radii.sm)
                            .padding(horizontal = 4.dp, vertical = 1.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "${idx + 1}".padStart(4),
                            style = OmniMonoStyle,
                            color = if (isHit) c.accent else c.textTertiary,
                        )
                        Text(
                            text = line.ifEmpty { " " },
                            style = OmniMonoStyle,
                            color = c.textPrimary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionItemPeekContent(payload: PeekPayload, onLaunch: () -> Unit) {
    val c = OmniTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(payload.item.title, style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
        Spacer(Modifier.height(8.dp))
        Text(payload.item.displayPath, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
        Spacer(Modifier.height(24.dp))
        OmniPrimaryButton(
            text = if (payload.item.kind == ItemKind.APP) "Launch app" else "Open setting",
            onClick = onLaunch,
        )
    }
}

@Composable
private fun GenericItemPeekContent(payload: PeekPayload) {
    val c = OmniTheme.colors
    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OmniCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Details", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Text("Path: ${payload.item.displayPath}", style = OmniMonoStyle, color = c.textSecondary)
                Text("Size: ${OmniFormatters.formatBytes(payload.item.sizeBytes)}", style = OmniMonoStyle, color = c.textSecondary)
                Text("Modified: ${OmniFormatters.formatRelativeDate(payload.item.modifiedEpochMs)}", style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
            }
        }
        OmniEmptyState(
            icon = Icons.AutoMirrored.Outlined.InsertDriveFile,
            title = "Preview not available for this format",
            message = "Metadata is indexed locally. Use Open in… to view this item in another app.",
        )
    }
}
