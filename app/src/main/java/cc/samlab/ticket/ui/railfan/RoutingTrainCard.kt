package cc.samlab.ticket.ui.railfan

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.AssignmentReturn
import androidx.compose.material.icons.outlined.Engineering
import androidx.compose.material.icons.outlined.FactCheck
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.trainlist.TrainListItem

@Composable
internal fun RoutingTrainCard(
    train: RoutingTrain,
    date: String,
    onNavigate: (String) -> Unit,
    showNoAcIcon: Boolean = false,
) {
    val service = remember(train.row.train) { routingService(train.row.train) }
    var explaining by rememberSaveable(train.row.train) { mutableStateOf(false) }
    if (explaining && service != null) {
        AlertDialog(
            onDismissRequest = { explaining = false },
            icon = {
                val colors = MaterialTheme.colorScheme
                Icon(
                    imageVector = when (service) {
                        RoutingService.Inspection -> Icons.Outlined.FactCheck
                        RoutingService.InspectionTransfer -> Icons.AutoMirrored.Outlined.AssignmentReturn
                        RoutingService.Transfer -> Icons.Outlined.SwapHoriz
                        RoutingService.Internal -> Icons.Outlined.Engineering
                    },
                    contentDescription = null,
                    modifier = Modifier.background(colors.primaryContainer, CircleShape).padding(14.dp),
                    tint = colors.onPrimaryContainer,
                )
            },
            title = { Text(stringResource(service.label)) },
            text = {
                Text(
                    stringResource(service.explanation),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                Button(onClick = { explaining = false }) {
                    Text(stringResource(R.string.action_confirm))
                }
            },
        )
    }
    TrainListItem(
        row = train.row,
        showNoAcIcon = showNoAcIcon,
        highlighted = train.highlighted,
        enabled = service != null || train.clickable,
        showDetails = service == null,
        stationCountLabel = service?.let { stringResource(it.label) },
    ) {
        if (service != null) {
            explaining = true
        } else if (train.clickable) onNavigate(
            "/train?train=${Uri.encode(train.detailTrain)}&date=${Uri.encode(date)}",
        )
    }
}
