package cc.samlab.ticket.ui.trainlist

import android.view.MotionEvent
import android.view.ViewGroup
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.channels.Channel
import me.zhanghai.android.fastscroll.FastScroller
import me.zhanghai.android.fastscroll.Predicate

internal data class TrainScrollLayout(
    val itemCount: Int,
    val firstIndex: Int,
    val firstOffset: Int,
    val lineSize: Int,
    val spacing: Int,
    val viewport: Int,
    val padding: Int,
    val canScrollForward: Boolean,
) {
    val stride get() = (lineSize + spacing).coerceAtLeast(1)
}

/** Connect AndroidFastScroll to lazy Compose content without measuring offscreen rows. */
internal class TrainListScrollAdapter(private val host: ViewGroup) : FastScroller.ViewHelper {
    private var layout: TrainScrollLayout? = null
    var touch: Predicate<MotionEvent>? = null
    var bounds = Rect.Zero
    val requests = Channel<Pair<Int, Int>>(Channel.CONFLATED)
    private var scrollChanged: Runnable? = null

    override fun addOnPreDrawListener(listener: Runnable) {
        host.viewTreeObserver.addOnPreDrawListener { listener.run(); true }
    }

    override fun addOnScrollChangedListener(listener: Runnable) { scrollChanged = listener }

    override fun addOnTouchEventListener(listener: Predicate<MotionEvent>) { touch = listener }

    private fun maximumOffset(info: TrainScrollLayout): Int =
        (info.itemCount.toLong() * info.stride - info.spacing + info.padding - info.viewport)
            .coerceIn(0L, Int.MAX_VALUE.toLong() - host.height).toInt()

    override fun getScrollRange(): Int = host.height + (layout?.let(::maximumOffset) ?: 0)

    override fun getScrollOffset(): Int {
        val info = layout ?: return 0
        val maximum = maximumOffset(info)
        if (!info.canScrollForward) return maximum
        return (info.firstIndex.toLong() * info.stride + info.firstOffset)
            .coerceIn(0L, maximum.toLong()).toInt()
    }

    override fun scrollTo(offset: Int) {
        val info = layout ?: return
        if (info.itemCount == 0) return
        val maximum = maximumOffset(info)
        val target = offset.coerceIn(0, maximum)
        if (target == maximum) {
            requests.trySend((info.itemCount - 1) to 0)
        } else {
            val line = (target / info.stride).coerceAtMost(info.itemCount - 1)
            requests.trySend(line to (target % info.stride))
        }
    }

    fun updateLayout(value: TrainScrollLayout?) {
        if (layout == value) return
        layout = value
        scrollChanged?.run()
        host.invalidate()
    }
}

@Composable
internal fun BindTrainListScroll(adapter: TrainListScrollAdapter, list: LazyListState) {
    LaunchedEffect(adapter, list) {
        for ((index, offset) in adapter.requests) {
            val count = list.scrollLayout()?.itemCount ?: 0
            if (count > 0) list.scrollToItem(index.coerceIn(0, count - 1), offset)
        }
    }
    LaunchedEffect(adapter, list) {
        snapshotFlow { list.scrollLayout() }.collect(adapter::updateLayout)
    }
}

private fun LazyListState.scrollLayout(): TrainScrollLayout? {
    val info = layoutInfo
    val first = info.visibleItemsInfo.firstOrNull() ?: return null
    return TrainScrollLayout(
        itemCount = info.totalItemsCount,
        firstIndex = firstVisibleItemIndex,
        firstOffset = firstVisibleItemScrollOffset,
        lineSize = first.size,
        spacing = info.mainAxisItemSpacing,
        viewport = info.viewportEndOffset - info.viewportStartOffset,
        padding = info.afterContentPadding,
        canScrollForward = canScrollForward,
    )
}
