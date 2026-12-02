package cc.samlab.ticket.ui.components

import androidx.compose.foundation.lazy.layout.LazyLayoutCacheWindow

internal val timetableScrollCacheWindow = LazyLayoutCacheWindow(
    aheadFraction = 0.25f,
    behindFraction = 0.25f,
    isNonScrollCachingEnabled = false,
)
