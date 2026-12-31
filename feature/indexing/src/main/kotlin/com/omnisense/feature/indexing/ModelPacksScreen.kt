package com.omnisense.feature.indexing

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.HourglassTop
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniMonoStyle
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.CentralModelRegistry
import com.omnisense.core.domain.DeviceCapabilitySnapshot
import com.omnisense.core.domain.DeviceCompatibilityEvaluator
import com.omnisense.core.domain.ModelLifecycleState
import com.omnisense.core.domain.ModelManagerEntry
import com.omnisense.core.domain.ModelManagerRepository
import com.omnisense.core.domain.SmartIndexProgress
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniSecondaryButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ModelPacksViewModel @Inject constructor(
    private val repo: ModelManagerRepository,
) : ViewModel() {

    val entries: StateFlow<List<ModelManagerEntry>> = repo.observeEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val capabilities: StateFlow<DeviceCapabilitySnapshot?> = repo.observeDeviceCapabilities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val smartProgress: StateFlow<SmartIndexProgress> = repo.observeSmartIndexProgress()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SmartIndexProgress())

    init {
        repo.ensureBuiltInModelsAndIndex(forceRescan = false)
    }

    fun refreshSmartIndex() = repo.ensureBuiltInModelsAndIndex(forceRescan = false)
    fun rebuildSmartIndex() = repo.ensureBuiltInModelsAndIndex(forceRescan = true)
}

@Composable
fun ModelPacksScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ModelPacksViewModel = hiltViewModel(),
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val caps by viewModel.capabilities.collectAsStateWithLifecycle()
    val progress by viewModel.smartProgress.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    var showDiagnostics by remember { mutableStateOf(false) }

    val tier = caps?.let { DeviceCompatibilityEvaluator.classifyTier(it) }
    val totalBundledBytes = CentralModelRegistry.ALL.sumOf { it.bundledSizeBytes }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = c.background,
        topBar = {
            Surface(color = c.primarySurface) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                        }
                        Text("Built-in AI engine", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    }
                    HorizontalDivider(color = c.divider)
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item {
                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.success, modifier = Modifier.size(18.dp))
                                Text(
                                    "Everything is built in & offline",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = c.textPrimary,
                                )
                            }
                            Text(
                                "All AI models are preloaded inside OmniSense. No separate downloads, no accounts, and zero internet permission.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                            Text(
                                buildString {
                                    append("Built-in engine: ${OmniFormatters.formatBytes(totalBundledBytes)}")
                                    tier?.let { append(" · ${it.displayLabel}") }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = c.textTertiary,
                            )
                            if (progress.isPreparingEngine) {
                                Text("Preparing built-in search engine for first use…", style = MaterialTheme.typography.labelSmall, color = c.accent)
                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
                            }
                        }
                    }
                }

                items(entries, key = { it.descriptor.id }) { entry ->
                    val spec = entry.descriptor
                    val isSiglip = spec.id == CentralModelRegistry.SIGLIP_BASE_P16_224.id
                    val isReady = entry.state == ModelLifecycleState.Ready
                    val isIndexing = if (isSiglip) progress.isPhotoIndexing else progress.isTextIndexing
                    val doneCount = if (isSiglip) progress.photosIndexed else progress.textsIndexed
                    val totalCount = if (isSiglip) progress.photosTotal else progress.textsTotal

                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = when (entry.state) {
                                        ModelLifecycleState.Ready -> Icons.Outlined.CheckCircle
                                        ModelLifecycleState.InitializationFailed -> Icons.Outlined.ErrorOutline
                                        else -> Icons.Outlined.HourglassTop
                                    },
                                    contentDescription = null,
                                    tint = when (entry.state) {
                                        ModelLifecycleState.Ready -> c.success
                                        ModelLifecycleState.InitializationFailed -> c.error
                                        else -> c.accent
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(spec.displayName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                    Text(
                                        "${OmniFormatters.formatBytes(spec.bundledSizeBytes)} built in · ${spec.licenseIdentifier}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = c.textTertiary,
                                    )
                                }
                            }

                            Text(spec.shortDescription, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)

                            if (isReady) {
                                if (isIndexing) {
                                    val label = if (isSiglip) {
                                        "Indexing photos · $doneCount / $totalCount"
                                    } else {
                                        "Indexing documents & OCR · $doneCount / $totalCount"
                                    }
                                    Text(label, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = c.textPrimary)
                                    LinearProgressIndicator(
                                        progress = { if (totalCount > 0) (doneCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) else 0f },
                                        modifier = Modifier.fillMaxWidth(),
                                        color = c.accent,
                                        trackColor = c.divider,
                                    )
                                } else {
                                    val noun = if (isSiglip) "photos" else "documents & notes"
                                    val statusText = if (totalCount > 0) {
                                        "Ready offline · $doneCount / $totalCount $noun indexed"
                                    } else {
                                        "Ready offline · auto-indexes as you add $noun"
                                    }
                                    Text(statusText, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = c.success)
                                }
                            } else if (entry.error != null) {
                                Text(entry.error!!.message, style = MaterialTheme.typography.labelSmall, color = c.error)
                            } else {
                                Text("Preparing built-in engine…", style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                            }
                        }
                    }
                }

                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        OmniSecondaryButton(
                            text = if (progress.isRunning) "Indexing…" else "Index new items",
                            onClick = { if (!progress.isRunning) viewModel.refreshSmartIndex() },
                            modifier = Modifier.weight(1f),
                        )
                        OmniSecondaryButton(
                            text = "Rebuild index",
                            onClick = viewModel::rebuildSmartIndex,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                item {
                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { showDiagnostics = !showDiagnostics }.padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Diagnostics & licenses", style = MaterialTheme.typography.titleSmall, color = c.textSecondary)
                                Icon(
                                    imageVector = if (showDiagnostics) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = if (showDiagnostics) "Collapse diagnostics" else "Expand diagnostics",
                                    tint = c.textTertiary,
                                )
                            }
                            AnimatedVisibility(visible = showDiagnostics) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    caps?.let {
                                        Text(
                                            "ABI: ${it.primaryAbi} · RAM: ${OmniFormatters.formatBytes(it.totalRamBytes)} (${OmniFormatters.formatBytes(it.availableRamBytes)} free) · API ${it.sdkInt}",
                                            style = OmniMonoStyle,
                                            color = c.textTertiary,
                                        )
                                    }
                                    CentralModelRegistry.ALL.forEach { spec ->
                                        Text(
                                            "${spec.sourceModelName} · ${spec.embeddingDim}-dim INT8 · ${spec.licenseIdentifier}",
                                            style = OmniMonoStyle,
                                            color = c.textTertiary,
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
