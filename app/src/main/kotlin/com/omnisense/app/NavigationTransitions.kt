package com.omnisense.app

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.navigation.NavBackStackEntry
import com.omnisense.core.designsystem.OmniMotion

/**
 * Optical Motion navigation transition factory.
 * - Top-level tab switches: subtle direction-aware slide scaled by tab order + quick fade.
 * - Forward/back detail routes: crisp directional horizontal shift, mirrored on back/predictive-back.
 * - Universal Peek: subtle rise + scale-in container reveal, mirrored smoothly on dismissal.
 * Respects [reduceMotion] by collapsing translations/scales into immediate or ultra-short fades.
 */
object NavigationTransitions {
    private val TAB_ORDER = mapOf(
        "search" to 0,
        "explore" to 1,
        "saved" to 2,
        "settings" to 3,
    )

    private fun routeKey(route: String?): String = route?.substringBefore('/').orEmpty()

    private fun isTopTab(route: String?): Boolean = routeKey(route) in TAB_ORDER

    private fun isPeek(route: String?): Boolean = routeKey(route) == "peek"

    fun enter(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        reduceMotion: Boolean,
    ): EnterTransition {
        if (reduceMotion) return fadeIn(tween(OmniMotion.Duration.Instant))
        val from = scope.initialState.destination.route
        val to = scope.targetState.destination.route

        if (isPeek(to)) {
            return fadeIn(tween(OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedDecel)) +
                scaleIn(
                    initialScale = OmniMotion.Scale.PeekEnter,
                    animationSpec = tween(OmniMotion.Duration.Expressive, easing = OmniMotion.emphasizedDecel),
                ) +
                slideInVertically(
                    animationSpec = tween(OmniMotion.Duration.Expressive, easing = OmniMotion.emphasizedDecel),
                ) { (it * OmniMotion.Distance.PeekRiseFraction).toInt() }
        }

        if (isTopTab(from) && isTopTab(to)) {
            val fromIdx = TAB_ORDER[routeKey(from)] ?: 0
            val toIdx = TAB_ORDER[routeKey(to)] ?: 0
            val dir = if (toIdx >= fromIdx) 1 else -1
            return fadeIn(tween(OmniMotion.Duration.Quick, easing = OmniMotion.standardEasing)) +
                slideInHorizontally(
                    animationSpec = tween(OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedDecel),
                ) { (it * OmniMotion.Distance.TabSlideFraction * dir).toInt() }
        }

        return fadeIn(tween(OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedDecel)) +
            slideInHorizontally(
                animationSpec = tween(OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedDecel),
            ) { (it * OmniMotion.Distance.NavSlideFraction).toInt() }
    }

    fun exit(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        reduceMotion: Boolean,
    ): ExitTransition {
        if (reduceMotion) return fadeOut(tween(OmniMotion.Duration.Instant))
        val from = scope.initialState.destination.route
        val to = scope.targetState.destination.route

        if (isPeek(to)) {
            return fadeOut(tween(OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedAccel)) +
                scaleOut(
                    targetScale = 0.985f,
                    animationSpec = tween(OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedAccel),
                )
        }

        if (isTopTab(from) && isTopTab(to)) {
            val fromIdx = TAB_ORDER[routeKey(from)] ?: 0
            val toIdx = TAB_ORDER[routeKey(to)] ?: 0
            val dir = if (toIdx >= fromIdx) -1 else 1
            return fadeOut(tween(OmniMotion.Duration.Micro, easing = OmniMotion.emphasizedAccel)) +
                slideOutHorizontally(
                    animationSpec = tween(OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedAccel),
                ) { (it * OmniMotion.Distance.TabSlideFraction * dir).toInt() }
        }

        return fadeOut(tween(OmniMotion.Duration.Micro, easing = OmniMotion.emphasizedAccel)) +
            slideOutHorizontally(
                animationSpec = tween(OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedAccel),
            ) { -(it * OmniMotion.Distance.NavSlideFraction * 0.5f).toInt() }
    }

    fun popEnter(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        reduceMotion: Boolean,
    ): EnterTransition {
        if (reduceMotion) return fadeIn(tween(OmniMotion.Duration.Instant))
        val from = scope.initialState.destination.route
        if (isPeek(from)) {
            return fadeIn(tween(OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedDecel)) +
                scaleIn(
                    initialScale = 0.985f,
                    animationSpec = tween(OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedDecel),
                )
        }
        return fadeIn(tween(OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedDecel)) +
            slideInHorizontally(
                animationSpec = tween(OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedDecel),
            ) { -(it * OmniMotion.Distance.NavSlideFraction * 0.5f).toInt() }
    }

    fun popExit(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        reduceMotion: Boolean,
    ): ExitTransition {
        if (reduceMotion) return fadeOut(tween(OmniMotion.Duration.Instant))
        val from = scope.initialState.destination.route
        if (isPeek(from)) {
            return fadeOut(tween(OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedAccel)) +
                scaleOut(
                    targetScale = OmniMotion.Scale.PeekEnter,
                    animationSpec = tween(OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedAccel),
                ) +
                slideOutVertically(
                    animationSpec = tween(OmniMotion.Duration.Standard, easing = OmniMotion.emphasizedAccel),
                ) { (it * OmniMotion.Distance.PeekRiseFraction).toInt() }
        }
        return fadeOut(tween(OmniMotion.Duration.Micro, easing = OmniMotion.emphasizedAccel)) +
            slideOutHorizontally(
                animationSpec = tween(OmniMotion.Duration.Quick, easing = OmniMotion.emphasizedAccel),
            ) { (it * OmniMotion.Distance.NavSlideFraction).toInt() }
    }
}
