package com.omnisense.feature.privacy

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniMonoStyle
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.EntityCategory
import com.omnisense.core.domain.EntityHit
import com.omnisense.core.domain.PrivacyAuditRepository
import com.omnisense.core.domain.SensitiveFindingView
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniSecondaryButton
import com.omnisense.core.ui.SearchScopeChip
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PrivacyAuditViewModel @Inject constructor(
    private val repo: PrivacyAuditRepository,
) : ViewModel() {

    val findings: StateFlow<List<SensitiveFindingView>> = repo.observeFindings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun dismiss(entityId: String) {
        viewModelScope.launch { repo.dismissFinding(entityId) }
    }

    suspend fun reveal(entity: EntityHit): String? = repo.revealFindingLiveText(entity)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrivacyAuditScreen(
    onBack: () -> Unit,
    onOpenItem: (itemId: String) -> Unit,
    onRedactItem: (itemId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PrivacyAuditViewModel = hiltViewModel(),
) {
    val findings by viewModel.findings.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    val scope = rememberCoroutineScope()
    var activeCategory by remember { mutableStateOf<EntityCategory?>(null) }
    // Ephemeral in-memory map — cleared when leaving screen, NEVER persisted
    val revealedMap = remember { mutableStateMapOf<String, String>() }

    val filtered = if (activeCategory == null) findings else findings.filter { it.entity.category == activeCategory }
    val filterCategories = listOf(
        null to "All",
        EntityCategory.API_KEY_LIKE to "API keys",
        EntityCategory.JWT_LIKE to "JWT",
        EntityCategory.CARD_LIKE to "Cards",
        EntityCategory.PASSWORD_LABEL to "Passwords",
        EntityCategory.EMAIL to "Emails",
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = c.background,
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
                        Text("Sensitive-data audit", style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                    }
                    HorizontalDivider(color = c.divider)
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
                // Calm, neutral privacy explanation (NOT an alarmist warning banner)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = OmniTheme.radii.card,
                    color = c.elevatedSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Icon(Icons.Outlined.Shield, contentDescription = null, tint = c.sensitive, modifier = Modifier.size(20.dp))
                        Text(
                            "Scanned locally using pattern rules. Findings are masked by default and may include false positives. Raw secrets are never stored in the index.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(filterCategories) { (cat, label) ->
                        SearchScopeChip(label = label, isSelected = activeCategory == cat, onClick = { activeCategory = cat })
                    }
                }
                Spacer(Modifier.height(12.dp))

                if (filtered.isEmpty()) {
                    OmniEmptyState(
                        icon = Icons.Outlined.Shield,
                        title = "No potential matches found",
                        message = "Local rules checked accessible indexed content. Always review screenshots before sharing.",
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filtered, key = { it.entity.entityId }) { item ->
                            val e = item.entity
                            val revealed = revealedMap[e.entityId]
                            OmniCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${friendlyCategory(e.category)} · ${item.sourceTitle}",
                                                style = MaterialTheme.typography.titleSmall,
                                                color = c.textPrimary,
                                            )
                                            Text(
                                                "${e.locationLabel} · ${OmniFormatters.formatRelativeDate(item.sourceModifiedMs)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = c.textTertiary,
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                if (revealed != null) {
                                                    revealedMap.remove(e.entityId)
                                                } else {
                                                    scope.launch {
                                                        val line = viewModel.reveal(e)
                                                        revealedMap[e.entityId] = line ?: "Source excerpt unavailable"
                                                    }
                                                }
                                            },
                                            modifier = Modifier.size(48.dp),
                                        ) {
                                            Icon(
                                                imageVector = if (revealed != null) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                                                contentDescription = if (revealed != null) "Hide value" else "Reveal match",
                                                tint = c.textSecondary,
                                            )
                                        }
                                    }
                                    Surface(shape = OmniTheme.radii.sm, color = c.elevatedSurface) {
                                        Text(
                                            text = revealed ?: e.maskedPreview,
                                            style = OmniMonoStyle,
                                            color = if (revealed != null) c.sensitive else c.textPrimary,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        )
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        OmniSecondaryButton(text = "Open", onClick = { onOpenItem(e.itemId) })
                                        if (item.isImageSource) {
                                            OmniSecondaryButton(text = "Redact copy", onClick = { onRedactItem(e.itemId) })
                                        }
                                        TextButton(onClick = { viewModel.dismiss(e.entityId) }) {
                                            Text("False positive", color = c.textTertiary)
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

private fun friendlyCategory(cat: EntityCategory): String = when (cat) {
    EntityCategory.API_KEY_LIKE -> "API-key-like"
    EntityCategory.TOKEN_LIKE -> "Token-like"
    EntityCategory.JWT_LIKE -> "JWT-like"
    EntityCategory.PASSWORD_LABEL -> "Password text"
    EntityCategory.CARD_LIKE -> "Card-like number"
    EntityCategory.EMAIL -> "Email address"
    else -> cat.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}
