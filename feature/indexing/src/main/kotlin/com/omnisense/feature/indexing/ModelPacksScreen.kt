package com.omnisense.feature.indexing

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.CentralModelRegistry
import com.omnisense.core.domain.DeviceCapabilitySnapshot
import com.omnisense.core.domain.ModelLifecycleState
import com.omnisense.core.domain.ModelManagerEntry
import com.omnisense.core.domain.ModelManagerRepository
import com.omnisense.core.domain.SmartIndexProgress
import com.omnisense.core.ui.LocalOmniToast
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniCategoryBadge
import com.omnisense.core.ui.OmniExpandChevron
import com.omnisense.core.ui.OmniGroupedSurface
import com.omnisense.core.ui.OmniHairlineDivider
import com.omnisense.core.ui.OmniSecondaryButton
import com.omnisense.core.ui.OmniTopBar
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

/**
 * Consumer-facing "On-device intelligence" screen.
 * Keeps runtime, model names, licenses, and hardware details tucked behind "Advanced information".
 */
@Composable
fun ModelPacksScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ModelPacksViewModel = hiltViewModel(),
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val caps by viewModel.capabilities.collectAsStateWithLifecycle()
    val progress by viewModel.smartProgress.collectAsStateWithLifecycle()
    val toast = LocalOmniToast.current
    val c = OmniTheme.colors
    var showAdvanced by remember { mutableStateOf(false) }

    val allReady = entries.isNotEmpty() && entries.all { it.state == ModelLifecycleState.Ready }
    val headlineState = when {
        progress.isPreparingEngine -> "Preparing on-device intelligence…"
        progress.isPhotoIndexing || progress.isTextIndexing -> "Learning your content…"
        allReady -> "Ready on this device"
        entries.any { it.state == ModelLifecycleState.InitializationFailed } -> "Needs attention"
        else -> "Getting ready…"
    }

    Surface(modifier = modifier.fillMaxSize(), color = c.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            OmniTopBar(
                title = "On-device intelligence",
                subtitle = "Built into OmniSense · works offline",
                onBack = onBack,
            )
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // Single calm readiness hero
                    item {
                        OmniCard(modifier = Modifier.fillMaxWidth(), containerColor = c.elevatedSurface) {
                            Column(
                                modifier = Modifier.padding(20.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                val reduceMotion = OmniTheme.reduceMotion
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    AnimatedContent(
                                        targetState = allReady && !progress.isRunning,
                                        transitionSpec = {
                                            if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                            else (fadeIn(tween(OmniMotion.Duration.Quick)) + scaleIn(initialScale = 0.78f, animationSpec = OmniSpring.emphasis())) togetherWith
                                                fadeOut(tween(OmniMotion.Duration.Micro))
                                        },
                                        label = "intel_ready_icon",
                                    ) { done ->
                                        Icon(
                                            if (done) Icons.Outlined.CheckCircle else Icons.Outlined.Lock,
                                            contentDescription = null,
                                            tint = if (done) c.success else c.accent,
                                        )
                                    }
                                    AnimatedContent(
                                        targetState = headlineState,
                                        transitionSpec = {
                                            if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                            else fadeIn(tween(OmniMotion.Duration.Quick)) togetherWith fadeOut(tween(OmniMotion.Duration.Micro))
                                        },
                                        label = "intel_headline",
                                    ) { label ->
                                        Text(label, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                                    }
                                }
                                Text(
                                    "Your photos, screenshots, and documents are understood privately on your phone. Nothing downloads separately and nothing leaves your device.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                                if (progress.isPreparingEngine) {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
                                }
                            }
                        }
                    }

                    // Human-friendly capability rows (grouped, zero tech jargon)
                    item {
                        OmniGroupedSurface {
                            entries.forEachIndexed { idx, entry ->
                                val isSiglip = entry.descriptor.id == CentralModelRegistry.SIGLIP_BASE_P16_224.id
                                val isIndexing = if (isSiglip) progress.isPhotoIndexing else progress.isTextIndexing
                                val done = if (isSiglip) progress.photosIndexed else progress.textsIndexed
                                val total = if (isSiglip) progress.photosTotal else progress.textsTotal
                                val icon = if (isSiglip) Icons.Outlined.ImageSearch else Icons.Outlined.Description
                                val tint = if (isSiglip) c.typeImage else c.typeDoc
                                val title = if (isSiglip) "Find photos by description" else "Search inside documents"
                                val desc = if (isSiglip) {
                                    "Search images using everyday words instead of filenames."
                                } else {
                                    "Find PDFs, notes, and screenshots by meaning even when exact words differ."
                                }

                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        OmniCategoryBadge(icon = icon, tint = tint, size = 42.dp, iconSize = 21.dp)
                                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                            Text(desc, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                        }
                                    }
                                    when {
                                        entry.error != null -> Text(entry.error!!.message, style = MaterialTheme.typography.labelSmall, color = c.error)
                                        isIndexing -> {
                                            val noun = if (isSiglip) "photos" else "items"
                                            val targetProg = if (total > 0) (done.toFloat() / total.toFloat()).coerceIn(0f, 1f) else 0f
                                            val smoothProg by animateFloatAsState(
                                                targetValue = targetProg,
                                                animationSpec = if (OmniTheme.reduceMotion) tween(0) else OmniSpring.soft(),
                                                label = "cap_progress",
                                            )
                                            Text(
                                                "Reading $noun · $done of $total",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = c.textPrimary,
                                            )
                                            LinearProgressIndicator(
                                                progress = { smoothProg },
                                                modifier = Modifier.fillMaxWidth(),
                                                color = tint,
                                                trackColor = c.divider,
                                            )
                                        }
                                        entry.state == ModelLifecycleState.Ready -> {
                                            val noun = if (isSiglip) "photos" else "documents & notes"
                                            val status = if (total > 0) "Ready · $done of $total $noun analyzed" else "Ready offline"
                                            Text(status, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = c.success)
                                        }
                                        else -> Text("Preparing…", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                                    }
                                }
                                if (idx < entries.lastIndex) OmniHairlineDivider(startIndent = 72.dp)
                            }
                        }
                    }

                    // Single clear action
                    item {
                        OmniSecondaryButton(
                            text = if (progress.isRunning) "Updating…" else "Scan for new items",
                            enabled = !progress.isRunning,
                            onClick = {
                                viewModel.refreshSmartIndex()
                                toast?.show("Checking for new photos & documents…")
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    // Technical details tucked calmly behind Advanced information
                    item {
                        OmniGroupedSurface {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { showAdvanced = !showAdvanced }.padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("Advanced information", style = MaterialTheme.typography.titleSmall, color = c.textSecondary)
                                    OmniExpandChevron(
                                        expanded = showAdvanced,
                                        contentDescription = if (showAdvanced) "Hide advanced information" else "Show advanced information",
                                        tint = c.textTertiary,
                                    )
                                }
                                AnimatedVisibility(
                                    visible = showAdvanced,
                                    enter = fadeIn(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Quick)) +
                                        expandVertically(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedDecel)),
                                    exit = fadeOut(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Micro)) +
                                        shrinkVertically(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedAccel)),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val totalBundled = CentralModelRegistry.ALL.sumOf { it.bundledSizeBytes }
                                        Text(
                                            "Built-in engine footprint: ${OmniFormatters.formatBytes(totalBundled)} (ONNX Runtime Android, MIT)",
                                            style = OmniMonoStyle,
                                            color = c.textTertiary,
                                        )
                                        caps?.let {
                                            Text(
                                                "ABI: ${it.primaryAbi} · RAM: ${OmniFormatters.formatBytes(it.totalRamBytes)} (${OmniFormatters.formatBytes(it.availableRamBytes)} free) · API ${it.sdkInt}",
                                                style = OmniMonoStyle,
                                                color = c.textTertiary,
                                            )
                                        }
                                        CentralModelRegistry.ALL.forEach { spec ->
                                            Text(
                                                "${spec.sourceModelName} · v${spec.version} · ${spec.embeddingDim}-dim INT8 · ${spec.licenseIdentifier}",
                                                style = OmniMonoStyle,
                                                color = c.textTertiary,
                                            )
                                        }
                                        OmniSecondaryButton(
                                            text = "Rebuild search index",
                                            enabled = !progress.isRunning,
                                            onClick = {
                                                viewModel.rebuildSmartIndex()
                                                toast?.show("Rebuilding photo & document index…")
                                            },
                                            modifier = Modifier.padding(top = 6.dp),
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
