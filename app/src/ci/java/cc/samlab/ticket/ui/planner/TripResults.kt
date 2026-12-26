package cc.samlab.ticket.ui.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.monitor.TicketSeats
import cc.samlab.ticket.ui.ExpressiveEmptyState
import cc.samlab.ticket.ui.monitor.MonitorTicketCard
import org.json.JSONArray

@Composable
internal fun TripResults(state: TripPlannerState, visible: Boolean, previous: () -> Unit) {
    val columns = remember(LocalConfiguration.current) {
        JSONArray(TicketSeats.columns.map { (key, label) -> listOf(key, label) })
    }
    val rows = state.results
    LazyVerticalGrid(
        columns = GridCells.Adaptive(320.dp),
        modifier = Modifier.fillMaxSize().testTag("planner-results"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 28.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(8.dp)) {
                    Text(state.date, style = MaterialTheme.typography.titleMedium)
                    Text(stringResource(R.string.train_list_total, rows.size))
                }
                OutlinedButton(onClick = previous) { Text(stringResource(R.string.quiz_previous)) }
            }
        }
        if (rows.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
            ExpressiveEmptyState(
                message = stringResource(R.string.monitor_results_empty),
                visible = visible,
                modifier = Modifier.fillMaxWidth().testTag("planner-empty"),
            )
        }
        items(rows, key = { it.getString("id") }) { row ->
            MonitorTicketCard(row, columns)
        }
    }
}
