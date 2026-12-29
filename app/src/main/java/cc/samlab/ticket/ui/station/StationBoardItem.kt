package cc.samlab.ticket.ui.station

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.rememberAppText
import cc.samlab.ticket.ui.components.NoAirConditioningIcon
import cc.samlab.ticket.ui.home.projectTitleFont

@Composable
internal fun StationBoardItem(
    row: StationBoardRow,
    tab: StationTab,
    highlight: StationHighlight,
    dark: Boolean,
    onTrain: () -> Unit,
    onStation: (String) -> Unit,
) {
    val textResources = rememberAppText()
    val colors = MaterialTheme.colorScheme
    fun timeColor(offset: Int, normal: Color): Color = when {
        offset > 0 -> if (dark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A)
        offset < 0 -> if (dark) Color(0xFF85D99A) else Color(0xFF196D35)
        else -> normal
    }
    val accent = when (highlight) {
        StationHighlight.IN_STATION -> if (dark) Color(0xFFFFC078) else Color(0xFF975009)
        StationHighlight.UPCOMING -> if (dark) Color(0xFF70DF97) else Color(0xFF18763B)
        StationHighlight.NONE -> colors.primary
    }
    Surface(
        onClick = onTrain,
        color = if (highlight == StationHighlight.NONE) colors.surfaceContainerLow
            else accent.copy(alpha = if (dark) 0.14f else 0.09f),
        shape = RoundedCornerShape(20.dp),
        modifier = Modifier.fillMaxWidth().testTag("station-card-${row.id}"),
    ) {
        Box {
            if (tab == StationTab.ALL) Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    StationTrainCode(
                        row.train,
                        accent,
                        onTrain,
                        fontFamily = projectTitleFont,
                        notRunning = row.notRunning,
                    )
                    StationStatus(row, highlight, accent)
                }
                StationRoute(row.from, row.to, onStation)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    StationTimeField(
                        textResources(R.string.station_arrival), row.arrival,
                        Modifier.weight(1f), timeColor(row.arrivalOffset, accent),
                    )
                    StationTimeField(
                        textResources(R.string.station_departure), row.departure,
                        Modifier.weight(1f), timeColor(row.departureOffset, accent),
                    )
                    StationTimeField(textResources(R.string.station_stay), row.stay, Modifier.weight(1f))
                }
            } else Row(
                Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    StationTrainCode(row.train, accent, onTrain, notRunning = row.notRunning)
                    StationStatus(row, highlight, accent)
                }
                Column(Modifier.weight(1.3f)) {
                    Text(
                        if (tab == StationTab.DEPARTURE) textResources(R.string.station_bound_for) else textResources(R.string.station_from),
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                    )
                    val station = if (tab == StationTab.DEPARTURE) row.to else row.from
                    StationName(station, onStation = { onStation(station) })
                }
                StationTimeField(
                    if (tab == StationTab.DEPARTURE) textResources(R.string.station_departure) else textResources(R.string.station_arrival),
                    if (tab == StationTab.DEPARTURE) row.departure else row.arrival,
                    Modifier.widthIn(min = 64.dp),
                    timeColor(if (tab == StationTab.DEPARTURE) row.departureOffset else row.arrivalOffset, accent),
                    prominent = true,
                )
            }
            if (row.noAirConditioning) {
                // 紧凑大屏的时刻靠右，图标只占原有的末端留白。
                val compact = tab != StationTab.ALL
                NoAirConditioningIcon(
                    Modifier.align(Alignment.BottomEnd)
                        .padding(end = if (compact) 3.dp else 16.dp, bottom = 10.dp)
                        .size(if (compact) 12.dp else 16.dp),
                )
            }
        }
    }
}
