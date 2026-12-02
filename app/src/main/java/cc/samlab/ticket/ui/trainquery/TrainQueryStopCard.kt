package cc.samlab.ticket.ui.trainquery

import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.i18n.rememberAppText
import cc.samlab.ticket.ui.home.projectTitleFont
import org.json.JSONObject

@Composable
internal fun TrainQueryStopCard(
    stop: JSONObject,
    index: Int,
    total: Int,
    highlight: QueryStopHighlight,
    dark: Boolean,
    onNavigate: ((String) -> Unit)?,
    showDepartureDay: Boolean = false,
) {
    val textResources = rememberAppText()
    val colors = MaterialTheme.colorScheme
    val background = when (highlight) {
        QueryStopHighlight.IN_STATION -> if (dark) Color(0xFF154B2D) else Color(0xFFD1F0DC)
        QueryStopHighlight.UPCOMING -> colors.secondaryContainer
        QueryStopHighlight.NONE -> colors.surfaceContainerLowest
    }
    val foreground = when (highlight) {
        QueryStopHighlight.IN_STATION -> if (dark) Color(0xFFD9FFE5) else Color(0xFF103D21)
        QueryStopHighlight.UPCOMING -> colors.onSecondaryContainer
        QueryStopHighlight.NONE -> colors.onSurface
    }
    val status = when (highlight) {
        QueryStopHighlight.IN_STATION -> textResources(R.string.station_in_station)
        QueryStopHighlight.UPCOMING -> textResources(R.string.station_upcoming)
        QueryStopHighlight.NONE -> ""
    }
    val action = if (onNavigate != null && stop.optBoolean("stationBoardAvailable", true)) {
        Modifier.clickable { onNavigate("/station?station=${Uri.encode(stop.optString("station"))}") }
    } else {
        Modifier
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = background,
        contentColor = foreground,
        border = BorderStroke(1.dp, if (status.isEmpty()) colors.outlineVariant else foreground.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().testTag("train-query-stop-$index")
            .then(action)
            .semantics { stateDescription = status },
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stop.optString("no", "${index + 1}"),
                    Modifier.background(foreground, RoundedCornerShape(12.dp)).padding(10.dp),
                    color = background,
                    fontFamily = projectTitleFont,
                    fontWeight = FontWeight.Normal,
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stop.optString("station"),
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Column(horizontalAlignment = Alignment.End) {
                    Text(stop.optString("train"), style = MaterialTheme.typography.labelLarge)
                    if (status.isNotEmpty()) Text(status, style = MaterialTheme.typography.labelMedium)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                val day = stop.optInt("arrivalDay")
                StopDetail(
                    textResources(R.string.station_arrival_time),
                    if (index == 0) textResources(R.string.station_origin) else stop.delayText("arrival"),
                    Modifier.weight(1f),
                    day = if (index > 0 && !stop.isNull("arrival")) day else 0,
                    valueColor = stop.delayColor("arrival", dark),
                )
                StopDetail(
                    textResources(R.string.station_departure_time),
                    if (index == total - 1) textResources(R.string.station_terminal) else stop.delayText("departure"),
                    Modifier.weight(1f),
                    day = if (showDepartureDay && index < total - 1 && !stop.isNull("departure")) {
                        stop.optInt("departureDay")
                    } else 0,
                    valueColor = stop.delayColor("departure", dark),
                )
            }
            Box(Modifier.fillMaxWidth()) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    StopDetail(
                        textResources(R.string.station_stay_duration),
                        if (stop.isNull("stay")) "—" else textResources(R.string.duration_minutes, stop.optString("stay")),
                        Modifier.weight(1f),
                    )
                    StopDetail(
                        textResources(R.string.ticket_mileage),
                        if (stop.isNull("mileage")) textResources(R.string.status_unavailable)
                        else textResources(R.string.distance_km, stop.optString("mileage")),
                        Modifier.weight(1f),
                    )
                }
                if (stop.optBoolean("isTurn", false)) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = colors.tertiaryContainer,
                        contentColor = colors.onTertiaryContainer,
                        modifier = Modifier.align(Alignment.BottomEnd).testTag("train-query-turn-$index"),
                    ) {
                        Text(
                            textResources(R.string.train_query_turn_station),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StopDetail(
    label: String,
    value: String,
    modifier: Modifier,
    day: Int = 0,
    valueColor: Color = Color.Unspecified,
) {
    val content = LocalContentColor.current
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = content.copy(alpha = 0.88f))
        if (day == 0) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor)
        } else Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor)
            val shape = RoundedCornerShape(6.dp)
            Text(
                if (day > 0) "+$day" else day.toString(),
                Modifier.background(content.copy(alpha = 0.12f), shape)
                    .border(1.dp, content.copy(alpha = 0.3f), shape)
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

private fun JSONObject.text(key: String) = if (isNull(key) || optString(key).isBlank()) "—" else optString(key)

private fun JSONObject.delayText(key: String): String {
    val offset = optInt("${key}Offset")
    return text(key) + if (offset == 0) "" else " (${if (offset > 0) "+" else ""}$offset')"
}

private fun JSONObject.delayColor(key: String, dark: Boolean): Color = when {
    optInt("${key}Offset") > 0 -> if (dark) Color(0xFFFFB4AB) else Color(0xFFBA1A1A)
    optInt("${key}Offset") < 0 -> if (dark) Color(0xFF85D99A) else Color(0xFF196D35)
    else -> Color.Unspecified
}
