package cc.samlab.ticket.ui.monitor

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.rememberAppText
import cc.samlab.ticket.ui.components.TrainAirInfoButton
import cc.samlab.ticket.ui.home.projectTitleFont
import cc.samlab.ticket.monitor.TicketSeats
import org.json.JSONArray
import org.json.JSONObject

@Composable
internal fun MonitorTicketCard(row: JSONObject, columns: JSONArray?) {
    val textResources = rememberAppText()
    val colors = MaterialTheme.colorScheme
    val seats = row.optJSONObject("seats") ?: JSONObject()
    val palette = monitorCardColors(seats, colors)
    val berthFares = row.optJSONObject("berthFares")
    val fares = row.optJSONObject("fares")
    var expandedSeats by rememberSaveable(row.optString("id")) {
        mutableStateOf(arrayListOf<String>())
    }
    val overrides = row.optJSONObject("seatLabelCodes")
    val namedOther = TicketSeats.otherLabels.filterKeys { TicketSeats.known(seats.optString(it.toString())) }
    val known = (0 until (columns?.length() ?: 0)).flatMap { index ->
        val column = columns!!.getJSONArray(index)
        val key = column.getString(0)
        if (key == "other" && namedOther.isNotEmpty()) {
            namedOther.map { (code, label) -> code.toString() to textResources(label) }
        } else if (TicketSeats.known(seats.optString(key))) {
            val label = TicketSeats.labelOverrides[overrides?.optString(key)]
            listOf(key to (label?.let { textResources(it) } ?: column.getString(1)))
        } else {
            emptyList()
        }
    }
    Surface(
        shape = RoundedCornerShape(28.dp),
        color = palette.container,
        contentColor = palette.content,
        modifier = Modifier.fillMaxWidth().testTag("monitor-ticket-${row.optString("train")}"),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val train = row.optString("train")
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        train,
                        Modifier.weight(1f, fill = false),
                        style = MaterialTheme.typography.headlineMedium,
                        fontFamily = projectTitleFont,
                        color = colors.primary,
                    )
                    if (row.optBoolean("noAirConditioning")) {
                        TrainAirInfoButton(train, row.optString("startTrainDate"))
                    }
                }
                Text(row.optString("duration"), style = MaterialTheme.typography.labelLarge)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(row.optString("departure"), style = MaterialTheme.typography.titleLarge)
                    Text(row.optString("from"))
                }
                Text("→", Modifier.padding(top = 12.dp), color = palette.accent)
                Column(horizontalAlignment = Alignment.End) {
                    Text(row.optString("arrival"), style = MaterialTheme.typography.titleLarge)
                    Text(row.optString("to"))
                }
            }
            HorizontalDivider(color = palette.divider)
            if (known.isEmpty()) {
                Text(textResources(R.string.monitor_seats_empty), color = palette.muted)
            } else {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    maxItemsInEachRow = 2,
                ) {
                    known.forEach { (key, label) ->
                        val berths = berthFares?.optJSONArray(key)
                        val prices = fares?.optJSONArray(key)
                        val expanded = key in expandedSeats
                        val quoteCount = (berths?.length() ?: 0).takeIf { it > 0 } ?: (prices?.length() ?: 0)
                        MonitorSeatFare(
                            key, label, seats.optString(key), palette, berths, prices, expanded,
                            onToggle = {
                                expandedSeats = ArrayList(
                                    if (expanded) expandedSeats - key else expandedSeats + key,
                                )
                            },
                            modifier = if (expanded && quoteCount > 1) Modifier.fillMaxWidth() else Modifier.weight(1f),
                        )
                    }
                }
            }
            val status = row.optString("status").replace("预订", "").trim()
            if (!row.optBoolean("canBuy") && status.isNotEmpty()) Text(status, color = colors.error)
        }
    }
}
