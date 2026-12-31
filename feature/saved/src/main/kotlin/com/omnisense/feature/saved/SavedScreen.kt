package com.omnisense.feature.saved

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniHaptics
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.IndexedItem
import com.omnisense.core.domain.SavedRepository
import com.omnisense.core.domain.SavedSnippet
import com.omnisense.core.domain.ScoreBreakdown
import com.omnisense.core.domain.SearchResult
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniHairlineDivider
import com.omnisense.core.ui.OmniSectionHeader
import com.omnisense.core.ui.SearchResultRow
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SavedViewModel @Inject constructor(
    private val savedRepository: SavedRepository,
) : ViewModel() {

    val pinned: StateFlow<List<IndexedItem>> = savedRepository.observePinnedItems()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val snippets: StateFlow<List<SavedSnippet>> = savedRepository.observeSavedSnippets()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun unpin(itemId: String) {
        viewModelScope.launch { savedRepository.togglePin(itemId) }
    }

    fun repin(itemId: String) {
        viewModelScope.launch { savedRepository.togglePin(itemId) }
    }

    fun removeSnippet(savedId: String) {
        viewModelScope.launch { savedRepository.removeSnippet(savedId) }
    }

    fun restoreSnippet(snip: SavedSnippet) {
        viewModelScope.launch {
            savedRepository.saveSnippet(snip.itemId, snip.sourceTitle, snip.excerpt, snip.evidenceLabel)
        }
    }
}

@Composable
fun SavedScreen(
    onOpenItem: (itemId: String) -> Unit,
    onExploreClick: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SavedViewModel = hiltViewModel(),
) {
    val pinned by viewModel.pinned.collectAsStateWithLifecycle()
    val snippets by viewModel.snippets.collectAsStateWithLifecycle()
    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Pinned, 2=Snippets
    val c = OmniTheme.colors
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val snackbarHost = remember { SnackbarHostState() }

    val showPins = filterTab == 0 || filterTab == 1
    val showSnippets = filterTab == 0 || filterTab == 2
    val isEmpty = (!showPins || pinned.isEmpty()) && (!showSnippets || snippets.isEmpty())

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = c.background,
        snackbarHost = { SnackbarHost(snackbarHost) },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 760.dp)
                    .padding(horizontal = 20.dp),
            ) {
                Spacer(Modifier.height(18.dp))
                Text("Saved", style = MaterialTheme.typography.displaySmall, color = c.textPrimary)
                Spacer(Modifier.height(6.dp))
                Text("Keep what matters.", style = MaterialTheme.typography.bodyLarge, color = c.textSecondary)
                Spacer(Modifier.height(18.dp))

                // Clean segmented control
                val segments = listOf(
                    "All",
                    "Pinned (${pinned.size})",
                    "Snippets (${snippets.size})",
                )
                Surface(
                    shape = OmniTheme.radii.card,
                    color = c.primarySurface,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(modifier = Modifier.padding(4.dp)) {
                        segments.forEachIndexed { idx, label ->
                            val active = filterTab == idx
                            val animMs = if (OmniTheme.reduceMotion) 0 else OmniMotion.CHIP_MS
                            val bg by animateColorAsState(
                                targetValue = if (active) c.accentContainer else Color.Transparent,
                                animationSpec = tween(animMs, easing = OmniMotion.standardEasing),
                                label = "seg_bg",
                            )
                            val fg by animateColorAsState(
                                targetValue = if (active) (if (c.isDark) c.accentHighlight else c.accent) else c.textSecondary,
                                animationSpec = tween(animMs, easing = OmniMotion.standardEasing),
                                label = "seg_fg",
                            )
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(OmniTheme.radii.sm)
                                    .background(bg)
                                    .semantics {
                                        role = Role.Tab
                                        selected = active
                                    }
                                    .clickable { filterTab = idx }
                                    .padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                                        fontFeatureSettings = "tnum",
                                    ),
                                    color = fg,
                                    maxLines = 1,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))

                val reduceMotion = OmniTheme.reduceMotion
                AnimatedContent(
                    targetState = Triple(filterTab, isEmpty, pinned.size + snippets.size),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        val dur = if (reduceMotion) 0 else OmniMotion.Duration.Quick
                        fadeIn(tween(dur, easing = OmniMotion.emphasizedDecel)) togetherWith fadeOut(tween(dur))
                    },
                    label = "saved_tab_content",
                ) { (activeTab, empty, _) ->
                    val tabShowPins = activeTab == 0 || activeTab == 1
                    val tabShowSnippets = activeTab == 0 || activeTab == 2
                    if (empty) {
                        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            OmniEmptyState(
                                icon = Icons.Outlined.BookmarkBorder,
                                title = when (activeTab) {
                                    1 -> "No pinned items yet"
                                    2 -> "No saved snippets yet"
                                    else -> "Nothing saved yet"
                                },
                                message = "Pin a file or keep a useful snippet from any preview so you can find it again instantly.",
                                actionLabel = "Explore your device",
                                onAction = onExploreClick,
                                usePrimaryAction = true,
                            )
                        }
                    } else {
                        LazyColumn(
                            contentPadding = PaddingValues(bottom = 32.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            if (tabShowPins && pinned.isNotEmpty()) {
                                if (activeTab == 0) {
                                    item(key = "hdr_pins") { OmniSectionHeader("Pinned") }
                                }
                                itemsIndexed(pinned, key = { _, it -> "pin_${it.itemId}" }) { idx, item ->
                                    val result = SearchResult(
                                        item = item,
                                        rank = 0,
                                        rrfScore = 0.0,
                                        scoreBreakdown = ScoreBreakdown(),
                                    )
                                    Column(
                                        modifier = Modifier.animateItem(
                                            fadeInSpec = if (OmniTheme.reduceMotion) null else tween(OmniMotion.Duration.Quick),
                                            fadeOutSpec = if (OmniTheme.reduceMotion) null else tween(OmniMotion.Duration.Micro),
                                            placementSpec = if (OmniTheme.reduceMotion) null else OmniSpring.standard(),
                                        ),
                                    ) {
                                        SearchResultRow(
                                            result = result,
                                            onClick = { onOpenItem(item.itemId) },
                                            onTogglePin = {
                                                viewModel.unpin(item.itemId)
                                                scope.launch {
                                                    val r = snackbarHost.showSnackbar(
                                                        "Unpinned ${item.title}",
                                                        actionLabel = "Undo",
                                                        duration = SnackbarDuration.Short,
                                                    )
                                                    if (r == SnackbarResult.ActionPerformed) viewModel.repin(item.itemId)
                                                }
                                            },
                                        )
                                        if (idx < pinned.lastIndex) OmniHairlineDivider(startIndent = 72.dp)
                                    }
                                }
                            }
                            if (tabShowSnippets && snippets.isNotEmpty()) {
                                if (activeTab == 0) {
                                    item(key = "hdr_snips") {
                                        OmniSectionHeader("Snippets", modifier = Modifier.padding(top = if (pinned.isNotEmpty()) 14.dp else 0.dp))
                                    }
                                }
                                itemsIndexed(snippets, key = { _, it -> "snip_${it.savedId}" }) { _, snip ->
                                    var copied by remember(snip.savedId) { mutableStateOf(false) }
                                    LaunchedEffect(copied) {
                                        if (copied) {
                                            delay(1_400L)
                                            copied = false
                                        }
                                    }
                                    OmniCard(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(bottom = 4.dp)
                                            .animateItem(
                                                fadeInSpec = if (OmniTheme.reduceMotion) null else tween(OmniMotion.Duration.Quick),
                                                fadeOutSpec = if (OmniTheme.reduceMotion) null else tween(OmniMotion.Duration.Micro),
                                                placementSpec = if (OmniTheme.reduceMotion) null else OmniSpring.standard(),
                                            ),
                                        onClick = if (snip.isSourceLive && snip.itemId != null) {
                                            { onOpenItem(snip.itemId!!) }
                                        } else null,
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    snip.sourceTitle,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = c.textPrimary,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis,
                                                    modifier = Modifier.weight(1f),
                                                )
                                                IconButton(
                                                    onClick = {
                                                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                                        cm.setPrimaryClip(ClipData.newPlainText(snip.sourceTitle, snip.excerpt))
                                                        OmniHaptics.selection(haptic)
                                                        copied = true
                                                        scope.launch { snackbarHost.showSnackbar("Copied snippet") }
                                                    },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    val copyReduceMotion = OmniTheme.reduceMotion
                                                    AnimatedContent(
                                                        targetState = copied,
                                                        transitionSpec = {
                                                            if (copyReduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                                            else (fadeIn(tween(OmniMotion.Duration.Micro)) + scaleIn(initialScale = 0.78f)) togetherWith fadeOut(tween(OmniMotion.Duration.Micro))
                                                        },
                                                        label = "copy_snippet_icon",
                                                    ) { done ->
                                                        Icon(
                                                            imageVector = if (done) Icons.Outlined.Check else Icons.Outlined.ContentCopy,
                                                            contentDescription = if (done) "Copied" else "Copy snippet",
                                                            tint = if (done) c.success else c.textSecondary,
                                                            modifier = Modifier.size(18.dp),
                                                        )
                                                    }
                                                }
                                                IconButton(
                                                    onClick = {
                                                        OmniHaptics.selection(haptic)
                                                        viewModel.removeSnippet(snip.savedId)
                                                        scope.launch {
                                                            val r = snackbarHost.showSnackbar(
                                                                "Snippet removed",
                                                                actionLabel = "Undo",
                                                                duration = SnackbarDuration.Short,
                                                            )
                                                            if (r == SnackbarResult.ActionPerformed) viewModel.restoreSnippet(snip)
                                                        }
                                                    },
                                                    modifier = Modifier.size(48.dp),
                                                ) {
                                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove snippet", tint = c.textTertiary, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                            Text(
                                                snip.excerpt,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = c.textSecondary,
                                                maxLines = 4,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = buildString {
                                                    append(snip.evidenceLabel)
                                                    append(" · ")
                                                    append(if (snip.isSourceLive) "Live source" else "Retained copy")
                                                    append(" · ")
                                                    append(OmniFormatters.formatRelativeDate(snip.savedEpochMs))
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.textTertiary,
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
    }
}
