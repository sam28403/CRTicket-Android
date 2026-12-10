package cc.samlab.ticket.ui.trainquery

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.ui.railfan.VehicleQuerySource
import org.json.JSONObject

@Composable
internal fun TrainQuerySupplementalSections(
    train: String,
    date: String?,
    dark: Boolean,
    calendar: OperatingCalendarState,
    route: JSONObject?,
    recentAssignment: RecentTrainVehicle?,
    nextRouting: JSONObject?,
    onVehicle: (VehicleQuerySource) -> Unit,
    onNavigate: (String) -> Unit,
) {
    TrainQueryAnimatedSection(date?.takeIf { !calendar.days?.dates.isNullOrEmpty() }) { day ->
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            TrainOperatingCalendar(calendar, day, dark)
        }
    }
    TrainQueryAnimatedSection(route?.takeIf { (it.optJSONArray("points")?.length() ?: 0) > 0 }) {
        TrainQueryRouteMap(it, train)
    }
    TrainQueryAnimatedSection(recentAssignment) { assignment ->
        TrainQueryRecentVehicle(assignment) { onVehicle(assignment.source) }
    }
    TrainQueryAnimatedSection(nextRouting) {
        TrainQueryNextRouting(it, date.orEmpty(), onNavigate)
    }
}

@Composable
private fun <T : Any> TrainQueryAnimatedSection(value: T?, content: @Composable (T) -> Unit) {
    Box(
        Modifier.fillMaxWidth().animateContentSize(
            animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
            alignment = Alignment.TopStart,
        ),
    ) {
        if (value != null) {
            Box(Modifier.fillMaxWidth().padding(top = 8.dp)) { content(value) }
        }
    }
}
