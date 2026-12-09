package cc.samlab.ticket.ui.trainlist

import androidx.compose.runtime.Composable
import cc.samlab.ticket.ui.components.DateSelectionDialog
import java.time.LocalDate

@Composable
internal fun TrainListDatePicker(date: String, onDismiss: () -> Unit, onSelect: (String) -> Unit) {
    DateSelectionDialog(
        initial = LocalDate.parse(date),
        onDismiss = onDismiss,
        onSelect = {
            onSelect(it.toString())
            onDismiss()
        },
    )
}
