package cc.samlab.ticket.ui.history

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.rememberAppText

@Composable
internal fun JourneyFields(draft: HistoryDraft, stations: List<HistoryStation>, enabled: Boolean) {
    val textResources = rememberAppText()
    EditorSection(textResources(R.string.ticket_section_journey)) {
        HistoryTextField(
            draft,
            "trainNo",
            textResources(R.string.ticket_train),
            textResources(R.string.ticket_train_hint),
            enabled = enabled,
        )
        HistoryStationField(draft, "from", textResources(R.string.ticket_from), stations, enabled)
        HistoryStationField(draft, "to", textResources(R.string.ticket_to), stations, enabled)
        HistoryDateTimeFields(draft, enabled)
        HistoryTextField(draft, "distance", textResources(R.string.ticket_distance), numeric = true, enabled = enabled)
    }
}

@Composable
internal fun TicketFields(
    draft: HistoryDraft,
    seats: List<HistoryChoice>,
    airDisabledSeats: Set<String>,
    enabled: Boolean,
) {
    val textResources = rememberAppText()
    EditorSection(textResources(R.string.ticket_section_details)) {
        HistoryTextField(
            draft,
            "number",
            textResources(R.string.ticket_number),
            textResources(R.string.ticket_number_hint),
            enabled = enabled,
        )
        HistoryTextField(draft, "price", textResources(R.string.ticket_price), numeric = true, enabled = enabled)
        HistoryChoiceField(draft, "seatType", textResources(R.string.ticket_seat_type), seats, enabled) { selected ->
            draft.fields["seatType"] = selected
            if (selected in airDisabledSeats) draft.conditioner = false
        }
        HistoryTextField(
            draft,
            "seatNo",
            textResources(R.string.ticket_seat_number),
            textResources(R.string.ticket_seat_number_hint),
            enabled = enabled,
        )
        HistorySwitch(textResources(R.string.ticket_use_credit), draft.credit, enabled, draft::changeCredit)
        HistorySwitch(
            textResources(R.string.ticket_air_conditioning), draft.conditioner,
            enabled && draft.value("seatType") !in airDisabledSeats,
        ) { draft.conditioner = it }
    }
}

@Composable
internal fun OtherTicketFields(
    draft: HistoryDraft,
    themes: List<HistoryChoice>,
    enabled: Boolean,
) {
    val textResources = rememberAppText()
    EditorSection(textResources(R.string.ticket_section_other)) {
        HistoryTextField(
            draft,
            "sellPlace",
            textResources(R.string.ticket_sell_place),
            textResources(R.string.ticket_sell_place_hint),
            enabled = enabled,
        )
        HistoryTextField(
            draft,
            "gate",
            textResources(R.string.ticket_gate),
            textResources(R.string.ticket_gate_hint),
            enabled = enabled,
        )
        HistoryChoiceField(draft, "theme", textResources(R.string.ticket_theme), themes, enabled)
        HistoryTextField(
            draft,
            "message",
            textResources(R.string.ticket_message),
            multiline = true,
            enabled = enabled,
        )
    }
}

@Composable
internal fun EditorSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}
