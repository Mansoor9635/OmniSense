package com.omnisense.feature.visualsearch

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.omnisense.core.designsystem.OmniMonoStyle
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.VisualSearchMode
import com.omnisense.core.domain.VisualSearchRepository
import com.omnisense.core.domain.VisualSearchResult
import com.omnisense.core.ui.MediaThumbnail
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniHairlineDivider
import com.omnisense.core.ui.OmniLoadingIndicator
import com.omnisense.core.ui.OmniTopBar
import com.omnisense.core.ui.SearchScopeChip
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class VisualSearchUiState(
    val referenceUri: String? = null,
    val mode: VisualSearchMode = VisualSearchMode.SIMILAR,
    val loading: Boolean = false,
    val results: List<VisualSearchResult> = emptyList(),
    val extractedText: String? = null,
    val modelNotice: String? = null,
    val elapsedMs: Long = 0L,
    val gridMode: Boolean = true,
)

@HiltViewModel
class VisualSearchViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repo: VisualSearchRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(
        VisualSearchUiState(
            referenceUri = savedStateHandle.get<String>(KEY_URI),
            mode = savedStateHandle.get<String>(KEY_MODE)?.let { runCatching { VisualSearchMode.valueOf(it) }.getOrNull() }
                ?: VisualSearchMode.SIMILAR,
        )
    )
    val state: StateFlow<VisualSearchUiState> = _state.asStateFlow()
    private var searchJob: Job? = null

    fun setReferenceUri(uri: String) {
        savedStateHandle[KEY_URI] = uri
        _state.update { it.copy(referenceUri = uri) }
        runSearch()
    }

    fun setMode(mode: VisualSearchMode) {
        savedStateHandle[KEY_MODE] = mode.name
        _state.update { it.copy(mode = mode) }
        if (_state.value.referenceUri != null) runSearch()
    }

    fun toggleGrid() { _state.update { it.copy(gridMode = !it.gridMode) } }

    private fun runSearch() {
        val uri = _state.value.referenceUri ?: return
        val mode = _state.value.mode
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            _state.update { it.copy(loading = true, modelNotice = null) }
            val resp = repo.searchByReferenceUri(uri, mode)
            _state.update {
                it.copy(
                    loading = false,
                    results = resp.results,
                    extractedText = resp.extractedText,
                    modelNotice = resp.modelNotice,
                    elapsedMs = resp.elapsedMs,
                )
            }
        }
    }

    companion object {
        private const val KEY_URI = "vs_ref_uri"
        private const val KEY_MODE = "vs_mode"
    }
}

@Composable
fun VisualSearchScreen(
    initialUri: String?,
    onBack: () -> Unit,
    onOpenItem: (itemId: String) -> Unit,
    onManageModels: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: VisualSearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.setReferenceUri(uri.toString())
    }

    LaunchedEffect(initialUri) {
        if (!initialUri.isNullOrBlank() && state.referenceUri != initialUri) {
            viewModel.setReferenceUri(initialUri)
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = c.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            OmniTopBar(
                title = "Visual search",
                subtitle = if (state.referenceUri != null && state.elapsedMs > 0L) "${state.results.size} matches · ${state.elapsedMs} ms" else null,
                onBack = onBack,
                trailingContent = {
                    if (state.referenceUri != null) {
                        TextButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                            Text("Replace", color = c.accent)
                        }
                    }
                },
            )
            val reduceMotion = OmniTheme.reduceMotion
            AnimatedContent(
                targetState = state.referenceUri != null,
                modifier = Modifier.fillMaxSize(),
                transitionSpec = {
                    val dur = if (reduceMotion) 0 else OmniMotion.Duration.Standard
                    fadeIn(tween(dur, easing = OmniMotion.emphasizedDecel)) togetherWith fadeOut(tween(dur / 2))
                },
                label = "visual_search_state",
            ) { hasReference ->
                if (!hasReference) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        OmniEmptyState(
                            icon = Icons.Outlined.ImageSearch,
                            title = "Find images with an image",
                            message = "Pick any photo or screenshot to find visually similar shots, exact copies, resized versions, or matching text — processed locally.",
                            accentTint = c.typeImage,
                            actionLabel = "Choose image",
                            onAction = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                            usePrimaryAction = true,
                        )
                    }
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                        item {
                            OmniCard(modifier = Modifier.fillMaxWidth(), containerColor = c.elevatedSurface) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    AsyncImage(
                                        model = ImageRequest.Builder(LocalContext.current).data(state.referenceUri).size(260).build(),
                                        contentDescription = "Selected reference image",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.size(64.dp).clip(OmniTheme.radii.sm).background(c.secondarySurface),
                                    )
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Reference image", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.success, modifier = Modifier.size(14.dp))
                                            Text("Analyzed on this device", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                                        }
                                    }
                                    IconButton(onClick = viewModel::toggleGrid, modifier = Modifier.size(48.dp)) {
                                        Icon(
                                            imageVector = if (state.gridMode) Icons.Outlined.ViewAgenda else Icons.Outlined.GridView,
                                            contentDescription = "Toggle grid or list",
                                            tint = c.textSecondary,
                                        )
                                    }
                                }
                            }
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    VisualSearchMode.entries.forEach { m ->
                                        SearchScopeChip(m.label, state.mode == m, { viewModel.setMode(m) })
                                    }
                                }
                                Text(state.mode.explanation, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                            }
                        }

                        if (state.modelNotice != null) {
                            item {
                                OmniCard(modifier = Modifier.fillMaxWidth(), containerColor = c.elevatedSurface) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(state.modelNotice!!, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, modifier = Modifier.weight(1f))
                                        if (state.mode == VisualSearchMode.SIMILAR) {
                                            TextButton(onClick = onManageModels) { Text("Status", color = c.accent) }
                                        }
                                    }
                                }
                            }
                        }

                        if (state.mode == VisualSearchMode.TEXT_INSIDE && !state.extractedText.isNullOrBlank()) {
                            item {
                                OmniCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text("Text read from image", style = MaterialTheme.typography.labelMedium, color = c.accent)
                                        Text(state.extractedText!!, style = OmniMonoStyle, color = c.textPrimary, maxLines = 4, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                        }

                        if (state.loading) {
                            item { OmniLoadingIndicator("Comparing images locally…") }
                        } else if (state.results.isEmpty()) {
                            item {
                                OmniEmptyState(
                                    icon = Icons.Outlined.ImageSearch,
                                    title = "No matching images yet",
                                    message = "Try another mode above or make sure Photos access is enabled in Search locations.",
                                    accentTint = c.typeImage,
                                )
                            }
                        } else if (state.gridMode) {
                            val rows = state.results.chunked(3)
                            items(rows.size) { idx ->
                                val rowItems = rows[idx]
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    rowItems.forEach { res ->
                                        Column(
                                            modifier = Modifier.weight(1f).clickable { onOpenItem(res.item.itemId) },
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                        ) {
                                            MediaThumbnail(item = res.item, size = 112.dp, modifier = Modifier.fillMaxWidth().aspectRatio(1f))
                                            Text(res.evidenceLabel, style = MaterialTheme.typography.labelSmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    repeat(3 - rowItems.size) { Spacer(Modifier.weight(1f)) }
                                }
                            }
                        } else {
                            itemsIndexed(state.results, key = { _, it -> it.item.itemId }) { idx, res ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(OmniTheme.radii.sm)
                                        .clickable { onOpenItem(res.item.itemId) }
                                        .padding(vertical = 10.dp, horizontal = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    MediaThumbnail(item = res.item, size = 54.dp)
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Text(res.item.title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(res.detailText ?: res.evidenceLabel, style = MaterialTheme.typography.bodySmall, color = c.textSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(res.evidenceLabel, style = MaterialTheme.typography.labelSmall, color = c.accent)
                                    }
                                }
                                if (idx < state.results.lastIndex) OmniHairlineDivider(startIndent = 72.dp)
                            }
                        }
                        }
                    }
                }
            }
        }
    }
}
