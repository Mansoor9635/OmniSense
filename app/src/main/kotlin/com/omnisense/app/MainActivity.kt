package com.omnisense.app

import android.content.Intent
import android.graphics.Color as AndroidColor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import com.omnisense.core.domain.ThemeMode
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.omnisense.core.ui.LocalOmniToast
import com.omnisense.core.ui.OmniEmptyState
import com.omnisense.core.ui.OmniToastController
import com.omnisense.core.ui.OmniToastHost
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.graphics.graphicsLayer
import com.omnisense.core.designsystem.OmniMotion
import com.omnisense.core.designsystem.OmniSpring
import com.omnisense.core.designsystem.OmniSenseTheme
import com.omnisense.core.designsystem.OmniTheme
import com.omnisense.core.domain.FilterOperator
import com.omnisense.core.domain.FilterSource
import com.omnisense.core.domain.FilterType
import com.omnisense.core.domain.IndexRepository
import com.omnisense.core.domain.ItemKind
import com.omnisense.core.domain.SearchFilter
import com.omnisense.core.domain.SearchScope
import com.omnisense.core.domain.SettingsRepository
import com.omnisense.core.domain.UserPreferences
import com.omnisense.feature.collections.DuplicatesScreen
import com.omnisense.feature.explore.ExploreScreen
import com.omnisense.feature.indexing.ModelPacksScreen
import com.omnisense.feature.onboarding.OnboardingScreen
import com.omnisense.feature.peek.PeekScreen
import com.omnisense.feature.peek.RedactionScreen
import com.omnisense.feature.privacy.PrivacyAuditScreen
import com.omnisense.feature.saved.SavedScreen
import com.omnisense.feature.search.SearchScreen
import com.omnisense.feature.search.SearchViewModel
import com.omnisense.feature.settings.IndexHubScreen
import com.omnisense.feature.settings.SettingsDetailScreen
import com.omnisense.feature.settings.SettingsScreen
import com.omnisense.feature.visualsearch.VisualSearchScreen
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.net.URLDecoder
import java.net.URLEncoder
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    companion object {
        const val ACTION_OPEN_SEARCH = "com.omnisense.action.OPEN_SEARCH"
        const val ACTION_OPEN_VISUAL_SEARCH = "com.omnisense.action.OPEN_VISUAL_SEARCH"
        const val ACTION_OPEN_DUPLICATES = "com.omnisense.action.OPEN_DUPLICATES"
        const val ACTION_OPEN_PRIVACY_AUDIT = "com.omnisense.action.OPEN_PRIVACY_AUDIT"
    }

    @Inject
    lateinit var settingsRepository: SettingsRepository

    @Inject
    lateinit var indexRepository: IndexRepository

    private val pendingIntentRoute = mutableStateOf<LaunchCommand?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingIntentRoute.value = parseLaunchCommand(intent)

        setContent {
            val prefs by settingsRepository.preferences.collectAsStateWithLifecycle(initialValue = null)
            val resolvedPrefs = prefs ?: UserPreferences()
            val systemDark = isSystemInDarkTheme()
            val useDarkBars = when (resolvedPrefs.themeMode) {
                ThemeMode.SYSTEM -> systemDark
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            SideEffect {
                enableEdgeToEdge(
                    statusBarStyle = if (useDarkBars) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                    navigationBarStyle = if (useDarkBars) {
                        SystemBarStyle.dark(AndroidColor.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(AndroidColor.TRANSPARENT, AndroidColor.TRANSPARENT)
                    },
                )
            }

            OmniSenseTheme(
                themeMode = resolvedPrefs.themeMode,
                accentPreset = resolvedPrefs.accentPreset,
                customAccentArgb = resolvedPrefs.customAccentArgb,
                useDynamicColor = resolvedPrefs.useDynamicColor,
                reduceMotionPref = resolvedPrefs.reduceMotion,
            ) {
                if (prefs != null) {
                    val cmd by pendingIntentRoute
                    OmniSenseRoot(
                        prefs = resolvedPrefs,
                        launchCommand = cmd,
                        onLaunchCommandConsumed = { pendingIntentRoute.value = null },
                        onRequestBiometricGate = { onUnlocked, onFallbackMsg ->
                            promptBiometricIfEnabled(resolvedPrefs.biometricLockAudit, onUnlocked, onFallbackMsg)
                        },
                        onResumePermissionRefresh = {
                            indexRepository.refreshSourcePermissions()
                        },
                    )
                } else {
                    Surface(modifier = Modifier.fillMaxSize(), color = OmniTheme.colors.background) {}
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingIntentRoute.value = parseLaunchCommand(intent)
    }

    private fun parseLaunchCommand(intent: Intent?): LaunchCommand? {
        if (intent == null) return null
        return when (intent.action) {
            ACTION_OPEN_SEARCH -> LaunchCommand.FocusSearch
            ACTION_OPEN_VISUAL_SEARCH -> LaunchCommand.OpenVisual(null)
            ACTION_OPEN_DUPLICATES -> LaunchCommand.OpenDuplicates
            ACTION_OPEN_PRIVACY_AUDIT -> LaunchCommand.OpenPrivacyAudit
            Intent.ACTION_SEND -> {
                val type = intent.type.orEmpty()
                if (type.startsWith("image/")) {
                    val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(Intent.EXTRA_STREAM)
                    }
                    uri?.let { LaunchCommand.OpenVisual(it.toString()) }
                } else if (type == "text/plain") {
                    val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()
                    if (!text.isNullOrBlank()) LaunchCommand.SearchText(text) else null
                } else null
            }
            else -> null
        }
    }

    private fun promptBiometricIfEnabled(
        enabled: Boolean,
        onUnlocked: () -> Unit,
        onMessage: (String) -> Unit,
    ) {
        if (!enabled) {
            onUnlocked()
            return
        }
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val manager = BiometricManager.from(this)
        if (manager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onMessage("No device lock or biometric configured. Opening audit without lock.")
            onUnlocked()
            return
        }
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(
            this,
            executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    onUnlocked()
                }
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED && errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON) {
                        onMessage(errString.toString())
                    }
                }
            },
        )
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Private info check")
            .setSubtitle("Verify to review masked local findings")
            .setAllowedAuthenticators(authenticators)
            .build()
        prompt.authenticate(info)
    }
}

private sealed interface LaunchCommand {
    data object FocusSearch : LaunchCommand
    data class SearchText(val text: String) : LaunchCommand
    data class OpenVisual(val uri: String?) : LaunchCommand
    data object OpenDuplicates : LaunchCommand
    data object OpenPrivacyAudit : LaunchCommand
}

private data class TopTab(
    val route: String,
    val label: String,
    val outlinedIcon: ImageVector,
    val filledIcon: ImageVector,
)

private val TOP_TABS = listOf(
    TopTab("search", "Search", Icons.Outlined.Search, Icons.Rounded.Search),
    TopTab("explore", "Explore", Icons.Outlined.Explore, Icons.Rounded.Explore),
    TopTab("saved", "Saved", Icons.Outlined.BookmarkBorder, Icons.Rounded.Bookmark),
    TopTab("settings", "Settings", Icons.Outlined.Settings, Icons.Rounded.Settings),
)

@Composable
private fun OmniSenseRoot(
    prefs: UserPreferences,
    launchCommand: LaunchCommand?,
    onLaunchCommandConsumed: () -> Unit,
    onRequestBiometricGate: (onUnlocked: () -> Unit, onFallbackMsg: (String) -> Unit) -> Unit,
    onResumePermissionRefresh: suspend () -> Unit,
) {
    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route
    val isTopLevel = TOP_TABS.any { it.route == currentRoute }
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val toastController = remember(snackbarHostState, scope) { OmniToastController(snackbarHostState, scope) }
    val c = OmniTheme.colors
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val startDest = rememberSaveable { if (prefs.onboardingCompleted) "search" else "onboarding" }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { onResumePermissionRefresh() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Shared SearchViewModel scoped to root so Explore -> Search smart collections hand off seamlessly
    val searchViewModel: SearchViewModel = hiltViewModel()
    var focusSignal by remember { mutableIntStateOf(0) }
    var searchReselectSignal by remember { mutableIntStateOf(0) }
    var expandedPeekId by rememberSaveable { mutableStateOf<String?>(null) }
    var expandedPeekQuery by rememberSaveable { mutableStateOf("") }
    var sharedVisualUri by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(launchCommand) {
        when (launchCommand) {
            LaunchCommand.FocusSearch -> {
                navController.navigate("search") {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                }
                focusSignal++
                onLaunchCommandConsumed()
            }
            is LaunchCommand.SearchText -> {
                searchViewModel.onQueryChange(launchCommand.text)
                navController.navigate("search") {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                }
                onLaunchCommandConsumed()
            }
            is LaunchCommand.OpenVisual -> {
                sharedVisualUri = launchCommand.uri
                navController.navigate("visual_search") { launchSingleTop = true }
                onLaunchCommandConsumed()
            }
            LaunchCommand.OpenDuplicates -> {
                navController.navigate("duplicates") { launchSingleTop = true }
                onLaunchCommandConsumed()
            }
            LaunchCommand.OpenPrivacyAudit -> {
                onLaunchCommandConsumed()
                onRequestBiometricGate(
                    { navController.navigate("privacy_audit") { launchSingleTop = true } },
                    { msg -> toastController.show(msg) },
                )
            }
            null -> Unit
        }
    }

    fun openPeek(itemId: String, query: String, isExpanded: Boolean) {
        if (isExpanded && currentRoute == "search") {
            expandedPeekId = itemId
            expandedPeekQuery = query
        } else {
            val encId = URLEncoder.encode(itemId, "UTF-8")
            val encQ = URLEncoder.encode(query, "UTF-8")
            navController.navigate("peek/$encId?q=$encQ")
        }
    }

    fun navigateTop(route: String) {
        if (currentRoute == route) {
            if (route == "search") searchReselectSignal++
            return
        }
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    val reduceMotion = OmniTheme.reduceMotion
    val density = LocalDensity.current
    var measuredBottomBarDp by remember { mutableStateOf(80.dp) }

    CompositionLocalProvider(LocalOmniToast provides toastController) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val isExpanded = maxWidth >= 840.dp
            val topTabBottomPad = if (!isExpanded && !imeOpen) measuredBottomBarDp else 0.dp
            val showOverlayBottomBar = !isExpanded && isTopLevel && !imeOpen

            Surface(modifier = Modifier.fillMaxSize(), color = c.background) {
                Box(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .imePadding(),
                    ) {
                        if (isExpanded && isTopLevel) {
                            NavigationRail(
                                containerColor = c.primarySurface,
                                modifier = Modifier.fillMaxHeight(),
                            ) {
                                TOP_TABS.forEach { tab ->
                                    val selected = backStack?.destination?.hierarchy?.any { it.route == tab.route } == true
                                    val iconScale by animateFloatAsState(
                                        targetValue = if (selected && !reduceMotion) 1.07f else 1f,
                                        animationSpec = if (reduceMotion) tween(0) else OmniSpring.snap(),
                                        label = "rail_icon_scale",
                                    )
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTop(tab.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.filledIcon else tab.outlinedIcon,
                                                contentDescription = tab.label,
                                                modifier = Modifier.graphicsLayer {
                                                    scaleX = iconScale
                                                    scaleY = iconScale
                                                },
                                            )
                                        },
                                        label = { Text(tab.label) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = if (c.isDark) c.accentHighlight else c.accent,
                                            selectedTextColor = if (c.isDark) c.accentHighlight else c.accent,
                                            indicatorColor = c.accentContainer,
                                            unselectedIconColor = c.textTertiary,
                                            unselectedTextColor = c.textTertiary,
                                        ),
                                    )
                                }
                            }
                            VerticalDivider(color = c.divider)
                        }

                        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            NavHost(
                                navController = navController,
                                startDestination = startDest,
                                enterTransition = { NavigationTransitions.enter(this, reduceMotion) },
                                exitTransition = { NavigationTransitions.exit(this, reduceMotion) },
                                popEnterTransition = { NavigationTransitions.popEnter(this, reduceMotion) },
                                popExitTransition = { NavigationTransitions.popExit(this, reduceMotion) },
                                predictivePopEnterTransition = { _ -> NavigationTransitions.popEnter(this, reduceMotion) },
                                predictivePopExitTransition = { _ -> NavigationTransitions.popExit(this, reduceMotion) },
                            ) {
                        composable("onboarding") {
                            OnboardingScreen(
                                onFinished = {
                                    navController.navigate("search") {
                                        popUpTo("onboarding") { inclusive = true }
                                    }
                                    searchViewModel.refreshIndex()
                                },
                            )
                        }
                        composable("search") {
                            Box(modifier = Modifier.fillMaxSize().padding(bottom = topTabBottomPad)) {
                            if (isExpanded) {
                                Row(modifier = Modifier.fillMaxSize()) {
                                    SearchScreen(
                                        viewModel = searchViewModel,
                                        onOpenResult = { id, q -> openPeek(id, q, isExpanded = true) },
                                        onOpenIndexHub = { navController.navigate("index_hub") },
                                        onPickImageForVisual = {
                                            navController.navigate("visual_search")
                                        },
                                        onOpenModelsManager = { navController.navigate("model_packs") },
                                        focusSignal = focusSignal,
                                        reselectSignal = searchReselectSignal,
                                        modifier = Modifier.width(420.dp),
                                    )
                                    VerticalDivider(color = c.divider)
                                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                        val peekId = expandedPeekId
                                        if (peekId != null) {
                                            PeekScreen(
                                                itemId = peekId,
                                                rawQuery = expandedPeekQuery,
                                                onBack = { expandedPeekId = null },
                                                onRedactImage = { id ->
                                                    val encId = URLEncoder.encode(id, "UTF-8")
                                                    navController.navigate("redact/$encId")
                                                },
                                                showBackButton = false,
                                            )
                                        } else {
                                            Surface(modifier = Modifier.fillMaxSize(), color = c.background) {
                                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                                    OmniEmptyState(
                                                        icon = Icons.Outlined.Search,
                                                        title = "Select a result to preview",
                                                        message = "Choose any file, photo, PDF, or app on the left to inspect evidence and actions here.",
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                SearchScreen(
                                    viewModel = searchViewModel,
                                    onOpenResult = { id, q -> openPeek(id, q, isExpanded = false) },
                                    onOpenIndexHub = { navController.navigate("index_hub") },
                                    onPickImageForVisual = {
                                        navController.navigate("visual_search")
                                    },
                                    onOpenModelsManager = { navController.navigate("model_packs") },
                                    focusSignal = focusSignal,
                                    reselectSignal = searchReselectSignal,
                                )
                            }
                            }
                        }
                        composable("explore") {
                            Box(modifier = Modifier.fillMaxSize().padding(bottom = topTabBottomPad)) {
                            ExploreScreen(
                                onOpenCollection = { colId ->
                                    when (colId) {
                                        "col_duplicates" -> navController.navigate("duplicates")
                                        "col_sensitive" -> onRequestBiometricGate(
                                            { navController.navigate("privacy_audit") },
                                            { msg -> toastController.show(msg) },
                                        )
                                        "col_screenshots_text" -> {
                                            searchViewModel.applySmartFilter(
                                                SearchScope.PHOTOS,
                                                SearchFilter("c_shots_txt", FilterType.HAS_TEXT, FilterOperator.EQ, listOf("true"), "Has text", FilterSource.SHEET),
                                            )
                                            navigateTop("search")
                                        }
                                        "col_receipts" -> {
                                            searchViewModel.applySmartFilter(SearchScope.ALL, null, "receipt")
                                            navigateTop("search")
                                        }
                                        "col_qr" -> {
                                            searchViewModel.applySmartFilter(SearchScope.ALL, SearchViewModel.QUICK_HAS_QR)
                                            navigateTop("search")
                                        }
                                        "col_pdfs" -> {
                                            searchViewModel.applySmartFilter(
                                                SearchScope.DOCUMENTS,
                                                SearchFilter("c_pdf", FilterType.KIND, FilterOperator.IN, listOf(ItemKind.PDF.name), "PDF", FilterSource.SHEET),
                                            )
                                            navigateTop("search")
                                        }
                                        "col_blurry" -> {
                                            searchViewModel.applySmartFilter(
                                                SearchScope.PHOTOS,
                                                SearchFilter("c_blurry", FilterType.IS_BLURRY, FilterOperator.EQ, listOf("true"), "Blurry photos", FilterSource.SHEET),
                                            )
                                            navigateTop("search")
                                        }
                                        "col_large" -> {
                                            searchViewModel.applySmartFilter(SearchScope.ALL, SearchViewModel.QUICK_SIZE_10MB)
                                            navigateTop("search")
                                        }
                                        else -> {
                                            searchViewModel.applySmartFilter(SearchScope.ALL)
                                            navigateTop("search")
                                        }
                                    }
                                },
                            )
                            }
                        }
                        composable("duplicates") {
                            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                            DuplicatesScreen(
                                onBack = { navController.popBackStack() },
                                onOpenItem = { id -> openPeek(id, "", isExpanded = false) },
                            )
                            }
                        }
                        composable("privacy_audit") {
                            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                            PrivacyAuditScreen(
                                onBack = { navController.popBackStack() },
                                onOpenItem = { id -> openPeek(id, "", isExpanded = false) },
                                onRedactItem = { id ->
                                    val encId = URLEncoder.encode(id, "UTF-8")
                                    navController.navigate("redact/$encId")
                                },
                            )
                            }
                        }
                        composable("redact/{itemId}") { entry ->
                            val rawId = entry.arguments?.getString("itemId").orEmpty()
                            val id = runCatching { URLDecoder.decode(rawId, "UTF-8") }.getOrDefault(rawId)
                            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                            RedactionScreen(
                                itemId = id,
                                onBack = { navController.popBackStack() },
                            )
                            }
                        }
                        composable("saved") {
                            Box(modifier = Modifier.fillMaxSize().padding(bottom = topTabBottomPad)) {
                            SavedScreen(
                                onOpenItem = { id -> openPeek(id, "", isExpanded = false) },
                                onExploreClick = { navigateTop("explore") },
                            )
                            }
                        }
                        composable("settings") {
                            Box(modifier = Modifier.fillMaxSize().padding(bottom = topTabBottomPad)) {
                            SettingsScreen(
                                onOpenIndexHub = { navController.navigate("index_hub") },
                                onOpenSection = { sec -> navController.navigate("settings/$sec") },
                                onOpenIntelligence = { navController.navigate("model_packs") },
                            )
                            }
                        }
                        composable("settings/{section}") { entry ->
                            val section = entry.arguments?.getString("section").orEmpty()
                            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                            SettingsDetailScreen(
                                section = section,
                                onBack = { navController.popBackStack() },
                            )
                            }
                        }
                        composable("index_hub") {
                            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                            IndexHubScreen(
                                onBack = { navController.popBackStack() },
                                onOpenModelPacks = { navController.navigate("model_packs") },
                            )
                            }
                        }
                        composable("model_packs") {
                            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                            ModelPacksScreen(onBack = { navController.popBackStack() })
                            }
                        }
                        composable("visual_search") {
                            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                            VisualSearchScreen(
                                initialUri = sharedVisualUri,
                                onBack = {
                                    sharedVisualUri = null
                                    navController.popBackStack()
                                },
                                onOpenItem = { id -> openPeek(id, "", isExpanded = false) },
                                onManageModels = { navController.navigate("model_packs") },
                            )
                            }
                        }
                        composable("peek/{itemId}?q={q}") { entry ->
                            val rawId = entry.arguments?.getString("itemId").orEmpty()
                            val rawQ = entry.arguments?.getString("q").orEmpty()
                            val id = runCatching { URLDecoder.decode(rawId, "UTF-8") }.getOrDefault(rawId)
                            val q = runCatching { URLDecoder.decode(rawQ, "UTF-8") }.getOrDefault(rawQ)
                            Box(modifier = Modifier.fillMaxSize().navigationBarsPadding()) {
                            PeekScreen(
                                itemId = id,
                                rawQuery = q,
                                onBack = { navController.popBackStack() },
                                onRedactImage = { rid ->
                                    val encId = URLEncoder.encode(rid, "UTF-8")
                                    navController.navigate("redact/$encId")
                                },
                            )
                            }
                        }
                    }
                        }
                    }

                    // Overlay bottom navigation bar so NavHost never jumps or clips leaving pages on Back
                    if (!isExpanded) {
                        AnimatedVisibility(
                            visible = showOverlayBottomBar,
                            modifier = Modifier.align(Alignment.BottomCenter),
                            enter = fadeIn(tween(if (reduceMotion) 0 else 180)) +
                                slideInVertically(tween(if (reduceMotion) 0 else 220, easing = OmniMotion.emphasizedDecel)) { it },
                            exit = fadeOut(tween(if (reduceMotion) 0 else 160)) +
                                slideOutVertically(tween(if (reduceMotion) 0 else 220, easing = OmniMotion.emphasizedAccel)) { it },
                        ) {
                            Surface(
                                color = c.primarySurface,
                                modifier = Modifier.onSizeChanged { sz ->
                                    val hDp = with(density) { sz.height.toDp() }
                                    if (hDp > 0.dp) measuredBottomBarDp = hDp
                                },
                            ) {
                                ColumnLikeDivider(c.divider) {
                                    NavigationBar(
                                        containerColor = c.primarySurface,
                                        tonalElevation = 0.dp,
                                        modifier = Modifier.navigationBarsPadding(),
                                    ) {
                                        TOP_TABS.forEach { tab ->
                                            val selected = backStack?.destination?.hierarchy?.any { it.route == tab.route } == true
                                            val iconScale by animateFloatAsState(
                                                targetValue = if (selected && !reduceMotion) 1.07f else 1f,
                                                animationSpec = if (reduceMotion) tween(0) else OmniSpring.snap(),
                                                label = "nav_icon_scale",
                                            )
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { navigateTop(tab.route) },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) tab.filledIcon else tab.outlinedIcon,
                                                        contentDescription = tab.label,
                                                        modifier = Modifier.graphicsLayer {
                                                            scaleX = iconScale
                                                            scaleY = iconScale
                                                        },
                                                    )
                                                },
                                                label = { Text(tab.label) },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = if (c.isDark) c.accentHighlight else c.accent,
                                                    selectedTextColor = if (c.isDark) c.accentHighlight else c.accent,
                                                    indicatorColor = c.accentContainer,
                                                    unselectedIconColor = c.textTertiary,
                                                    unselectedTextColor = c.textTertiary,
                                                ),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Single floating Optical Depth 2.0 toast host above the nav bar
                    OmniToastHost(
                        hostState = snackbarHostState,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = if (showOverlayBottomBar) measuredBottomBarDp else 0.dp)
                            .then(if (showOverlayBottomBar) Modifier else Modifier.navigationBarsPadding()),
                    )
                }
            }
        }
    }
}

@Composable
private fun ColumnLikeDivider(
    dividerColor: androidx.compose.ui.graphics.Color,
    content: @Composable () -> Unit,
) {
    androidx.compose.foundation.layout.Column {
        HorizontalDivider(color = dividerColor)
        content()
    }
}
