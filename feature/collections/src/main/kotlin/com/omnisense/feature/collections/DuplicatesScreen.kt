package com.omnisense.feature.collections

import android.app.Activity
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.DuplicateClass
import com.omnisense.core.domain.DuplicateGroup
import com.omnisense.core.domain.DuplicatesRepository
import com.omnisense.core.domain.IndexedItem
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniLoadingIndicator
import com.omnisense.core.ui.OmniSecondaryButton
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

    fun runScan() {
        if (_scanning.value) return
        viewModelScope.launch {
            _scanning.value = true
            runCatching { repo.scanTier2VisualAndExactHashes() }
            _scanning.value = false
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
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    val filtered = allGroups.filter { it.classification == activeClass }
    val selectedItems = filtered.flatMap { it.items }.filter { it.itemId in selectedIds }.distinctBy { it.itemId }
    val selectedBytes = selectedItems.sumOf { it.sizeBytes }

    val trashLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val ids = selectedItems.map { it.itemId }
            viewModel.markDeleted(ids)
            selectedIds.clear()
            scope.launch { snackbar.showSnackbar("Moved ${ids.size} item(s) to trash.") }
        } else {
            scope.launch { snackbar.showSnackbar("No files were changed.") }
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
                        Text("Duplicates & cleanup", style = MaterialTheme.typography.titleMedium, color = c.textPrimary, modifier = Modifier.weight(1f))
                        IconButton(onClick = viewModel::runScan, enabled = !scanning, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "Run duplicate scan", tint = if (scanning) c.textTertiary else c.accent)
                        }
                    }
                    HorizontalDivider(color = c.divider)
                }
            }
        },
        bottomBar = {
            if (selectedItems.isNotEmpty()) {
                Surface(color = c.elevatedSurface) {
                    Column {
                        HorizontalDivider(color = c.divider)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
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
                            OmniSecondaryButton(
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
                                                scope.launch { snackbar.showSnackbar("System trash dialog unavailable for these files.") }
                                            }
                                        } else {
                                            scope.launch { snackbar.showSnackbar("Only MediaStore items support bulk trash here.") }
                                        }
                                    } else {
                                        scope.launch { snackbar.showSnackbar("Bulk trash confirmation requires Android 11+.") }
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
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DuplicateClass.entries.forEach { cls ->
                        val count = allGroups.count { it.classification == cls }
                        SearchScopeChip(
                            label = "${cls.label.substringBefore(' ')} ($count)",
                            isSelected = activeClass == cls,
                            onClick = {
                                activeClass = cls
                                selectedIds.clear()
                            },
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(activeClass.explanation, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                Spacer(Modifier.height(12.dp))

                if (scanning) {
                    OmniLoadingIndicator("Checking full SHA-256 & perceptual hashes…", modifier = Modifier.padding(bottom = 12.dp))
                }

                if (filtered.isEmpty()) {
                    OmniEmptyState(
                        icon = Icons.Outlined.FileCopy,
                        title = "No ${activeClass.label.lowercase()} found",
                        message = "Tap Scan to verify file fingerprints and perceptual hashes on accessible sources.",
                        actionLabel = "Scan now",
                        onAction = viewModel::runScan,
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(filtered, key = { it.groupId }) { group ->
                            DuplicateGroupCard(
                                group = group,
                                selectedIds = selectedIds.toSet(),
                                onToggleSelect = { id ->
                                    if (id in selectedIds) selectedIds.remove(id) else selectedIds.add(id)
                                },
                                onOpenItem = onOpenItem,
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
) {
    val c = OmniTheme.colors
    OmniCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${group.classification.label} · ${group.items.size} copies",
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                )
                if (group.reclaimableBytes > 0L) {
                    Text(
                        "Up to ${OmniFormatters.formatBytes(group.reclaimableBytes)}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = c.textTertiary,
                    )
                }
            }
            Text(group.keepReason, style = MaterialTheme.typography.labelSmall, color = c.success)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                group.items.take(2).forEach { item ->
                    val isKeep = item.itemId == group.suggestedKeepItemId
                    val isSelected = item.itemId in selectedIds
                    CompareTile(
                        item = item,
                        isSuggestedKeep = isKeep,
                        isSelected = isSelected,
                        onToggleSelect = { onToggleSelect(item.itemId) },
                        onOpen = { onOpenItem(item.itemId) },
                        modifier = Modifier.weight(1f),
                    )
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
        shape = OmniTheme.radii.chip,
        color = c.elevatedSurface,
        border = BorderStroke(1.dp, if (isSelected) c.error else if (isSuggestedKeep) c.success.copy(alpha = 0.6f) else c.divider),
        onClick = onOpen,
    ) {
        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(110.dp)
                    .clip(OmniTheme.radii.sm)
                    .background(c.secondarySurface),
            ) {
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current).data(item.localUri).size(300).build(),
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
            Text(item.displayPath.substringBeforeLast('/', ""), style = MaterialTheme.typography.labelSmall, color = c.textTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    colors = CheckboxDefaults.colors(checkedColor = c.error),
                )
            }
        }
    }
}
