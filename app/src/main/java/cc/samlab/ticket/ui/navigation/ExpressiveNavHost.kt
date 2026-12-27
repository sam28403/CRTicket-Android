package cc.samlab.ticket.ui.navigation

import android.annotation.SuppressLint
import androidx.activity.BackEventCompat
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigation.NavType
import androidx.navigation.createGraph
import androidx.navigation.navArgument
import androidx.navigation.compose.ComposeNavigator
import androidx.navigation.compose.LocalOwnersProvider
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController

private fun keepsParent(parent: String, child: String): Boolean =
    when (ExpressiveRoutes.path(child)) {
        "/railfan/quiz/report" -> ExpressiveRoutes.path(parent) == "/railfan/quiz"
        "/settings/map" -> ExpressiveRoutes.path(parent) in
            setOf("/station", "/railfan/speedometer/track")
        else -> false
    }

/** Uses Navigation's stack and saved-state owners, with separate gesture and release clocks. */
@Composable
internal fun ExpressiveNavHost(
    navigator: ExpressiveNavigator,
    largeScreen: Boolean,
    onDestination: (String, Boolean, Boolean) -> Unit,
    content: @Composable (String, Boolean) -> Unit,
) {
    val nav = rememberNavController()
    val lifecycle = LocalLifecycleOwner.current
    val viewModels = checkNotNull(LocalViewModelStoreOwner.current)
    nav.setViewModelStore(viewModels.viewModelStore)
    val graph = remember(nav) {
        nav.createGraph(startDestination = "/home?location={location}") {
            (ExpressiveRoutes.pages + "/web").forEach { page ->
                composable(
                    route = "$page?location={location}",
                    arguments = listOf(navArgument("location") {
                        type = NavType.StringType
                        defaultValue = page
                    }),
                ) { }
            }
        }
    }
    nav.graph = graph
    val composeNavigator = remember(nav) {
        nav.navigatorProvider.getNavigator<ComposeNavigator>("composable")
    }
    val stack by composeNavigator.backStack.collectAsState()
    val current = stack.lastOrNull()
    val motionScope = rememberCoroutineScope()
    val motion = remember(nav) { ExpressiveNavigationMotion(nav, composeNavigator, motionScope) }
    val savedState = rememberSaveableStateHolder()
    val callback by rememberUpdatedState(onDestination)
    val latestContent by rememberUpdatedState(content)
    val context = LocalContext.current
    val density = LocalDensity.current
    var size by remember { mutableStateOf(IntSize(1, 1)) }
    val system = remember(context, density, size) {
        SystemRouteAnimations(context, size.width, size.height)
    }
    val scrim = if (androidx.compose.foundation.isSystemInDarkTheme()) 0.8f else 0.2f
    SideEffect {
        navigator.largeScreen = largeScreen
        motion.size = size
        motion.density = density.density
        motion.scrim = scrim
    }
    DisposableEffect(nav, lifecycle) {
        nav.setLifecycleOwner(lifecycle)
        onDispose { }
    }
    DisposableEffect(nav, navigator) {
        navigator.largeScreen = largeScreen
        navigator.attach(nav) { location, popped, mirror -> callback(location, popped, mirror) }
        onDispose { navigator.detach() }
    }
    LaunchedEffect(current?.id) { motion.navigate(stack, system) }
    val canPop = WideNavigationPolicy.canPop(
        largeScreen,
        stack.getOrNull(stack.lastIndex - 1)?.let(ExpressiveRoutes::location),
        current?.let(ExpressiveRoutes::location),
    )
    val dispatcher = checkNotNull(LocalOnBackPressedDispatcherOwner.current).onBackPressedDispatcher
    val isLargeScreen by rememberUpdatedState(largeScreen)
    val backCallback = remember(motion) {
        object : OnBackPressedCallback(false) {
            override fun handleOnBackStarted(backEvent: BackEventCompat) = motion.startBack(isLargeScreen)
            override fun handleOnBackProgressed(backEvent: BackEventCompat) = motion.progressBack(backEvent)
            override fun handleOnBackCancelled() = motion.cancelBack()
            override fun handleOnBackPressed() = motion.commitBack(isLargeScreen)
        }
    }
    SideEffect { backCallback.isEnabled = canPop }
    DisposableEffect(dispatcher, lifecycle, backCallback) {
        dispatcher.addCallback(lifecycle, backCallback)
        onDispose {
            backCallback.remove()
            motion.disposeBack()
        }
    }
    Box(
        Modifier.fillMaxSize().clipToBounds()
            .testTag("expressive-navigation")
            .onSizeChanged { size = it },
    ) {
        // Keep the old page composed and put the new page at its animation origin
        // in this composition, before LaunchedEffect starts the transition clock.
        val scene = motion.scene ?: motion.pendingScene(stack, system)
        // Keep the session or WebView mounted only while its child covers it.
        val parent = stack.getOrNull(stack.lastIndex - 1)
        val covered = if (scene == null && current != null && parent != null &&
            keepsParent(ExpressiveRoutes.location(parent), ExpressiveRoutes.location(current))
        ) parent else null
        val entries = if (scene == null) {
            listOfNotNull(covered, current).map { it to (it == current) }
        } else if (scene.back) {
            listOf(scene.incoming to true, scene.outgoing to false)
        } else {
            listOf(scene.outgoing to false, scene.incoming to true)
        }
        entries.forEach { (entry, incoming) ->
            key(entry.id) {
                val location = ExpressiveRoutes.location(entry)
                val visibility = if (entry == covered) {
                    Modifier.clearAndSetSemantics { }.layout { measurable, constraints ->
                        val child = measurable.measure(constraints)
                        layout(child.width, child.height) { }
                    }
                } else Modifier
                Box(
                    visibility.fillMaxSize().graphicsLayer {
                        val frame = scene?.frame(incoming) ?: RouteFrame()
                        transformOrigin = TransformOrigin(0f, 0f)
                        translationX = frame.x
                        translationY = frame.y
                        scaleX = frame.scale
                        scaleY = frame.scale
                        alpha = frame.alpha
                        shape = RoundedCornerShape(28.dp)
                        clip = scene?.predictive == true
                    }.testTag("navigation-page:$location").drawWithContent {
                        drawContent()
                        val frame = scene?.frame(incoming) ?: RouteFrame()
                        if (frame.dim > 0f) drawRect(Color.Black.copy(alpha = frame.dim))
                    },
                ) {
                    val lifecycle = entry.lifecycle
                    val state by lifecycle.currentStateAsState()
                    // An interrupted transition can outlive its back stack entry.
                    // Read the current state as well, in case collection is a frame behind.
                    @SuppressLint("LifecycleCurrentStateInComposition")
                    val currentState = lifecycle.currentState
                    if (state.isAtLeast(Lifecycle.State.CREATED) &&
                        currentState.isAtLeast(Lifecycle.State.CREATED)
                    ) {
                        entry.LocalOwnersProvider(savedState) {
                            latestContent(location, current?.id == entry.id)
                        }
                    }
                }
            }
        }
    }
}
