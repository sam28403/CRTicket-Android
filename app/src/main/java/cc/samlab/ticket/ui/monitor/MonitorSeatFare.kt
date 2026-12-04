package cc.samlab.ticket.ui.monitor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.rememberAppText
import cc.samlab.ticket.monitor.TicketSeats
import java.text.NumberFormat
import java.util.Currency
import org.json.JSONArray

@Composable
internal fun MonitorSeatFare(
    seat: String,
    label: String,
    value: String,
    palette: MonitorCardColors,
    berths: JSONArray?,
    fares: JSONArray?,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val textResources = rememberAppText()
    val valueStyle = MaterialTheme.typography.titleMedium.copy(
        color = if (TicketSeats.available(value)) palette.accent else palette.muted,
    )
    val hasFares = (berths?.length() ?: 0) > 0 || (fares?.length() ?: 0) > 0
    val showingFare = hasFares && expanded
    val interaction = if (hasFares) {
        Modifier.clickable(
            role = Role.Button,
            onClickLabel = textResources(
                if (showingFare) R.string.monitor_show_count else R.string.monitor_show_fare,
            ),
            onClick = onToggle,
        )
    } else {
        Modifier
    }
    FlowRow(
        modifier.then(interaction).heightIn(min = 30.dp).testTag("monitor-seat-$seat"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelMedium)
        if (showingFare) {
            val locale = LocalConfiguration.current.locales[0]
            val formatter = remember(locale) {
                NumberFormat.getCurrencyInstance(locale).apply {
                    currency = Currency.getInstance("CNY")
                    minimumFractionDigits = 0
                    maximumFractionDigits = 1
                }
            }
            if (berths != null && berths.length() > 0) {
                for (index in 0 until berths.length()) {
                    val berth = berths.getJSONObject(index)
                    val position = when (berth.getInt("level")) {
                        3 -> R.string.monitor_berth_upper
                        2 -> R.string.monitor_berth_middle
                        else -> R.string.monitor_berth_lower
                    }
                    Text(
                        "${textResources(position)} ${formatter.format(berth.getDouble("price"))}",
                        Modifier.alignByBaseline(),
                        style = valueStyle,
                    )
                }
            } else if (fares != null) {
                for (index in 0 until fares.length()) {
                    Text(
                        formatter.format(fares.getDouble(index)),
                        Modifier.alignByBaseline(),
                        style = valueStyle,
                    )
                }
            }
        } else {
            val count = value.toIntOrNull()
            Text(
                when {
                    value in listOf("有", ">20") -> textResources(R.string.monitor_tickets_many)
                    value == "无" -> textResources(R.string.monitor_tickets_zero)
                    count != null -> textResources(R.string.monitor_tickets_count, count)
                    else -> value
                },
                Modifier.alignByBaseline(),
                style = valueStyle,
            )
        }
    }
}
