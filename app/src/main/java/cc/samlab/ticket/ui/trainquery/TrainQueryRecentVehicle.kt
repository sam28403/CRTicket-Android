package cc.samlab.ticket.ui.trainquery

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.railfan.VehicleAssignmentCard
import cc.samlab.ticket.ui.railfan.VehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleQueryRepository
import cc.samlab.ticket.ui.railfan.VehicleQuerySource
import cc.samlab.ticket.ui.railfan.VehicleSearch
import kotlinx.coroutines.CancellationException

internal data class RecentTrainVehicle(val row: VehicleHistory, val source: VehicleQuerySource)

internal suspend fun loadRecentTrainVehicle(
    query: VehicleSearch,
    load: suspend (VehicleSearch, VehicleQuerySource) -> List<VehicleHistory> = { request, source ->
        VehicleQueryRepository.firstPage(request, source).rows
    },
): RecentTrainVehicle? {
    for (source in listOf(VehicleQuerySource.LiHugang, VehicleQuerySource.RailRe)) {
        val row = try {
            load(query, source).firstOrNull()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        if (row != null) return RecentTrainVehicle(row, source)
    }
    return null
}

internal class RecentVehicleViewModel : ViewModel() {
    var assignment: RecentTrainVehicle? = null
}

@Composable
internal fun rememberRecentTrainVehicle(
    query: VehicleSearch,
    date: String,
    active: Boolean,
): RecentTrainVehicle? = key(query, date) {
    val state = viewModel<RecentVehicleViewModel>(key = "vehicle:${query.path}:$date")
    produceState(state.assignment, active) {
        if (active && value == null) {
            value = loadRecentTrainVehicle(query).also { state.assignment = it }
        }
    }.value
}

@Composable
internal fun TrainQueryRecentVehicle(assignment: RecentTrainVehicle, onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().testTag("train-query-recent-vehicle"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.train_query_recent_vehicle),
            Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
            style = MaterialTheme.typography.titleMedium,
        )
        VehicleAssignmentCard(
            assignment.row, assignment.source,
            Modifier.testTag("train-query-recent-vehicle-card"),
            onClick,
        )
    }
}
