package com.omnisense.feature.explore

import android.os.Environment
import android.os.StatFs
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.BlurOn
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.FileCopy
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Screenshot
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.designsystem.itemKindBadge
import com.omnisense.core.designsystem.itemKindTint
import com.omnisense.core.domain.CollectionSummary
import com.omnisense.core.domain.SearchRepository
import com.omnisense.core.domain.StorageCategorySummary
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniCategoryBadge
import com.omnisense.core.ui.OmniSectionHeader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class ExploreViewModel @Inject constructor(
    searchRepository: SearchRepository,
) : ViewModel() {

    val storage: StateFlow<List<StorageCategorySummary>> = searchRepository.observeStorageBreakdown()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val collections: StateFlow<List<CollectionSummary>> = searchRepository.observeSmartCollections()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExploreScreen(
    onOpenCollection: (collectionId: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ExploreViewModel = hiltViewModel(),
) {
    val storage by viewModel.storage.collectAsStateWithLifecycle()
    val collections by viewModel.collections.collectAsStateWithLifecycle()
    val c = OmniTheme.colors
    val totalIndexedBytes = storage.sumOf { it.totalBytes }
    val totalIndexedCount = storage.sumOf { it.count }
    val osStorage = remember {
        runCatching {
            val stat = StatFs(Environment.getDataDirectory().path)
            stat.availableBytes to stat.totalBytes
        }.getOrNull()
    }

    val spotlight = collections.firstOrNull { it.collectionId == "col_screenshots_text" && it.itemCount > 0 }
        ?: collections.firstOrNull { it.collectionId == "col_duplicates" }
        ?: collections.firstOrNull()
    val attentionCols = collections.filter {
        it.collectionId in setOf("col_duplicates", "col_sensitive", "col_blurry") && it.collectionId != spotlight?.collectionId
    }
    val browseCols = collections.filter {
        it.collectionId != spotlight?.collectionId && it !in attentionCols
    }

    Surface(modifier = modifier.fillMaxSize(), color = c.background) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                // Editorial header
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Explore", style = MaterialTheme.typography.displaySmall, color = c.textPrimary)
                        Text(
                            "Your device, organized.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = c.textSecondary,
                        )
                    }
                }

                // Compact search coverage overview (not an engineering dashboard)
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom,
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Search coverage", style = MaterialTheme.typography.labelMedium, color = c.textTertiary)
                                Text(
                                    "${OmniFormatters.formatCount(totalIndexedCount)} items ready",
                                    style = MaterialTheme.typography.titleLarge.copy(fontFeatureSettings = "tnum"),
                                    color = c.textPrimary,
                                )
                            }
                            if (totalIndexedBytes > 0L) {
                                Text(
                                    OmniFormatters.formatBytes(totalIndexedBytes),
                                    style = MaterialTheme.typography.titleSmall.copy(fontFeatureSettings = "tnum"),
                                    color = c.accent,
                                )
                            }
                        }

                        if (totalIndexedBytes > 0L) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(OmniTheme.radii.xs)
                                    .background(c.elevatedSurface),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                storage.filter { it.totalBytes > 0L }.forEach { cat ->
                                    val targetWeight = (cat.totalBytes.toFloat() / totalIndexedBytes.toFloat()).coerceAtLeast(0.03f)
                                    val weight by animateFloatAsState(
                                        targetValue = targetWeight,
                                        animationSpec = if (OmniTheme.reduceMotion) tween(0) else OmniSpring.soft(),
                                        label = "storage_bar_weight",
                                    )
                                    Box(
                                        modifier = Modifier
                                            .weight(weight.coerceAtLeast(0.01f))
                                            .fillMaxHeight()
                                            .clip(OmniTheme.radii.xs)
                                            .background(itemKindTint(cat.kind)),
                                    )
                                }
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                storage.filter { it.totalBytes > 0L }.take(4).forEach { cat ->
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .background(itemKindTint(cat.kind), CircleShape),
                                        )
                                        Text(
                                            itemKindBadge(cat.kind),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = c.textSecondary,
                                        )
                                    }
                                }
                            }
                        }
                        if (osStorage != null) {
                            Text(
                                "${OmniFormatters.formatBytes(osStorage.first)} free on device",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = c.textTertiary,
                            )
                        }
                    }
                }

                // Spotlight hero collection
                if (spotlight != null) {
                    item {
                        val tint = collectionTint(spotlight.collectionId)
                        OmniCard(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = { onOpenCollection(spotlight.collectionId) },
                            containerColor = c.elevatedSurface,
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp),
                            ) {
                                OmniCategoryBadge(
                                    icon = collectionIcon(spotlight.collectionId),
                                    tint = tint,
                                    size = 52.dp,
                                    iconSize = 26.dp,
                                )
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Text(spotlight.title, style = MaterialTheme.typography.titleMedium, color = c.textPrimary)
                                    Text(spotlight.subtitle, style = MaterialTheme.typography.bodySmall, color = c.textSecondary)
                                    Text(
                                        "${OmniFormatters.formatCount(spotlight.itemCount)} ${if (spotlight.itemCount == 1) "item" else "items"}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                        color = tint,
                                    )
                                }
                                Icon(Icons.Outlined.ChevronRight, contentDescription = null, tint = c.textTertiary)
                            }
                        }
                    }
                }

                // Smart collections grid
                if (browseCols.isNotEmpty()) {
                    item { OmniSectionHeader("Smart collections") }
                    val rows = browseCols.chunked(2)
                    items(rows.size) { rowIdx ->
                        val pair = rows[rowIdx]
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { col ->
                                CollectionTile(
                                    summary = col,
                                    onClick = { onOpenCollection(col.collectionId) },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }

                // Needs attention section (cleanup & privacy review)
                if (attentionCols.isNotEmpty()) {
                    item { OmniSectionHeader("Review & cleanup") }
                    val rows = attentionCols.chunked(2)
                    items(rows.size) { rowIdx ->
                        val pair = rows[rowIdx]
                        Row(
                            modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Max),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            pair.forEach { col ->
                                CollectionTile(
                                    summary = col,
                                    onClick = { onOpenCollection(col.collectionId) },
                                    modifier = Modifier.weight(1f).fillMaxHeight(),
                                )
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectionTile(
    summary: CollectionSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    val tint = collectionTint(summary.collectionId)
    OmniCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier.fillMaxHeight().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                OmniCategoryBadge(
                    icon = collectionIcon(summary.collectionId),
                    tint = tint,
                    size = 40.dp,
                    iconSize = 20.dp,
                )
                Text(
                    OmniFormatters.formatCount(summary.itemCount),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = if (summary.itemCount > 0) c.textPrimary else c.textTertiary,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(summary.title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary, maxLines = 2)
                Text(summary.subtitle, style = MaterialTheme.typography.labelSmall, color = c.textTertiary, maxLines = 2)
            }
        }
    }
}

@Composable
private fun collectionTint(id: String): Color {
    val c = OmniTheme.colors
    return when (id) {
        "col_duplicates" -> c.typeArchive
        "col_sensitive" -> c.sensitive
        "col_screenshots_text" -> c.typeImage
        "col_receipts" -> c.typeAudio
        "col_qr" -> c.typeSetting
        "col_pdfs" -> c.typePdf
        "col_blurry" -> c.typeVideo
        "col_large" -> c.typeApp
        else -> c.accent
    }
}

private fun collectionIcon(id: String): ImageVector = when (id) {
    "col_duplicates" -> Icons.Outlined.FileCopy
    "col_screenshots_text" -> Icons.Outlined.Screenshot
    "col_receipts" -> Icons.AutoMirrored.Outlined.ReceiptLong
    "col_qr" -> Icons.Outlined.QrCode2
    "col_pdfs" -> Icons.Outlined.PictureAsPdf
    "col_blurry" -> Icons.Outlined.BlurOn
    "col_large" -> Icons.Outlined.DataUsage
    "col_sensitive" -> Icons.Outlined.Shield
    else -> Icons.Outlined.AccessTime
}
