package cc.samlab.ticket.ui.search

import androidx.compose.runtime.mutableStateOf
import cc.samlab.ticket.ui.railfan.VehicleHistory
import cc.samlab.ticket.ui.railfan.VehicleQuerySource
import cc.samlab.ticket.ui.railfan.VehicleSearch

internal data class SearchVehicleLookup(val query: VehicleSearch, val source: VehicleQuerySource)

internal fun searchVehicleLookups(input: String): List<SearchVehicleLookup> {
    val parsed = VehicleSearch.parse(input)
    val train = VehicleSearch.forTrain(input) ?: parsed?.takeIf { it.byTrain }
    if (train != null) return VehicleQuerySource.entries.map { SearchVehicleLookup(train, it) }
    return listOfNotNull(parsed?.let { SearchVehicleLookup(it, VehicleQuerySource.RailRe) })
}

internal class SearchVehicleState {
    val rows = mutableStateOf<List<VehicleHistory>>(emptyList())
    val loading = mutableStateOf(true)
    var completed = false
}
