package com.omnisense.feature.peek

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CropSquare
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.designsystem.OmniHaptics
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.IndexRepository
import com.omnisense.core.domain.SearchRepository
import com.omnisense.core.media.DocumentTextExtractor
import com.omnisense.core.media.Phase2MediaTools
import com.omnisense.core.media.RedactionBox
import com.omnisense.core.parser.EntityDetector
import com.omnisense.core.ui.LocalOmniToast
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniHairlineDivider
import com.omnisense.core.ui.OmniLoadingIndicator
import com.omnisense.core.ui.OmniPrimaryButton
import com.omnisense.core.ui.OmniSecondaryButton
import com.omnisense.core.ui.OmniTopBar
import com.omnisense.core.ui.SearchScopeChip
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.max
import kotlin.math.min

sealed interface RedactionUiState {
    data object Loading : RedactionUiState
    data class Ready(
        val title: String,
        val bitmap: Bitmap,
        val suggestedBoxes: List<RedactionBox>,
    ) : RedactionUiState
    data class Error(val message: String) : RedactionUiState
}

@HiltViewModel
class RedactionViewModel @Inject constructor(
    private val searchRepository: SearchRepository,
    private val indexRepository: IndexRepository,
    private val extractor: DocumentTextExtractor,
) : ViewModel() {

    private val _state = MutableStateFlow<RedactionUiState>(RedactionUiState.Loading)
    val state: StateFlow<RedactionUiState> = _state.asStateFlow()

    fun load(itemId: String) {
        _state.value = RedactionUiState.Loading
        viewModelScope.launch {
            val payload = if (itemId.startsWith("content://") || itemId.startsWith("file://")) null else searchRepository.getPeekPayload(itemId)
            val uriStr = payload?.item?.localUri ?: itemId.takeIf { it.startsWith("content://") || it.startsWith("file://") }
            if (uriStr.isNullOrBlank()) {
                _state.value = RedactionUiState.Error("Couldn’t load the source image.")
                return@launch
            }
            val bmp = extractor.decodeUprightBitmap(Uri.parse(uriStr), maxDimPx = 1800)
            if (bmp == null) {
                _state.value = RedactionUiState.Error("This image couldn’t be decoded for redaction.")
                return@launch
            }
            // Auto-suggest redaction boxes strictly from OCR lines matching sensitive patterns
            val suggested = payload?.ocrBlocks.orEmpty().mapNotNull { block ->
                val hits = EntityDetector.detect(itemId, block.text, "OCR")
                if (hits.any { it.isSensitive }) {
                    val b = block.normalizedBox
                    val padX = (b.w * 0.02f).coerceIn(0.005f, 0.016f)
                    val padY = (b.h * 0.35f).coerceIn(0.006f, 0.018f)
                    RedactionBox(
                        normalizedLeft = (b.x - padX).coerceAtLeast(0f),
                        normalizedTop = (b.y - padY).coerceAtLeast(0f),
                        normalizedRight = (b.x + b.w + padX).coerceAtMost(1f),
                        normalizedBottom = (b.y + b.h + padY).coerceAtMost(1f),
                        blurMode = false,
                    )
                } else null
            }
            _state.value = RedactionUiState.Ready(payload?.item?.title ?: "Selected photo", bmp, suggested)
        }
    }

    fun refreshAfterExport() {
        viewModelScope.launch {
            indexRepository.ensureTier0Indexed()
            indexRepository.triggerTier1Indexing()
        }
    }
}

@Composable
fun RedactionScreen(
    itemId: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RedactionViewModel = hiltViewModel(),
) {
    LaunchedEffect(itemId) { viewModel.load(itemId) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val toast = LocalOmniToast.current
    val scope = rememberCoroutineScope()

    val boxes = remember { mutableStateListOf<RedactionBox>() }
    val redoStack = remember { mutableStateListOf<RedactionBox>() }
    var useBlurMode by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    var savedUri by remember { mutableStateOf<Uri?>(null) }
    var dragStart by remember { mutableStateOf<Offset?>(null) }
    var dragEnd by remember { mutableStateOf<Offset?>(null) }
    var initializedSuggestions by remember(itemId) { mutableStateOf(false) }

    val ready = state as? RedactionUiState.Ready
    LaunchedEffect(ready) {
        if (ready != null && !initializedSuggestions) {
            boxes.clear()
            boxes.addAll(ready.suggestedBoxes)
            initializedSuggestions = true
        }
    }

    DisposableEffect(itemId) {
        onDispose {
            // Leave GC safe recycling to ViewModel lifecycle / screen exit
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = c.background,
        topBar = {
            OmniTopBar(
                title = "Redact copy",
                subtitle = "Original is never overwritten",
                onBack = onBack,
                trailingContent = {
                    Row {
                        IconButton(
                            enabled = boxes.isNotEmpty(),
                            onClick = {
                                OmniHaptics.selection(haptic)
                                val last = boxes.removeAt(boxes.lastIndex)
                                redoStack.add(last)
                                savedUri = null
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Undo, contentDescription = "Undo", tint = if (boxes.isNotEmpty()) c.textPrimary else c.textTertiary)
                        }
                        IconButton(
                            enabled = redoStack.isNotEmpty(),
                            onClick = {
                                OmniHaptics.selection(haptic)
                                val next = redoStack.removeAt(redoStack.lastIndex)
                                boxes.add(next)
                                savedUri = null
                            },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(Icons.AutoMirrored.Outlined.Redo, contentDescription = "Redo", tint = if (redoStack.isNotEmpty()) c.textPrimary else c.textTertiary)
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (ready != null) {
                Surface(color = c.elevatedSurface) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                SearchScopeChip("Blackout", !useBlurMode, { useBlurMode = false })
                                SearchScopeChip("Pixelate", useBlurMode, { useBlurMode = true })
                            }
                            Text(
                                "${boxes.size} ${if (boxes.size == 1) "region" else "regions"}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = c.textSecondary,
                            )
                        }
                        val reduceMotion = OmniTheme.reduceMotion
                        AnimatedContent(
                            targetState = savedUri != null,
                            transitionSpec = {
                                val dur = if (reduceMotion) 0 else OmniMotion.Duration.Quick
                                fadeIn(tween(dur, easing = OmniMotion.emphasizedDecel)) togetherWith
                                    fadeOut(tween(if (reduceMotion) 0 else OmniMotion.Duration.Micro))
                            },
                            label = "redact_save_state",
                        ) { isSaved ->
                            if (isSaved) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = c.success, modifier = Modifier.size(18.dp))
                                    Text("Saved to Pictures/OmniSense Redacted", style = MaterialTheme.typography.bodySmall, color = c.success, modifier = Modifier.weight(1f))
                                    OmniSecondaryButton(
                                        text = "Share copy",
                                        onClick = {
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "image/png"
                                                putExtra(Intent.EXTRA_STREAM, savedUri)
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Share redacted copy"))
                                        },
                                    )
                                }
                            } else {
                                OmniPrimaryButton(
                                    text = if (saving) "Exporting…" else "Save redacted copy",
                                    enabled = boxes.isNotEmpty() && !saving,
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        saving = true
                                        scope.launch {
                                            val uri = Phase2MediaTools.exportRedactedCopy(
                                                context = context,
                                                source = ready.bitmap,
                                                boxes = boxes.toList(),
                                                originalTitle = ready.title,
                                            )
                                            saving = false
                                            if (uri != null) {
                                                savedUri = uri
                                                OmniHaptics.confirm(haptic)
                                                toast?.show("Saved redacted copy to Pictures")
                                                viewModel.refreshAfterExport()
                                            } else {
                                                toast?.show("Couldn’t save redacted copy")
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.Center,
        ) {
            when (val s = state) {
                RedactionUiState.Loading -> OmniLoadingIndicator("Preparing redaction canvas…")
                is RedactionUiState.Error -> Text(s.message, color = c.error, style = MaterialTheme.typography.bodyMedium)
                is RedactionUiState.Ready -> {
                    Column(modifier = Modifier.fillMaxSize()) {
                        Surface(color = c.elevatedSurface, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = if (s.suggestedBoxes.isNotEmpty()) {
                                    "Suggested ${s.suggestedBoxes.size} region(s) from detected text. Drag to cover any additional area."
                                } else {
                                    "Drag across the image to mark regions to permanently blackout or pixelate."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                        BoxWithConstraints(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                                .padding(12.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            val imgW = s.bitmap.width.toFloat().coerceAtLeast(1f)
                            val imgH = s.bitmap.height.toFloat().coerceAtLeast(1f)
                            val imgRatio = imgW / imgH
                            val boxW = constraints.maxWidth.toFloat()
                            val boxH = constraints.maxHeight.toFloat()
                            val boxRatio = boxW / boxH.coerceAtLeast(1f)
                            val drawW = if (imgRatio > boxRatio) boxW else boxH * imgRatio
                            val drawH = if (imgRatio > boxRatio) boxW / imgRatio else boxH
                            val padL = (boxW - drawW) / 2f
                            val padT = (boxH - drawH) / 2f

                            val imgBitmap = remember(s.bitmap) { s.bitmap.asImageBitmap() }

                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .pointerInput(useBlurMode, drawW, drawH, padL, padT) {
                                        detectDragGestures(
                                            onDragStart = { pos ->
                                                dragStart = pos
                                                dragEnd = pos
                                            },
                                            onDrag = { change, _ ->
                                                change.consume()
                                                dragEnd = change.position
                                            },
                                            onDragEnd = {
                                                val st = dragStart
                                                val en = dragEnd
                                                if (st != null && en != null && drawW > 0f && drawH > 0f) {
                                                    val nl = ((min(st.x, en.x) - padL) / drawW).coerceIn(0f, 1f)
                                                    val nt = ((min(st.y, en.y) - padT) / drawH).coerceIn(0f, 1f)
                                                    val nr = ((max(st.x, en.x) - padL) / drawW).coerceIn(0f, 1f)
                                                    val nb = ((max(st.y, en.y) - padT) / drawH).coerceIn(0f, 1f)
                                                    if ((nr - nl) > 0.015f && (nb - nt) > 0.015f) {
                                                        boxes.add(RedactionBox(nl, nt, nr, nb, blurMode = useBlurMode))
                                                        redoStack.clear()
                                                        savedUri = null
                                                    }
                                                }
                                                dragStart = null
                                                dragEnd = null
                                            },
                                            onDragCancel = {
                                                dragStart = null
                                                dragEnd = null
                                            },
                                        )
                                    },
                            ) {
                                Image(
                                    bitmap = imgBitmap,
                                    contentDescription = "Redaction image preview",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize(),
                                )
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    boxes.forEach { b ->
                                        val tl = Offset(padL + b.normalizedLeft * drawW, padT + b.normalizedTop * drawH)
                                        val sz = Size((b.normalizedRight - b.normalizedLeft) * drawW, (b.normalizedBottom - b.normalizedTop) * drawH)
                                        drawRect(
                                            color = if (b.blurMode) Color(0xFF334155).copy(alpha = 0.88f) else Color.Black,
                                            topLeft = tl,
                                            size = sz,
                                        )
                                        drawRect(
                                            color = if (b.blurMode) c.accent else Color.White.copy(alpha = 0.35f),
                                            topLeft = tl,
                                            size = sz,
                                            style = Stroke(width = 2f),
                                        )
                                    }
                                    val st = dragStart
                                    val en = dragEnd
                                    if (st != null && en != null) {
                                        val tl = Offset(min(st.x, en.x), min(st.y, en.y))
                                        val sz = Size(kotlin.math.abs(en.x - st.x), kotlin.math.abs(en.y - st.y))
                                        drawRect(
                                            color = c.accent.copy(alpha = 0.25f),
                                            topLeft = tl,
                                            size = sz,
                                        )
                                        drawRect(
                                            color = c.accent,
                                            topLeft = tl,
                                            size = sz,
                                            style = Stroke(width = 2.5f),
                                        )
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
