package com.omnisense.feature.search

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material.icons.outlined.FolderZip
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.SearchOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniHaptics
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.IndexRunState
import com.omnisense.core.domain.RankingProfile
import com.omnisense.core.domain.SearchFilter
import com.omnisense.core.domain.SearchScope
import com.omnisense.core.ui.DismissibleFilterChip
import com.omnisense.core.ui.LocalOmniToast
import com.omnisense.core.ui.MediaThumbnail
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniCategoryBadge
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniHairlineDivider
import com.omnisense.core.ui.OmniPrimaryButton
import com.omnisense.core.ui.OmniSearchField
import com.omnisense.core.ui.OmniSectionHeader
import com.omnisense.core.ui.OmniSkeletonRow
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
    reselectSignal: Int = 0,
    onOpenModelsManager: () -> Unit = onOpenIndexHub,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val indexStatus by viewModel.indexStatus.collectAsStateWithLifecycle()
    val recent by viewModel.recentSearches.collectAsStateWithLifecycle()
    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val smartProgress by viewModel.smartIndexProgress.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val haptic = LocalHapticFeedback.current
    val toast = LocalOmniToast.current
    val listState = rememberLazyListState()
    var isSearchFocused by remember { mutableStateOf(false) }

    val isEmptyQueryState = state.rawQuery.isBlank() && state.scope == SearchScope.ALL && state.userFilters.isEmpty()

    // Pressing Back exits search focus / clears active search before leaving the app
    BackHandler(enabled = isSearchFocused || !isEmptyQueryState) {
        if (state.rawQuery.isNotEmpty() || state.scope != SearchScope.ALL || state.userFilters.isNotEmpty()) {
            viewModel.clearQuery()
            viewModel.resetFilters()
        }
        focusManager.clearFocus()
        isSearchFocused = false
    }

    LaunchedEffect(focusSignal) {
        if (focusSignal > 0) {
            runCatching { focusRequester.requestFocus() }
        }
    }

    LaunchedEffect(reselectSignal) {
        if (reselectSignal > 0) {
            runCatching { listState.animateScrollToItem(0) }
        }
    }

    val activeChips = state.parsedFilters + state.userFilters
    val collapseHeader = !isEmptyQueryState || isSearchFocused
    val animMs = if (OmniTheme.reduceMotion) 0 else OmniMotion.CONTENT_MS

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
                .padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
            ) {
                // Editorial hero header — collapses smoothly during active search / typing
                AnimatedVisibility(
                    visible = !collapseHeader,
                    enter = fadeIn(tween(animMs, easing = OmniMotion.emphasizedDecel)) +
                        expandVertically(tween(animMs, easing = OmniMotion.emphasizedDecel)),
                    exit = fadeOut(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Micro, easing = OmniMotion.emphasizedAccel)) +
                        shrinkVertically(tween(animMs, easing = OmniMotion.emphasizedAccel)),
                ) {
                    Column(modifier = Modifier.padding(top = 18.dp, bottom = 18.dp)) {
                        val isIndexing = indexStatus.state == IndexRunState.INDEXING || smartProgress.isRunning
                        val showStatusPill = isIndexing || indexStatus.state == IndexRunState.PAUSED || indexStatus.indexedItemCount == 0
                        if (showStatusPill) {
                            val statusText = when {
                                isIndexing -> "Getting your device ready"
                                indexStatus.state == IndexRunState.PAUSED -> "Search updates paused"
                                else -> "Add locations to start"
                            }
                            OmniStatusPill(
                                text = statusText,
                                isActive = isIndexing,
                                onClick = onOpenIndexHub,
                            )
                            Spacer(Modifier.height(10.dp))
                        }
                        Text(
                            text = "Find anything.",
                            style = MaterialTheme.typography.displayLarge,
                            color = c.textPrimary,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "Search across your accessible device content.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.textSecondary,
                        )
                    }
                }

                if (collapseHeader) Spacer(Modifier.height(10.dp))

                OmniSearchField(
                    query = state.rawQuery,
                    onQueryChange = viewModel::onQueryChange,
                    placeholder = "Search files, photos, apps and more",
                    focusRequester = focusRequester,
                    onClear = viewModel::clearQuery,
                    onImageSearchClick = onPickImageForVisual,
                    onSearchAction = viewModel::submitCurrentSearch,
                    onFocusChanged = { isSearchFocused = it },
                    showBackButton = collapseHeader && isSearchFocused,
                    onBackClick = {
                        focusManager.clearFocus()
                        isSearchFocused = false
                    },
                )

                Spacer(Modifier.height(12.dp))

                // Icon-assisted category scope row + compact filter action
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    LazyRow(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(end = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(SearchScope.entries) { scope ->
                            SearchScopeChip(
                                label = scope.displayLabel,
                                isSelected = state.scope == scope,
                                icon = scopeIcon(scope),
                                accentTint = scopeTint(scope),
                                onClick = { viewModel.onScopeChange(scope) },
                            )
                        }
                    }
                    IconButton(
                        onClick = { viewModel.setFiltersSheetVisible(true) },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Tune,
                            contentDescription = "Open search filters",
                            tint = if (state.userFilters.isNotEmpty()) c.accent else c.textSecondary,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }

                AnimatedVisibility(
                    visible = activeChips.isNotEmpty(),
                    enter = fadeIn(tween(animMs, easing = OmniMotion.emphasizedDecel)) +
                        expandVertically(tween(animMs, easing = OmniMotion.emphasizedDecel)),
                    exit = fadeOut(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Micro, easing = OmniMotion.emphasizedAccel)) +
                        shrinkVertically(tween(animMs, easing = OmniMotion.emphasizedAccel)),
                ) {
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
                                onDismiss = {
                                    OmniHaptics.selection(haptic)
                                    viewModel.dismissFilter(chip)
                                },
                            )
                        }
                    }
                }

                if (state.announcementText.isNotEmpty()) {
                    Text(
                        text = state.announcementText,
                        color = c.background,
                        modifier = Modifier
                            .height(1.dp)
                            .semantics { liveRegion = LiveRegionMode.Polite },
                    )
                }

                Spacer(Modifier.height(10.dp))
            }

            AnimatedContent(
                targetState = isEmptyQueryState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .widthIn(max = 720.dp),
                transitionSpec = {
                    fadeIn(tween(animMs, easing = OmniMotion.standardEasing)) togetherWith
                        fadeOut(tween(animMs, easing = OmniMotion.standardEasing))
                },
                label = "search_mode",
            ) { empty ->
                if (empty) {
                    LazyColumn(
                        contentPadding = PaddingValues(top = 8.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(26.dp),
                    ) {
                        // Contextual indexing progress ONLY while active
                        if (smartProgress.isRunning) {
                            item(key = "home_smart_progress") {
                                OmniCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = onOpenModelsManager,
                                    containerColor = c.elevatedSurface,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        val label = when {
                                            smartProgress.isPreparingEngine -> "Preparing on-device intelligence…"
                                            smartProgress.isPhotoIndexing -> "Learning your photos · ${smartProgress.photosIndexed} of ${smartProgress.photosTotal}"
                                            else -> "Reading documents & notes · ${smartProgress.textsIndexed} of ${smartProgress.textsTotal}"
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(label, style = MaterialTheme.typography.labelMedium, color = c.textPrimary)
                                            Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = c.textTertiary, modifier = Modifier.size(16.dp))
                                        }
                                        val frac = when {
                                            smartProgress.isPhotoIndexing && smartProgress.photosTotal > 0 ->
                                                (smartProgress.photosIndexed.toFloat() / smartProgress.photosTotal.toFloat()).coerceIn(0f, 1f)
                                            smartProgress.isTextIndexing && smartProgress.textsTotal > 0 ->
                                                (smartProgress.textsIndexed.toFloat() / smartProgress.textsTotal.toFloat()).coerceIn(0f, 1f)
                                            else -> null
                                        }
                                        if (frac != null) {
                                            val smoothFrac by animateFloatAsState(
                                                targetValue = frac,
                                                animationSpec = if (OmniTheme.reduceMotion) tween(0) else OmniSpring.soft(),
                                                label = "home_index_prog",
                                            )
                                            LinearProgressIndicator(progress = { smoothFrac }, modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
                                        } else {
                                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
                                        }
                                    }
                                }
                            }
                        }

                        // Borderless editorial Recent Searches list
                        if (prefs.searchHistoryEnabled && recent.isNotEmpty()) {
                            item {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OmniSectionHeader(
                                        title = "Recent",
                                        trailingText = "Clear all",
                                        onTrailingClick = {
                                            viewModel.clearRecentSearches()
                                            toast?.show("Search history cleared")
                                        },
                                    )
                                    recent.take(5).forEachIndexed { idx, rec ->
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(OmniTheme.radii.sm)
                                                .clickable { viewModel.applyRecentSearch(rec.query) }
                                                .padding(start = 4.dp, end = 0.dp, top = 4.dp, bottom = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Icon(
                                                Icons.Outlined.History,
                                                contentDescription = null,
                                                tint = c.textTertiary,
                                                modifier = Modifier.size(19.dp),
                                            )
                                            Spacer(Modifier.width(14.dp))
                                            Text(
                                                rec.query,
                                                style = MaterialTheme.typography.bodyLarge,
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
                                                onClick = {
                                                    val removed = rec.query
                                                    viewModel.removeRecentSearch(removed)
                                                    toast?.show("Removed from recent", actionLabel = "Undo") {
                                                        viewModel.restoreRecentSearch(removed)
                                                    }
                                                },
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
                                            OmniHairlineDivider(startIndent = 37.dp)
                                        }
                                    }
                                }
                            }
                        }

                        // Asymmetric Discover your device section
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                OmniSectionHeader(title = "Discover your device")
                                if (indexStatus.indexedItemCount == 0) {
                                    OmniEmptyState(
                                        icon = Icons.Outlined.FilterList,
                                        title = "Let's make your device searchable",
                                        message = "Choose the folders and media you want OmniSense to organize privately.",
                                        actionLabel = "Add a location",
                                        onAction = onOpenIndexHub,
                                        usePrimaryAction = true,
                                    )
                                } else {
                                    // Prominent feature tile
                                    OmniCard(
                                        modifier = Modifier.fillMaxWidth(),
                                        onClick = { viewModel.applySmartFilter(SearchScope.PHOTOS) },
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(18.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        ) {
                                            OmniCategoryBadge(
                                                icon = Icons.Outlined.Screenshot,
                                                tint = c.typeImage,
                                                size = 48.dp,
                                                iconSize = 24.dp,
                                            )
                                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                                Text(
                                                    "Photos & screenshots",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    color = c.textPrimary,
                                                )
                                                Text(
                                                    "Describe scenes or find text captured inside screenshots.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = c.textSecondary,
                                                )
                                            }
                                            Icon(
                                                Icons.Outlined.ChevronRight,
                                                contentDescription = null,
                                                tint = c.textTertiary,
                                            )
                                        }
                                    }

                                    // Compact supporting shortcuts
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    ) {
                                        DiscoverShortcutTile(
                                            icon = Icons.Outlined.PictureAsPdf,
                                            tint = c.typePdf,
                                            title = "Documents",
                                            subtitle = "PDFs & notes",
                                            onClick = { viewModel.applySmartFilter(SearchScope.DOCUMENTS) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        DiscoverShortcutTile(
                                            icon = Icons.Outlined.Android,
                                            tint = c.typeApp,
                                            title = "Apps",
                                            subtitle = "Launch fast",
                                            onClick = { viewModel.applySmartFilter(SearchScope.APPS) },
                                            modifier = Modifier.weight(1f),
                                        )
                                        DiscoverShortcutTile(
                                            icon = Icons.Outlined.Settings,
                                            tint = c.typeSetting,
                                            title = "Settings",
                                            subtitle = "Shortcuts",
                                            onClick = { viewModel.applySmartFilter(SearchScope.SETTINGS) },
                                            modifier = Modifier.weight(1f),
                                        )
                                    }
                                }
                            }
                        }

                        // Subtle natural-query hint
                        item {
                            Text(
                                text = "Try “sunset mountains”, “receipt”, or “tax pdf last month”",
                                style = MaterialTheme.typography.labelSmall,
                                color = c.textTertiary,
                                modifier = Modifier.padding(horizontal = 4.dp),
                            )
                        }
                    }
                } else {
                    // Active Search Results
                    if (state.results.isEmpty() && !state.isQuerying) {
                        val (title, recoveryMessage, actionLabel, actionFn) = when {
                            indexStatus.indexedItemCount == 0 -> Quad(
                                "No locations added yet",
                                "Choose folders or media permissions so OmniSense can search them locally.",
                                "Manage locations",
                                onOpenIndexHub,
                            )
                            activeChips.isNotEmpty() -> Quad(
                                "No matches yet",
                                "Try removing a filter or widening your search across all categories.",
                                "Clear filters",
                                viewModel::resetFilters,
                            )
                            state.scope != SearchScope.ALL -> Quad(
                                "No matches in ${state.scope.displayLabel}",
                                "Try searching across all categories for “${state.rawQuery.trim()}”.",
                                "Search all categories",
                                { viewModel.onScopeChange(SearchScope.ALL) },
                            )
                            else -> Quad(
                                "No matches yet",
                                "Try another keyword or check whether that folder is included in Search locations.",
                                "Manage locations",
                                onOpenIndexHub,
                            )
                        }
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                            OmniEmptyState(
                                icon = Icons.Outlined.SearchOff,
                                title = title,
                                message = recoveryMessage,
                                actionLabel = actionLabel,
                                onAction = actionFn,
                            )
                        }
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(bottom = 32.dp),
                        ) {
                            item(key = "results_meta") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val countLabel = "${state.results.size} ${if (state.results.size == 1) "match" else "matches"}"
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
                                                modifier = Modifier.size(19.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            if (smartProgress.isRunning && (state.scope == SearchScope.PHOTOS || state.scope == SearchScope.DOCUMENTS || state.scope == SearchScope.ALL)) {
                                item(key = "smart_indexing_banner") {
                                    OmniCard(
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                        onClick = onOpenModelsManager,
                                        containerColor = c.elevatedSurface,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp),
                                        ) {
                                            val label = when {
                                                smartProgress.isPreparingEngine -> "Preparing on-device intelligence…"
                                                smartProgress.isPhotoIndexing -> "Learning photos for visual search · ${smartProgress.photosIndexed} / ${smartProgress.photosTotal}"
                                                else -> "Reading documents by meaning · ${smartProgress.textsIndexed} / ${smartProgress.textsTotal}"
                                            }
                                            Text(
                                                label,
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = c.textPrimary,
                                            )
                                            val frac = when {
                                                smartProgress.isPhotoIndexing && smartProgress.photosTotal > 0 ->
                                                    (smartProgress.photosIndexed.toFloat() / smartProgress.photosTotal.toFloat()).coerceIn(0f, 1f)
                                                smartProgress.isTextIndexing && smartProgress.textsTotal > 0 ->
                                                    (smartProgress.textsIndexed.toFloat() / smartProgress.textsTotal.toFloat()).coerceIn(0f, 1f)
                                                else -> null
                                            }
                                            if (frac != null) {
                                                val smoothFrac by animateFloatAsState(
                                                    targetValue = frac,
                                                    animationSpec = if (OmniTheme.reduceMotion) tween(0) else OmniSpring.soft(),
                                                    label = "results_index_prog",
                                                )
                                                LinearProgressIndicator(progress = { smoothFrac }, modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
                                            } else {
                                                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = c.accent, trackColor = c.divider)
                                            }
                                        }
                                    }
                                }
                            }

                            if (state.isQuerying && state.results.isEmpty()) {
                                items(5, key = { "skel_$it" }) {
                                    OmniSkeletonRow()
                                    OmniHairlineDivider(startIndent = 72.dp)
                                }
                            }

                            if (state.scope == SearchScope.PHOTOS && prefs.mediaGridMode) {
                                val rows = state.results.chunked(3)
                                items(rows, key = { r -> r.joinToString("_") { it.item.itemId } }) { chunk ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        chunk.forEach { res ->
                                            MediaThumbnail(
                                                item = res.item,
                                                size = 112.dp,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .aspectRatio(1f)
                                                    .clip(OmniTheme.radii.sm)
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
                                            modifier = Modifier.padding(top = 14.dp, bottom = 4.dp, start = 4.dp),
                                        )
                                    }
                                    itemsIndexed(
                                        items = group.items,
                                        key = { _, it -> "${group.title}_${it.item.itemId}" },
                                    ) { idx, result ->
                                        Column(
                                            modifier = Modifier.animateItem(
                                                fadeInSpec = if (OmniTheme.reduceMotion) null else tween(OmniMotion.Duration.Quick),
                                                fadeOutSpec = if (OmniTheme.reduceMotion) null else tween(OmniMotion.Duration.Micro),
                                                placementSpec = if (OmniTheme.reduceMotion) null else OmniSpring.standard(),
                                            ),
                                        ) {
                                            SearchResultRow(
                                                result = result,
                                                density = prefs.density,
                                                selected = result.item.itemId == state.selectedItemId,
                                                onClick = {
                                                    viewModel.selectResult(result.item.itemId)
                                                    onOpenResult(result.item.itemId, state.rawQuery)
                                                },
                                                onTogglePin = {
                                                    viewModel.togglePin(result.item.itemId) { nowPinned ->
                                                        toast?.show(
                                                            if (nowPinned) "Pinned to Saved" else "Removed from Saved",
                                                            actionLabel = if (!nowPinned) "Undo" else null,
                                                        ) {
                                                            viewModel.togglePin(result.item.itemId)
                                                        }
                                                    }
                                                },
                                            )
                                            if (idx < group.items.lastIndex) {
                                                OmniHairlineDivider(startIndent = 72.dp)
                                            }
                                        }
                                    }
                                }
                            }

                            if (indexStatus.state == IndexRunState.INDEXING) {
                                item(key = "indexing_strip") {
                                    Text(
                                        text = "Still scanning deeper content — new matches appear automatically.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = c.textTertiary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 14.dp),
                                    )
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
                onReset = {
                    viewModel.resetFilters()
                    toast?.show("Filters cleared")
                },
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

private data class Quad(val a: String, val b: String, val c: String, val d: () -> Unit)

@Composable
private fun scopeIcon(scope: SearchScope): ImageVector? = when (scope) {
    SearchScope.ALL -> null
    SearchScope.PHOTOS -> Icons.Outlined.Image
    SearchScope.DOCUMENTS -> Icons.Outlined.Description
    SearchScope.VIDEOS -> Icons.Outlined.VideoFile
    SearchScope.AUDIO -> Icons.Outlined.AudioFile
    SearchScope.APPS -> Icons.Outlined.Android
    SearchScope.SETTINGS -> Icons.Outlined.Settings
    SearchScope.ARCHIVES -> Icons.Outlined.FolderZip
}

@Composable
private fun scopeTint(scope: SearchScope): Color {
    val c = OmniTheme.colors
    return when (scope) {
        SearchScope.PHOTOS -> c.typeImage
        SearchScope.DOCUMENTS -> c.typeDoc
        SearchScope.VIDEOS -> c.typeVideo
        SearchScope.AUDIO -> c.typeAudio
        SearchScope.APPS -> c.typeApp
        SearchScope.SETTINGS -> c.typeSetting
        SearchScope.ARCHIVES -> c.typeArchive
        SearchScope.ALL -> c.accent
    }
}

@Composable
private fun DiscoverShortcutTile(
    icon: ImageVector,
    tint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    OmniCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OmniCategoryBadge(icon = icon, tint = tint, size = 36.dp, iconSize = 18.dp)
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(title, style = MaterialTheme.typography.titleSmall.copy(fontSize = 14.sp), color = c.textPrimary, maxLines = 1)
                Text(subtitle, style = MaterialTheme.typography.labelSmall, color = c.textTertiary, maxLines = 1)
            }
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
            .padding(horizontal = 24.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Filters", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
            TextButton(onClick = onReset) { Text("Clear filters", color = c.accent) }
        }

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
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

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Search preference", style = MaterialTheme.typography.titleSmall, color = c.textSecondary)
            val haptic = LocalHapticFeedback.current
            RankingProfile.entries.forEach { prof ->
                val selected = rankingProfile == prof
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(OmniTheme.radii.sm)
                        .background(if (selected) c.accentContainer else Color.Transparent)
                        .clickable {
                            OmniHaptics.selection(haptic)
                            onSelectRanking(prof)
                        }
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            prof.displayLabel,
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium),
                            color = if (selected) (if (c.isDark) c.accentHighlight else c.accent) else c.textPrimary,
                        )
                        Text(prof.description, style = MaterialTheme.typography.labelSmall, color = c.textSecondary)
                    }
                    AnimatedVisibility(visible = selected) {
                        Icon(Icons.Outlined.Check, contentDescription = null, tint = c.accent, modifier = Modifier.size(18.dp))
                    }
                }
            }
        }

        OmniPrimaryButton(
            text = if (resultCount > 0) "Show $resultCount results" else "Done",
            onClick = onApply,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 18.dp),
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
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Keyboard shortcuts", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
        shortcuts.forEach { (keys, desc) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(desc, style = MaterialTheme.typography.bodyMedium, color = c.textSecondary)
                Surface(shape = OmniTheme.radii.xs, color = c.secondarySurface) {
                    Text(keys, style = MaterialTheme.typography.labelMedium, color = c.textPrimary, modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp))
                }
            }
        }
        OmniPrimaryButton(text = "Done", onClick = onClose, modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp))
    }
}
