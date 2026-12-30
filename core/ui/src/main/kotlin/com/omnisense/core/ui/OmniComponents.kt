package com.omnisense.core.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ImageSearch
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniMonoStyle
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.designsystem.itemKindBadge
import com.omnisense.core.designsystem.itemKindIcon
import com.omnisense.core.designsystem.itemKindTint
import com.omnisense.core.domain.IndexedItem
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.MatchEvidence
import com.omnisense.core.domain.MatchSnippet
import com.omnisense.core.domain.ResultDensity
import com.omnisense.core.domain.SearchResult
import com.omnisense.core.domain.TextRange

@Composable
fun OmniSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String = "Find anything on this device",
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onClear: () -> Unit = { onQueryChange("") },
    onImageSearchClick: (() -> Unit)? = null,
    onSearchAction: () -> Unit = {},
) {
    val c = OmniTheme.colors
    var focused by remember { mutableStateOf(false) }
    val borderColor = if (focused) c.accent else c.divider
    val borderWidth = if (focused) 1.5.dp else 1.dp

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .border(borderWidth, borderColor, OmniTheme.radii.search),
        shape = OmniTheme.radii.search,
        color = c.primarySurface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = Icons.Outlined.Search,
                contentDescription = null,
                tint = if (focused) c.accent else c.textTertiary,
                modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(12.dp))
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Normal),
                        color = c.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester)
                        .onFocusChanged { focused = it.isFocused }
                        .semantics { contentDescription = "Search this device" },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.titleSmall.copy(color = c.textPrimary),
                    cursorBrush = SolidColor(c.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearchAction() }),
                )
            }
            AnimatedVisibility(
                visible = query.isNotEmpty(),
                enter = fadeIn(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.ICON_MS)),
                exit = fadeOut(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.ICON_MS)),
            ) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Close,
                        contentDescription = "Clear search",
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
            if (onImageSearchClick != null) {
                IconButton(
                    onClick = onImageSearchClick,
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.ImageSearch,
                        contentDescription = "Search by image",
                        tint = c.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
fun SearchScopeChip(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 38.dp)
            .clip(OmniTheme.radii.chip)
            .semantics {
                role = Role.Tab
                selected = isSelected
            }
            .clickable(onClick = onClick),
        shape = OmniTheme.radii.chip,
        color = if (isSelected) c.secondarySurface else c.elevatedSurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (isSelected) c.accent.copy(alpha = 0.7f) else c.divider.copy(alpha = 0.7f),
        ),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = if (isSelected) c.accent else c.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun DismissibleFilterChip(
    label: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = true,
) {
    val c = OmniTheme.colors
    Surface(
        modifier = modifier
            .heightIn(min = 36.dp)
            .clip(OmniTheme.radii.chip)
            .clickable(onClick = onDismiss)
            .semantics { contentDescription = "Remove filter $label" },
        shape = OmniTheme.radii.chip,
        color = if (emphasized) c.secondarySurface else c.elevatedSurface,
        border = BorderStroke(1.dp, if (emphasized) c.accent.copy(alpha = 0.65f) else c.divider),
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (emphasized) c.accent else c.textPrimary,
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = null,
                tint = if (emphasized) c.accent else c.textTertiary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
fun EvidenceChip(
    evidence: MatchEvidence,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    Surface(
        modifier = modifier.semantics {
            contentDescription = "Matched by ${evidence.label}"
        },
        shape = OmniTheme.radii.sm,
        color = c.elevatedSurface,
    ) {
        Text(
            text = evidence.label,
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun OmniStatusPill(
    text: String,
    isActive: Boolean = false,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    val dotColor = if (isActive) c.accent else c.success
    Surface(
        modifier = modifier
            .clip(OmniTheme.radii.chip)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = OmniTheme.radii.chip,
        color = c.elevatedSurface,
        border = BorderStroke(1.dp, c.divider.copy(alpha = 0.6f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .background(dotColor, CircleShape),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = c.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun OmniCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val c = OmniTheme.colors
    Surface(
        modifier = modifier
            .clip(OmniTheme.radii.card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = OmniTheme.radii.card,
        color = c.primarySurface,
        border = BorderStroke(1.dp, c.divider.copy(alpha = 0.65f)),
    ) {
        content()
    }
}

@Composable
fun OmniSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    onTrailingClick: (() -> Unit)? = null,
) {
    val c = OmniTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = c.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailingText != null) {
            val clickableMod = if (onTrailingClick != null) {
                Modifier
                    .clip(OmniTheme.radii.sm)
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            } else {
                Modifier.padding(horizontal = 4.dp)
            }
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = if (onTrailingClick != null) c.accent else c.textTertiary,
                modifier = clickableMod,
            )
        }
    }
}

@Composable
fun OmniPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = OmniTheme.colors
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = OmniTheme.radii.card,
        colors = ButtonDefaults.buttonColors(
            containerColor = c.accent,
            contentColor = c.onAccent,
            disabledContainerColor = c.secondarySurface,
            disabledContentColor = c.textTertiary,
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.titleSmall.copy(fontSize = 15.sp))
    }
}

@Composable
fun OmniSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val c = OmniTheme.colors
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = OmniTheme.radii.card,
        border = BorderStroke(1.dp, c.divider),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = c.textPrimary,
            disabledContentColor = c.textTertiary,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 12.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
    }
}

@Composable
fun MediaThumbnail(
    item: IndexedItem,
    size: Dp = 48.dp,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    val isVisualMedia = (item.kind == ItemKind.IMAGE || item.kind == ItemKind.SCREENSHOT || item.kind == ItemKind.VIDEO) &&
        !item.localUri.isNullOrBlank()
    val tint = itemKindTint(item.kind)

    Box(
        modifier = modifier
            .size(size)
            .clip(OmniTheme.radii.chip)
            .background(c.elevatedSurface)
            .border(1.dp, c.divider.copy(alpha = 0.5f), OmniTheme.radii.chip),
        contentAlignment = Alignment.Center,
    ) {
        if (isVisualMedia) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(item.localUri)
                    .crossfade(!OmniTheme.reduceMotion)
                    .size(192)
                    .build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            Icon(
                imageVector = itemKindIcon(item.kind),
                contentDescription = itemKindBadge(item.kind, item.extension),
                tint = tint,
                modifier = Modifier.size(size * 0.48f),
            )
        }
    }
}

@Composable
fun buildHighlightedText(
    text: String,
    ranges: List<TextRange>,
): AnnotatedString {
    val c = OmniTheme.colors
    if (ranges.isEmpty() || text.isEmpty()) return AnnotatedString(text)
    return buildAnnotatedString {
        append(text)
        for (r in ranges) {
            val start = r.start.coerceIn(0, text.length)
            val end = r.end.coerceIn(start, text.length)
            if (end > start) {
                addStyle(
                    style = SpanStyle(
                        background = c.highlightContainer,
                        color = c.textPrimary,
                        fontWeight = FontWeight.Medium,
                    ),
                    start = start,
                    end = end,
                )
            }
        }
    }
}

@Composable
fun SearchResultRow(
    result: SearchResult,
    onClick: () -> Unit,
    onTogglePin: () -> Unit,
    modifier: Modifier = Modifier,
    density: ResultDensity = ResultDensity.COMFORTABLE,
    selected: Boolean = false,
) {
    val c = OmniTheme.colors
    val item = result.item
    var menuExpanded by remember { mutableStateOf(false) }
    val vPad = if (density == ResultDensity.COMPACT) 8.dp else 12.dp
    val primaryEvidence = result.evidences.firstOrNull()
    val metaLine = buildString {
        append(itemKindBadge(item.kind, item.extension))
        if (item.sizeBytes > 0L) {
            append(" · ")
            append(OmniFormatters.formatBytes(item.sizeBytes))
        }
        val rel = OmniFormatters.formatRelativeDate(item.modifiedEpochMs)
        if (rel.isNotEmpty() && item.kind != ItemKind.APP && item.kind != ItemKind.SETTING) {
            append(" · ")
            append(rel)
        }
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(OmniTheme.radii.card)
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = "${item.title}. ${primaryEvidence?.label ?: metaLine}."
            },
        shape = OmniTheme.radii.card,
        color = if (selected) c.secondarySurface else c.primarySurface,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) c.accent.copy(alpha = 0.7f) else c.divider.copy(alpha = 0.6f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 12.dp, top = vPad, bottom = vPad, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MediaThumbnail(
                item = item,
                size = if (density == ResultDensity.COMPACT) 40.dp else 48.dp,
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val snippet = result.snippet
                if (snippet != null && snippet.text.isNotBlank()) {
                    Text(
                        text = buildHighlightedText(snippet.text, snippet.matchedRanges),
                        style = if (item.kind == ItemKind.CODE) OmniMonoStyle else MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        text = item.displayPath.ifBlank { metaLine },
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textTertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.padding(top = 2.dp),
                ) {
                    if (primaryEvidence != null) {
                        EvidenceChip(primaryEvidence, modifier = Modifier.weight(1f, fill = false))
                    }
                    if (item.kind != ItemKind.SETTING && item.kind != ItemKind.APP) {
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                            color = c.textTertiary,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                }
            }
            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MoreVert,
                        contentDescription = "More actions for ${item.title}",
                        tint = c.textTertiary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = c.elevatedSurface,
                ) {
                    DropdownMenuItem(
                        text = { Text("Open preview", color = c.textPrimary) },
                        onClick = {
                            menuExpanded = false
                            onClick()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text(if (item.isPinned) "Unpin" else "Pin to Saved", color = c.textPrimary) },
                        leadingIcon = {
                            Icon(
                                imageVector = if (item.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                contentDescription = null,
                                tint = if (item.isPinned) c.accent else c.textSecondary,
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onTogglePin()
                        },
                    )
                }
            }
        }
    }
}

@Composable
fun OmniEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val c = OmniTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(c.elevatedSurface, OmniTheme.radii.cardLg)
                .border(1.dp, c.divider, OmniTheme.radii.cardLg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = c.textSecondary,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = c.textPrimary,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(6.dp))
            OmniSecondaryButton(text = actionLabel, onClick = onAction)
        }
    }
}

@Composable
fun OmniLoadingIndicator(
    label: String,
    modifier: Modifier = Modifier,
) {
    val c = OmniTheme.colors
    Surface(
        modifier = modifier,
        shape = OmniTheme.radii.chip,
        color = c.elevatedSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(16.dp),
                strokeWidth = 2.dp,
                color = c.accent,
                trackColor = c.divider,
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = c.textSecondary,
            )
        }
    }
}
