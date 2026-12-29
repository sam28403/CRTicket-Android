package cc.samlab.ticket.ui.railfan

import androidx.annotation.StringRes
import cc.samlab.ticket.R

internal enum class RoutingService(@StringRes val label: Int, @StringRes val explanation: Int) {
    Inspection(R.string.routing_dj, R.string.routing_dj_info),
    InspectionTransfer(R.string.routing_0j, R.string.routing_0j_info),
    Transfer(R.string.routing_transfer, R.string.routing_transfer_info),
    Internal(R.string.routing_internal, R.string.routing_internal_info),
}

private val serviceNumber = Regex("([A-Z]*|0[A-Z]*)[0-9]+(?:/[A-Z]*[0-9]+)*")

internal fun routingService(train: String): RoutingService? {
    val code = train.trim().uppercase()
    val prefix = serviceNumber.matchEntire(code)?.groupValues?.get(1) ?: return null
    return when {
        prefix == "0J" -> RoutingService.InspectionTransfer
        code.startsWith("0") -> RoutingService.Transfer
        prefix == "DJ" -> RoutingService.Inspection
        prefix.isEmpty() && code.substringBefore('/').length == 5 -> RoutingService.Internal
        else -> null
    }
}
