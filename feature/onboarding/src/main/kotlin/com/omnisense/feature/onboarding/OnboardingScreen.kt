package com.omnisense.feature.onboarding

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.AccessState
import com.omnisense.core.domain.IndexRepository
import com.omnisense.core.domain.SettingsRepository
import com.omnisense.core.permissions.MediaPermissionSnapshot
import com.omnisense.core.permissions.PermissionChecker
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniPrimaryButton
import com.omnisense.core.ui.OmniSecondaryButton
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class OnboardingUiState(
    val step: Int = 0, // 0 = Value, 1 = Choose Sources, 2 = Ready
    val permissions: MediaPermissionSnapshot? = null,
    val folderCount: Int = 0,
    val completing: Boolean = false,
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val permissionChecker: PermissionChecker,
    private val indexRepository: IndexRepository,
    private val settingsRepository: SettingsRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(OnboardingUiState())
    val state: StateFlow<OnboardingUiState> = _state.asStateFlow()

    init {
        refreshPermissions()
    }

    fun refreshPermissions() {
        val snap = permissionChecker.snapshot()
        _state.update { it.copy(permissions = snap, folderCount = snap.persistedFolderUris.size) }
    }

    fun photosPermissions(): Array<String> = permissionChecker.photosRequestPermissions()
    fun videosPermissions(): Array<String> = permissionChecker.videosRequestPermissions()
    fun audioPermissions(): Array<String> = permissionChecker.audioRequestPermissions()

    fun onFolderSelected(context: Context, uri: Uri) {
        runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(uri, flags)
        }
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
        val label = docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Selected folder" }
        viewModelScope.launch {
            indexRepository.addSafFolder(uri.toString(), label)
            refreshPermissions()
        }
    }

    fun nextStep() {
        refreshPermissions()
        _state.update { it.copy(step = (it.step + 1).coerceAtMost(2)) }
    }

    fun prevStep() {
        _state.update { it.copy(step = (it.step - 1).coerceAtLeast(0)) }
    }

    fun complete(onFinished: () -> Unit) {
        if (_state.value.completing) return
        _state.update { it.copy(completing = true) }
        viewModelScope.launch {
            indexRepository.refreshSourcePermissions()
            settingsRepository.setOnboardingCompleted(true)
            onFinished()
        }
    }
}

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = OmniTheme.colors

    val photosLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refreshPermissions()
    }
    val videosLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refreshPermissions()
    }
    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        viewModel.refreshPermissions()
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onFolderSelected(context, uri)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = c.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // Subtle 3-step indicator
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(3) { idx ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .background(
                                color = if (idx <= state.step) c.accent else c.divider,
                                shape = OmniTheme.radii.sm,
                            ),
                    )
                }
            }

            val reduceMotion = OmniTheme.reduceMotion
            AnimatedContent(
                targetState = state.step,
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = 520.dp),
                transitionSpec = {
                    val dur = if (reduceMotion) 0 else OmniMotion.CONTENT_MS
                    fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                },
                label = "onboarding_step",
            ) { step ->
                when (step) {
                    0 -> OnboardingValueStep()
                    1 -> OnboardingSourcesStep(
                        snapshot = state.permissions,
                        folderCount = state.folderCount,
                        onRequestPhotos = { photosLauncher.launch(viewModel.photosPermissions()) },
                        onRequestVideos = { videosLauncher.launch(viewModel.videosPermissions()) },
                        onRequestAudio = { audioLauncher.launch(viewModel.audioPermissions()) },
                        onPickFolder = { folderLauncher.launch(null) },
                    )
                    else -> OnboardingReadyStep(
                        snapshot = state.permissions,
                        folderCount = state.folderCount,
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 520.dp)
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (state.step) {
                    0 -> Spacer(Modifier.size(1.dp))
                    1 -> TextButton(onClick = viewModel::nextStep) {
                        Text("Skip for now", color = c.textSecondary)
                    }
                    else -> TextButton(onClick = viewModel::prevStep) {
                        Text("Back", color = c.textSecondary)
                    }
                }
                when (state.step) {
                    0 -> OmniPrimaryButton(text = "Continue", onClick = viewModel::nextStep, modifier = Modifier.fillMaxWidth())
                    1 -> OmniPrimaryButton(text = "Continue", onClick = viewModel::nextStep)
                    else -> OmniPrimaryButton(
                        text = if (state.completing) "Opening…" else "Start searching",
                        enabled = !state.completing,
                        onClick = { viewModel.complete(onFinished) },
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingValueStep() {
    val c = OmniTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        // Minimal restrained optical-lens mark (no gradients, no sparkles)
        Canvas(modifier = Modifier.size(72.dp)) {
            val center = Offset(size.width * 0.44f, size.height * 0.44f)
            drawCircle(color = c.divider, radius = size.minDimension * 0.38f, center = center, style = Stroke(2.dp.toPx()))
            drawCircle(color = c.accent, radius = size.minDimension * 0.25f, center = center, style = Stroke(2.5.dp.toPx()))
            drawCircle(color = c.accent, radius = size.minDimension * 0.08f, center = center)
            drawLine(
                color = c.textSecondary,
                start = Offset(size.width * 0.70f, size.height * 0.70f),
                end = Offset(size.width * 0.90f, size.height * 0.90f),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        Spacer(Modifier.height(28.dp))
        Text(
            text = "Everything you need, already on your device.",
            style = MaterialTheme.typography.displaySmall,
            color = c.textPrimary,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Find files, photos, documents and text without sending your data anywhere.",
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(28.dp))
        OmniCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.success, modifier = Modifier.size(20.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Offline by design", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(
                        "No internet permission in core search. No account, no ads, no tracking.",
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                    )
                }
            }
        }
    }
}

@Composable
private fun OnboardingSourcesStep(
    snapshot: MediaPermissionSnapshot?,
    folderCount: Int,
    onRequestPhotos: () -> Unit,
    onRequestVideos: () -> Unit,
    onRequestAudio: () -> Unit,
    onPickFolder: () -> Unit,
) {
    val c = OmniTheme.colors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Choose what OmniSense can search", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
        Text(
            "All sources are optional and processed locally. You can change or remove access anytime in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(6.dp))

        SourceChoiceCard(
            icon = Icons.Outlined.Image,
            title = "Photos & screenshots",
            description = "Find screenshots by text inside them, receipts, and QR codes.",
            statusText = accessLabel(snapshot?.photos ?: AccessState.DENIED),
            isGranted = snapshot?.photos != AccessState.DENIED,
            actionLabel = when (snapshot?.photos) {
                AccessState.GRANTED -> "Allowed"
                AccessState.PARTIAL -> "Add more"
                else -> "Allow"
            },
            onClick = onRequestPhotos,
        )
        SourceChoiceCard(
            icon = Icons.Outlined.FolderOpen,
            title = "Document folders",
            description = "Pick folders like Downloads or Notes to search PDFs, code, docs and ZIPs.",
            statusText = if (folderCount > 0) "$folderCount folder(s) selected" else "None selected",
            isGranted = folderCount > 0,
            actionLabel = if (folderCount > 0) "Add another" else "Choose folder",
            onClick = onPickFolder,
        )
        SourceChoiceCard(
            icon = Icons.Outlined.VideoFile,
            title = "Videos",
            description = "Search video filenames, dates and metadata locally.",
            statusText = accessLabel(snapshot?.videos ?: AccessState.DENIED),
            isGranted = snapshot?.videos != AccessState.DENIED,
            actionLabel = if (snapshot?.videos == AccessState.GRANTED) "Allowed" else "Allow",
            onClick = onRequestVideos,
        )
        SourceChoiceCard(
            icon = Icons.Outlined.AudioFile,
            title = "Audio recordings",
            description = "Search voice memos and audio files by name and metadata.",
            statusText = accessLabel(snapshot?.audio ?: AccessState.DENIED),
            isGranted = snapshot?.audio != AccessState.DENIED,
            actionLabel = if (snapshot?.audio == AccessState.GRANTED) "Allowed" else "Allow",
            onClick = onRequestAudio,
        )
        Text(
            "Apps and Android settings shortcuts work immediately without extra permissions.",
            style = MaterialTheme.typography.labelSmall,
            color = c.textTertiary,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
private fun SourceChoiceCard(
    icon: ImageVector,
    title: String,
    description: String,
    statusText: String,
    isGranted: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
) {
    val c = OmniTheme.colors
    OmniCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(icon, contentDescription = null, tint = if (isGranted) c.accent else c.textSecondary, modifier = Modifier.size(22.dp))
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isGranted) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = c.success, modifier = Modifier.size(16.dp))
                    }
                    Text(
                        statusText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isGranted) c.success else c.textTertiary,
                    )
                }
                OmniSecondaryButton(text = actionLabel, onClick = onClick)
            }
        }
    }
}

@Composable
private fun OnboardingReadyStep(
    snapshot: MediaPermissionSnapshot?,
    folderCount: Int,
) {
    val c = OmniTheme.colors
    val sources = buildList {
        add("Installed apps & Android settings shortcuts")
        if (snapshot?.photos == AccessState.GRANTED) add("Photos & screenshots (full access)")
        if (snapshot?.photos == AccessState.PARTIAL) add("Photos & screenshots (selected items only)")
        if (snapshot?.videos != AccessState.DENIED && snapshot != null) add("Videos")
        if (snapshot?.audio == AccessState.GRANTED) add("Audio recordings")
        if (folderCount > 0) add("$folderCount selected document folder(s)")
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("Ready to search", style = MaterialTheme.typography.headlineLarge, color = c.textPrimary)
        Spacer(Modifier.height(10.dp))
        Text(
            "You can start searching right away. Text inside recent documents and screenshots becomes searchable as local indexing runs.",
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(20.dp))
        OmniCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Available now", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
                sources.forEach { label ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = c.success, modifier = Modifier.size(18.dp))
                        Text(label, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                    }
                }
            }
        }
    }
}

private fun accessLabel(state: AccessState): String = when (state) {
    AccessState.GRANTED -> "Allowed"
    AccessState.PARTIAL -> "Selected items only"
    AccessState.REVOKED -> "Access changed"
    else -> "Not enabled"
}
