package cc.samlab.ticket.ui.history

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ScrollFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.rememberAppText
import cc.samlab.ticket.ui.components.PickerWheel
import cc.samlab.ticket.ui.components.PickerWheelState
import java.text.NumberFormat

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun HistoryTimeWheels(hours: PickerWheelState, minutes: PickerWheelState) {
    val text = rememberAppText()
    val locale = LocalConfiguration.current.locales[0]
    val hourDescriptions = remember(locale, text) {
        val numbers = NumberFormat.getIntegerInstance(locale)
        List(24) { text(R.string.duration_compact_hours, numbers.format(it)) }
    }
    val minuteDescriptions = remember(locale, text) {
        val numbers = NumberFormat.getIntegerInstance(locale)
        List(60) { text(R.string.duration_compact_minutes, numbers.format(it)) }
    }
    val colors = ScrollFieldDefaults.colors()
    val selectedLineHeight = MaterialTheme.typography.displayLargeEmphasized.lineHeight
    val itemHeight = with(LocalDensity.current) {
        maxOf(ScrollFieldDefaults.ScrollFieldHeight / 3, selectedLineHeight.toDp() + 4.dp)
    }
    val wheelHeight = itemHeight * 3
    val wheelSize = Modifier.size(width = 100.dp, height = wheelHeight)
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(Modifier.testTag("history-time-scroll").semantics { isTraversalGroup = true }) {
            PickerWheel(
                state = hours,
                description = text(R.string.duration_compact_hours, "").trim(),
                modifier = wheelSize,
                colors = colors,
                itemHeight = itemHeight,
                optionDescription = { hourDescriptions[it] },
            )
            Box(
                modifier = Modifier.size(width = 24.dp, height = wheelHeight).clearAndSetSemantics {},
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = ":",
                    color = MaterialTheme.colorScheme.onSurface,
                    style = MaterialTheme.typography.displayLarge.copy(
                        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
                    ),
                )
            }
            PickerWheel(
                state = minutes,
                description = text(R.string.duration_compact_minutes, "").trim(),
                modifier = wheelSize,
                colors = colors,
                itemHeight = itemHeight,
                optionDescription = { minuteDescriptions[it] },
            )
        }
    }
}
