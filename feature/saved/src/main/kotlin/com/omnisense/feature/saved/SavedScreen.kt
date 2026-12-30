package com.omnisense.feature.saved

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.IndexedItem
import com.omnisense.core.domain.SavedRepository
import com.omnisense.core.domain.SavedSnippet
import com.omnisense.core.domain.ScoreBreakdown
import com.omnisense.core.domain.SearchResult
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.SearchResultRow
import com.omnisense.core.ui.SearchScopeChip
import dagger.hilt.android.lifecycle.HiltViewModel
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

    fun removeSnippet(savedId: String) {
        viewModelScope.launch { savedRepository.removeSnippet(savedId) }
    }
}

@Composable
fun SavedScreen(
    onOpenItem: (itemId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SavedViewModel = hiltViewModel(),
) {
    val pinned by viewModel.pinned.collectAsStateWithLifecycle()
    val snippets by viewModel.snippets.collectAsStateWithLifecycle()
    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Pins, 2=Snippets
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
                    .padding(horizontal = 16.dp),
            ) {
                Spacer(Modifier.size(14.dp))
                Text("Saved", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                Spacer(Modifier.size(12.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    SearchScopeChip("All", filterTab == 0, { filterTab = 0 })
                    SearchScopeChip("Pinned (${pinned.size})", filterTab == 1, { filterTab = 1 })
                    SearchScopeChip("Snippets (${snippets.size})", filterTab == 2, { filterTab = 2 })
                }
                Spacer(Modifier.size(12.dp))

                if (isEmpty) {
                    OmniEmptyState(
                        icon = Icons.Outlined.BookmarkBorder,
                        title = "Nothing saved yet",
                        message = "Pin files or save text snippets from Peek to keep them handy here.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (showPins && pinned.isNotEmpty()) {
                            items(pinned, key = { "pin_${it.itemId}" }) { item ->
                                val result = SearchResult(
                                    item = item,
                                    rank = 0,
                                    rrfScore = 0.0,
                                    scoreBreakdown = ScoreBreakdown(),
                                )
                                SearchResultRow(
                                    result = result,
                                    onClick = { onOpenItem(item.itemId) },
                                    onTogglePin = { viewModel.unpin(item.itemId) },
                                )
                            }
                        }
                        if (showSnippets && snippets.isNotEmpty()) {
                            items(snippets, key = { "snip_${it.savedId}" }) { snip ->
                                OmniCard(
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = if (snip.isSourceLive && snip.itemId != null) {
                                        { onOpenItem(snip.itemId!!) }
                                    } else null,
                                ) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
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
                                                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                    scope.launch { snackbarHost.showSnackbar("Copied snippet") }
                                                },
                                                modifier = Modifier.size(48.dp),
                                            ) {
                                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy snippet", tint = c.textSecondary, modifier = Modifier.size(18.dp))
                                            }
                                            IconButton(
                                                onClick = { viewModel.removeSnippet(snip.savedId) },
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
                                                append(if (snip.isSourceLive) "Live source" else "Retained snippet only")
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
