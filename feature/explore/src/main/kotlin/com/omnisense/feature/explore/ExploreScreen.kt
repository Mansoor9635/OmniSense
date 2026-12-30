package com.omnisense.feature.explore

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import android.os.Environment
import android.os.StatFs
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.BlurOn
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.designsystem.itemKindBadge
import com.omnisense.core.designsystem.itemKindTint
import com.omnisense.core.domain.CollectionSummary
import com.omnisense.core.domain.SearchRepository
import com.omnisense.core.domain.StorageCategorySummary
import com.omnisense.core.ui.OmniCard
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

    Surface(modifier = modifier.fillMaxSize(), color = c.background) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Explore", style = MaterialTheme.typography.headlineMedium, color = c.textPrimary)
                        Text(
                            "Smart views built strictly from indexed sources on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = c.textSecondary,
                        )
                    }
                }

                // Real indexed storage breakdown card (never pretends to be full device storage)
                item {
                    OmniCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("Indexed sources", style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                                Text(
                                    OmniFormatters.formatBytes(totalIndexedBytes),
                                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                                    color = c.accent,
                                )
                            }

                            if (totalIndexedBytes > 0L) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(OmniTheme.radii.sm)
                                        .background(c.elevatedSurface),
                                ) {
                                    storage.filter { it.totalBytes > 0L }.forEach { cat ->
                                        val weight = (cat.totalBytes.toFloat() / totalIndexedBytes.toFloat()).coerceAtLeast(0.02f)
                                        Box(
                                            modifier = Modifier
                                                .weight(weight)
                                                .height(8.dp)
                                                .background(itemKindTint(cat.kind)),
                                        )
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    storage.filter { it.totalBytes > 0L }.take(5).forEach { cat ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .background(itemKindTint(cat.kind), CircleShape),
                                                )
                                                Text(
                                                    "${itemKindBadge(cat.kind)} (${cat.count})",
                                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                    color = c.textSecondary,
                                                )
                                            }
                                            Text(
                                                OmniFormatters.formatBytes(cat.totalBytes),
                                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                                color = c.textTertiary,
                                            )
                                        }
                                    }
                                }
                            } else {
                                Text(
                                    "${OmniFormatters.formatCount(totalIndexedCount)} items indexed. Add photos or document folders in Settings to see storage breakdown.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = c.textTertiary,
                                )
                            }
                            val osStorage = androidx.compose.runtime.remember {
                                runCatching {
                                    val stat = StatFs(Environment.getDataDirectory().path)
                                    stat.availableBytes to stat.totalBytes
                                }.getOrNull()
                            }
                            if (osStorage != null) {
                                Text(
                                    "Device-wide (OS): ${OmniFormatters.formatBytes(osStorage.first)} free of ${OmniFormatters.formatBytes(osStorage.second)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = c.textTertiary,
                                )
                            }
                        }
                    }
                }

                item {
                    OmniSectionHeader(title = "Smart collections")
                }

                val rows = collections.chunked(2)
                items(rows.size) { rowIdx ->
                    val pair = rows[rowIdx]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Max),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        pair.forEach { col ->
                            CollectionCard(
                                summary = col,
                                icon = collectionIcon(col.collectionId),
                                isSensitive = col.collectionId == "col_sensitive",
                                onClick = { onOpenCollection(col.collectionId) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight(),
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
private fun CollectionCard(
    summary: CollectionSummary,
    icon: ImageVector,
    isSensitive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    OmniCard(modifier = modifier, onClick = onClick) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isSensitive) c.sensitive else c.accent,
                modifier = Modifier.size(22.dp),
            )
            Text(
                text = summary.title,
                style = MaterialTheme.typography.titleSmall,
                color = c.textPrimary,
                maxLines = 2,
            )
            Text(
                text = summary.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = c.textTertiary,
                maxLines = 2,
            )
            Spacer(Modifier.weight(1f))
            Text(
                text = "${OmniFormatters.formatCount(summary.itemCount)} ${if (summary.itemCount == 1) "item" else "items"}",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = if (isSensitive && summary.itemCount > 0) c.sensitive else c.textSecondary,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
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
