package cc.samlab.ticket.ui.monitor

import androidx.compose.runtime.Composable
import cc.samlab.ticket.ui.components.DateSelectionDialog
import java.time.LocalDate
import java.time.ZoneId

@Composable
internal fun MonitorDatePicker(date: String, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    val today = LocalDate.now(ZoneId.of("Asia/Shanghai"))
    val max = today.plusDays(14)
    DateSelectionDialog(
        initial = runCatching { LocalDate.parse(date) }.getOrDefault(today),
        range = today..max,
        onDismiss = onDismiss,
        onSelect = {
            onSelect(it.toString())
            onDismiss()
        },
    )
}
