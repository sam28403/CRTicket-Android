package cc.samlab.ticket.ui.navigation

import android.os.SystemClock
import android.view.MotionEvent
import android.view.VelocityTracker
import androidx.activity.BackEventCompat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.unit.IntSize
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.compose.ComposeNavigator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** Owns the clock: a committed gesture always gets a fresh system-length release phase. */
internal class ExpressiveNavigationMotion(
    private val nav: NavHostController,
    private val navigator: ComposeNavigator,
    private val scope: CoroutineScope,
) {
    var scene by mutableStateOf<NavigationScene?>(null)
        private set
    var shown by mutableStateOf<NavBackStackEntry?>(null)
        private set
    var size = IntSize(1, 1)
    var density = 1f
    var scrim = 0.8f
    private var normalJob: Job? = null
    private var gesture: BackGesture? = null
    private var settleJob: Job? = null
    private var finishSettle: (() -> Unit)? = null
    private val pendingCompletions = mutableSetOf<NavBackStackEntry>()

    private fun completeTransitions(vararg entries: NavBackStackEntry) {
        pendingCompletions.addAll(entries)
        val drawing = scene?.let { setOf(it.outgoing.id, it.incoming.id) }.orEmpty()
        pendingCompletions.filter { it.id !in drawing }.forEach { entry ->
            navigator.onTransitionComplete(entry)
            pendingCompletions.remove(entry)
        }
    }

    fun pendingScene(
        stack: List<NavBackStackEntry>,
        system: SystemRouteAnimations,
    ): NavigationScene? {
        val source = shown ?: return null
        val destination = stack.lastOrNull() ?: return null
        if (source.id == destination.id) return null
        val back = stack.none { it.id == source.id }
        val transition = RouteTransition(
            enter = if (back) system.closeEnter else system.openEnter,
            exit = if (back) system.closeExit else system.openExit,
        )
        return NavigationScene(
            source, destination, transition.closing, transition.entering, back,
            transition = transition,
        )
    }

    suspend fun navigate(stack: List<NavBackStackEntry>, system: SystemRouteAnimations) {
        val destination = stack.lastOrNull() ?: return
        if (settleJob != null && scene?.outgoing?.id != destination.id) {
            finishBackAnimation()
        }
        val active = gesture
        if (active != null && active.outgoing.id != destination.id) {
            disposeGesture()
            if (active.lastEvent != null) {
                scene = null
                pendingCompletions.addAll(listOf(active.outgoing, active.incoming))
            }
        }
        val source = shown
        val next = pendingScene(stack, system)
        shown = destination
        if (source == null || source.id == destination.id) {
            completeTransitions(destination)
            return
        }
        normalJob = currentCoroutineContext()[Job]
        val transition = requireNotNull(next?.transition)
        val duration = transition.duration
        scene = next
        try {
            // Lay out the incoming page at its initial pose before starting its clock.
            withFrameNanos { }
            Animatable(0f).animateTo(duration.toFloat(), tween(duration, easing = LinearEasing)) {
                transition.timeMillis = value
            }
            scene = null
        } finally {
            pendingCompletions.addAll(listOf(source, destination))
            // An interrupted push can become the outgoing page of the next pop.
            // Retain its owners until that replacement animation has stopped drawing it.
            if (currentCoroutineContext().isActive) completeTransitions()
            normalJob = null
        }
    }

    private class BackGesture(
        val outgoing: NavBackStackEntry,
        val incoming: NavBackStackEntry,
    ) {
        val velocityTracker: VelocityTracker = VelocityTracker.obtain()
        var firstY = 0f
        var downTime = 0L
        var lastEvent: BackEventCompat? = null
    }

    private fun previousBackEntry(largeScreen: Boolean): NavBackStackEntry? =
        nav.previousBackStackEntry?.takeIf {
            WideNavigationPolicy.canPop(
                largeScreen, ExpressiveRoutes.location(it),
                nav.currentBackStackEntry?.let(ExpressiveRoutes::location),
            )
        }

    fun startBack(largeScreen: Boolean) {
        // A new gesture selects its entries after any confirmed back has popped.
        finishBackAnimation()
        val outgoing = nav.currentBackStackEntry ?: return
        val incoming = previousBackEntry(largeScreen) ?: return
        gesture = BackGesture(outgoing, incoming)
    }

    fun progressBack(event: BackEventCompat) {
        val active = gesture ?: return
        val eventTime = event.frameTimeMillis.takeIf { it > 0 } ?: SystemClock.uptimeMillis()
        if (active.lastEvent == null) {
            normalJob?.cancel()
            shown = active.outgoing
            active.firstY = event.touchY
            active.downTime = eventTime
            navigator.prepareForTransition(active.outgoing)
            navigator.prepareForTransition(active.incoming)
        }
        // Shell measures interpolated progress using event timestamps, not dispatch latency.
        val movement = MotionEvent.obtain(
            active.downTime, eventTime,
            MotionEvent.ACTION_MOVE, ExpressiveRouteMotion.gestureProgress(event.progress) * 100f,
            0f, 0,
        )
        active.velocityTracker.addMovement(movement)
        movement.recycle()
        active.lastEvent = event
        val (closing, entering) = ExpressiveRouteMotion.preview(
            event.progress, event.swipeEdge, event.touchY - active.firstY,
            size.width.toFloat(), size.height.toFloat(), density, scrim,
        )
        scene = NavigationScene(
            active.outgoing, active.incoming, closing, entering, back = true, predictive = true,
        )
    }

    fun commitBack(largeScreen: Boolean) {
        finishBackAnimation()
        val active = gesture
        val event = active?.lastEvent
        val preview = scene?.takeIf { it.predictive }
        if (active == null || event == null || preview == null) {
            disposeGesture()
            val outgoing = nav.currentBackStackEntry
            if (outgoing != null && previousBackEntry(largeScreen) != null && nav.popBackStack()) {
                // Two synchronous button presses can skip composing the intermediate entry.
                if (outgoing.id == shown?.id || outgoing.id == scene?.outgoing?.id ||
                    outgoing.id == scene?.incoming?.id
                ) {
                    pendingCompletions.add(outgoing)
                } else {
                    navigator.onTransitionComplete(outgoing)
                }
            }
            return
        }

        active.velocityTracker.computeCurrentVelocity(1_000)
        val velocity = active.velocityTracker.xVelocity / 100f
        disposeGesture()
        animateBack(active, commit = true) {
            Animatable(0f).animateTo(
                ExpressiveRouteMotion.CommitDuration.toFloat(),
                tween(ExpressiveRouteMotion.CommitDuration, easing = LinearEasing),
            ) {
                val (closing, entering) = ExpressiveRouteMotion.commit(
                    value, preview.closing, preview.entering, density, velocity,
                    event.progress, size.width.toFloat(), size.height.toFloat(),
                )
                scene = preview.copy(closing = closing, entering = entering)
            }
        }
    }

    fun cancelBack() {
        val active = gesture ?: return
        val event = active.lastEvent
        val preview = scene?.takeIf { it.predictive }
        disposeGesture()
        if (event == null || preview == null) return
        animateBack(active, commit = false) {
            // Same critically damped spring as framework BackProgressAnimator.
            Animatable(event.progress).animateTo(
                0f, spring(dampingRatio = 1f, stiffness = 1_500f, visibilityThreshold = 0.0001f),
            ) {
                val (closing, entering) = ExpressiveRouteMotion.preview(
                    value, event.swipeEdge, event.touchY - active.firstY,
                    size.width.toFloat(), size.height.toFloat(), density, scrim,
                )
                scene = preview.copy(closing = closing, entering = entering)
            }
        }
    }

    private fun animateBack(active: BackGesture, commit: Boolean, animation: suspend () -> Unit) {
        finishSettle = {
            scene = null
            if (commit && nav.currentBackStackEntry?.id == active.outgoing.id &&
                nav.previousBackStackEntry?.id == active.incoming.id
            ) {
                shown = active.incoming
                nav.popBackStack()
            }
            completeTransitions(active.outgoing, active.incoming)
        }
        settleJob = scope.launch {
            animation()
            settleJob = null
            finishBackAnimation()
        }
    }

    private fun finishBackAnimation() {
        settleJob?.cancel()
        settleJob = null
        val finish = finishSettle
        finishSettle = null
        finish?.invoke()
    }

    private fun disposeGesture() {
        gesture?.velocityTracker?.recycle()
        gesture = null
    }

    fun disposeBack() {
        disposeGesture()
        settleJob?.cancel()
        settleJob = null
        finishSettle = null
    }
}
