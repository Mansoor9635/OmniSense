package com.omnisense.app

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.navigation.NavBackStackEntry
import com.omnisense.core.designsystem.OmniMotion

/**
 * Optical Motion navigation transition factory.
 * - Top-level tab switches (exact route match only!): gentle direction-aware slide + smooth fade.
 *   Note: "settings/{section}" is a DETAIL route, NOT a top tab — exact matching prevents
 *   Settings sub-pages from ever sliding backwards!
 * - Detail routes & Peek: crisp full-width native horizontal push/pop (100% opaque outgoing
 *   page on back pop over a subtly parallaxed underlying screen — zero ghosting, zero dark flash).
 * - Respects [reduceMotion] by collapsing all movement to immediate switches.
 */
object NavigationTransitions {
    private val TAB_ORDER = mapOf(
        "search" to 0,
        "explore" to 1,
        "saved" to 2,
        "settings" to 3,
    )

    private const val TAB_SLIDE_FRACTION = 0.05f
    private const val PARALLAX_FRACTION = 0.22f
    private const val PAGE_MS = 280
    private const val TAB_MS = 200

    /** Exact route match so "settings/{section}" is never misclassified as top-level "settings". */
    private fun isTopTab(route: String?): Boolean = route != null && route in TAB_ORDER

    fun enter(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        reduceMotion: Boolean,
    ): EnterTransition {
        if (reduceMotion) return fadeIn(tween(OmniMotion.Duration.Instant))
        val from = scope.initialState.destination.route
        val to = scope.targetState.destination.route

        if (isTopTab(from) && isTopTab(to)) {
            val fromIdx = TAB_ORDER[from] ?: 0
            val toIdx = TAB_ORDER[to] ?: 0
            val dir = if (toIdx >= fromIdx) 1 else -1
            return fadeIn(
                animationSpec = tween(TAB_MS, easing = OmniMotion.standardEasing),
            ) + slideInHorizontally(
                animationSpec = tween(TAB_MS, easing = OmniMotion.emphasizedDecel),
            ) { (it * TAB_SLIDE_FRACTION * dir).toInt() }
        }

        // Solid full-width page push from the right edge
        return slideInHorizontally(
            animationSpec = tween(PAGE_MS, easing = OmniMotion.emphasizedDecel),
        ) { it }
    }

    fun exit(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        reduceMotion: Boolean,
    ): ExitTransition {
        if (reduceMotion) return fadeOut(tween(OmniMotion.Duration.Instant))
        val from = scope.initialState.destination.route
        val to = scope.targetState.destination.route

        if (isTopTab(from) && isTopTab(to)) {
            val fromIdx = TAB_ORDER[from] ?: 0
            val toIdx = TAB_ORDER[to] ?: 0
            val dir = if (toIdx >= fromIdx) -1 else 1
            return fadeOut(
                animationSpec = tween(TAB_MS, easing = OmniMotion.standardEasing),
            ) + slideOutHorizontally(
                animationSpec = tween(TAB_MS, easing = OmniMotion.standardEasing),
            ) { (it * TAB_SLIDE_FRACTION * dir).toInt() }
        }

        // Slight parallax nudge left underneath the incoming opaque screen
        return slideOutHorizontally(
            animationSpec = tween(PAGE_MS, easing = OmniMotion.emphasizedDecel),
        ) { -(it * PARALLAX_FRACTION).toInt() } + fadeOut(
            animationSpec = tween(PAGE_MS, easing = OmniMotion.standardEasing),
            targetAlpha = 0.86f,
        )
    }

    fun popEnter(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        reduceMotion: Boolean,
    ): EnterTransition {
        if (reduceMotion) return fadeIn(tween(OmniMotion.Duration.Instant))
        val from = scope.initialState.destination.route
        val to = scope.targetState.destination.route

        if (isTopTab(from) && isTopTab(to)) {
            val fromIdx = TAB_ORDER[from] ?: 0
            val toIdx = TAB_ORDER[to] ?: 0
            val dir = if (toIdx >= fromIdx) 1 else -1
            return fadeIn(
                animationSpec = tween(TAB_MS, easing = OmniMotion.standardEasing),
            ) + slideInHorizontally(
                animationSpec = tween(TAB_MS, easing = OmniMotion.emphasizedDecel),
            ) { (it * TAB_SLIDE_FRACTION * dir).toInt() }
        }

        // Returning screen glides smoothly back from parallax left — never blank/black
        return slideInHorizontally(
            animationSpec = tween(PAGE_MS, easing = OmniMotion.emphasizedDecel),
        ) { -(it * PARALLAX_FRACTION).toInt() } + fadeIn(
            animationSpec = tween(PAGE_MS, easing = OmniMotion.standardEasing),
            initialAlpha = 0.86f,
        )
    }

    fun popExit(
        scope: AnimatedContentTransitionScope<NavBackStackEntry>,
        reduceMotion: Boolean,
    ): ExitTransition {
        if (reduceMotion) return fadeOut(tween(OmniMotion.Duration.Instant))
        val from = scope.initialState.destination.route
        val to = scope.targetState.destination.route

        if (isTopTab(from) && isTopTab(to)) {
            val fromIdx = TAB_ORDER[from] ?: 0
            val toIdx = TAB_ORDER[to] ?: 0
            val dir = if (toIdx >= fromIdx) -1 else 1
            return fadeOut(
                animationSpec = tween(TAB_MS, easing = OmniMotion.standardEasing),
            ) + slideOutHorizontally(
                animationSpec = tween(TAB_MS, easing = OmniMotion.standardEasing),
            ) { (it * TAB_SLIDE_FRACTION * dir).toInt() }
        }

        // 100% opaque full-width slide off to the right edge — zero ghosting, matches Android swipe-back
        return slideOutHorizontally(
            animationSpec = tween(PAGE_MS, easing = OmniMotion.emphasizedDecel),
        ) { it }
    }
}
