package cc.samlab.ticket.ui.railfan

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.CancellationException

@Composable
internal fun VehicleAssignmentCard(
    row: VehicleHistory,
    source: VehicleQuerySource,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val context = LocalContext.current.applicationContext
    var loading by remember(row.vehicle) { mutableStateOf(true) }
    val image by produceState<ImageBitmap?>(null, row.vehicle) {
        value = null
        loading = true
        try {
            value = VehicleQueryRepository.image(context, row.modelKey, row.vehicle)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            value = null
        } finally {
            loading = false
        }
    }
    VehicleHistoryCard(
        row, image, loading, modifier,
        subtitle = row.day.replace('-', '.'),
        sourceLabel = source.label,
        onClick = onClick,
    )
}
