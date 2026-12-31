package com.omnisense.core.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ExpandMore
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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniHaptics
import com.omnisense.core.designsystem.OmniMonoStyle
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.designsystem.omniPressScale
import com.omnisense.core.designsystem.itemKindBadge
import com.omnisense.core.designsystem.itemKindIcon
import com.omnisense.core.designsystem.itemKindTint
import com.omnisense.core.domain.IndexedItem
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.MatchEvidence
import com.omnisense.core.domain.ResultDensity
import com.omnisense.core.domain.SearchResult
import com.omnisense.core.domain.TextRange

@Composable
fun OmniSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String = "Search files, photos, apps and more",
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
    onClear: () -> Unit = { onQueryChange("") },
    onImageSearchClick: (() -> Unit)? = null,
    onSearchAction: () -> Unit = {},
    onFocusChanged: ((Boolean) -> Unit)? = null,
    showBackButton: Boolean = false,
    onBackClick: (() -> Unit)? = null,
) {
    val c = OmniTheme.colors
    var focused by remember { mutableStateOf(false) }
    val animMs = if (OmniTheme.reduceMotion) 0 else OmniMotion.CONTROL_MS
    val containerColor by animateColorAsState(
        targetValue = if (focused) c.elevatedSurface else c.primarySurface,
        animationSpec = tween(animMs, easing = OmniMotion.standardEasing),
        label = "search_bg",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) c.accent.copy(alpha = 0.72f) else c.outline.copy(alpha = if (c.isDark) 0.45f else 0.75f),
        animationSpec = tween(animMs, easing = OmniMotion.standardEasing),
        label = "search_border",
    )
    val iconTint by animateColorAsState(
        targetValue = if (focused) c.accent else c.textTertiary,
        animationSpec = tween(animMs, easing = OmniMotion.standardEasing),
        label = "search_icon",
    )

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
        shape = OmniTheme.radii.search,
        color = containerColor,
        border = BorderStroke(if (focused) 1.5.dp else 1.dp, borderColor),
        shadowElevation = if (c.isDark) 0.dp else if (focused) 4.dp else 1.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (showBackButton && onBackClick != null) 6.dp else 18.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AnimatedVisibility(
                visible = showBackButton && onBackClick != null,
                enter = fadeIn(tween(animMs)) + expandHorizontally(tween(animMs, easing = OmniMotion.emphasizedDecel)),
                exit = fadeOut(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Micro)) + shrinkHorizontally(tween(animMs, easing = OmniMotion.emphasizedAccel)),
            ) {
                IconButton(
                    onClick = { onBackClick?.invoke() },
                    modifier = Modifier.size(48.dp),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Exit search focus",
                        tint = c.textPrimary,
                        modifier = Modifier.size(21.dp),
                    )
                }
            }
            if (!(showBackButton && onBackClick != null)) {
                Icon(
                    imageVector = Icons.Outlined.Search,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(12.dp))
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 14.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyLarge,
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
                        .onFocusChanged {
                            focused = it.isFocused
                            onFocusChanged?.invoke(it.isFocused)
                        }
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
                enter = fadeIn(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.ICON_MS)) +
                    scaleIn(initialScale = 0.8f, animationSpec = if (OmniTheme.reduceMotion) tween(0) else OmniSpring.snap()),
                exit = fadeOut(tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Micro)) +
                    scaleOut(targetScale = 0.8f, animationSpec = tween(if (OmniTheme.reduceMotion) 0 else OmniMotion.Duration.Micro)),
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
                        tint = if (focused) c.textPrimary else c.textSecondary,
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
    icon: ImageVector? = null,
    accentTint: Color? = null,
) {
    val c = OmniTheme.colors
    val animMs = if (OmniTheme.reduceMotion) 0 else OmniMotion.CHIP_MS
    val effectiveTint = accentTint ?: c.accent
    val interactionSource = remember { MutableInteractionSource() }
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) c.accentContainer else c.elevatedSurface,
        animationSpec = tween(animMs, easing = OmniMotion.standardEasing),
        label = "chip_bg",
    )
    val fgColor by animateColorAsState(
        targetValue = if (isSelected) (if (c.isDark) c.accentHighlight else c.accent) else c.textSecondary,
        animationSpec = tween(animMs, easing = OmniMotion.standardEasing),
        label = "chip_fg",
    )

    Surface(
        modifier = modifier
            .omniPressScale(interactionSource, pressedScale = OmniMotion.Scale.PressedChip)
            .heightIn(min = 38.dp)
            .clip(OmniTheme.radii.chip)
            .semantics {
                role = Role.Tab
                selected = isSelected
            }
            .clickable(interactionSource = interactionSource, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick),
        shape = OmniTheme.radii.chip,
        color = bgColor,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (icon != null) 12.dp else 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (isSelected) fgColor else effectiveTint.copy(alpha = 0.85f),
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                ),
                color = fgColor,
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
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .omniPressScale(interactionSource, pressedScale = OmniMotion.Scale.PressedChip)
            .heightIn(min = 36.dp)
            .clip(OmniTheme.radii.chip)
            .clickable(interactionSource = interactionSource, indication = androidx.compose.foundation.LocalIndication.current, onClick = onDismiss)
            .semantics { contentDescription = "Remove filter $label" },
        shape = OmniTheme.radii.chip,
        color = if (emphasized) c.accentContainer else c.elevatedSurface,
    ) {
        Row(
            modifier = Modifier.padding(start = 12.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Medium),
                color = if (emphasized) (if (c.isDark) c.accentHighlight else c.accent) else c.textPrimary,
                maxLines = 1,
            )
            Icon(
                imageVector = Icons.Outlined.Close,
                contentDescription = null,
                tint = if (emphasized) (if (c.isDark) c.accentHighlight else c.accent) else c.textTertiary,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
fun EvidenceChip(
    evidence: MatchEvidence,
    modifier: Modifier = Modifier,
    tint: Color? = null,
) {
    val c = OmniTheme.colors
    val effectiveTint = tint ?: c.accent
    Row(
        modifier = modifier.semantics { contentDescription = "Matched by ${evidence.label}" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(5.dp)
                .background(effectiveTint.copy(alpha = 0.9f), CircleShape),
        )
        Text(
            text = evidence.label,
            style = MaterialTheme.typography.labelMedium,
            color = c.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
    val reduce = OmniTheme.reduceMotion
    val dotColor by animateColorAsState(
        targetValue = if (isActive) c.accent else c.success,
        animationSpec = tween(if (reduce) 0 else OmniMotion.CONTROL_MS),
        label = "status_dot",
    )
    Row(
        modifier = modifier
            .clip(OmniTheme.radii.sm)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .background(dotColor, CircleShape),
        )
        AnimatedContent(
            targetState = text,
            transitionSpec = {
                if (reduce) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                else fadeIn(tween(OmniMotion.Duration.Quick)) togetherWith fadeOut(tween(OmniMotion.Duration.Micro))
            },
            label = "status_text",
        ) { current ->
            Text(
                text = current,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = c.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun OmniCategoryBadge(
    icon: ImageVector,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    iconSize: Dp = 20.dp,
) {
    val c = OmniTheme.colors
    Box(
        modifier = modifier
            .size(size)
            .background(tint.copy(alpha = if (c.isDark) 0.14f else 0.11f), OmniTheme.radii.sm),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(iconSize),
        )
    }
}

/**
 * Clean tonal surface reserved for genuinely grouped content or hero panels.
 * Drops heavy nested outlines so content leads visually.
 */
@Composable
fun OmniCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    containerColor: Color? = null,
    content: @Composable () -> Unit,
) {
    val c = OmniTheme.colors
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .then(if (onClick != null) Modifier.omniPressScale(interactionSource, pressedScale = OmniMotion.Scale.PressedCard) else Modifier)
            .clip(OmniTheme.radii.cardLg)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = onClick,
                    )
                } else Modifier
            ),
        shape = OmniTheme.radii.cardLg,
        color = containerColor ?: c.primarySurface,
        tonalElevation = 0.dp,
        shadowElevation = if (c.isDark) 0.dp else 0.5.dp,
    ) {
        content()
    }
}

/**
 * Consumer-style grouped section surface with rounded outer corners and subtle internal hairlines.
 */
@Composable
fun OmniGroupedSurface(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val c = OmniTheme.colors
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = OmniTheme.radii.cardLg,
        color = c.primarySurface,
        shadowElevation = if (c.isDark) 0.dp else 0.5.dp,
    ) {
        Column(content = content)
    }
}

@Composable
fun OmniSettingsRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    showChevron: Boolean = true,
) {
    val c = OmniTheme.colors
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        OmniCategoryBadge(icon = icon, tint = iconTint, size = 38.dp, iconSize = 20.dp)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = c.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (!trailingText.isNullOrBlank()) {
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                color = c.textTertiary,
                maxLines = 1,
            )
        }
        if (showChevron) {
            Icon(
                imageVector = Icons.Outlined.ChevronRight,
                contentDescription = null,
                tint = c.textTertiary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
fun OmniTopBar(
    title: String,
    onBack: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailingContent: @Composable (() -> Unit)? = null,
) {
    val c = OmniTheme.colors
    Surface(color = c.background, modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (onBack != null) 4.dp else 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onBack != null) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Outlined.ArrowBack,
                        contentDescription = "Back",
                        tint = c.textPrimary,
                    )
                }
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    color = c.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() },
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = c.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            trailingContent?.invoke()
        }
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
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 19.sp),
            color = c.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (trailingText != null) {
            val clickableMod = if (onTrailingClick != null) {
                Modifier
                    .clip(OmniTheme.radii.xs)
                    .clickable(onClick = onTrailingClick)
                    .padding(horizontal = 8.dp, vertical = 6.dp)
            } else {
                Modifier.padding(horizontal = 4.dp)
            }
            Text(
                text = trailingText,
                style = MaterialTheme.typography.labelMedium.copy(
                    fontFeatureSettings = "tnum",
                    fontWeight = FontWeight.Medium,
                ),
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
    val interactionSource = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        modifier = modifier
            .omniPressScale(interactionSource, pressedScale = OmniMotion.Scale.PressedButton, enabled = enabled)
            .heightIn(min = 50.dp),
        shape = OmniTheme.radii.card,
        colors = ButtonDefaults.buttonColors(
            containerColor = c.accent,
            contentColor = c.onAccent,
            disabledContainerColor = c.secondarySurface,
            disabledContentColor = c.textTertiary,
        ),
        contentPadding = PaddingValues(horizontal = 22.dp, vertical = 13.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold, fontSize = 15.sp))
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
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier
            .omniPressScale(interactionSource, pressedScale = OmniMotion.Scale.PressedButton, enabled = enabled)
            .heightIn(min = 46.dp)
            .clip(OmniTheme.radii.card)
            .then(
                if (enabled) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = androidx.compose.foundation.LocalIndication.current,
                        onClick = onClick,
                    )
                } else Modifier
            ),
        shape = OmniTheme.radii.card,
        color = if (enabled) c.elevatedSurface else c.elevatedSurface.copy(alpha = 0.5f),
    ) {
        Box(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                color = if (enabled) c.textPrimary else c.textTertiary,
                maxLines = 1,
            )
        }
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
            .clip(OmniTheme.radii.sm)
            .background(if (isVisualMedia) c.elevatedSurface else tint.copy(alpha = if (c.isDark) 0.14f else 0.11f)),
        contentAlignment = Alignment.Center,
    ) {
        if (isVisualMedia) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    .data(item.localUri)
                    .crossfade(!OmniTheme.reduceMotion)
                    .size(220)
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
                modifier = Modifier.size(size * 0.46f),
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
                        color = if (c.isDark) c.accentHighlight else c.textPrimary,
                        fontWeight = FontWeight.Medium,
                    ),
                    start = start,
                    end = end,
                )
            }
        }
    }
}

/**
 * Open, borderless editorial search result row.
 * Uses category-tinted thumbnails, crisp hierarchy, and quiet inline evidence instead of card soup.
 */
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
    val haptic = LocalHapticFeedback.current
    val item = result.item
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val vPad = if (density == ResultDensity.COMPACT) 9.dp else 13.dp
    val primaryEvidence = result.evidences.firstOrNull()
    val kindTint = itemKindTint(item.kind)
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

    Row(
        modifier = modifier
            .fillMaxWidth()
            .omniPressScale(interactionSource, pressedScale = OmniMotion.Scale.PressedCard)
            .clip(OmniTheme.radii.card)
            .background(if (selected) c.accentContainer.copy(alpha = 0.7f) else Color.Transparent)
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current,
                onClick = onClick,
            )
            .padding(start = 8.dp, top = vPad, bottom = vPad, end = 2.dp)
            .semantics {
                contentDescription = "${item.title}. ${primaryEvidence?.label ?: metaLine}."
            },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MediaThumbnail(
            item = item,
            size = if (density == ResultDensity.COMPACT) 42.dp else 50.dp,
        )
        Spacer(Modifier.width(14.dp))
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
            } else if (item.displayPath.isNotBlank() && item.kind != ItemKind.APP && item.kind != ItemKind.SETTING) {
                Text(
                    text = item.displayPath,
                    style = MaterialTheme.typography.bodySmall,
                    color = c.textTertiary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(top = 1.dp),
            ) {
                if (primaryEvidence != null) {
                    EvidenceChip(primaryEvidence, tint = kindTint, modifier = Modifier.weight(1f, fill = false))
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
                            val reduceMotion = OmniTheme.reduceMotion
                            AnimatedContent(
                                targetState = item.isPinned,
                                transitionSpec = {
                                    if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                    else (fadeIn(tween(OmniMotion.Duration.Quick)) + scaleIn(initialScale = 0.75f, animationSpec = OmniSpring.emphasis())) togetherWith
                                        fadeOut(tween(OmniMotion.Duration.Micro))
                                },
                                label = "row_pin_icon",
                            ) { pinned ->
                                Icon(
                                    imageVector = if (pinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                                    contentDescription = null,
                                    tint = if (pinned) c.accent else c.textSecondary,
                                )
                            }
                        },
                        onClick = {
                            OmniHaptics.confirm(haptic)
                            menuExpanded = false
                            onTogglePin()
                        },
                    )
            }
        }
    }
}

@Composable
fun OmniExpandChevron(
    expanded: Boolean,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = OmniTheme.colors.textTertiary,
) {
    val reduce = OmniTheme.reduceMotion
    val rotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = if (reduce) tween(0) else OmniSpring.snap(),
        label = "expand_chevron",
    )
    Icon(
        imageVector = Icons.Outlined.ExpandMore,
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.graphicsLayer { rotationZ = rotation },
    )
}

@Composable
fun OmniSkeletonRow(modifier: Modifier = Modifier) {
    val c = OmniTheme.colors
    val reduce = OmniTheme.reduceMotion
    val alpha = if (reduce) {
        0.78f
    } else {
        val inf = rememberInfiniteTransition(label = "skeleton_pulse")
        val a by inf.animateFloat(
            initialValue = 0.50f,
            targetValue = 0.92f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 900, easing = OmniMotion.standardEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "skeleton_alpha",
        )
        a
    }
    val blockColor = c.elevatedSurface
    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { this.alpha = alpha }
            .padding(horizontal = 8.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .background(blockColor, OmniTheme.radii.sm),
        )
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(modifier = Modifier.fillMaxWidth(0.58f).height(14.dp).background(blockColor, OmniTheme.radii.xs))
            Box(modifier = Modifier.fillMaxWidth(0.84f).height(11.dp).background(blockColor.copy(alpha = 0.72f), OmniTheme.radii.xs))
        }
    }
}

@Composable
fun OmniHairlineDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = 0.dp,
) {
    HorizontalDivider(
        modifier = modifier.padding(start = startIndent),
        thickness = 0.75.dp,
        color = OmniTheme.colors.divider.copy(alpha = 0.75f),
    )
}

/**
 * Refined empty state featuring an original concentric optical lens composition
 * built strictly with native Canvas arcs (no stock art or generic boxed icons).
 */
@Composable
fun OmniEmptyState(
    icon: ImageVector,
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    accentTint: Color? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    usePrimaryAction: Boolean = false,
) {
    val c = OmniTheme.colors
    val tint = accentTint ?: c.accent
    val reduce = OmniTheme.reduceMotion
    val entryOffsetPx = with(LocalDensity.current) { OmniMotion.Distance.EntryOffset.toPx() }
    val entrance = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!reduce) {
            entrance.animateTo(1f, tween(OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedDecel))
        }
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 420.dp)
            .graphicsLayer {
                alpha = entrance.value
                translationY = (1f - entrance.value) * entryOffsetPx
            }
            .padding(horizontal = 24.dp, vertical = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier.size(92.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(92.dp)) {
                val center = Offset(size.width / 2f, size.height / 2f)
                drawCircle(
                    color = tint.copy(alpha = if (c.isDark) 0.08f else 0.07f),
                    radius = size.minDimension * 0.49f,
                    center = center,
                )
                drawCircle(
                    color = tint.copy(alpha = if (c.isDark) 0.22f else 0.20f),
                    radius = size.minDimension * 0.36f,
                    center = center,
                    style = Stroke(width = 1.5.dp.toPx()),
                )
                drawCircle(
                    color = c.elevatedSurface,
                    radius = size.minDimension * 0.27f,
                    center = center,
                )
            }
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(26.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = c.textPrimary,
            textAlign = TextAlign.Center,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = c.textSecondary,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(8.dp))
            if (usePrimaryAction) {
                OmniPrimaryButton(text = actionLabel, onClick = onAction)
            } else {
                OmniSecondaryButton(text = actionLabel, onClick = onAction)
            }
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
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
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
