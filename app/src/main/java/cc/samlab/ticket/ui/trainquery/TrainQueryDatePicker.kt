package cc.samlab.ticket.ui.trainquery

import androidx.compose.runtime.Composable
import cc.samlab.ticket.ui.components.DateSelectionDialog
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun TrainQueryDatePicker(
    date: String,
    offline: Boolean,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val today = LocalDate.now(ZoneId.of("Asia/Shanghai"))
    val min = today.minusDays(2)
    val max = today.plusDays(14)
    val entered = runCatching { LocalDate.parse(date) }.getOrDefault(today)
    DateSelectionDialog(
        initial = entered,
        range = if (offline) null else min..max,
        defaultYears = if (offline) 1..9999 else min.year..max.year,
        onDismiss = onDismiss,
        onSelect = {
            onSelect(it.toString())
            onDismiss()
        },
    )
}
