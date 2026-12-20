package com.vasilispngs.videoplayer.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.onConsumedWindowInsetsChanged
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FadeThroughNavigationTransitions
import androidx.compose.material3.HorizontalSharedAxisNavigationTransitions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.material3.ScrimDefaults
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarState
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.rememberTooltipState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusEvent
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindow
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.isCrossWindowBlurEnabled
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.window.core.layout.WindowSizeClass
import com.vasilispngs.videoplayer.AppContainer
import com.vasilispngs.videoplayer.R
import com.vasilispngs.videoplayer.appContainer
import com.vasilispngs.videoplayer.data.ErrorCode
import com.vasilispngs.videoplayer.data.SelfUpdate
import com.vasilispngs.videoplayer.data.ThemeMode
import com.vasilispngs.videoplayer.player.resetDisplayMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import kotlinx.serialization.serializer

private val CompactMargin = 16.dp
internal val ContentMargin = 16.dp
private val WideMargin = 24.dp
private val MaxListWidth = WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND.dp
internal val SmallSpacing = 8.dp
private val HeaderSpacing = 20.dp
private val OptionHeight = 56.dp
private val EmptyPadding = 48.dp
private val EmptyIconSize = 48.dp
private val TvOverscanHorizontal = 48.dp
private val TvOverscanVertical = 27.dp
private const val PREDICTIVE_BACK_EXIT_SCALE = 0.9f
private const val PREDICTIVE_BACK_ENTER_SCALE = 1.1f
private const val PREDICTIVE_BACK_FADE_THRESHOLD = 0.35f
private val PredictiveBackEasing = CubicBezierEasing(0.1f, 0.1f, 0f, 1f)
private val PredictiveBackExitFade = Easing { (PredictiveBackEasing.transform(it) / PREDICTIVE_BACK_FADE_THRESHOLD).coerceAtMost(1f) }
private val PredictiveBackEnterFade = Easing {
    ((PredictiveBackEasing.transform(it) - PREDICTIVE_BACK_FADE_THRESHOLD) / (1f - PREDICTIVE_BACK_FADE_THRESHOLD)).coerceAtLeast(0f)
}
private val DialogBlurRadius = 15.dp
private const val BLURRED_SCRIM_ALPHA = 0.2f
internal const val TABULAR_FIGURES = "tnum"

@Serializable
sealed interface Screen : NavKey {
    @Serializable
    data object Home : Screen

    @Serializable
    data object Settings : Screen

    @Serializable
    data class Folder(val uri: String, val title: String) : Screen

    @Serializable
    data class Player(val uri: String) : Screen
}

private class TopLevelItem(
    @StringRes val labelRes: Int,
    @DrawableRes val iconRes: Int,
    @DrawableRes val selectedIconRes: Int
)

private val TopLevelItems = mapOf(
    Screen.Home to TopLevelItem(R.string.home, R.drawable.ic_home, R.drawable.ic_home_filled),
    Screen.Settings to TopLevelItem(R.string.settings, R.drawable.ic_settings, R.drawable.ic_settings_filled)
)

@Composable
fun VideoPlayerApp(viewModel: HomeViewModel, themeMode: ThemeMode, modifier: Modifier = Modifier) {
    val backStack = rememberSerializable(serializer = serializer()) { NavBackStack<Screen>(Screen.Home) }
    val context = LocalContext.current
    val container = remember(context) { context.appContainer }
    val window = LocalWindow.current
    val playing = backStack.last() is Screen.Player
    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.checkSelfUpdate() }
    SideEffect(playing) { if (!playing) window?.resetDisplayMode() }
    val updateConfirmation by viewModel.updateConfirmation.collectAsStateWithLifecycle()
    updateConfirmation?.let { confirmation ->
        SideEffect(confirmation) {
            viewModel.updateConfirmationShown(confirmation)
            val _ = runCatching { context.startActivity(confirmation) }
        }
    }
    val navigationSuiteType = NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfoV2())
    val navigationBar = navigationSuiteType == NavigationSuiteType.ShortNavigationBarCompact ||
        navigationSuiteType == NavigationSuiteType.ShortNavigationBarMedium
    val navigationBarScrim = (playing || !navigationBar) && WindowInsets.navigationBars.getBottom(LocalDensity.current) > 0
    SideEffect(window, navigationBarScrim) { window?.isNavigationBarContrastEnforced = navigationBarScrim }

    val goBack: () -> Unit = { backStack.removeLastOrNull() }

    NavDisplay(
        backStack = if (playing) listOf(Screen.Home, backStack.last()) else listOf(Screen.Home),
        modifier = modifier,
        onBack = goBack,
        entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
        transitionSpec = { HorizontalSharedAxisNavigationTransitions.forwardTransform() },
        popTransitionSpec = { HorizontalSharedAxisNavigationTransitions.backwardTransform() },
        predictivePopTransitionSpec = { predictiveBackTransition() },
        entryProvider = entryProvider {
            entry<Screen.Home> {
                Library(
                    backStack = backStack,
                    navigationSuiteType = navigationSuiteType,
                    navigationBar = navigationBar,
                    viewModel = viewModel,
                    themeMode = themeMode,
                    container = container
                )
            }
            entry<Screen.Player> { key ->
                val player = viewModel {
                    PlayerViewModel(key.uri.toUri(), container.library, container.playback, container.scope)
                }
                PlayerScreen(
                    viewModel = player,
                    onExit = goBack,
                    onNext = { next ->
                        if (backStack.lastOrNull() is Screen.Player) {
                            backStack[backStack.lastIndex] = Screen.Player(next.toString())
                        }
                    }
                )
            }
        }
    )
}

@Composable
private fun Library(
    backStack: NavBackStack<Screen>,
    navigationSuiteType: NavigationSuiteType,
    navigationBar: Boolean,
    viewModel: HomeViewModel,
    themeMode: ThemeMode,
    container: AppContainer
) {
    val entries = backStack.filterNot { it is Screen.Player }
    val current = entries.last()
    val topLevel = if (current == Screen.Settings) Screen.Settings else Screen.Home
    val selfUpdate by viewModel.selfUpdate.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val activity = LocalActivity.current
    val resources = LocalResources.current
    val notifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.updateApp() }
    val onUpdateApp = {
        if (askForNotifications(context, activity)) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            viewModel.updateApp()
        }
    }
    val homeListState = rememberLazyListState()
    val settingsListState = rememberLazyListState()
    val homeBarState = rememberTopAppBarState()
    val settingsBarState = rememberTopAppBarState()
    val homeFocus = remember { FocusRequester() }
    val settingsFocus = remember { FocusRequester() }
    val snackbarFocus = remember { FocusRequester() }
    var folderFocus by remember { mutableStateOf<FocusRequester?>(null) }
    var homeHasContent by remember { mutableStateOf(false) }
    var folderHasContent by remember { mutableStateOf(false) }
    val coroutineScope = rememberCoroutineScope()
    var tabSwitch by remember { mutableStateOf(false) }

    LaunchedEffect(selfUpdate) {
        if (selfUpdate == SelfUpdate.Idle) return@LaunchedEffect
        val result = when (val status = selfUpdate) {
            SelfUpdate.Available -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_available),
                actionLabel = resources.getString(R.string.self_update_install),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Downloading -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_downloading),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Installing -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_installing),
                duration = SnackbarDuration.Indefinite
            )
            is SelfUpdate.Failed -> snackbarHostState.showSnackbar(
                message = resources.getString(R.string.self_update_failed).withCode(status.code, resources),
                actionLabel = resources.getString(R.string.try_again),
                duration = SnackbarDuration.Indefinite
            )
            SelfUpdate.Idle -> return@LaunchedEffect
        }
        if (result == SnackbarResult.ActionPerformed) onUpdateApp()
    }

    val snackbarAction = snackbarHostState.currentSnackbarData?.visuals?.actionLabel != null
    val activeFocus = when (current) {
        Screen.Home -> homeFocus
        Screen.Settings -> settingsFocus
        is Screen.Folder -> folderFocus ?: FocusRequester.Default
        else -> FocusRequester.Default
    }
    val activeContent = when (current) {
        Screen.Home -> homeHasContent
        Screen.Settings -> true
        is Screen.Folder -> folderHasContent
        else -> false
    }
    val open: (Screen) -> Unit = { screen ->
        if (backStack.last() != screen) {
            tabSwitch = false
            backStack.add(screen)
        }
    }
    val goBack: () -> Unit = {
        tabSwitch = false
        backStack.removeLastOrNull()
    }
    val navigate: (Screen) -> Unit = { screen ->
        when {
            screen != current -> {
                tabSwitch = true
                backStack.subList(1, backStack.size).clear()
                if (screen != Screen.Home) backStack.add(screen)
            }
            screen == Screen.Home -> coroutineScope.reveal(homeListState, homeBarState)
            else -> coroutineScope.reveal(settingsListState, settingsBarState)
        }
    }
    NavigationSuiteScaffold(
        navigationItems = {
            TopLevelItems.forEach { (screen, item) ->
                val selected = screen == topLevel
                NavigationSuiteItem(
                    selected = selected,
                    onClick = { navigate(screen) },
                    icon = {
                        Icon(
                            painter = painterResource(if (selected) item.selectedIconRes else item.iconRes),
                            contentDescription = null
                        )
                    },
                    label = { Text(text = stringResource(item.labelRes)) },
                    navigationSuiteType = navigationSuiteType,
                    modifier = Modifier.focusProperties {
                        val first = screen == TopLevelItems.keys.first()
                        val last = screen == TopLevelItems.keys.last()
                        val contentTarget = when {
                            activeContent -> activeFocus
                            snackbarAction -> snackbarFocus
                            else -> FocusRequester.Default
                        }
                        if (navigationBar) {
                            up = contentTarget
                            if (first) start = FocusRequester.Cancel
                            if (last) end = FocusRequester.Cancel
                        } else {
                            end = contentTarget
                            if (first) up = FocusRequester.Cancel
                            if (last) down = if (snackbarAction) snackbarFocus else FocusRequester.Cancel
                        }
                    }
                )
            }
        },
        modifier = Modifier.windowInsetsPadding(tvOverscan().only(WindowInsetsSides.Start)),
        navigationSuiteType = navigationSuiteType,
        navigationItemVerticalArrangement = Arrangement.Center
    ) {
        NavDisplay(
            backStack = entries,
            onBack = goBack,
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), rememberViewModelStoreNavEntryDecorator()),
            transitionSpec = {
                if (tabSwitch) FadeThroughNavigationTransitions.transform() else HorizontalSharedAxisNavigationTransitions.forwardTransform()
            },
            popTransitionSpec = {
                if (tabSwitch) FadeThroughNavigationTransitions.transform() else HorizontalSharedAxisNavigationTransitions.backwardTransform()
            },
            predictivePopTransitionSpec = { predictiveBackTransition() },
            entryProvider = entryProvider {
                entry<Screen.Home> {
                    val focusOnOpen = remember { !tabSwitch }
                    HomeScreen(
                        viewModel = viewModel,
                        thumbnails = container.thumbnails,
                        listState = homeListState,
                        barState = homeBarState,
                        focus = homeFocus,
                        focusOnOpen = focusOnOpen,
                        onOpen = open,
                        snackbarHost = {
                            if (current == Screen.Home) {
                                SnackbarHost(hostState = snackbarHostState, modifier = Modifier.focusRequester(snackbarFocus))
                            }
                        },
                        onFocusContent = { homeHasContent = it }
                    )
                }
                entry<Screen.Settings> {
                    SettingsScreen(
                        viewModel = viewModel,
                        themeMode = themeMode,
                        listState = settingsListState,
                        barState = settingsBarState,
                        focus = settingsFocus,
                        snackbarHost = {
                            if (current == Screen.Settings) {
                                SnackbarHost(hostState = snackbarHostState, modifier = Modifier.focusRequester(snackbarFocus))
                            }
                        }
                    )
                }
                entry<Screen.Folder> { key ->
                    val folder = viewModel { FolderViewModel(key.uri.toUri(), container.library, container.playback) }
                    val entryFocus = remember { FocusRequester() }
                    if (current == key) {
                        SideEffect { folderFocus = entryFocus }
                    }
                    DisposableEffect(entryFocus) {
                        onDispose { if (folderFocus === entryFocus) folderFocus = null }
                    }
                    FolderScreen(
                        title = key.title,
                        viewModel = folder,
                        thumbnails = container.thumbnails,
                        onOpen = open,
                        onBack = goBack,
                        focus = entryFocus,
                        snackbarFocus = snackbarFocus,
                        snackbarAction = snackbarAction,
                        snackbarHost = {
                            if (current == key) {
                                SnackbarHost(hostState = snackbarHostState, modifier = Modifier.focusRequester(snackbarFocus))
                            }
                        },
                        onFocusContent = { if (current == key) folderHasContent = it }
                    )
                }
            }
        )
    }
}

@Composable
internal fun ListScreen(
    title: String,
    focus: FocusRequester,
    onBack: (() -> Unit)?,
    listState: LazyListState,
    barState: TopAppBarState = rememberTopAppBarState(),
    hasContent: Boolean = true,
    snackbarFocus: FocusRequester? = null,
    snackbarAction: Boolean = false,
    snackbarHost: @Composable () -> Unit = {},
    content: @Composable (contentPadding: PaddingValues, nestedScroll: NestedScrollConnection, reveal: TopReveal) -> Unit
) {
    val windowInfo = currentWindowAdaptiveInfoV2()
    val margin = if (windowInfo.windowSizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)) {
        WideMargin
    } else {
        CompactMargin
    }
    val overscan = tvOverscan()
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior(scrollableState = listState, state = barState)
    val reveal = rememberTopReveal(listState, barState)
    val contentInsets = ScaffoldDefaults.contentWindowInsets.add(overscan.only(WindowInsetsSides.Bottom + WindowInsetsSides.End))
    var consumedInsets by remember { mutableStateOf(WindowInsets(0)) }
    var snackbarHeight by remember { mutableIntStateOf(0) }
    BoxWithConstraints(modifier = Modifier.onConsumedWindowInsetsChanged { consumedInsets = it }) {
        val layoutDirection = LocalLayoutDirection.current
        val insets = contentInsets.exclude(consumedInsets).asPaddingValues()
        val safeWidth = maxWidth - insets.calculateStartPadding(layoutDirection) - insets.calculateEndPadding(layoutDirection)
        val sideMargin = ((safeWidth - MaxListWidth) / 2).coerceAtLeast(margin)
        val backDown = when {
            hasContent -> focus
            snackbarAction && snackbarFocus != null -> snackbarFocus
            else -> FocusRequester.Default
        }
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(text = title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        if (onBack != null) {
                            BarAction(
                                icon = R.drawable.ic_arrow_back,
                                label = stringResource(R.string.back),
                                onClick = onBack,
                                modifier = Modifier.focusProperties { down = backDown }
                            )
                        }
                    },
                    windowInsets = TopAppBarDefaults.windowInsets.add(overscan.only(WindowInsetsSides.Top + WindowInsetsSides.End)),
                    contentPadding = PaddingValues(horizontal = sideMargin - CompactMargin),
                    scrollBehavior = scrollBehavior
                )
            },
            snackbarHost = {
                Box(modifier = Modifier.onSizeChanged { snackbarHeight = it.height }) {
                    snackbarHost()
                }
            },
            contentWindowInsets = contentInsets
        ) { padding ->
            val density = LocalDensity.current
            val contentPadding = PaddingValues(
                start = padding.calculateStartPadding(layoutDirection) + sideMargin,
                top = padding.calculateTopPadding(),
                end = padding.calculateEndPadding(layoutDirection) + sideMargin,
                bottom = padding.calculateBottomPadding() + margin + with(density) { snackbarHeight.toDp() }
            )
            val platformScroll = LocalBringIntoViewSpec.current
            val focusScroll = remember(platformScroll, density) { FocusScroll(platformScroll, density) }
            SideEffect { focusScroll.padding = contentPadding }

            CompositionLocalProvider(LocalBringIntoViewSpec provides focusScroll) {
                content(contentPadding, scrollBehavior.nestedScrollConnection, reveal)
            }
        }
    }
}

@Composable
internal fun isTelevision(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) }
}

@Composable
internal fun tvOverscan(): WindowInsets = if (isTelevision()) {
    WindowInsets(TvOverscanHorizontal, TvOverscanVertical, TvOverscanHorizontal, TvOverscanVertical)
} else {
    WindowInsets(0)
}

@Composable
internal fun rememberInitialFocus(ready: Boolean = true, focus: FocusRequester = remember { FocusRequester() }): FocusRequester {
    val inputModeManager = LocalInputModeManager.current
    LaunchedEffect(ready) {
        if (ready && inputModeManager.inputMode == InputMode.Keyboard) focus.requestFocus()
    }
    return focus
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ActionTooltip(
    label: String,
    position: TooltipAnchorPosition = TooltipAnchorPosition.Above,
    content: @Composable () -> Unit
) {
    if (isTelevision()) {
        content()
    } else {
        TooltipBox(
            positionProvider = TooltipDefaults.rememberTooltipPositionProvider(position),
            tooltip = { PlainTooltip { Text(text = label) } },
            state = rememberTooltipState(),
            content = content
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BarAction(
    @DrawableRes icon: Int,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    ActionTooltip(label = label) {
        IconButton(onClick = onClick, shapes = IconButtonDefaults.shapes(), modifier = modifier) {
            Icon(painter = painterResource(icon), contentDescription = label)
        }
    }
}

@Composable
internal fun EmptyState(@DrawableRes symbol: Int, title: String, contentPadding: PaddingValues, message: String? = null) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(contentPadding)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = maxHeight)
                .padding(horizontal = ContentMargin, vertical = EmptyPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SmallSpacing, Alignment.CenterVertically)
        ) {
            Icon(
                painter = painterResource(symbol),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(EmptyIconSize)
            )
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            if (message != null) {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
internal fun SectionHeader(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLargeEmphasized,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .padding(start = ContentMargin, top = HeaderSpacing, end = ContentMargin, bottom = SmallSpacing)
            .semantics { heading() }
    )
}

@Composable
internal fun <T> OptionDialog(
    title: String,
    options: List<T>,
    current: T,
    onDismiss: () -> Unit,
    onSelect: (T) -> Unit,
    label: @Composable (T) -> String,
    extraButton: (@Composable () -> Unit)? = null
) {
    val parentInput = LocalInputModeManager.current
    val focus = remember { FocusRequester() }
    val focusedIndex = options.indexOf(current).takeIf { it >= 0 } ?: 0
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            val dialogInput = LocalInputModeManager.current
            TextButton(
                onClick = onDismiss,
                shapes = ButtonDefaults.shapes(),
                modifier = if (options.isEmpty()) Modifier.focusRequester(focus) else Modifier
            ) {
                Text(text = stringResource(R.string.cancel))
            }
            LaunchedEffect(Unit) {
                if (parentInput.inputMode == InputMode.Keyboard || dialogInput.inputMode == InputMode.Keyboard) {
                    focus.requestFocus()
                }
            }
        },
        dismissButton = extraButton,
        title = { Text(text = title) },
        text = {
            val optionShape = MaterialTheme.shapes.large
            Column(modifier = Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
                options.forEachIndexed { index, option ->
                    val selected = option == current
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(if (index == focusedIndex) Modifier.focusRequester(focus) else Modifier)
                            .height(OptionHeight)
                            .clip(optionShape)
                            .selectable(
                                selected = selected,
                                interactionSource = null,
                                indication = ripple(focusRingShape = optionShape),
                                role = Role.RadioButton,
                                onClick = { onSelect(option) }
                            )
                            .padding(horizontal = SmallSpacing),
                        horizontalArrangement = Arrangement.spacedBy(ContentMargin),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Text(text = label(option), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        properties = dialogProperties()
    )
}

@Composable
internal fun dialogProperties() = DialogProperties(
    blurBehindRadius = DialogBlurRadius,
    scrimAlpha = if (LocalWindowInfo.current.isCrossWindowBlurEnabled) BLURRED_SCRIM_ALPHA else ScrimDefaults.color.alpha
)

@Composable
internal fun listItemColors() = MaterialTheme.colorScheme.surfaceContainer.let { container ->
    ListItemDefaults.segmentedColors(containerColor = container, disabledContainerColor = container)
}

@Composable
internal fun String.withCode(code: ErrorCode?): String = withCode(code, LocalResources.current)

private fun String.withCode(code: ErrorCode?, resources: Resources): String = code?.let {
    resources.getString(
        R.string.error_with_code,
        this,
        when (it) {
            is ErrorCode.Http -> resources.getString(R.string.error_code_http, it.status)
            is ErrorCode.Named -> it.name
        }
    )
} ?: this

private fun askForNotifications(context: Context, activity: Activity?): Boolean =
    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
        activity?.shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) == false

private fun predictiveBackTransition() =
    (fadeIn(tween(easing = PredictiveBackEnterFade)) + scaleIn(tween(easing = PredictiveBackEasing), PREDICTIVE_BACK_ENTER_SCALE))
        .togetherWith(fadeOut(tween(easing = PredictiveBackExitFade)) + scaleOut(tween(easing = PredictiveBackEasing), PREDICTIVE_BACK_EXIT_SCALE))

internal class TopReveal(scope: CoroutineScope, listState: LazyListState, barState: TopAppBarState) {
    val modifier = Modifier.onFocusEvent { state ->
        if (state.hasFocus) scope.reveal(listState, barState)
    }
}

@Composable
private fun rememberTopReveal(listState: LazyListState, barState: TopAppBarState): TopReveal {
    val scope = rememberCoroutineScope()
    return remember(listState, barState, scope) { TopReveal(scope, listState, barState) }
}

private fun CoroutineScope.reveal(listState: LazyListState, barState: TopAppBarState) {
    launch {
        listState.animateScrollToItem(0)
        barState.contentOffset = 0f
    }
}

private class FocusScroll(private val platform: BringIntoViewSpec, private val density: Density) : BringIntoViewSpec {
    var padding = PaddingValues()

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val top = with(density) { padding.calculateTopPadding().toPx() }
        val bottom = with(density) { padding.calculateBottomPadding().toPx() }
        return platform.calculateScrollDistance(offset - top, size, containerSize - top - bottom)
    }
}
