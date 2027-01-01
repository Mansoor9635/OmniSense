package com.omnisense.feature.collections

import android.app.Activity
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniHaptics
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.DuplicateClass
import com.omnisense.core.domain.DuplicateGroup
import com.omnisense.core.domain.DuplicatesRepository
import com.omnisense.core.domain.IndexedItem
import com.omnisense.core.ui.LocalOmniToast
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniHairlineDivider
import com.omnisense.core.ui.OmniLoadingIndicator
import com.omnisense.core.ui.OmniPrimaryButton
import com.omnisense.core.ui.OmniTopBar
import com.omnisense.core.ui.SearchScopeChip
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class DuplicatesViewModel @Inject constructor(
    private val repo: DuplicatesRepository,
) : ViewModel() {

    val groups: StateFlow<List<DuplicateGroup>> = repo.observeDuplicateGroups()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _scanning = MutableStateFlow(false)
    val scanning: StateFlow<Boolean> = _scanning.asStateFlow()

    fun runScan(onFinished: ((Int) -> Unit)? = null) {
        if (_scanning.value) return
        viewModelScope.launch {
            _scanning.value = true
            runCatching { repo.scanTier2VisualAndExactHashes() }
            _scanning.value = false
            onFinished?.invoke(groups.value.size)
        }
    }

    fun markDeleted(deletedIds: List<String>) {
        viewModelScope.launch { repo.refreshAfterDeletion(deletedIds) }
    }
}

@Composable
fun DuplicatesScreen(
    onBack: () -> Unit,
    onOpenItem: (itemId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: DuplicatesViewModel = hiltViewModel(),
) {
    val allGroups by viewModel.groups.collectAsStateWithLifecycle()
    val scanning by viewModel.scanning.collectAsStateWithLifecycle()
    var activeClass by remember { mutableStateOf(DuplicateClass.EXACT) }
    val selectedIds = remember { mutableStateListOf<String>() }
    val c = OmniTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val toast = LocalOmniToast.current

    val filtered = allGroups.filter { it.classification == activeClass }
    val selectedItems = filtered.flatMap { it.items }.filter { it.itemId in selectedIds }.distinctBy { it.itemId }
    val selectedBytes = selectedItems.sumOf { it.sizeBytes }

    val trashLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val ids = selectedItems.map { it.itemId }
            viewModel.markDeleted(ids)
            selectedIds.clear()
            toast?.show("Moved ${ids.size} ${if (ids.size == 1) "item" else "items"} to trash")
        } else {
            toast?.show("No files were changed")
        }
    }

    val startScan: () -> Unit = {
        viewModel.runScan { count ->
            toast?.show(
                if (count == 0) "No duplicates found"
                else "Found $count duplicate ${if (count == 1) "group" else "groups"}"
            )
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = c.background,
        topBar = {
            OmniTopBar(
                title = "Duplicates & cleanup",
                onBack = onBack,
                trailingContent = {
                    IconButton(onClick = startScan, enabled = !scanning, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Outlined.Refresh, contentDescription = "Scan for duplicates", tint = if (scanning) c.textTertiary else c.accent)
                    }
                },
            )
        },
        bottomBar = {
            AnimatedVisibility(
                visible = selectedItems.isNotEmpty(),
                enter = fadeIn(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Quick)) +
                    slideInVertically(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedDecel)) { it },
                exit = fadeOut(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Micro)) +
                    slideOutVertically(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedAccel)) { it },
            ) {
                Surface(color = c.elevatedSurface) {
                    Column {
                        OmniHairlineDivider()
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column {
                                Text(
                                    "${selectedItems.size} selected",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    color = c.textPrimary,
                                )
                                Text(
                                    OmniFormatters.formatBytes(selectedBytes),
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = c.textSecondary,
                                )
                            }
                            OmniPrimaryButton(
                                text = "Move to trash",
                                onClick = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                                        val uris = selectedItems.mapNotNull { it.localUri?.let(Uri::parse) }
                                            .filter { it.scheme == "content" && it.authority == MediaStore.AUTHORITY }
                                        if (uris.isNotEmpty()) {
                                            runCatching {
                                                val pi = MediaStore.createTrashRequest(context.contentResolver, uris, true)
                                                trashLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                                            }.onFailure {
                                                toast?.show("System trash dialog unavailable for these files")
                                            }
                                        } else {
                                            toast?.show("Only gallery photos and videos can be trashed in bulk here")
                                        }
                                    } else {
                                        toast?.show("Bulk trash requires Android 11 or newer")
                                    }
                                },
                            )
                        }
                    }
                }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            Column(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp).padding(horizontal = 20.dp)) {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DuplicateClass.entries.forEach { cls ->
                        val count = allGroups.count { it.classification == cls }
                        SearchScopeChip(
                            label = "${cls.label.substringBefore(' ')} ($count)",
                            isSelected = activeClass == cls,
                            onClick = { activeClass = cls; selectedIds.clear() },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(activeClass.explanation, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                Spacer(Modifier.height(14.dp))

                AnimatedVisibility(visible = scanning) {
                    OmniLoadingIndicator("Looking for duplicate and similar files…", modifier = Modifier.padding(bottom = 12.dp))
                }

                if (filtered.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        OmniEmptyState(
                            icon = Icons.Outlined.FileCopy,
                            title = "No ${activeClass.label.lowercase()} yet",
                            message = "Scan your library to spot exact copies, resized images, and look-alike photos.",
                            accentTint = c.typeArchive,
                            actionLabel = "Scan now",
                            onAction = startScan,
                            usePrimaryAction = true,
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        items(filtered, key = { it.groupId }) { group ->
                            DuplicateGroupCard(
                                group = group,
                                selectedIds = selectedIds.toSet(),
                                onToggleSelect = { id ->
                                    OmniHaptics.selection(haptic)
                                    if (id in selectedIds) selectedIds.remove(id) else selectedIds.add(id)
                                },
                                onOpenItem = onOpenItem,
                                modifier = Modifier.animateItem(
                                    fadeInSpec = if (OmniTheme.reduceMotion) null else tween(OmniMotion.Duration.Quick),
                                    fadeOutSpec = if (OmniTheme.reduceMotion) null else tween(OmniMotion.Duration.Micro),
                                    placementSpec = if (OmniTheme.reduceMotion) null else OmniSpring.standard(),
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DuplicateGroupCard(
    group: DuplicateGroup,
    selectedIds: Set<String>,
    onToggleSelect: (String) -> Unit,
    onOpenItem: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    OmniCard(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("${group.classification.label} · ${group.items.size} copies", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                if (group.reclaimableBytes > 0L) {
                    Text(
                        "Save ${OmniFormatters.formatBytes(group.reclaimableBytes)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = c.accent,
                    )
                }
            }
            Text(group.keepReason, style = MaterialTheme.typography.labelSmall, color = c.success)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                group.items.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { item ->
                            CompareTile(
                                item = item,
                                isSuggestedKeep = item.itemId == group.suggestedKeepItemId,
                                isSelected = item.itemId in selectedIds,
                                onToggleSelect = { onToggleSelect(item.itemId) },
                                onOpen = { onOpenItem(item.itemId) },
                                modifier = Modifier.weight(1f),
                            )
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun CompareTile(
    item: IndexedItem,
    isSuggestedKeep: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    Surface(
        modifier = modifier,
        shape = OmniTheme.radii.sm,
        color = c.elevatedSurface,
        border = if (isSelected) BorderStroke(1.5.dp, c.error) else null,
        onClick = onOpen,
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier.fillMaxWidth().height(116.dp).clip(OmniTheme.radii.xs).background(c.secondarySurface),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(item.localUri).size(320).build(),
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Text(item.title, style = MaterialTheme.typography.labelMedium, color = c.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val dims = listOfNotNull(item.metadata["widthPx"], item.metadata["heightPx"]).takeIf { it.size == 2 }?.joinToString("×")
            Text(
                buildString {
                    if (dims != null) append("$dims · ")
                    append(OmniFormatters.formatBytes(item.sizeBytes))
                },
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = c.textTertiary,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (isSuggestedKeep) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, tint = c.success, modifier = Modifier.size(14.dp))
                        Text("Keep", style = MaterialTheme.typography.labelSmall, color = c.success)
                    }
                } else {
                    Text("Copy", style = MaterialTheme.typography.labelSmall, color = c.textTertiary)
                }
                Checkbox(checked = isSelected, onCheckedChange = { onToggleSelect() }, colors = CheckboxDefaults.colors(checkedColor = c.error))
            }
        }
    }
}
