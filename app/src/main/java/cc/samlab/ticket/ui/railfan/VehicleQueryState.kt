package cc.samlab.ticket.ui.railfan

import androidx.compose.runtime.*
import androidx.lifecycle.ViewModel
import cc.samlab.ticket.ui.trainlist.TrainListRow

// Keep history and pagination in memory for this navigation entry only.
internal class VehicleQueryState : ViewModel() {
    var initialized = false
    var photoState by mutableStateOf(VehicleQueryPhotoState())
    var revision by mutableIntStateOf(0)
    val pages = mutableStateListOf<VehicleQueryPage>()
    var restoredTrainRows by mutableStateOf<Map<String, TrainListRow>?>(null)
    var generation = 0
    var query by mutableStateOf<VehicleSearch?>(null)
    var rows by mutableStateOf<List<VehicleHistory>>(emptyList())
    var continuation by mutableStateOf<LiHugangVehicleHistory.Continuation?>(null)
    var loading by mutableStateOf(false)
    var loadingMore by mutableStateOf(false)
    var refreshing by mutableStateOf(false)
    var error by mutableStateOf(false)
    var invalid by mutableStateOf(false)
    var job: kotlinx.coroutines.Job? = null
}

internal class VehicleQueryPhotoState {
    var photo by mutableStateOf<VehiclePhoto?>(null)
    var loadedRows: List<VehicleHistory>? = null
}
