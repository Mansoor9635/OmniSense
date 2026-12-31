package com.omnisense.feature.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.common.OmniFormatters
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
import com.omnisense.core.ui.OmniSecondaryButton
import com.omnisense.core.ui.OmniSectionHeader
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onOpenIndexHub: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val status by viewModel.indexStatus.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    var confirmWipe by remember { mutableStateOf(false) }

    Surface(modifier = modifier.fillMaxSize(), color = c.background) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Text("Settings", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                }

                // Index & Privacy Hub entry card
                item {
                    OmniCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenIndexHub) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Icon(Icons.Outlined.Storage, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Index & Privacy Hub", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                Text(
                                    "${OmniFormatters.formatCount(status.indexedItemCount)} items · ${status.activeStageLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                            }
                            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = c.textTertiary)
                        }
                    }
                }

                // Appearance
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OmniSectionHeader("Appearance")
                        OmniCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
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
                                HorizontalDivider(color = c.divider.copy(alpha = 0.6f))
                                Text("Accent color", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    AccentPreset.entries.forEach { preset ->
                                        val swatch = Color(if (c.isDark) preset.darkHex else preset.lightHex)
                                        val selected = !prefs.useDynamicColor && prefs.accentPreset == preset
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    width = if (selected) 2.5.dp else 1.dp,
                                                    color = if (selected) c.textPrimary else c.divider,
                                                    shape = CircleShape,
                                                )
                                                .padding(5.dp)
                                                .clip(CircleShape)
                                                .background(swatch)
                                                .clickable {
                                                    viewModel.setDynamicColor(false)
                                                    viewModel.setAccentPreset(preset)
                                                },
                                        )
                                    }
                                }
                                Text(
                                    if (prefs.useDynamicColor) "Using Android wallpaper accent" else prefs.accentPreset.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textTertiary,
                                )
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                                    SettingsSwitchRow(
                                        title = "Wallpaper dynamic color",
                                        subtitle = "Derive accent safely with automatic contrast clamping",
                                        checked = prefs.useDynamicColor,
                                        onCheckedChange = viewModel::setDynamicColor,
                                    )
                                }
                                HorizontalDivider(color = c.divider.copy(alpha = 0.6f))
                                Text("Result density", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    ResultDensity.entries.forEach { d ->
                                        SearchScopeChip(d.label, prefs.density == d, { viewModel.setDensity(d) })
                                    }
                                }
                            }
                        }
                    }
                }

                // Search
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OmniSectionHeader("Search")
                        OmniCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("Ranking profile", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    RankingProfile.entries.forEach { prof ->
                                        SearchScopeChip(prof.displayLabel, prefs.rankingProfile == prof, { viewModel.setRankingProfile(prof) })
                                    }
                                }
                                HorizontalDivider(color = c.divider.copy(alpha = 0.6f))
                                SettingsSwitchRow(
                                    title = "Save recent searches",
                                    subtitle = "Stored only on this device",
                                    checked = prefs.searchHistoryEnabled,
                                    onCheckedChange = viewModel::setHistoryEnabled,
                                )
                                OmniSecondaryButton(text = "Clear search history", onClick = viewModel::clearHistory)
                            }
                        }
                    }
                }

                // Accessibility & Privacy
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        OmniSectionHeader("Accessibility & privacy")
                        OmniCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                SettingsSwitchRow(
                                    title = "Reduce motion",
                                    subtitle = "Minimize transitions and crossfades",
                                    checked = prefs.reduceMotion,
                                    onCheckedChange = viewModel::setReduceMotion,
                                )
                                HorizontalDivider(color = c.divider.copy(alpha = 0.6f))
                                SettingsSwitchRow(
                                    title = "Charging-only deep indexing",
                                    subtitle = "Pause heavier background tasks on battery",
                                    checked = prefs.chargingOnlyDeepIndex,
                                    onCheckedChange = viewModel::setChargingOnly,
                                )
                                HorizontalDivider(color = c.divider.copy(alpha = 0.6f))
                                SettingsSwitchRow(
                                    title = "Lock Sensitive-data audit",
                                    subtitle = "Require device biometric or screen lock to open audit",
                                    checked = prefs.biometricLockAudit,
                                    onCheckedChange = viewModel::setBiometricLockAudit,
                                )
                                HorizontalDivider(color = c.divider.copy(alpha = 0.6f))
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OmniSecondaryButton(text = "Reset preferences", onClick = viewModel::resetPreferences)
                                    TextButton(onClick = { confirmWipe = true }) {
                                        Text("Wipe index", color = c.error)
                                    }
                                }
                            }
                        }
                    }
                }

                // About
                item {
                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text("OmniSense 0.2.0", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                            Text(
                                "Search, OCR, barcode reading, PDFs, duplicates, and redaction run locally on this device. Optional one-time HTTPS downloads fetch verified open-license models only when you approve them. No account, no ads, no analytics.",
                                style = MaterialTheme.typography.bodySmall,
                                color = c.textSecondary,
                            )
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
            title = { Text("Wipe local index?", color = c.textPrimary) },
            text = {
                Text(
                    "This removes all indexed text, OCR data, recent searches, and skipped logs. Your actual files and photos are never touched.",
                    color = c.textSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = { confirmWipe = false; viewModel.wipeIndex() }) {
                    Text("Wipe index", color = c.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipe = false }) {
                    Text("Cancel", color = c.textSecondary)
                }
            },
        )
    }
}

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
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) viewModel.onFolderAdded(context, uri)
    }

    Surface(modifier = modifier.fillMaxSize(), color = c.background) {
        Column(modifier = Modifier.fillMaxSize()) {
            Surface(color = c.primarySurface) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back", tint = c.textPrimary)
                        }
                        Text("Search locations & privacy", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    }
                    HorizontalDivider(color = c.divider)
                }
            }

            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 720.dp),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item {
                        OmniCard(modifier = Modifier.fillMaxWidth()) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Text(
                                    "${OmniFormatters.formatCount(status.indexedItemCount)} items indexed",
                                    style = MaterialTheme.typography.headlineMedium.copy(fontFeatureSettings = "tnum"),
                                    color = c.textPrimary,
                                )
                                Text(
                                    "Stage: ${status.activeStageLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textSecondary,
                                )
                                status.lastCompletedEpochMs?.let { ts ->
                                    Text(
                                        "Last updated: ${OmniFormatters.formatRelativeDate(ts)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.textTertiary,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    OmniSecondaryButton(
                                        text = if (status.state == IndexRunState.PAUSED) "Resume" else "Pause",
                                        onClick = viewModel::pauseOrResume,
                                    )
                                    OmniSecondaryButton(text = "Reindex now", onClick = viewModel::reindexNow)
                                }
                            }
                        }
                    }

                    item {
                        OmniSectionHeader(
                            title = "Search sources",
                            trailingText = "Add folder",
                            onTrailingClick = { folderLauncher.launch(null) },
                        )
                    }

                    items(sources.size) { idx ->
                        val src = sources[idx]
                        OmniCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(src.displayName, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                    val friendlyStatus = when {
                                        !src.enabled -> "Paused"
                                        src.accessState.name == "GRANTED" -> "Accessible"
                                        src.accessState.name == "PARTIAL" -> "Selected items only"
                                        src.accessState.name == "REVOKED" -> "Access changed — reconnect"
                                        else -> "Not enabled"
                                    }
                                    Text(
                                        "$friendlyStatus · ${OmniFormatters.formatCount(src.itemCount)} ${if (src.itemCount == 1) "item" else "items"}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = if (src.accessState.name == "REVOKED") c.warning else c.textTertiary,
                                    )
                                }
                                if (src.type == ContentSourceType.DOCUMENT_FOLDER) {
                                    IconButton(onClick = { confirmRemoveSource = src }, modifier = Modifier.size(48.dp)) {
                                        Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove ${src.displayName} from search", tint = c.textTertiary)
                                    }
                                }
                                Switch(
                                    checked = src.enabled,
                                    onCheckedChange = { viewModel.toggleSource(src.sourceId, it) },
                                    colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
                                )
                            }
                        }
                    }

                    item {
                        OmniCard(modifier = Modifier.fillMaxWidth(), onClick = onOpenModelPacks) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Icon(Icons.Outlined.Memory, contentDescription = null, tint = c.accent, modifier = Modifier.size(22.dp))
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Built-in AI engine", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                    Text("Photo description & smart document search status — ready offline", style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                }
                                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = c.textTertiary)
                            }
                        }
                    }

                    item {
                        OmniSecondaryButton(
                            text = "Open Android app permissions",
                            onClick = { viewModel.openAppSettings(context) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    if (skipped.isNotEmpty()) {
                        item {
                            OmniSectionHeader(
                                title = "Skipped items (${skipped.size})",
                                trailingText = "Retry all",
                                onTrailingClick = viewModel::retrySkipped,
                            )
                        }
                        items(skipped.take(15).size) { idx ->
                            val sk = skipped[idx]
                            OmniCard(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(sk.displayName, style = MaterialTheme.typography.bodyMedium, color = c.textPrimary)
                                    Text(sk.reason, style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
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
            title = { Text("Remove ${src.displayName} from search?", color = c.textPrimary) },
            text = {
                Text(
                    "OmniSense will stop indexing this location and remove its search entries. Files on your device are never deleted.",
                    color = c.textSecondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val id = src.sourceId
                    confirmRemoveSource = null
                    viewModel.forgetSource(id)
                }) { Text("Remove from search", color = c.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveSource = null }) { Text("Cancel", color = c.textSecondary) }
            },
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
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedTrackColor = c.accent, checkedThumbColor = c.onAccent),
        )
    }
}
