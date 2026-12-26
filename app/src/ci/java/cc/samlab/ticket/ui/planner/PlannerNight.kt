package cc.samlab.ticket.ui.planner

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R

internal data class PlannerNight(val from: String, val to: String) {
    // 柳园、柳园南归乌鲁木齐局，但位于甘肃。
    private fun cutoff(code: String) =
        if (code.endsWith('R') && code != "DHR" && code != "LNR") "08:00" else "06:00"

    val departureEnd = cutoff(from)
    val arrivalEnd = cutoff(to)

    fun allows(departure: String, arrival: String) =
        departure >= departureEnd && arrival >= arrivalEnd
}

@Composable
internal fun NightQuestion(night: PlannerNight, selected: Boolean?, onSelect: (Boolean) -> Unit) {
    if (night.departureEnd == night.arrivalEnd) {
        Text("00:00–${night.departureEnd}", style = MaterialTheme.typography.titleLarge)
    } else {
        NightRange(stringResource(R.string.station_departure_time), night.departureEnd)
        NightRange(stringResource(R.string.station_arrival_time), night.arrivalEnd)
    }
    Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for (answer in listOf(true, false)) {
            val checked = selected == answer
            PlannerChoiceCard(
                stringResource(if (answer) R.string.trip_yes else R.string.trip_no),
                checked,
                Modifier.testTag("planner-night-$answer")
                    .selectable(checked, role = Role.RadioButton) { onSelect(answer) },
            )
        }
    }
}

@Composable
private fun NightRange(label: String, end: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f))
        Text("00:00–$end", style = MaterialTheme.typography.titleMedium)
    }
}
