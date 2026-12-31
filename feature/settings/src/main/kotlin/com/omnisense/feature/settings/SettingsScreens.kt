package com.omnisense.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniHaptics
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.AccentPreset
import com.omnisense.core.domain.ContentSource
import com.omnisense.core.domain.ContentSourceType
import com.omnisense.core.domain.IndexRepository
import com.omnisense.core.domain.IndexRunState
import com.omnisense.core.domain.IndexStatus
import com.omnisense.core.domain.RankingProfile
import com.omnisense.core.domain.ResultDensity
import com.omnisense.core.domain.SearchRepository
import com.omnisense.core.domain.SettingsRepository
import com.omnisense.core.domain.SkippedItem
import com.omnisense.core.domain.ThemeMode
import com.omnisense.core.domain.UserPreferences
import com.omnisense.core.permissions.PermissionChecker
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniCategoryBadge
import com.omnisense.core.ui.OmniExpandChevron
import com.omnisense.core.ui.OmniGroupedSurface
import com.omnisense.core.ui.OmniHairlineDivider
import com.omnisense.core.ui.OmniPrimaryButton
import com.omnisense.core.ui.OmniSecondaryButton
import com.omnisense.core.ui.OmniSectionHeader
import com.omnisense.core.ui.OmniSettingsRow
import com.omnisense.core.ui.OmniTopBar
import com.omnisense.core.ui.SearchScopeChip
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val settingsRepository: SettingsRepository,
    private val indexRepository: IndexRepository,
    private val searchRepository: SearchRepository,
    private val permissionChecker: PermissionChecker,
) : ViewModel() {

    val preferences: StateFlow<UserPreferences> = settingsRepository.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UserPreferences())

    val indexStatus: StateFlow<IndexStatus> = indexRepository.observeStatus()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), IndexStatus())

    val sources: StateFlow<List<ContentSource>> = indexRepository.observeSources()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val skipped: StateFlow<List<SkippedItem>> = indexRepository.observeSkippedItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { settingsRepository.setThemeMode(mode) }
    fun setAccentPreset(preset: AccentPreset) = viewModelScope.launch { settingsRepository.setAccentPreset(preset) }
    fun setCustomAccentArgb(argb: Long?) = viewModelScope.launch { settingsRepository.setCustomAccentArgb(argb) }
    fun setDynamicColor(enabled: Boolean) = viewModelScope.launch { settingsRepository.setUseDynamicColor(enabled) }
    fun setDensity(density: ResultDensity) = viewModelScope.launch { settingsRepository.setDensity(density) }
    fun setReduceMotion(enabled: Boolean) = viewModelScope.launch { settingsRepository.setReduceMotion(enabled) }
    fun setRankingProfile(profile: RankingProfile) = viewModelScope.launch { settingsRepository.setRankingProfile(profile) }
    fun setHistoryEnabled(enabled: Boolean) = viewModelScope.launch { settingsRepository.setSearchHistoryEnabled(enabled) }
    fun setChargingOnly(enabled: Boolean) = viewModelScope.launch { settingsRepository.setChargingOnlyDeepIndex(enabled) }
    fun setBiometricLockAudit(enabled: Boolean) = viewModelScope.launch { settingsRepository.setBiometricLockAudit(enabled) }
    fun clearHistory() = viewModelScope.launch { searchRepository.clearRecentSearches() }
    fun resetPreferences() = viewModelScope.launch { settingsRepository.resetPreferences() }

    fun toggleSource(sourceId: String, enabled: Boolean) = viewModelScope.launch {
        indexRepository.toggleSourceEnabled(sourceId, enabled)
    }

    fun forgetSource(sourceId: String) = viewModelScope.launch { indexRepository.forgetSource(sourceId) }
    fun pauseOrResume() = viewModelScope.launch {
        if (indexStatus.value.state == IndexRunState.PAUSED) {
            indexRepository.resumeIndexing()
        } else {
            indexRepository.pauseIndexing()
        }
    }

    fun reindexNow() = viewModelScope.launch {
        indexRepository.refreshSourcePermissions()
        indexRepository.ensureTier0Indexed()
        indexRepository.triggerTier1Indexing()
    }

    fun retrySkipped() = viewModelScope.launch { indexRepository.retrySkippedItems() }
    fun wipeIndex() = viewModelScope.launch { indexRepository.wipeAllIndexData() }

    fun onFolderAdded(context: Context, uri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val docId = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull().orEmpty()
        val label = docId.substringAfterLast(':').substringAfterLast('/').ifBlank { "Selected folder" }
        viewModelScope.launch { indexRepository.addSafFolder(uri.toString(), label) }
    }

    fun openAppSettings(context: Context) {
        runCatching { context.startActivity(permissionChecker.appSettingsIntent()) }
    }
}

/**
 * Calm, consumer-grade top-level Settings hub.
 * Progressive disclosure moves detailed controls to focused sub-pages.
 */
@Composable
fun SettingsScreen(
    onOpenIndexHub: () -> Unit,
    onOpenSection: (String) -> Unit = {},
    onOpenIntelligence: () -> Unit = onOpenIndexHub,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val status by viewModel.indexStatus.collectAsStateWithLifecycle()
    val c = OmniTheme.colors

    val accentSummary = when {
        prefs.useDynamicColor -> "Wallpaper color"
        prefs.customAccentArgb != null -> "Custom accent"
        else -> prefs.accentPreset.label
    }

    Surface(modifier = modifier.fillMaxSize(), color = c.background) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Settings", style = MaterialTheme.typography.displaySmall, color = c.textPrimary)
                        Text("Tailor search, privacy, and appearance.", style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
                    }
                }

                // Personalization & Search
                item {
                    OmniGroupedSurface {
                        OmniSettingsRow(
                            icon = Icons.Outlined.Palette,
                            iconTint = c.accent,
                            title = "Appearance",
                            subtitle = "${prefs.themeMode.label} · $accentSummary",
                            onClick = { onOpenSection("appearance") },
                        )
                        OmniHairlineDivider(startIndent = 68.dp)
                        OmniSettingsRow(
                            icon = Icons.Outlined.Search,
                            iconTint = c.typeImage,
                            title = "Search preferences",
                            subtitle = prefs.rankingProfile.displayLabel,
                            onClick = { onOpenSection("search") },
                        )
                    }
                }

                // Device coverage & local AI
                item {
                    OmniGroupedSurface {
                        OmniSettingsRow(
                            icon = Icons.Outlined.FolderOpen,
                            iconTint = c.typeDoc,
                            title = "Search locations",
                            subtitle = if (status.state == IndexRunState.INDEXING) "Getting your device ready" else "Choose folders & media",
                            trailingText = OmniFormatters.formatCount(status.indexedItemCount),
                            onClick = onOpenIndexHub,
                        )
                        OmniHairlineDivider(startIndent = 68.dp)
                        OmniSettingsRow(
                            icon = Icons.Outlined.AutoAwesome,
                            iconTint = c.typeSetting,
                            title = "On-device intelligence",
                            subtitle = "Built-in photo & document understanding",
                            trailingText = "Ready",
                            onClick = onOpenIntelligence,
                        )
                    }
                }

                // Privacy, Accessibility, About
                item {
                    OmniGroupedSurface {
                        OmniSettingsRow(
                            icon = Icons.Outlined.Shield,
                            iconTint = c.sensitive,
                            title = "Privacy & data",
                            subtitle = "Local-only storage, lock & reset",
                            onClick = { onOpenSection("privacy") },
                        )
                        OmniHairlineDivider(startIndent = 68.dp)
                        OmniSettingsRow(
                            icon = Icons.Outlined.AccessibilityNew,
                            iconTint = c.typeAudio,
                            title = "Accessibility",
                            subtitle = if (prefs.reduceMotion) "Reduced motion on" else "Motion & readability",
                            onClick = { onOpenSection("accessibility") },
                        )
                        OmniHairlineDivider(startIndent = 68.dp)
                        OmniSettingsRow(
                            icon = Icons.Outlined.Info,
                            iconTint = c.textSecondary,
                            title = "About OmniSense",
                            subtitle = "Offline design & version info",
                            trailingText = "0.4.0",
                            onClick = { onOpenSection("about") },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDetailScreen(
    section: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    var confirmWipe by remember { mutableStateOf(false) }

    val title = when (section) {
        "appearance" -> "Appearance"
        "search" -> "Search preferences"
        "privacy" -> "Privacy & data"
        "accessibility" -> "Accessibility"
        else -> "About OmniSense"
    }

    Surface(modifier = modifier.fillMaxSize(), color = c.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            OmniTopBar(title = title, onBack = onBack)
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    when (section) {
                        "appearance" -> {
                            // Real-time interactive preview
                            item {
                                AppearanceLivePreview()
                            }
                            item {
                                OmniGroupedSurface {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text("Theme", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            ThemeMode.entries.forEach { mode ->
                                                SearchScopeChip(mode.label, prefs.themeMode == mode, { viewModel.setThemeMode(mode) })
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                OmniGroupedSurface {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp),
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text("Accent color", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                            TextButton(onClick = {
                                                viewModel.setDynamicColor(false)
                                                viewModel.setAccentPreset(AccentPreset.OPTICAL_TEAL)
                                            }) { Text("Reset", color = c.accent) }
                                        }
                                        FlowRow(
                                            modifier = Modifier.fillMaxWidth(),
                                            maxItemsInEachRow = 4,
                                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                                            verticalArrangement = Arrangement.spacedBy(12.dp),
                                        ) {
                                            AccentPreset.entries.forEach { preset ->
                                                val swatch = Color(if (c.isDark) preset.darkHex else preset.lightHex)
                                                val selected = !prefs.useDynamicColor && prefs.customAccentArgb == null && prefs.accentPreset == preset
                                                val haptic = LocalHapticFeedback.current
                                                val swatchScale by animateFloatAsState(
                                                    targetValue = if (selected && !OmniTheme.reduceMotion) 1.08f else 1f,
                                                    animationSpec = if (OmniTheme.reduceMotion) tween(0) else OmniSpring.emphasis(),
                                                    label = "swatch_scale",
                                                )
                                                Box(
                                                    modifier = Modifier
                                                        .size(48.dp)
                                                        .graphicsLayer {
                                                            scaleX = swatchScale
                                                            scaleY = swatchScale
                                                        }
                                                        .clip(CircleShape)
                                                        .border(
                                                            width = if (selected) 2.5.dp else 1.dp,
                                                            color = if (selected) c.textPrimary else Color.Transparent,
                                                            shape = CircleShape,
                                                        )
                                                        .padding(4.dp)
                                                        .clip(CircleShape)
                                                        .background(swatch)
                                                        .clickable {
                                                            OmniHaptics.selection(haptic)
                                                            viewModel.setDynamicColor(false)
                                                            viewModel.setAccentPreset(preset)
                                                        },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    if (selected) {
                                                        Icon(Icons.Outlined.Check, contentDescription = preset.label, tint = c.onAccent, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                            }
                                        }
                                        OmniHairlineDivider()
                                        // Custom Hue Picker
                                        var hue by remember(prefs.customAccentArgb) {
                                            val initial = if (prefs.customAccentArgb != null) {
                                                val hsl = FloatArray(3)
                                                ColorUtils.colorToHSL(prefs.customAccentArgb!!.toInt(), hsl)
                                                hsl[0]
                                            } else 169f
                                            mutableFloatStateOf(initial)
                                        }
                                        Text("Custom color", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(10.dp)
                                                .clip(OmniTheme.radii.xs)
                                                .background(
                                                    Brush.horizontalGradient(
                                                        listOf(
                                                            Color.Red, Color.Yellow, Color.Green,
                                                            Color.Cyan, Color.Blue, Color.Magenta, Color.Red,
                                                        )
                                                    )
                                                ),
                                        )
                                        Slider(
                                            value = hue,
                                            onValueChange = { next ->
                                                hue = next
                                                val sat = if (c.isDark) 0.68f else 0.72f
                                                val lit = if (c.isDark) 0.68f else 0.34f
                                                val argb = ColorUtils.HSLToColor(floatArrayOf(next, sat, lit))
                                                viewModel.setDynamicColor(false)
                                                viewModel.setCustomAccentArgb(argb.toLong())
                                            },
                                            valueRange = 0f..360f,
                                            colors = SliderDefaults.colors(
                                                thumbColor = c.accent,
                                                activeTrackColor = c.accent,
                                                inactiveTrackColor = c.divider,
                                            ),
                                        )
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                            OmniHairlineDivider()
                                            SettingsSwitchRow(
                                                title = "Wallpaper color",
                                                subtitle = "Match your Android wallpaper with safe contrast",
                                                checked = prefs.useDynamicColor,
                                                onCheckedChange = viewModel::setDynamicColor,
                                            )
                                        }
                                    }
                                }
                            }
                            item {
                                OmniGroupedSurface {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text("Result spacing", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            ResultDensity.entries.forEach { d ->
                                                SearchScopeChip(d.label, prefs.density == d, { viewModel.setDensity(d) })
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        "search" -> {
                            item {
                                OmniGroupedSurface {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        Text("Search preference", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                        RankingProfile.entries.forEach { prof ->
                                            val selected = prefs.rankingProfile == prof
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(OmniTheme.radii.sm)
                                                    .background(if (selected) c.accentContainer else Color.Transparent)
                                                    .clickable { viewModel.setRankingProfile(prof) }
                                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Text(
                                                        prof.displayLabel,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                                                        color = if (selected) (if (c.isDark) c.accentHighlight else c.accent) else c.textPrimary,
                                                    )
                                                    Text(prof.description, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                                }
                                                if (selected) {
                                                    Icon(Icons.Outlined.Check, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                OmniGroupedSurface {
                                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                        SettingsSwitchRow(
                                            title = "Save recent searches",
                                            subtitle = "Stored privately on this device only",
                                            checked = prefs.searchHistoryEnabled,
                                            onCheckedChange = viewModel::setHistoryEnabled,
                                        )
                                        OmniSecondaryButton(text = "Clear search history", onClick = viewModel::clearHistory)
                                    }
                                }
                            }
                        }

                        "privacy" -> {
                            item {
                                OmniCard(modifier = Modifier.fillMaxWidth(), containerColor = c.elevatedSurface) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                        verticalAlignment = Alignment.Top,
                                    ) {
                                        Icon(Icons.Outlined.Lock, contentDescription = null, tint = c.success, modifier = Modifier.size(20.dp))
                                        Text(
                                            "Everything runs locally on your phone. OmniSense has zero internet permission, no accounts, no ads, and no cloud backups.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary,
                                        )
                                    }
                                }
                            }
                            item {
                                OmniGroupedSurface {
                                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                        SettingsSwitchRow(
                                            title = "Lock sensitive-data review",
                                            subtitle = "Ask for biometric or screen lock before opening audit",
                                            checked = prefs.biometricLockAudit,
                                            onCheckedChange = viewModel::setBiometricLockAudit,
                                        )
                                        OmniHairlineDivider()
                                        SettingsSwitchRow(
                                            title = "Pause heavy indexing on battery",
                                            subtitle = "Wait for charging before deep background analysis",
                                            checked = prefs.chargingOnlyDeepIndex,
                                            onCheckedChange = viewModel::setChargingOnly,
                                        )
                                    }
                                }
                            }
                            item {
                                OmniGroupedSurface {
                                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        Text("Clear local search data", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                        Text(
                                            "Removes indexed text, OCR extracts, and search history. Your actual files and photos are never deleted.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary,
                                        )
                                        TextButton(onClick = { confirmWipe = true }) {
                                            Text("Clear search data", color = c.error)
                                        }
                                    }
                                }
                            }
                        }

                        "accessibility" -> {
                            item {
                                OmniGroupedSurface {
                                    Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                        SettingsSwitchRow(
                                            title = "Reduce motion",
                                            subtitle = "Minimize transitions, fades, and movement across screens",
                                            checked = prefs.reduceMotion,
                                            onCheckedChange = viewModel::setReduceMotion,
                                        )
                                        OmniHairlineDivider()
                                        Text(
                                            "Text size, bold text, and system animation scale are inherited automatically from Android Accessibility settings.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary,
                                        )
                                    }
                                }
                            }
                        }

                        else -> {
                            item {
                                OmniGroupedSurface {
                                    Column(modifier = Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text("OmniSense 0.4.0", style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
                                        Text(
                                            "Universal offline device search powered by built-in SigLIP Base Patch16, BGE-small-en-v1.5, ML Kit OCR/Barcode, PDFBox-Android, and SQLite FTS5.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary,
                                        )
                                        Text(
                                            "Zero internet permission · Zero accounts · Zero ads",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = c.success,
                                        )
                                    }
                                }
                            }
                            item {
                                OmniSecondaryButton(
                                    text = "Reset preferences to default",
                                    onClick = viewModel::resetPreferences,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            containerColor = c.elevatedSurface,
            title = { Text("Clear local search data?", color = c.textPrimary) },
            text = {
                Text(
                    "This removes all indexed text, OCR data, recent searches, and skipped items. Your actual files and photos are never touched.",
                    color = c.textSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmWipe = false; viewModel.wipeIndex() }) {
                    Text("Clear data", color = c.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipe = false }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }
}

@Composable
private fun AppearanceLivePreview() {
    val c = OmniTheme.colors
    OmniCard(modifier = Modifier.fillMaxWidth(), containerColor = c.primarySurface) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Live preview", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
            Surface(
                shape = OmniTheme.radii.search,
                color = c.elevatedSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Outlined.Search, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    Text("sunset mountains", style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SearchScopeChip("Photos", isSelected = true, onClick = {})
                    SearchScopeChip("Docs", isSelected = false, onClick = {})
                }
                OmniPrimaryButton(text = "Open", onClick = {})
            }
        }
    }
}

/**
 * Redesigned consumer-friendly Search Locations screen (replaces developer-like Index Hub).
 */
@Composable
fun IndexHubScreen(
    onBack: () -> Unit,
    onOpenModelPacks: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val status by viewModel.indexStatus.collectAsStateWithLifecycle()
    val sources by viewModel.sources.collectAsStateWithLifecycle()
    val skipped by viewModel.skipped.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val c = OmniTheme.colors
    var confirmRemoveSource by remember { mutableStateOf<ContentSource?>(null) }
    var showPrivacyNote by remember { mutableStateOf(false) }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onFolderAdded(context, uri)
    }

    val builtinSources = sources.filter { it.type != ContentSourceType.DOCUMENT_FOLDER }
    val folderSources = sources.filter { it.type == ContentSourceType.DOCUMENT_FOLDER }
    val activeCount = sources.count { it.enabled && it.accessState.name != "DENIED" && it.accessState.name != "REVOKED" }
    val attentionCount = sources.count { it.accessState.name == "REVOKED" }

    Surface(modifier = modifier.fillMaxSize(), color = c.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            OmniTopBar(
                title = "Search locations",
                subtitle = "Choose what OmniSense can access and search.",
                onBack = onBack,
            )
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().widthIn(max = 720.dp),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    // Calm human-readable status summary
                    item {
                        OmniCard(modifier = Modifier.fillMaxWidth(), containerColor = c.primarySurface) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    when {
                                        status.state == IndexRunState.INDEXING -> "Getting your device ready"
                                        status.state == IndexRunState.PAUSED -> "Updates paused"
                                        else -> "Your device is searchable"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = c.textPrimary,
                                )
                                Text(
                                    buildString {
                                        append("$activeCount active ${if (activeCount == 1) "location" else "locations"}")
                                        append(" · ${OmniFormatters.formatCount(status.indexedItemCount)} items")
                                        if (attentionCount > 0) append(" · $attentionCount needs attention")
                                        status.lastCompletedEpochMs?.let { append(" · updated ${OmniFormatters.formatRelativeDate(it)}") }
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = c.textSecondary,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OmniSecondaryButton(
                                        text = if (status.state == IndexRunState.PAUSED) "Resume" else "Pause",
                                        onClick = viewModel::pauseOrResume,
                                    )
                                    OmniSecondaryButton(text = "Refresh search data", onClick = viewModel::reindexNow)
                                }
                            }
                        }
                    }

                    // Built-in content categories
                    if (builtinSources.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OmniSectionHeader("Device categories")
                                OmniGroupedSurface {
                                    builtinSources.forEachIndexed { idx, src ->
                                        LocationSourceRow(
                                            src = src,
                                            onToggle = { viewModel.toggleSource(src.sourceId, it) },
                                            onRemove = null,
                                        )
                                        if (idx < builtinSources.lastIndex) OmniHairlineDivider(startIndent = 68.dp)
                                    }
                                }
                            }
                        }
                    }

                    // User-selected folders
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            OmniSectionHeader(
                                title = "Selected folders",
                                trailingText = "Add folder",
                                onTrailingClick = { folderLauncher.launch(null) },
                            )
                            if (folderSources.isEmpty()) {
                                OmniCard(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Text("No folders added yet", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                        Text(
                                            "Pick Downloads, Notes, or any folder to search PDFs, code, documents, and archives.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = c.textSecondary,
                                        )
                                        OmniPrimaryButton(text = "Add a location", onClick = { folderLauncher.launch(null) })
                                    }
                                }
                            } else {
                                OmniGroupedSurface {
                                    folderSources.forEachIndexed { idx, src ->
                                        LocationSourceRow(
                                            src = src,
                                            onToggle = { viewModel.toggleSource(src.sourceId, it) },
                                            onRemove = { confirmRemoveSource = src },
                                        )
                                        if (idx < folderSources.lastIndex) OmniHairlineDivider(startIndent = 68.dp)
                                    }
                                }
                            }
                        }
                    }

                    // Intelligence & permissions links
                    item {
                        OmniGroupedSurface {
                            OmniSettingsRow(
                                icon = Icons.Outlined.AutoAwesome,
                                iconTint = c.accent,
                                title = "On-device intelligence",
                                subtitle = "Photo & document understanding — ready offline",
                                onClick = onOpenModelPacks,
                            )
                            OmniHairlineDivider(startIndent = 68.dp)
                            OmniSettingsRow(
                                icon = Icons.Outlined.Settings,
                                iconTint = c.typeSetting,
                                title = "Android app permissions",
                                subtitle = "Adjust system photo, video, or audio access",
                                onClick = { viewModel.openAppSettings(context) },
                            )
                        }
                    }

                    // Expandable privacy note
                    item {
                        OmniGroupedSurface {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().clickable { showPrivacyNote = !showPrivacyNote }.padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text("How privacy works", style = MaterialTheme.typography.titleSmall, color = c.textSecondary)
                                    OmniExpandChevron(
                                        expanded = showPrivacyNote,
                                        contentDescription = if (showPrivacyNote) "Collapse privacy note" else "Expand privacy note",
                                        tint = c.textTertiary,
                                    )
                                }
                                AnimatedVisibility(
                                    visible = showPrivacyNote,
                                    enter = fadeIn(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Quick)) +
                                        expandVertically(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedDecel)),
                                    exit = fadeOut(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Micro)) +
                                        shrinkVertically(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedAccel)),
                                ) {
                                    Text(
                                        "OmniSense only reads locations you explicitly allow. Removing a location only deletes its local search entries — never your original files.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = c.textTertiary,
                                    )
                                }
                            }
                        }
                    }

                    if (skipped.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OmniSectionHeader(
                                    title = "Needs attention (${skipped.size})",
                                    trailingText = "Retry all",
                                    onTrailingClick = viewModel::retrySkipped,
                                )
                                OmniGroupedSurface {
                                    skipped.take(15).forEachIndexed { idx, sk ->
                                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                            Text(sk.displayName, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                                            Text(sk.reason, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                                        }
                                        if (idx < minOf(skipped.lastIndex, 14)) OmniHairlineDivider()
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmRemoveSource?.let { src ->
        AlertDialog(
            onDismissRequest = { confirmRemoveSource = null },
            containerColor = c.elevatedSurface,
            title = { Text("Remove ${src.displayName}?", color = c.textPrimary) },
            text = {
                Text(
                    "OmniSense will stop searching this folder and remove its entries. Your files stay untouched.",
                    color = c.textSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = src.sourceId
                    confirmRemoveSource = null
                    viewModel.forgetSource(id)
                }) { Text("Remove", color = c.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveSource = null }) { Text("Cancel", color = c.textSecondary) }
            },
        )
    }
}

@Composable
private fun LocationSourceRow(
    src: ContentSource,
    onToggle: (Boolean) -> Unit,
    onRemove: (() -> Unit)?,
) {
    val c = OmniTheme.colors
    val (icon, tint) = when (src.type) {
        ContentSourceType.PHOTOS -> Icons.Outlined.Image to c.typeImage
        ContentSourceType.VIDEOS -> Icons.Outlined.VideoFile to c.typeVideo
        ContentSourceType.AUDIO -> Icons.Outlined.AudioFile to c.typeAudio
        ContentSourceType.APPS -> Icons.Outlined.Android to c.typeApp
        ContentSourceType.SETTINGS -> Icons.Outlined.Settings to c.typeSetting
        else -> Icons.Outlined.FolderOpen to c.typeDoc
    }
    val statusLabel = when {
        !src.enabled -> "Paused"
        src.accessState.name == "GRANTED" -> "Available"
        src.accessState.name == "PARTIAL" -> "Selected items only"
        src.accessState.name == "REVOKED" -> "Access changed"
        else -> "Not enabled"
    }
    val statusColor = when {
        src.accessState.name == "REVOKED" -> c.warning
        !src.enabled || src.accessState.name == "DENIED" -> c.textTertiary
        else -> c.success
    }

    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OmniCategoryBadge(icon = icon, tint = tint, size = 38.dp, iconSize = 19.dp)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(src.displayName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(
                "$statusLabel · ${OmniFormatters.formatCount(src.itemCount)}",
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = statusColor,
            )
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove ${src.displayName}", tint = c.textTertiary, modifier = Modifier.size(19.dp))
            }
        }
        Switch(
            checked = src.enabled,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val c = OmniTheme.colors
    val haptic = LocalHapticFeedback.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = {
                OmniHaptics.toggle(haptic)
                onCheckedChange(it)
            },
            colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
        )
    }
}
