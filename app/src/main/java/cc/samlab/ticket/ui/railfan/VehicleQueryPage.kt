package cc.samlab.ticket.ui.railfan

import cc.samlab.ticket.ui.trainlist.TrainListRow

internal data class VehicleQueryPage(
    val id: Int,
    val query: VehicleSearch?,
    val source: VehicleQuerySource,
    val rows: List<VehicleHistory>,
    val continuation: LiHugangVehicleHistory.Continuation?,
    val trainRows: Map<String, TrainListRow>,
    val error: Boolean,
    val loading: Boolean,
)

internal data class VehicleHistoryPage(
    val rows: List<VehicleHistory>,
    val continuation: LiHugangVehicleHistory.Continuation? = null,
)
