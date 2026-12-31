package com.omnisense.feature.peek

import android.net.Uri
import android.view.ViewGroup
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.omnisense.core.common.OmniFormatters
import com.omnisense.core.designsystem.OmniHaptics
import com.omnisense.core.designsystem.OmniMonoStyle
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.PeekPayload
import com.omnisense.core.ui.OmniCard
import com.omnisense.core.ui.OmniCategoryBadge
import kotlinx.coroutines.delay

@Composable
internal fun VideoPeekContent(payload: PeekPayload) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val c = OmniTheme.colors
    val uriStr = payload.item.localUri ?: return

    val player = remember(uriStr) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)))
            prepare()
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(player, lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player.pause()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.release()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    layoutParams = ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT,
                    )
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        )
        OmniCard(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(payload.item.title, style = MaterialTheme.typography.titleSmall, color = c.textPrimary)
                Text(payload.item.displayPath, style = OmniMonoStyle, color = c.textTertiary)
            }
        }
    }
}

@Composable
internal fun AudioPeekContent(payload: PeekPayload) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val c = OmniTheme.colors
    val uriStr = payload.item.localUri ?: return

    val player = remember(uriStr) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(Uri.parse(uriStr)))
            prepare()
        }
    }
    var isPlaying by remember { mutableStateOf(false) }
    var posMs by remember { mutableLongStateOf(0L) }
    var durMs by remember { mutableLongStateOf(payload.item.metadata["durationMs"]?.toLongOrNull() ?: 0L) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(player, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (player.duration > 0L) durMs = player.duration
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                player.pause()
            }
        }
        player.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.release()
        }
    }

    LaunchedEffect(isPlaying, player) {
        while (isPlaying) {
            posMs = player.currentPosition.coerceAtLeast(0L)
            if (player.duration > 0L) durMs = player.duration
            delay(250L)
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        OmniCategoryBadge(icon = Icons.Outlined.AudioFile, tint = c.typeAudio, size = 84.dp, iconSize = 40.dp)
        Spacer(Modifier.height(20.dp))
        Text(payload.item.title, style = MaterialTheme.typography.titleLarge, color = c.textPrimary)
        Spacer(Modifier.height(4.dp))
        Text(payload.item.displayPath, style = MaterialTheme.typography.bodySmall, color = c.textTertiary)
        Spacer(Modifier.height(28.dp))
        OmniCard(modifier = Modifier.fillMaxWidth(), containerColor = c.elevatedSurface) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val safeDur = durMs.coerceAtLeast(1L).toFloat()
                Slider(
                    value = posMs.toFloat().coerceIn(0f, safeDur),
                    onValueChange = { posMs = it.toLong(); player.seekTo(posMs) },
                    valueRange = 0f..safeDur,
                    colors = SliderDefaults.colors(
                        thumbColor = c.accent,
                        activeTrackColor = c.accent,
                        inactiveTrackColor = c.divider,
                    ),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(OmniFormatters.formatDuration(posMs), style = OmniMonoStyle.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
                    IconButton(
                        onClick = {
                            OmniHaptics.selection(haptic)
                            if (player.isPlaying) player.pause() else player.play()
                        },
                        modifier = Modifier.size(52.dp),
                    ) {
                        val reduceMotion = OmniTheme.reduceMotion
                        AnimatedContent(
                            targetState = isPlaying,
                            transitionSpec = {
                                if (reduceMotion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
                                else (fadeIn(tween(OmniMotion.Duration.Micro)) + scaleIn(initialScale = 0.78f, animationSpec = OmniSpring.snap())) togetherWith
                                    (fadeOut(tween(OmniMotion.Duration.Micro)) + scaleOut(targetScale = 0.78f))
                            },
                            label = "play_pause_icon",
                        ) { playing ->
                            Icon(
                                imageVector = if (playing) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                contentDescription = if (playing) "Pause" else "Play",
                                tint = c.accent,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                    Text(OmniFormatters.formatDuration(durMs), style = OmniMonoStyle.copy(fontFeatureSettings = "tnum"), color = c.textSecondary)
                }
            }
        }
    }
}
