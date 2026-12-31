package com.omnisense.feature.search

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Keyboard
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.IndexRunState
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.RankingProfile
import com.omnisense.core.domain.SearchFilter
import com.omnisense.core.domain.SearchScope
import com.omnisense.core.ui.DismissibleFilterChip
import com.omnisense.core.ui.MediaThumbnail
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniLoadingIndicator
import com.omnisense.core.ui.OmniPrimaryButton
import com.omnisense.core.ui.OmniSearchField
import com.omnisense.core.ui.OmniSectionHeader
import com.omnisense.core.ui.OmniStatusPill
import com.omnisense.core.ui.SearchResultRow
import com.omnisense.core.ui.SearchScopeChip

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    viewModel: SearchViewModel,
    onOpenResult: (itemId: String, queryTerms: String) -> Unit,
    onOpenIndexHub: () -> Unit,
    onPickImageForVisual: () -> Unit,
    modifier: Modifier = Modifier,
    focusSignal: Int = 0,
    onOpenModelsManager: () -> Unit = onOpenIndexHub,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val indexStatus by viewModel.indexStatus.collectAsStateWithLifecycle()
    val recent by viewModel.recentSearches.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val isPhotoSearchReady by viewModel.isPhotoSearchReady.collectAsStateWithLifecycle()
    val photoEmbedProgress by viewModel.photoEmbedProgress.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    val focusRequester = remember { FocusRequester() }
    val listState = rememberLazyListState()

    LaunchedEffect(focusSignal) {
        if (focusSignal > 0) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    val isEmptyQueryState = state.rawQuery.isBlank() && state.scope == SearchScope.ALL && state.userFilters.isEmpty()
    val activeChips = state.parsedFilters + state.userFilters

    Surface(
        modifier = modifier
            .fillMaxSize()
            .onPreviewKeyEvent { ev ->
                if (ev.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when {
                    ev.isCtrlPressed && ev.key == Key.K -> {
                        focusRequester.requestFocus(); true
                    }
                    ev.isCtrlPressed && ev.key == Key.F -> {
                        viewModel.setFiltersSheetVisible(true); true
                    }
                    ev.isCtrlPressed && ev.key == Key.Slash -> {
                        viewModel.setShortcutsSheetVisible(true); true
                    }
                    ev.key == Key.DirectionDown -> {
                        viewModel.moveSelection(1); true
                    }
                    ev.key == Key.DirectionUp -> {
                        viewModel.moveSelection(-1); true
                    }
                    ev.key == Key.Enter && state.selectedItemId != null -> {
                        onOpenResult(state.selectedItemId!!, state.rawQuery); true
                    }
                    ev.key == Key.Escape && state.rawQuery.isNotEmpty() -> {
                        viewModel.clearQuery(); true
                    }
                    else -> false
                }
            },
        color = c.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
            ) {
                Spacer(Modifier.height(12.dp))
                // Compact top brand + honest indexing status pill
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text(
                            text = "OmniSense",
                            style = MaterialTheme.typography.headlineMedium,
                            color = c.textPrimary,
                        )
                    }
                    val statusLabel = when (indexStatus.state) {
                        IndexRunState.INDEXING -> "Indexing · ${OmniFormatters.formatCount(indexStatus.indexedItemCount)}"
                        IndexRunState.PAUSED -> "Paused · ${OmniFormatters.formatCount(indexStatus.indexedItemCount)}"
                        else -> "${OmniFormatters.formatCount(indexStatus.indexedItemCount)} on-device"
                    }
                    OmniStatusPill(
                        text = statusLabel,
                        isActive = indexStatus.state == IndexRunState.INDEXING,
                        onClick = onOpenIndexHub,
                    )
                }

                Spacer(Modifier.height(14.dp))

                OmniSearchField(
                    query = state.rawQuery,
                    onQueryChange = viewModel::onQueryChange,
                    placeholder = "Search files, photos, text and more",
                    focusRequester = focusRequester,
                    onClear = viewModel::clearQuery,
                    onImageSearchClick = onPickImageForVisual,
                    onSearchAction = viewModel::submitCurrentSearch,
                )

                Spacer(Modifier.height(12.dp))

                // Horizontal scope chips + filters trigger
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(end = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(SearchScope.entries) { scope ->
                            SearchScopeChip(
                                label = scope.displayLabel,
                                isSelected = state.scope == scope,
                                onClick = { viewModel.onScopeChange(scope) },
                            )
                        }
                    }
                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(22.dp)
                            .background(c.divider),
                    )
                    Spacer(Modifier.width(2.dp))
                    IconButton(
                        onClick = { viewModel.setFiltersSheetVisible(true) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.FilterList,
                            contentDescription = "Open search filters",
                            tint = if (state.userFilters.isNotEmpty()) c.accent else c.textSecondary,
                        )
                    }
                }

                // Editable parsed + active filter chips
                if (activeChips.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        activeChips.forEach { chip ->
                            DismissibleFilterChip(
                                label = chip.label,
                                onDismiss = { viewModel.dismissFilter(chip) },
                            )
                        }
                    }
                }

                // Invisible screen-reader polite live region (debounced)
                if (state.announcementText.isNotEmpty()) {
                    Text(
                        text = state.announcementText,
                        color = c.background,
                        modifier = Modifier
                            .height(1.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                Spacer(Modifier.height(12.dp))
            }

            val reduceMotion = OmniTheme.reduceMotion
            AnimatedContent(
                targetState = isEmptyQueryState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                transitionSpec = {
                    val dur = if (reduceMotion) 0 else OmniMotion.CONTENT_MS
                    fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                },
                label = "search_mode",
            ) { empty ->
                if (empty) {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (prefs.searchHistoryEnabled && recent.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OmniSectionHeader(
                                        title = "Recent searches",
                                        trailingText = "Clear all",
                                        onTrailingClick = viewModel::clearRecentSearches,
                                    )
                                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                                        Column {
                                            recent.take(5).forEachIndexed { idx, rec ->
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clickable { viewModel.applyRecentSearch(rec.query) }
                                                        .padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                ) {
                                                    Icon(
                                                        Icons.Outlined.History,
                                                        contentDescription = null,
                                                        tint = c.textTertiary,
                                                        modifier = Modifier.size(18.dp),
                                                    )
                                                    Spacer(Modifier.width(12.dp))
                                                    Text(
                                                        rec.query,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = c.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                        modifier = Modifier.weight(1f),
                                                    )
                                                    Text(
                                                        OmniFormatters.formatRelativeDate(rec.lastUsedEpochMs),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = c.textTertiary,
                                                    )
                                                    IconButton(
                                                        onClick = { viewModel.removeRecentSearch(rec.query) },
                                                        modifier = Modifier.size(48.dp),
                                                    ) {
                                                        Icon(
                                                            Icons.Outlined.Close,
                                                            contentDescription = "Remove ${rec.query}",
                                                            tint = c.textTertiary,
                                                            modifier = Modifier.size(16.dp),
                                                        )
                                                    }
                                                }
                                                if (idx < minOf(recent.lastIndex, 4)) {
                                                    HorizontalDivider(color = c.divider.copy(alpha = 0.6f))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                OmniSectionHeader(title = "Explore your device")
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    QuickScopeTile(
                                        icon = Icons.Outlined.Screenshot,
                                        title = "Screenshots",
                                        subtitle = "Text inside captures",
                                        onClick = { viewModel.applySmartFilter(SearchScope.PHOTOS) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    QuickScopeTile(
                                        icon = Icons.Outlined.PictureAsPdf,
                                        title = "PDF documents",
                                        subtitle = "Pages & content",
                                        onClick = { viewModel.applySmartFilter(SearchScope.DOCUMENTS) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    QuickScopeTile(
                                        icon = Icons.Outlined.Android,
                                        title = "Installed apps",
                                        subtitle = "Launch instantly",
                                        onClick = { viewModel.applySmartFilter(SearchScope.APPS) },
                                        modifier = Modifier.weight(1f),
                                    )
                                    QuickScopeTile(
                                        icon = Icons.Outlined.Settings,
                                        title = "Device settings",
                                        subtitle = "System shortcuts",
                                        onClick = { viewModel.applySmartFilter(SearchScope.SETTINGS) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Try: “sunset mountains”, “dog on beach”, or “tax pdf”",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = c.textTertiary,
                                )
                                IconButton(
                                    onClick = { viewModel.setShortcutsSheetVisible(true) },
                                    modifier = Modifier.size(48.dp),
                                ) {
                                    Icon(
                                        Icons.Outlined.Keyboard,
                                        contentDescription = "Keyboard shortcuts",
                                        tint = c.textTertiary,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Active Search Results
                    if (state.results.isEmpty() && !state.isQuerying) {
                        val recoveryMessage = when {
                            activeChips.isNotEmpty() -> "No items matched your query with the active filters."
                            state.scope != SearchScope.ALL -> "No ${state.scope.displayLabel.lowercase()} matched “${state.rawQuery.trim()}”."
                            else -> "Check if the relevant folder or media source is enabled in Index & Privacy."
                        }
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            OmniEmptyState(
                                icon = Icons.Outlined.SearchOff,
                                title = "No matches found",
                                message = recoveryMessage,
                                actionLabel = when {
                                    activeChips.isNotEmpty() || state.scope != SearchScope.ALL -> "Reset filters"
                                    else -> "Check sources"
                                },
                                onAction = when {
                                    activeChips.isNotEmpty() || state.scope != SearchScope.ALL -> viewModel::resetFilters
                                    else -> onOpenIndexHub
                                },
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(bottom = 28.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "results_meta") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(bottom = 2.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val countLabel = buildString {
                                        append("${state.results.size} ${if (state.results.size == 1) "result" else "results"}")
                                        if (state.elapsedMs > 0L) append(" · ${state.elapsedMs} ms")
                                    }
                                    Text(
                                        text = countLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = c.textTertiary,
                                    )
                                    if (state.scope == SearchScope.PHOTOS) {
                                        IconButton(
                                            onClick = viewModel::toggleMediaGridMode,
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (prefs.mediaGridMode) Icons.Outlined.ViewAgenda else Icons.Outlined.GridView,
                                                contentDescription = if (prefs.mediaGridMode) "Switch to list view" else "Switch to grid view",
                                                tint = c.textSecondary,
                                                modifier = Modifier.size(18.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.scope == SearchScope.PHOTOS && !isPhotoSearchReady) {
                                item(key = "clip_setup_banner") {
                                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Text(
                                                "Describe any photo to find it offline (147 MB setup).",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = c.textSecondary,
                                                modifier = Modifier.weight(1f),
                                            )
                                            TextButton(onClick = onOpenModelsManager) {
                                                Text("Set up", color = c.accent)
                                            }
                                        }
                                    }
                                }
                            } else if (photoEmbedProgress.isRunning && (state.scope == SearchScope.PHOTOS || state.scope == SearchScope.ALL)) {
                                item(key = "clip_indexing_banner") {
                                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            Text(
                                                "Analyzing photos for description search · ${photoEmbedProgress.indexedCount} / ${photoEmbedProgress.totalCount}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = c.textPrimary,
                                            )
                                            LinearProgressIndicator(
                                                progress = {
                                                    if (photoEmbedProgress.totalCount > 0) {
                                                        (photoEmbedProgress.indexedCount.toFloat() / photoEmbedProgress.totalCount.toFloat()).coerceIn(0f, 1f)
                                                    } else 0f
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                color = c.accent,
                                                trackColor = c.divider,
                                            )
                                        }
                                    }
                                }
                            }

                            if (state.isQuerying && state.results.isEmpty()) {
                                item(key = "querying_pill") {
                                    OmniLoadingIndicator(label = "Searching local index…")
                                }
                            }

                            if (state.scope == SearchScope.PHOTOS && prefs.mediaGridMode) {
                                val rows = state.results.chunked(3)
                                items(rows, key = { r -> r.joinToString("_") { it.item.itemId } }) { chunk ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        chunk.forEach { res ->
                                            MediaThumbnail(
                                                item = res.item,
                                                size = 112.dp,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clickable {
                                                        viewModel.selectResult(res.item.itemId)
                                                        onOpenResult(res.item.itemId, state.rawQuery)
                                                    }
                                                    .semantics { contentDescription = res.item.title },
                                            )
                                        }
                                        repeat(3 - chunk.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            } else {
                                state.groups.forEach { group ->
                                    item(key = "hdr_${group.title}") {
                                        OmniSectionHeader(
                                            title = group.title,
                                            trailingText = "${group.items.size}",
                                            modifier = Modifier.padding(top = 6.dp),
                                        )
                                    }
                                    items(
                                        items = group.items,
                                        key = { "${group.title}_${it.item.itemId}" },
                                    ) { result ->
                                        SearchResultRow(
                                            result = result,
                                            density = prefs.density,
                                            selected = result.item.itemId == state.selectedItemId,
                                            onClick = {
                                                viewModel.selectResult(result.item.itemId)
                                                onOpenResult(result.item.itemId, state.rawQuery)
                                            },
                                            onTogglePin = { viewModel.togglePin(result.item.itemId) },
                                        )
                                    }
                                }
                            }

                            if (indexStatus.state == IndexRunState.INDEXING) {
                                item(key = "indexing_strip") {
                                    Surface(
                                        shape = OmniTheme.radii.chip,
                                        color = c.elevatedSurface,
                                        modifier = Modifier.padding(top = 8.dp),
                                    ) {
                                        Text(
                                            text = "Still checking deeper content — new matches appear automatically.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.textSecondary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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

    if (state.showFiltersSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { viewModel.setFiltersSheetVisible(false) },
            sheetState = sheetState,
            containerColor = c.elevatedSurface,
            shape = OmniTheme.radii.sheet,
        ) {
            AdvancedFiltersSheetContent(
                activeFilters = state.userFilters,
                rankingProfile = prefs.rankingProfile,
                onToggleFilter = viewModel::toggleUserFilter,
                onSelectRanking = viewModel::setRankingProfile,
                onReset = viewModel::resetFilters,
                onApply = { viewModel.setFiltersSheetVisible(false) },
                resultCount = state.results.size,
            )
        }
    }

    if (state.showShortcutsSheet) {
        ModalBottomSheet(
            onDismissRequest = { viewModel.setShortcutsSheetVisible(false) },
            containerColor = c.elevatedSurface,
            shape = OmniTheme.radii.sheet,
        ) {
            KeyboardShortcutsSheetContent(
                onClose = { viewModel.setShortcutsSheetVisible(false) },
            )
        }
    }
}

@Composable
private fun QuickScopeTile(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    OmniCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(icon, contentDescription = null, tint = c.accent, modifier = Modifier.size(20.dp))
            Text(title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 1)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = c.textTertiary, maxLines = 1)
        }
    }
}

@Composable
private fun AdvancedFiltersSheetContent(
    activeFilters: List<SearchFilter>,
    rankingProfile: RankingProfile,
    onToggleFilter: (SearchFilter) -> Unit,
    onSelectRanking: (RankingProfile) -> Unit,
    onReset: () -> Unit,
    onApply: () -> Unit,
    resultCount: Int,
) {
    val c = OmniTheme.colors
    val quickFilters = listOf(
        SearchViewModel.QUICK_SIZE_1MB,
        SearchViewModel.QUICK_SIZE_10MB,
        SearchViewModel.QUICK_HAS_TEXT,
        SearchViewModel.QUICK_HAS_QR,
        SearchViewModel.QUICK_SENSITIVE,
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Filters", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            TextButton(onClick = onReset) { Text("Reset", color = c.accent) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Content & size", style = MaterialTheme.typography.titleSmall, color = c.textSecondary)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                quickFilters.forEach { f ->
                    val selected = activeFilters.any { it.id == f.id }
                    SearchScopeChip(label = f.label, isSelected = selected, onClick = { onToggleFilter(f) })
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Ranking priority", style = MaterialTheme.typography.titleSmall, color = c.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RankingProfile.entries.forEach { prof ->
                    SearchScopeChip(
                        label = prof.displayLabel,
                        isSelected = rankingProfile == prof,
                        onClick = { onSelectRanking(prof) },
                    )
                }
            }
        }

        OmniPrimaryButton(
            text = if (resultCount > 0) "Show $resultCount results" else "Done",
            onClick = onApply,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 16.dp),
        )
    }
}

@Composable
private fun KeyboardShortcutsSheetContent(onClose: () -> Unit) {
    val c = OmniTheme.colors
    val shortcuts = listOf(
        "Ctrl + K" to "Focus search field",
        "Ctrl + F" to "Open filters",
        "↑ / ↓" to "Move result selection",
        "Enter" to "Open selected result",
        "Esc" to "Clear query / close sheet",
        "Ctrl + /" to "Show this shortcuts guide",
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("Keyboard shortcuts", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
        shortcuts.forEach { (keys, desc) ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                Surface(shape = OmniTheme.radii.sm, color = c.secondarySurface) {
                    Text(keys, style = MaterialTheme.typography.labelMedium, color = c.textPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
        }
        OmniPrimaryButton(text = "Close", onClick = onClose, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }
}
