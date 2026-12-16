package cc.samlab.ticket.ui.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.rememberAppText

@Composable
internal fun HistoryEditorContent(controller: NativeHistoryController, draft: HistoryDraft) {
    val textResources = rememberAppText()
    val enabled = !controller.ui.busy
    BoxWithConstraints(Modifier.fillMaxSize().testTag("history-editor")) {
        val wide = maxWidth >= 720.dp
        // WebViewLayout already insets the native host above the IME.
        // Applying imePadding here would subtract the keyboard height a second time.
        Column(
            Modifier.fillMaxSize().testTag("history-editor-scroll")
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (wide) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) { JourneyFields(draft, controller.stations, enabled) }
                Column(Modifier.weight(1f)) {
                    TicketFields(draft, controller.seats, controller.airDisabledSeats, enabled)
                }
            } else {
                JourneyFields(draft, controller.stations, enabled)
                TicketFields(draft, controller.seats, controller.airDisabledSeats, enabled)
            }
            OtherTicketFields(draft, controller.themes, enabled)
            Row(
                Modifier.fillMaxWidth().padding(bottom = 24.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = { controller.ui.closeDetail() }, enabled = enabled) {
                    Text(textResources(R.string.action_cancel))
                }
                Spacer(Modifier.width(12.dp))
                Button(
                    onClick = controller::submit, enabled = enabled,
                    modifier = Modifier.testTag("history-save"),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 16.dp),
                ) { Text(if (enabled) textResources(R.string.history_save) else textResources(R.string.status_saving)) }
            }
        }
    }
}
