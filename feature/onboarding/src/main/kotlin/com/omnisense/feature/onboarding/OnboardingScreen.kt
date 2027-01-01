package com.omnisense.feature.onboarding

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.omnisense.core.domain.AccessState
import com.omnisense.core.domain.IndexRepository
import com.omnisense.core.domain.SettingsRepository
import com.omnisense.core.permissions.MediaPermissionSnapshot
import com.omnisense.core.permissions.PermissionChecker
import com.omnisense.core.ui.LocalOmniToast
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniCategoryBadge
import com.omnisense.core.ui.OmniGroupedSurface
import com.omnisense.core.ui.OmniHairlineDivider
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

    init { refreshPermissions() }

    fun refreshPermissions() {
        val snap = permissionChecker.snapshot()
        _state.update { it.copy(permissions = snap, folderCount = snap.persistedFolderUris.size) }
    }

    fun photosPermissions(): Array<String> = permissionChecker.photosRequestPermissions()
    fun videosPermissions(): Array<String> = permissionChecker.videosRequestPermissions()
    fun audioPermissions(): Array<String> = permissionChecker.audioRequestPermissions()

    fun onFolderSelected(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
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
    val haptic = LocalHapticFeedback.current
    val toast = LocalOmniToast.current
    val c = OmniTheme.colors

    // Back moves to the previous onboarding step instead of closing the app
    BackHandler(enabled = state.step > 0) {
        viewModel.prevStep()
    }

    val photosLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        OmniHaptics.confirm(haptic)
        viewModel.refreshPermissions()
    }
    val videosLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        OmniHaptics.confirm(haptic)
        viewModel.refreshPermissions()
    }
    val audioLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        OmniHaptics.confirm(haptic)
        viewModel.refreshPermissions()
    }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            OmniHaptics.confirm(haptic)
            viewModel.onFolderSelected(context, uri)
            toast?.show("Folder added")
        }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = c.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                repeat(3) { idx ->
                    val segColor by animateColorAsState(
                        targetValue = if (idx <= state.step) c.accent else c.divider,
                        animationSpec = tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Quick),
                        label = "onboard_step_bar",
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .background(segColor, OmniTheme.radii.xs),
                    )
                }
            }

            val reduceMotion = OmniTheme.reduceMotion
            AnimatedContent(
                targetState = state.step,
                modifier = Modifier.weight(1f).widthIn(max = 520.dp),
                transitionSpec = {
                    if (reduceMotion) {
                        fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                    } else {
                        val forward = targetState > initialState
                        val dir = if (forward) 1 else -1
                        (fadeIn(tween(OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedDecel)) +
                            slideInHorizontally(tween(OmniMotion.Duration.Expressive, easing = OmniMotion.emphasizedDecel)) { (it * 0.12f * dir).toInt() }) togetherWith
                            (fadeOut(tween(OmniMotion.Duration.Micro, easing = OmniMotion.emphasizedAccel)) +
                                slideOutHorizontally(tween(OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedAccel)) { -(it * 0.08f * dir).toInt() })
                    }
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
                    else -> OnboardingReadyStep(snapshot = state.permissions, folderCount = state.folderCount)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().widthIn(max = 520.dp).padding(top = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                when (state.step) {
                    0 -> Spacer(Modifier.size(1.dp))
                    1 -> TextButton(onClick = viewModel::nextStep) { Text("Skip for now", color = c.textSecondary) }
                    else -> TextButton(onClick = viewModel::prevStep) { Text("Back", color = c.textSecondary) }
                }
                when (state.step) {
                    0 -> OmniPrimaryButton(text = "Get started", onClick = viewModel::nextStep, modifier = Modifier.fillMaxWidth())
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
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start,
    ) {
        Canvas(modifier = Modifier.size(84.dp)) {
            val center = Offset(size.width * 0.44f, size.height * 0.44f)
            drawCircle(color = c.accentContainer, radius = size.minDimension * 0.42f, center = center)
            drawCircle(color = c.accent.copy(alpha = 0.55f), radius = size.minDimension * 0.30f, center = center, style = Stroke(2.dp.toPx()))
            drawCircle(color = c.accent, radius = size.minDimension * 0.11f, center = center)
            drawLine(
                color = c.accent,
                start = Offset(size.width * 0.68f, size.height * 0.68f),
                end = Offset(size.width * 0.88f, size.height * 0.88f),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        Spacer(Modifier.height(32.dp))
        Text(
            text = "Everything you need,\nalready on your device.",
            style = MaterialTheme.typography.displayLarge,
            color = c.textPrimary,
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = "Find photos by describing them, screenshots by text, and PDFs by meaning — privately and completely offline.",
            style = MaterialTheme.typography.bodyLarge,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(32.dp))
        OmniCard(modifier = Modifier.fillMaxWidth(), containerColor = c.elevatedSurface) {
            Row(
                modifier = Modifier.padding(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                OmniCategoryBadge(icon = Icons.Outlined.Lock, tint = c.success, size = 40.dp, iconSize = 20.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Private by design", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                    Text(
                        "Built-in AI with zero downloads, zero internet permission, no account, and no tracking.",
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
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(top = 24.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Choose your locations", style = MaterialTheme.typography.headlineLarge, color = c.textPrimary)
        Text(
            "Every location is optional and stays strictly on this phone. Change access anytime in Settings.",
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
        )
        OmniGroupedSurface {
            SourceChoiceRow(
                icon = Icons.Outlined.Image,
                tint = c.typeImage,
                title = "Photos & screenshots",
                description = "Visual descriptions, receipts, text & QR codes",
                statusText = accessLabel(snapshot?.photos ?: AccessState.DENIED),
                isGranted = snapshot?.photos != AccessState.DENIED,
                actionLabel = when (snapshot?.photos) {
                    AccessState.GRANTED -> "Allowed"
                    AccessState.PARTIAL -> "Add more"
                    else -> "Allow"
                },
                onClick = onRequestPhotos,
            )
            OmniHairlineDivider(startIndent = 68.dp)
            SourceChoiceRow(
                icon = Icons.Outlined.FolderOpen,
                tint = c.typeDoc,
                title = "Document folders",
                description = "PDFs, notes, code, office files & archives",
                statusText = if (folderCount > 0) "$folderCount selected" else "Not enabled",
                isGranted = folderCount > 0,
                actionLabel = if (folderCount > 0) "Add" else "Choose",
                onClick = onPickFolder,
            )
            OmniHairlineDivider(startIndent = 68.dp)
            SourceChoiceRow(
                icon = Icons.Outlined.VideoFile,
                tint = c.typeVideo,
                title = "Videos",
                description = "Names, dates & metadata",
                statusText = accessLabel(snapshot?.videos ?: AccessState.DENIED),
                isGranted = snapshot?.videos != AccessState.DENIED,
                actionLabel = if (snapshot?.videos == AccessState.GRANTED) "Allowed" else "Allow",
                onClick = onRequestVideos,
            )
            OmniHairlineDivider(startIndent = 68.dp)
            SourceChoiceRow(
                icon = Icons.Outlined.AudioFile,
                tint = c.typeAudio,
                title = "Audio recordings",
                description = "Voice notes & audio metadata",
                statusText = accessLabel(snapshot?.audio ?: AccessState.DENIED),
                isGranted = snapshot?.audio != AccessState.DENIED,
                actionLabel = if (snapshot?.audio == AccessState.GRANTED) "Allowed" else "Allow",
                onClick = onRequestAudio,
            )
        }
        Text(
            "Apps and Android settings shortcuts are ready immediately with no extra permission.",
            style = MaterialTheme.typography.labelSmall,
            color = c.textTertiary,
        )
    }
}

@Composable
private fun SourceChoiceRow(
    icon: ImageVector,
    tint: Color,
    title: String,
    description: String,
    statusText: String,
    isGranted: Boolean,
    actionLabel: String,
    onClick: () -> Unit,
) {
    val c = OmniTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OmniCategoryBadge(icon = icon, tint = tint, size = 40.dp, iconSize = 20.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
            Text(statusText, style = MaterialTheme.typography.labelSmall, color = if (isGranted) c.success else c.textTertiary)
        }
        OmniSecondaryButton(text = actionLabel, onClick = onClick)
    }
}

@Composable
private fun OnboardingReadyStep(
    snapshot: MediaPermissionSnapshot?,
    folderCount: Int,
) {
    val c = OmniTheme.colors
    val sources = buildList {
        add("Apps & Android settings shortcuts")
        if (snapshot?.photos == AccessState.GRANTED) add("Photos & screenshots")
        if (snapshot?.photos == AccessState.PARTIAL) add("Selected photos & screenshots")
        if (snapshot?.videos != AccessState.DENIED && snapshot != null) add("Videos")
        if (snapshot?.audio == AccessState.GRANTED) add("Audio recordings")
        if (folderCount > 0) add("$folderCount selected document folder(s)")
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.Center,
    ) {
        Text("You're ready.", style = MaterialTheme.typography.displayLarge, color = c.textPrimary)
        Spacer(Modifier.height(10.dp))
        Text(
            "Start searching right away. Photo understanding and document reading run quietly in the background.",
            style = MaterialTheme.typography.bodyLarge,
            color = c.textSecondary,
        )
        Spacer(Modifier.height(24.dp))
        OmniGroupedSurface {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Included now", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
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
