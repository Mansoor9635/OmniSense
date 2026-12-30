package com.omnisense.feature.indexing

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import com.omnisense.core.domain.ModelPackInfo
import com.omnisense.core.domain.ModelPackRepository
import com.omnisense.core.domain.ModelPackState
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniSecondaryButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ModelPacksViewModel @Inject constructor(
    private val repo: ModelPackRepository,
) : ViewModel() {

    val packs: StateFlow<List<ModelPackInfo>> = repo.observePacks()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _busyPackId = MutableStateFlow<String?>(null)
    val busyPackId: StateFlow<String?> = _busyPackId.asStateFlow()

    fun importPack(packId: String, uri: String, onMessage: (String) -> Unit) {
        viewModelScope.launch {
            _busyPackId.value = packId
            val res = repo.importLocalOnnxPack(packId, uri)
            _busyPackId.value = null
            onMessage(
                res.fold(
                    onSuccess = { "Verified and installed ${it.spec.displayName}" },
                    onFailure = { it.message ?: "Could not verify ONNX pack" },
                )
            )
        }
    }

    fun removePack(packId: String) {
        viewModelScope.launch { repo.removePack(packId) }
    }
}

@Composable
fun ModelPacksScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ModelPacksViewModel = hiltViewModel(),
) {
    val packs by viewModel.packs.collectAsStateWithLifecycle()
    val busyPackId by viewModel.busyPackId.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    var pendingImportPackId by remember { mutableStateOf<String?>(null) }
    var confirmRemove by remember { mutableStateOf<ModelPackInfo?>(null) }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val pid = pendingImportPackId
        pendingImportPackId = null
        if (uri != null && pid != null) {
            viewModel.importPack(pid, uri.toString()) { msg ->
                scope.launch { snackbar.showSnackbar(msg) }
            }
        }
    }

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
                        Text("Local AI model packs", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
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
                    Surface(shape = OmniTheme.radii.card, color = c.elevatedSurface, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "This offline build has zero internet permission. Import approved ONNX (.onnx) model files from local storage — every file is SHA-256 hashed and graph-validated before activation. Filename, OCR, QR, PDF, and duplicate search work without any pack.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                            modifier = Modifier.padding(14.dp),
                        )
                    }
                }

                items(packs, key = { it.spec.packId }) { info ->
                    val installed = info.state == ModelPackState.VERIFIED || info.state == ModelPackState.UNVERIFIED_LOCAL
                    val busy = busyPackId == info.spec.packId
                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Outlined.Memory, contentDescription = null, tint = if (installed) c.success else c.accent, modifier = Modifier.size(22.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(info.spec.displayName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                    Text("${info.spec.license} · v${info.spec.version} · ~${info.spec.approxSizeMb} MB", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                                }
                                if (installed) {
                                    Icon(Icons.Outlined.CheckCircle, contentDescription = "Installed", tint = c.success, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text(info.spec.purpose, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                            Text("Source: ${info.spec.sourceHint}", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                            if (info.computedSha256Hex != null) {
                                Text(
                                    "SHA-256: ${info.computedSha256Hex!!.take(16)}… · ${OmniFormatters.formatBytes(info.installedSizeBytes)}",
                                    style = OmniMonoStyle,
                                    color = c.textTertiary,
                                )
                            }
                            info.statusNote?.let { note ->
                                Text(note, style = MaterialTheme.typography.labelSmall, color = c.success)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OmniSecondaryButton(
                                    text = if (busy) "Verifying…" else if (installed) "Replace .onnx" else "Import .onnx",
                                    enabled = !busy,
                                    onClick = {
                                        pendingImportPackId = info.spec.packId
                                        filePicker.launch(arrayOf("*/*"))
                                    },
                                )
                                if (installed) {
                                    TextButton(onClick = { confirmRemove = info }) {
                                        Text("Remove", color = c.error)
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Text(
                        "Licensing note: MobileCLIP / MobileCLIP2 are excluded because their weights use Apple’s non-commercial research license.",
                        style = MaterialTheme.typography.labelSmall,
                        color = c.textTertiary,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
    }

    confirmRemove?.let { info ->
        AlertDialog(
            onDismissRequest = { confirmRemove = null },
            containerColor = c.elevatedSurface,
            title = { Text("Remove ${info.spec.displayName}?", color = c.textPrimary) },
            text = { Text("Deletes the local model file and its cached embeddings. Your personal files and OCR index stay intact.", color = c.textSecondary) },
            confirmButton = {
                TextButton(onClick = {
                    val id = info.spec.packId
                    confirmRemove = null
                    viewModel.removePack(id)
                }) { Text("Remove", color = c.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemove = null }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }
}
