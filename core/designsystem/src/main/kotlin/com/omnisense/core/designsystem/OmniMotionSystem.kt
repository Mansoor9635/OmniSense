package com.omnisense.core.designsystem

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.unit.dp

/**
 * Optical Motion — Responsive Intelligence.
 * Centralized springs, easing curves, distances, and duration tokens across OmniSense.
 * All tokens respect [OmniTheme.reduceMotion] (in-app toggle + Android system animator scale).
 */
object OmniMotion {
    // Legacy flat aliases preserved for clean compatibility across modules
    const val PRESS_MS = 100
    const val ICON_MS = 150
    const val CONTROL_MS = 180
    const val CHIP_MS = 170
    const val CONTENT_MS = 230
    const val SHEET_MS = 260
    const val SHARED_MS = 300
    const val NAV_MS = 260
    const val SCREEN_MS = 290
    const val SPATIAL_MS = 340

    object Duration {
        const val Instant = 0
        const val Micro = 100
        const val Quick = 160
        const val Standard = 230
        const val Expressive = 300
        const val Spatial = 340
        const val Emphasis = 420
    }

    object Distance {
        val EntryOffset = 12.dp
        val SheetOffset = 24.dp
        const val NavSlideFraction = 0.08f
        const val TabSlideFraction = 0.045f
        const val PeekRiseFraction = 0.045f
    }

    object Scale {
        const val Resting = 1f
        const val PressedButton = 0.965f
        const val PressedCard = 0.982f
        const val PressedChip = 0.955f
        const val PeekEnter = 0.955f
        const val IconPop = 1.12f
    }

    // Platform-aligned bezier curves
    val standardEasing: Easing = CubicBezierEasing(0.2f, 0.0f, 0.0f, 1.0f)
    val emphasizedDecel: Easing = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1.0f)
    val emphasizedAccel: Easing = CubicBezierEasing(0.3f, 0.0f, 0.8f, 0.15f)

    fun <T> chipSpring() = spring<T>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium)
    fun <T> settleSpring() = spring<T>(dampingRatio = 0.92f, stiffness = Spring.StiffnessMediumLow)
}

/**
 * Reusable physics-based spring configurations.
 * Near-critically damped for frequent controls so content never wobbles after settling.
 */
object OmniSpring {
    fun <T> snap() = spring<T>(dampingRatio = 0.90f, stiffness = Spring.StiffnessHigh)
    fun <T> standard() = spring<T>(dampingRatio = 0.88f, stiffness = Spring.StiffnessMedium)
    fun <T> spatial() = spring<T>(dampingRatio = 0.90f, stiffness = 360f)
    fun <T> soft() = spring<T>(dampingRatio = 0.94f, stiffness = Spring.StiffnessMediumLow)
    fun <T> emphasis() = spring<T>(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium)
}

/**
 * Restrained haptic feedback wrapper honoring Android system haptic preferences.
 */
object OmniHaptics {
    fun selection(haptic: HapticFeedback) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun confirm(haptic: HapticFeedback) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }

    fun toggle(haptic: HapticFeedback) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun destructive(haptic: HapticFeedback) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
}

/**
 * Immediate, interruptible draw-layer press scale using [OmniSpring.snap].
 * Zero layout-phase work, zero child recomposition, automatically bypassed when reduceMotion is active.
 */
fun Modifier.omniPressScale(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = OmniMotion.Scale.PressedCard,
    enabled: Boolean = true,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val reduce = OmniTheme.reduceMotion
    val target = if (enabled && pressed && !reduce) pressedScale else OmniMotion.Scale.Resting
    val scale by animateFloatAsState(
        targetValue = target,
        animationSpec = if (reduce) tween(0) else OmniSpring.snap(),
        label = "omni_press_scale",
    )
    this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Helper combining clickable ripple + subtle press scale with zero duplicated InteractionSource boilerplate.
 */
fun Modifier.omniPressClickable(
    enabled: Boolean = true,
    pressedScale: Float = OmniMotion.Scale.PressedCard,
    onClick: () -> Unit,
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    this
        .omniPressScale(interactionSource, pressedScale = pressedScale, enabled = enabled)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            onClick = onClick,
        )
}
