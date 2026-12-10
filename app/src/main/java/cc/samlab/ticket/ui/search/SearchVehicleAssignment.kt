package cc.samlab.ticket.ui.search

import android.net.Uri
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.railfan.VehicleAssignmentCard
import cc.samlab.ticket.ui.railfan.VehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleQueryRepository
import cc.samlab.ticket.ui.railfan.VehicleTrainHistoryCard
import cc.samlab.ticket.ui.trainlist.NativeTrainListController
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

internal fun LazyListScope.searchVehicleResults(
    states: Map<SearchVehicleLookup, SearchVehicleState>,
    vehicleTitle: String,
    timetable: NativeTrainListController?,
    expanded: Boolean,
    onExpand: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val results = states.mapValues { (_, state) -> state.rows.value }.filterValues { it.isNotEmpty() }
    val assignments = results.filterKeys { it.query.byTrain }
    if (assignments.isNotEmpty()) {
        val train = assignments.keys.first().query.keyword
        item(key = "vehicle-assignments:$train") {
            Text(
                stringResource(R.string.vehicle_query_search_assignment, train),
                Modifier.padding(start = 8.dp, top = 16.dp, bottom = 4.dp)
                    .testTag("global-vehicle-search"),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        assignments.forEach { (lookup, rows) ->
            item(key = "vehicle-assignment:$train:${lookup.source.name}") {
                VehicleAssignmentCard(
                    rows.first(), lookup.source,
                    Modifier.animateItem().testTag("global-vehicle-latest:${lookup.source.name}"),
                ) { onNavigate(lookup.query.route(lookup.source)) }
            }
        }
    }

    results.filterKeys { !it.query.byTrain }.forEach { (lookup, rows) ->
        val query = lookup.query
        item(key = "vehicle-link:${query.path}") {
            TextButton(
                onClick = { onNavigate(query.route(lookup.source)) },
                modifier = Modifier.fillMaxWidth().testTag("global-vehicle-search"),
            ) { Text("${stringResource(R.string.railfan_vehicle)} ${query.keyword}") }
        }
        searchResultGroup(
            "vehicle:${query.path}", vehicleTitle, query.keyword,
            rows, expanded, onExpand,
        ) { row, _, _ ->
            Box(Modifier.testTag("global-vehicle-latest")) {
                VehicleTrainHistoryCard(
                    row, timetable?.vehicleRows?.get("${row.day}|${row.train}"),
                    { train -> onNavigate("/railfan/vehicle?train=${Uri.encode(train)}") },
                    onNavigate,
                )
            }
        }
    }
}

@Composable
internal fun LoadSearchVehicle(
    lookup: SearchVehicleLookup,
    active: Boolean,
    state: SearchVehicleState,
    timetable: NativeTrainListController? = null,
    search: suspend (SearchVehicleLookup) -> List<VehicleHistory> = {
        VehicleQueryRepository.firstPage(it.query, it.source).rows
    },
) {
    LaunchedEffect(lookup, active, state) {
        if (!active || state.completed) return@LaunchedEffect
        state.loading.value = true
        try {
            delay(250)
            val rows = search(lookup)
            state.rows.value = if (lookup.query.byTrain) rows.take(1) else rows
            if (!lookup.query.byTrain) timetable?.requestVehicleRows(rows)
            state.completed = true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            state.rows.value = emptyList()
        } finally {
            state.loading.value = false
        }
    }
}
