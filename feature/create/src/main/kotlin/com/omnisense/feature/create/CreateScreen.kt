package com.omnisense.feature.create

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniMonoStyle
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.CentralModelRegistry
import com.omnisense.core.domain.CompatibilityStatus
import com.omnisense.core.domain.CreationQuality
import com.omnisense.core.domain.CreationStyle
import com.omnisense.core.domain.GeneratedCreation
import com.omnisense.core.domain.GenerationUiState
import com.omnisense.core.domain.ImageGenerationRepository
import com.omnisense.core.domain.ModelLifecycleState
import com.omnisense.core.domain.ModelManagerEntry
import com.omnisense.core.domain.ModelManagerRepository
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniPrimaryButton
import com.omnisense.core.ui.OmniSecondaryButton
import com.omnisense.core.ui.OmniSectionHeader
import com.omnisense.core.ui.SearchScopeChip
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

private val EXAMPLE_PROMPTS = listOf(
    "A misty mountain village at sunrise, warm golden light",
    "Minimal matte ceramic mug on a dark slate table",
    "Watercolor painting of a quiet rainy street at dusk",
    "Cozy wooden reading room with soft lamp light",
    "Fresh espresso poured into a glass cup, studio shot",
    "Stylized floating botanical greenhouse above clouds",
)

@HiltViewModel
class CreateViewModel @Inject constructor(
    private val modelManager: ModelManagerRepository,
    private val genRepo: ImageGenerationRepository,
) : ViewModel() {

    val downloadsSupported: Boolean get() = modelManager.downloadsSupported

    val sdEntry: StateFlow<ModelManagerEntry?> = modelManager.observeEntries()
        .map { list -> list.firstOrNull { it.descriptor.id == CentralModelRegistry.SD15_MEDIAPIPE.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val genState: StateFlow<GenerationUiState> = genRepo.observeState()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), GenerationUiState.Idle)

    val recentCreations: StateFlow<List<GeneratedCreation>> = genRepo.observeRecentCreations()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var genJob: Job? = null

    fun startSetup(allowMetered: Boolean = false) {
        viewModelScope.launch {
            modelManager.startOrResumeDownload(CentralModelRegistry.SD15_MEDIAPIPE.id, allowMetered)
        }
    }

    fun pauseSetup() = modelManager.pauseDownload(CentralModelRegistry.SD15_MEDIAPIPE.id)
    fun cancelSetup() = modelManager.cancelDownload(CentralModelRegistry.SD15_MEDIAPIPE.id)

    fun generate(prompt: String, style: CreationStyle, quality: CreationQuality, seedText: String) {
        genJob?.cancel()
        val parsedSeed = seedText.trim().toIntOrNull()?.takeIf { it > 0 }
        genJob = viewModelScope.launch {
            genRepo.generate(prompt, style, quality, parsedSeed)
        }
    }

    fun cancelGeneration() {
        genRepo.cancel()
        genJob?.cancel()
    }

    fun deleteCreation(id: String) {
        viewModelScope.launch { genRepo.deleteCreation(id) }
    }
}

@Composable
fun CreateScreen(
    onOpenModelsManager: () -> Unit,
    onEditLocalPhoto: (uriString: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: CreateViewModel = hiltViewModel(),
) {
    val sdEntry by viewModel.sdEntry.collectAsStateWithLifecycle()
    val genState by viewModel.genState.collectAsStateWithLifecycle()
    val creations by viewModel.recentCreations.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var prompt by rememberSaveable { mutableStateOf("") }
    var style by rememberSaveable { mutableStateOf(CreationStyle.NONE) }
    var quality by rememberSaveable { mutableStateOf(CreationQuality.BALANCED) }
    var seedText by rememberSaveable { mutableStateOf("") }
    var showAdvanced by rememberSaveable { mutableStateOf(false) }
    var showLicenseDialog by remember { mutableStateOf(false) }
    var selectedCreation by remember { mutableStateOf<GeneratedCreation?>(null) }

    val editPhotoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onEditLocalPhoto(uri.toString())
    }

    val activeEntry = sdEntry
    val isReady = activeEntry?.state == ModelLifecycleState.Ready

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = c.background,
        snackbarHost = { SnackbarHost(snackbar) },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.fillMaxSize().widthIn(max = 760.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Create", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.success, modifier = Modifier.size(14.dp))
                            Text(
                                "Runs privately on this device once set up. Prompts never leave your phone.",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textSecondary,
                            )
                        }
                    }
                }

                // Consumer-friendly Setup / Compatibility / Ready Gate
                if (!isReady && activeEntry != null) {
                    item {
                        CreateSetupCard(
                            entry = activeEntry,
                            downloadsSupported = viewModel.downloadsSupported,
                            onSetUp = { showLicenseDialog = true },
                            onResume = { viewModel.startSetup(allowMetered = false) },
                            onResumeMetered = { viewModel.startSetup(allowMetered = true) },
                            onPause = viewModel::pauseSetup,
                            onCancel = viewModel::cancelSetup,
                            onManageStorage = onOpenModelsManager,
                        )
                    }
                }

                // Real Prompt Workspace (enabled when ready)
                item {
                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("Describe your image", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            OutlinedTextField(
                                value = prompt,
                                onValueChange = { prompt = it },
                                modifier = Modifier.fillMaxWidth(),
                                minLines = 3,
                                maxLines = 5,
                                placeholder = {
                                    Text("e.g., A quiet mountain village at sunrise", color = c.textTertiary)
                                },
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedBorderColor = c.accent,
                                    unfocusedBorderColor = c.divider,
                                    focusedTextColor = c.textPrimary,
                                    unfocusedTextColor = c.textPrimary,
                                    cursorColor = c.accent,
                                ),
                                shape = OmniTheme.radii.card,
                            )

                            // Tappable prompt ideas (never auto-inserted)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(EXAMPLE_PROMPTS) { idea ->
                                    Surface(
                                        modifier = Modifier.clip(OmniTheme.radii.chip).clickable { prompt = idea },
                                        shape = OmniTheme.radii.chip,
                                        color = c.elevatedSurface,
                                        border = BorderStroke(1.dp, c.divider.copy(alpha = 0.7f)),
                                    ) {
                                        Text(
                                            idea.take(32) + if (idea.length > 32) "…" else "",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.textSecondary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                        )
                                    }
                                }
                            }

                            Text("Style", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CreationStyle.entries.forEach { st ->
                                    SearchScopeChip(st.label, style == st, { style = st })
                                }
                            }

                            Text("Quality (512×512 · Stable Diffusion 1.5)", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                CreationQuality.entries.forEach { q ->
                                    SearchScopeChip(q.label, quality == q, { quality = q })
                                }
                            }
                            Text(quality.summary, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)

                            // Progressive disclosure for Seed
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(OmniTheme.radii.sm)
                                    .clickable { showAdvanced = !showAdvanced }
                                    .padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Advanced options", style = MaterialTheme.typography.labelMedium, color = c.textSecondary)
                                Icon(
                                    imageVector = if (showAdvanced) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                    contentDescription = if (showAdvanced) "Hide advanced options" else "Show advanced options",
                                    tint = c.textTertiary,
                                )
                            }
                            AnimatedVisibility(visible = showAdvanced) {
                                OutlinedTextField(
                                    value = seedText,
                                    onValueChange = { s -> seedText = s.filter { it.isDigit() }.take(9) },
                                    singleLine = true,
                                    label = { Text("Seed (optional — reuse to reproduce)") },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = c.accent,
                                        unfocusedBorderColor = c.divider,
                                        focusedTextColor = c.textPrimary,
                                        unfocusedTextColor = c.textPrimary,
                                    ),
                                )
                            }

                            val isRunning = genState is GenerationUiState.Preparing || genState is GenerationUiState.Running
                            if (isRunning) {
                                val (stage, frac) = when (val gs = genState) {
                                    is GenerationUiState.Preparing -> gs.message to null
                                    is GenerationUiState.Running -> gs.stage to gs.progress
                                    else -> "Working…" to null
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(stage, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                                    if (frac != null) {
                                        LinearProgressIndicator(
                                            progress = { frac.coerceIn(0f, 1f) },
                                            modifier = Modifier.fillMaxWidth(),
                                            color = c.accent,
                                            trackColor = c.divider,
                                        )
                                    } else {
                                        LinearProgressIndicator(
                                            modifier = Modifier.fillMaxWidth(),
                                            color = c.accent,
                                            trackColor = c.divider,
                                        )
                                    }
                                    OmniSecondaryButton(
                                        text = "Cancel",
                                        onClick = viewModel::cancelGeneration,
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            } else {
                                OmniPrimaryButton(
                                    text = if (isReady) "Create image" else "Set up image creation first",
                                    enabled = isReady && prompt.isNotBlank(),
                                    onClick = { viewModel.generate(prompt, style, quality, seedText) },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }

                            if (genState is GenerationUiState.Error) {
                                val err = (genState as GenerationUiState.Error).error
                                Surface(shape = OmniTheme.radii.chip, color = c.elevatedSurface, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(err.title, style = MaterialTheme.typography.titleSmall, color = c.error)
                                        Text(err.message, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                    }
                                }
                            }
                        }
                    }
                }

                // Latest Generated Output Card
                if (genState is GenerationUiState.Success) {
                    val item = (genState as GenerationUiState.Success).creation
                    item {
                        CreationResultCard(
                            item = item,
                            onSave = { format ->
                                scope.launch {
                                    val msg = saveCreationToGallery(context, item, format)
                                    snackbar.showSnackbar(msg)
                                }
                            },
                            onShare = { shareCreation(context, item) },
                            onRegenerate = { viewModel.generate(item.prompt, style, quality, "") },
                        )
                    }
                }

                // Honest Edit a Photo card (zero-permission Photo Picker -> real local redaction; NO fake AI filter!)
                item {
                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(Icons.Outlined.PhotoLibrary, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
                                Text("Edit a photo privately", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            }
                            Text(
                                "Pick any photo without granting full library access to blackout or pixelate sensitive areas and save a safe copy. Note: AI prompt-based photo restyling (image-to-image) is not available with the SD 1.5 Text-to-Image pack because it omits the VAE encoder.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
                            OmniSecondaryButton(
                                text = "Choose photo to redact",
                                onClick = {
                                    editPhotoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                            )
                        }
                    }
                }

                // Recent Creations Library
                item { OmniSectionHeader("Recent creations", trailingText = if (creations.isNotEmpty()) "${creations.size}" else null) }
                if (creations.isEmpty()) {
                    item {
                        OmniEmptyState(
                            icon = Icons.Outlined.Palette,
                            title = "Nothing here yet",
                            message = "Images you create will be saved privately in OmniSense and appear here.",
                        )
                    }
                } else {
                    val rows = creations.chunked(2)
                    items(rows.size) { idx ->
                        val pair = rows[idx]
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            pair.forEach { item ->
                                OmniCard(modifier = Modifier.weight(1f), onClick = { selectedCreation = item }) {
                                    Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        AsyncImage(
                                            model = ImageRequest.Builder(context).data(File(item.filePath)).size(420).build(),
                                            contentDescription = item.prompt,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(OmniTheme.radii.sm),
                                        )
                                        Text(item.prompt, style = MaterialTheme.typography.labelSmall, color = c.textPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                    }
                                }
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }

    if (showLicenseDialog && activeEntry != null) {
        val spec = activeEntry.descriptor
        AlertDialog(
            onDismissRequest = { showLicenseDialog = false },
            containerColor = c.elevatedSurface,
            title = { Text("Set up image creation?", color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "One-time download of ${OmniFormatters.formatBytes(spec.downloadSizeBytes)} (~${OmniFormatters.formatBytes(spec.requiredStorageBytes)} free space needed while unpacking). Wi-Fi is recommended.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                    spec.licenseDisclosure?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showLicenseDialog = false
                    viewModel.startSetup(allowMetered = false)
                }) { Text("Download on Wi-Fi", color = c.accent) }
            },
            dismissButton = {
                TextButton(onClick = { showLicenseDialog = false }) { Text("Not now", color = c.textSecondary) }
            },
        )
    }

    selectedCreation?.let { item ->
        AlertDialog(
            onDismissRequest = { selectedCreation = null },
            containerColor = c.elevatedSurface,
            title = { Text("Creation details", color = c.textPrimary) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    AsyncImage(
                        model = ImageRequest.Builder(context).data(File(item.filePath)).build(),
                        contentDescription = item.prompt,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(OmniTheme.radii.sm),
                    )
                    Text(item.prompt, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
                    Text(
                        "Seed ${item.seed} · ${item.steps} steps · ${item.width}×${item.height} · ${item.styleLabel}",
                        style = OmniMonoStyle,
                        color = c.textTertiary,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch {
                        snackbar.showSnackbar(saveCreationToGallery(context, item, Bitmap.CompressFormat.PNG))
                    }
                }) { Text("Save PNG", color = c.accent) }
            },
            dismissButton = {
                Row {
                    TextButton(onClick = { shareCreation(context, item) }) { Text("Share", color = c.textPrimary) }
                    TextButton(onClick = {
                        val id = item.id
                        selectedCreation = null
                        viewModel.deleteCreation(id)
                    }) { Text("Delete", color = c.error) }
                }
            },
        )
    }
}

@Composable
private fun CreateSetupCard(
    entry: ModelManagerEntry,
    downloadsSupported: Boolean,
    onSetUp: () -> Unit,
    onResume: () -> Unit,
    onResumeMetered: () -> Unit,
    onPause: () -> Unit,
    onCancel: () -> Unit,
    onManageStorage: () -> Unit,
) {
    val c = OmniTheme.colors
    OmniCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(
                    imageVector = if (entry.compatibility.status == CompatibilityStatus.UNSUPPORTED_DEVICE) Icons.Outlined.WarningAmber else Icons.Outlined.Download,
                    contentDescription = null,
                    tint = if (entry.compatibility.status == CompatibilityStatus.UNSUPPORTED_DEVICE) c.warning else c.accent,
                    modifier = Modifier.size(22.dp),
                )
                Column {
                    Text("Create privately on your device", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(entry.compatibility.headline, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                }
            }
            Text(entry.compatibility.detail, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)

            when (entry.state) {
                ModelLifecycleState.Downloading, ModelLifecycleState.Queued, ModelLifecycleState.Verifying, ModelLifecycleState.Installing -> {
                    val label = when (entry.state) {
                        ModelLifecycleState.Verifying -> "Checking files…"
                        ModelLifecycleState.Installing -> "Getting everything ready…"
                        ModelLifecycleState.Queued -> "Preparing download…"
                        else -> "Downloading · ${OmniFormatters.formatBytes(entry.progress.downloadedBytes)} of ${OmniFormatters.formatBytes(entry.progress.totalBytes)}"
                    }
                    Text(label, style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"), color = c.textPrimary)
                    val frac = entry.progress.fraction
                    if (frac != null && entry.state == ModelLifecycleState.Downloading) {
                        LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (entry.state == ModelLifecycleState.Downloading) {
                            OmniSecondaryButton("Pause", onClick = onPause)
                        }
                        TextButton(onClick = onCancel) { Text("Cancel", color = c.textTertiary) }
                    }
                }
                ModelLifecycleState.Paused -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OmniPrimaryButton("Resume", onClick = onResume)
                        TextButton(onClick = onCancel) { Text("Cancel", color = c.textTertiary) }
                    }
                }
                ModelLifecycleState.WaitingForWifi -> {
                    Text(entry.error?.message ?: "Connect to Wi-Fi to start this download.", style = MaterialTheme.typography.labelSmall, color = c.warning)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OmniPrimaryButton("Use mobile data", onClick = onResumeMetered)
                        TextButton(onClick = onCancel) { Text("Wait for Wi-Fi", color = c.textSecondary) }
                    }
                }
                ModelLifecycleState.UnsupportedDevice -> {
                    Text("Search, OCR, PDFs, duplicates, and redaction remain fully available on this device.", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                }
                ModelLifecycleState.InsufficientStorage -> {
                    OmniSecondaryButton("Manage AI storage", onClick = onManageStorage)
                }
                else -> {
                    if (downloadsSupported) {
                        OmniPrimaryButton(
                            text = "Set up image creation (${OmniFormatters.formatBytes(entry.descriptor.downloadSizeBytes)})",
                            onClick = onSetUp,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    } else {
                        Text(
                            "This air-gapped offline edition disables automatic downloads. Manage local packs in Settings → AI models & storage.",
                            style = MaterialTheme.typography.labelSmall,
                            color = c.textTertiary,
                        )
                        OmniSecondaryButton("Open AI models & storage", onClick = onManageStorage)
                    }
                }
            }
            entry.error?.let { err ->
                if (entry.state != ModelLifecycleState.WaitingForWifi) {
                    Text(err.message, style = MaterialTheme.typography.labelSmall, color = c.error)
                }
            }
        }
    }
}

@Composable
private fun CreationResultCard(
    item: GeneratedCreation,
    onSave: (Bitmap.CompressFormat) -> Unit,
    onShare: () -> Unit,
    onRegenerate: () -> Unit,
) {
    val c = OmniTheme.colors
    OmniCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(File(item.filePath)).build(),
                contentDescription = item.prompt,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(OmniTheme.radii.chip).background(c.elevatedSurface),
            )
            Text(item.prompt, style = MaterialTheme.typography.bodySmall, color = c.textPrimary)
            Text("Seed ${item.seed} · ${item.steps} steps · ${item.width}×${item.height}", style = OmniMonoStyle, color = c.textTertiary)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OmniPrimaryButton("Save PNG", onClick = { onSave(Bitmap.CompressFormat.PNG) })
                OmniSecondaryButton("Save JPEG", onClick = { onSave(Bitmap.CompressFormat.JPEG) })
                OmniSecondaryButton("Share", onClick = onShare)
                IconButton(onClick = onRegenerate, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Outlined.Refresh, contentDescription = "Create another variation", tint = c.textSecondary)
                }
            }
        }
    }
}

private suspend fun saveCreationToGallery(
    context: Context,
    item: GeneratedCreation,
    format: Bitmap.CompressFormat,
): String = withContext(Dispatchers.IO) {
    val ext = when (format) {
        Bitmap.CompressFormat.JPEG -> "jpg"
        else -> "png"
    }
    val mime = if (format == Bitmap.CompressFormat.JPEG) "image/jpeg" else "image/png"
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "OmniSense_${item.id}.$ext")
        put(MediaStore.Images.Media.MIME_TYPE, mime)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/OmniSense")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: return@withContext "Couldn't save the image."
    return@withContext runCatching {
        val bmp = BitmapFactory.decodeFile(item.filePath) ?: error("decode")
        resolver.openOutputStream(uri)?.use { out ->
            if (!bmp.compress(format, 95, out)) error("compress")
        } ?: error("stream")
        bmp.recycle()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            resolver.update(uri, done, null, null)
        }
        "Saved to Pictures/OmniSense"
    }.getOrElse {
        resolver.delete(uri, null, null)
        "Couldn't save the image. Check free storage."
    }
}

private fun shareCreation(context: Context, item: GeneratedCreation) {
    runCatching {
        val src = File(item.filePath)
        val bmp = BitmapFactory.decodeFile(src.absolutePath) ?: return
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, "OmniSense_share_${item.id}.png")
            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/OmniSense")
            }
        }
        val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return
        context.contentResolver.openOutputStream(uri)?.use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share creation"))
    }
}
