package com.omnisense.feature.indexing

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.omnisense.core.domain.CompatibilityStatus
import com.omnisense.core.domain.DeviceCapabilitySnapshot
import com.omnisense.core.domain.DeviceCompatibilityEvaluator
import com.omnisense.core.domain.ModelLifecycleState
import com.omnisense.core.domain.ModelManagerEntry
import com.omnisense.core.domain.ModelManagerRepository
import com.omnisense.core.domain.PhotoEmbeddingProgress
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniPrimaryButton
import com.omnisense.core.ui.OmniSecondaryButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ModelPacksViewModel @Inject constructor(
    private val repo: ModelManagerRepository,
) : ViewModel() {

    val downloadsSupported: Boolean get() = repo.downloadsSupported

    val entries: StateFlow<List<ModelManagerEntry>> = repo.observeEntries()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val capabilities: StateFlow<DeviceCapabilitySnapshot?> = repo.observeDeviceCapabilities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val photoEmbedProgress: StateFlow<PhotoEmbeddingProgress> = repo.observePhotoEmbeddingProgress()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhotoEmbeddingProgress())

    fun reindexPhotos() = repo.triggerPhotoEmbeddingIndex()

    fun startOrResume(modelId: String, allowMetered: Boolean, onMsg: (String) -> Unit) {
        viewModelScope.launch {
            val res = repo.startOrResumeDownload(modelId, allowMetered)
            if (res.isFailure) {
                onMsg(res.exceptionOrNull()?.message ?: "Download could not start")
            }
        }
    }

    fun pause(modelId: String) = repo.pauseDownload(modelId)
    fun cancel(modelId: String) = repo.cancelDownload(modelId)
    fun remove(modelId: String) {
        viewModelScope.launch { repo.removeModel(modelId) }
    }

    fun importLocal(modelId: String, uri: String, onMsg: (String) -> Unit) {
        viewModelScope.launch {
            val res = repo.importLocalFile(modelId, uri)
            onMsg(
                res.fold(
                    onSuccess = { "Verified and installed locally." },
                    onFailure = { it.message ?: "Couldn't verify selected file." },
                )
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ModelPacksScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ModelPacksViewModel = hiltViewModel(),
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    val caps by viewModel.capabilities.collectAsStateWithLifecycle()
    val photoProgress by viewModel.photoEmbedProgress.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var pendingImportId by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<ModelManagerEntry?>(null) }
    var confirmLicense by remember { mutableStateOf<ModelManagerEntry?>(null) }
    var showAdvanced by remember { mutableStateOf(false) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val id = pendingImportId
        pendingImportId = null
        if (uri != null && id != null) {
            viewModel.importLocal(id, uri.toString()) { msg -> scope.launch { snackbar.showSnackbar(msg) } }
        }
    }

    val totalInstalledBytes = entries.sumOf { it.installedSizeBytes }
    val tier = caps?.let { DeviceCompatibilityEvaluator.classifyTier(it) }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = c.background,
        snackbarHost = { SnackbarHost(snackbar) },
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
                        Text("AI models & storage", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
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
                // Plain-English device capability summary
                item {
                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                tier?.let { "This device: ${it.displayLabel}" } ?: "Checking device…",
                                style = MaterialTheme.typography.titleSmall,
                                color = c.textPrimary,
                            )
                            tier?.let {
                                Text(it.summary, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            }
                            Text(
                                buildString {
                                    append("Installed packs: ${OmniFormatters.formatBytes(totalInstalledBytes)}")
                                    caps?.let { append(" · Free space: ${OmniFormatters.formatBytes(it.freeStorageBytes)}") }
                                },
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = c.textTertiary,
                            )
                            if (!viewModel.downloadsSupported) {
                                Text(
                                    "Offline air-gapped edition: automatic downloads are disabled. Core search, OCR, PDF, and duplicates work with no downloads.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.warning,
                                )
                            }
                        }
                    }
                }

                items(entries, key = { it.descriptor.id }) { entry ->
                    val spec = entry.descriptor
                    val isReady = entry.state == ModelLifecycleState.Ready
                    val isBusy = entry.state in setOf(
                        ModelLifecycleState.Queued, ModelLifecycleState.Downloading,
                        ModelLifecycleState.Verifying, ModelLifecycleState.Installing,
                    )
                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = when {
                                        isReady -> Icons.Outlined.CheckCircle
                                        entry.compatibility.status == CompatibilityStatus.UNSUPPORTED_DEVICE -> Icons.Outlined.WarningAmber
                                        else -> Icons.Outlined.Memory
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        isReady -> c.success
                                        entry.compatibility.status == CompatibilityStatus.UNSUPPORTED_DEVICE -> c.warning
                                        else -> c.accent
                                    },
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(spec.displayName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                    Text(
                                        "${spec.qualityTierLabel} · ${OmniFormatters.formatBytes(spec.downloadSizeBytes)} download · ${spec.licenseIdentifier}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = c.textTertiary,
                                    )
                                }
                            }
                            Text(spec.shortDescription, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)

                            if (isReady) {
                                Text(
                                    "Ready for offline use · ${OmniFormatters.formatBytes(entry.installedSizeBytes)} on device",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = c.success,
                                )
                                if (spec.id == CentralModelRegistry.CLIP_VIT_B32.id) {
                                    if (photoProgress.isRunning) {
                                        Text(
                                            "Analyzing photos for description search · ${photoProgress.indexedCount} / ${photoProgress.totalCount}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = c.textPrimary,
                                        )
                                        LinearProgressIndicator(
                                            progress = {
                                                if (photoProgress.totalCount > 0) {
                                                    (photoProgress.indexedCount.toFloat() / photoProgress.totalCount.toFloat()).coerceIn(0f, 1f)
                                                } else 0f
                                            },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = c.accent,
                                            trackColor = c.divider,
                                        )
                                    } else if (photoProgress.totalCount > 0) {
                                        Text(
                                            "${photoProgress.indexedCount} photos indexed for description search",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = c.textSecondary,
                                        )
                                    }
                                }
                            } else if (isBusy) {
                                val statusLine = when (entry.state) {
                                    ModelLifecycleState.Verifying -> "Checking file integrity…"
                                    ModelLifecycleState.Installing -> "Getting everything ready…"
                                    ModelLifecycleState.Queued -> "Preparing download…"
                                    else -> buildString {
                                        append("Downloading ${OmniFormatters.formatBytes(entry.progress.downloadedBytes)} / ${OmniFormatters.formatBytes(entry.progress.totalBytes)}")
                                        if (entry.progress.speedBytesPerSec > 0L) {
                                            append(" · ${OmniFormatters.formatBytes(entry.progress.speedBytesPerSec)}/s")
                                        }
                                    }
                                }
                                Text(statusLine, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = c.textPrimary)
                                val frac = entry.progress.fraction
                                if (frac != null && entry.state == ModelLifecycleState.Downloading) {
                                    LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
                                } else {
                                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
                                }
                            } else if (entry.compatibility.status == CompatibilityStatus.UNSUPPORTED_DEVICE ||
                                entry.compatibility.status == CompatibilityStatus.INSUFFICIENT_STORAGE
                            ) {
                                Text(entry.compatibility.detail, style = MaterialTheme.typography.labelSmall, color = c.warning)
                            }

                            entry.error?.let { err ->
                                val tint = if (entry.state == ModelLifecycleState.WaitingForWifi || entry.state == ModelLifecycleState.WaitingForNetwork) {
                                    c.warning
                                } else {
                                    c.error
                                }
                                Text(err.message, style = MaterialTheme.typography.labelSmall, color = tint)
                            }

                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                when {
                                    isBusy -> {
                                        if (entry.state == ModelLifecycleState.Downloading) {
                                            OmniSecondaryButton("Pause", onClick = { viewModel.pause(spec.id) })
                                        }
                                        TextButton(onClick = { viewModel.cancel(spec.id) }) { Text("Cancel", color = c.textTertiary) }
                                    }
                                    entry.state == ModelLifecycleState.Paused -> {
                                        OmniPrimaryButton("Resume", onClick = {
                                            viewModel.startOrResume(spec.id, false) { msg -> scope.launch { snackbar.showSnackbar(msg) } }
                                        })
                                        TextButton(onClick = { viewModel.cancel(spec.id) }) { Text("Cancel", color = c.textTertiary) }
                                    }
                                    entry.state == ModelLifecycleState.WaitingForWifi -> {
                                        OmniPrimaryButton("Use mobile data", onClick = {
                                            viewModel.startOrResume(spec.id, true) { msg -> scope.launch { snackbar.showSnackbar(msg) } }
                                        })
                                    }
                                    isReady -> {
                                        if (spec.id == CentralModelRegistry.CLIP_VIT_B32.id && !photoProgress.isRunning) {
                                            OmniSecondaryButton("Index photos", onClick = viewModel::reindexPhotos)
                                        }
                                        TextButton(onClick = { confirmRemove = entry }) { Text("Remove", color = c.error) }
                                    }
                                    viewModel.downloadsSupported && entry.compatibility.status != CompatibilityStatus.UNSUPPORTED_DEVICE &&
                                        entry.compatibility.status != CompatibilityStatus.INSUFFICIENT_STORAGE -> {
                                        OmniPrimaryButton("Set up", onClick = {
                                            if (spec.requiresLicenseAcceptance) {
                                                confirmLicense = entry
                                            } else {
                                                viewModel.startOrResume(spec.id, false) { msg -> scope.launch { snackbar.showSnackbar(msg) } }
                                            }
                                        })
                                    }
                                }
                            }
                        }
                    }
                }

                // Collapsed Advanced disclosure (ordinary users never need manual file import!)
                item {
                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().clickable { showAdvanced = !showAdvanced }.padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Advanced & diagnostics", style = MaterialTheme.typography.titleSmall, color = c.textSecondary)
                                Icon(
                                    imageVector = if (showAdvanced) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = if (showAdvanced) "Collapse advanced" else "Expand advanced",
                                    tint = c.textTertiary,
                                )
                            }
                            AnimatedVisibility(visible = showAdvanced) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    caps?.let {
                                        Text(
                                            "ABI: ${it.primaryAbi} · RAM: ${OmniFormatters.formatBytes(it.totalRamBytes)} (${OmniFormatters.formatBytes(it.availableRamBytes)} free) · API ${it.sdkInt}",
                                            style = OmniMonoStyle,
                                            color = c.textTertiary,
                                        )
                                    }
                                    Text(
                                        "For air-gapped setups, you can import a local model file manually:",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.textTertiary,
                                    )
                                    entries.forEach { entry ->
                                        TextButton(onClick = {
                                            pendingImportId = entry.descriptor.id
                                            filePicker.launch(arrayOf("*/*"))
                                        }) {
                                            Text("Import file for ${entry.descriptor.displayName}", color = c.accent)
                                        }
                                    }
                                    Text(
                                        "Note: MobileCLIP / MobileCLIP2 are excluded due to Apple's non-commercial license.",
                                        style = MaterialTheme.typography.labelSmall,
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

    confirmLicense?.let { entry ->
        val spec = entry.descriptor
        AlertDialog(
            onDismissRequest = { confirmLicense = null },
            containerColor = c.elevatedSurface,
            title = { Text("License & download info", color = c.textPrimary) },
            text = {
                Text(
                    buildString {
                        append("Downloads ${OmniFormatters.formatBytes(spec.downloadSizeBytes)} over HTTPS from Hugging Face (verified before install). ")
                        spec.licenseDisclosure?.let { append(it) }
                    },
                    color = c.textSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = spec.id
                    confirmLicense = null
                    viewModel.startOrResume(id, false) { msg -> scope.launch { snackbar.showSnackbar(msg) } }
                }) { Text("Accept & download", color = c.accent) }
            },
            dismissButton = {
                TextButton(onClick = { confirmLicense = null }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }

    confirmRemove?.let { entry ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            containerColor = c.elevatedSurface,
            title = { Text("Remove ${entry.descriptor.displayName}?", color = c.textPrimary) },
            text = {
                Text(
                    "Frees ${OmniFormatters.formatBytes(entry.installedSizeBytes)}. Your personal files, search index, and saved creations are never deleted.",
                    color = c.textSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = entry.descriptor.id
                    confirmRemove = null
                    viewModel.remove(id)
                }) { Text("Remove", color = c.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = null }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }
}
