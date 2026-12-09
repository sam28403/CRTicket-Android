package cc.samlab.ticket.ui.history

import androidx.compose.runtime.Composable
import cc.samlab.ticket.ui.components.DateSelectionDialog
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun HistoryDatePicker(
    date: String,
    onDismiss: () -> Unit,
    onSelect: (String) -> Unit,
) {
    val initial = historyEditorDate(date) ?: LocalDate.now()
    DateSelectionDialog(
        initial = initial,
        onDismiss = onDismiss,
        onSelect = { selected ->
            // Keep the ticket format expected by validation, persistence and export.
            onSelect(selected.format(DateTimeFormatter.ofPattern("yyyy年MM月dd日")))
        },
    )
}
