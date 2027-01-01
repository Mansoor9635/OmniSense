package com.omnisense.feature.privacy

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniHaptics
import com.omnisense.core.designsystem.OmniMonoStyle
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.EntityCategory
import com.omnisense.core.domain.EntityHit
import com.omnisense.core.domain.PrivacyAuditRepository
import com.omnisense.core.domain.SensitiveFindingView
import com.omnisense.core.ui.LocalOmniToast
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniSecondaryButton
import com.omnisense.core.ui.OmniTopBar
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

    fun restore(entityId: String) {
        viewModelScope.launch { repo.restoreFinding(entityId) }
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
    val haptic = LocalHapticFeedback.current
    val toast = LocalOmniToast.current
    val scope = rememberCoroutineScope()
    var activeCategory by remember { mutableStateOf<EntityCategory?>(null) }
    // Ephemeral in-memory map — cleared when leaving screen, NEVER persisted
    val revealedMap = remember { mutableStateMapOf<String, String>() }

    val filtered = if (activeCategory == null) findings else findings.filter { it.entity.category == activeCategory }
    val filterCategories = listOf(
        null to "All",
        EntityCategory.API_KEY_LIKE to "Access keys",
        EntityCategory.JWT_LIKE to "Login tokens",
        EntityCategory.CARD_LIKE to "Cards",
        EntityCategory.PASSWORD_LABEL to "Passwords",
        EntityCategory.EMAIL to "Emails",
    )

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = c.background,
        topBar = {
            OmniTopBar(
                title = "Private info check",
                subtitle = "Masked local review",
                onBack = onBack,
            )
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
                            "Checked privately on your phone. Details stay hidden until you tap the eye icon, and false matches are possible.",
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
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        OmniEmptyState(
                            icon = Icons.Outlined.Shield,
                            title = "No potential matches yet",
                            message = "Local rules checked accessible content. Always review screenshots before sharing.",
                            accentTint = c.sensitive,
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 28.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        items(filtered, key = { it.entity.entityId }) { item ->
                            val e = item.entity
                            val revealed = revealedMap[e.entityId]
                            OmniCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .animateItem(
                                        fadeInSpec = if (OmniTheme.reduceMotion) null else tween(OmniMotion.Duration.Quick),
                                        fadeOutSpec = if (OmniTheme.reduceMotion) null else tween(OmniMotion.Duration.Micro),
                                        placementSpec = if (OmniTheme.reduceMotion) null else OmniSpring.standard(),
                                    ),
                            ) {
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
                                                OmniHaptics.selection(haptic)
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
                                    val reduceMotion = OmniTheme.reduceMotion
                                    Surface(shape = OmniTheme.radii.sm, color = c.elevatedSurface) {
                                        AnimatedContent(
                                            targetState = revealed,
                                            transitionSpec = {
                                                val dur = if (reduceMotion) 0 else OmniMotion.Duration.Quick
                                                fadeIn(tween(dur)) togetherWith fadeOut(tween(dur))
                                            },
                                            label = "sensitive_reveal",
                                        ) { shown ->
                                            Text(
                                                text = shown ?: e.maskedPreview,
                                                style = OmniMonoStyle,
                                                color = if (shown != null) c.sensitive else c.textPrimary,
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            )
                                        }
                                    }
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        OmniSecondaryButton(text = "Open", onClick = { onOpenItem(e.itemId) })
                                        if (item.isImageSource) {
                                            OmniSecondaryButton(text = "Redact copy", onClick = { onRedactItem(e.itemId) })
                                        }
                                        TextButton(onClick = {
                                            viewModel.dismiss(e.entityId)
                                            toast?.show("Marked as not sensitive", actionLabel = "Undo") {
                                                viewModel.restore(e.entityId)
                                            }
                                        }) {
                                            Text("Not sensitive", color = c.textTertiary)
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
    EntityCategory.API_KEY_LIKE -> "Access key"
    EntityCategory.TOKEN_LIKE -> "Access token"
    EntityCategory.JWT_LIKE -> "Login token"
    EntityCategory.PASSWORD_LABEL -> "Password text"
    EntityCategory.CARD_LIKE -> "Card number"
    EntityCategory.EMAIL -> "Email address"
    else -> cat.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
}
