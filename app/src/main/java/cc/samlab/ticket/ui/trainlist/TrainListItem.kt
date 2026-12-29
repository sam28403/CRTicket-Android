package cc.samlab.ticket.ui.trainlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.components.NoAirConditioningIcon
import cc.samlab.ticket.ui.home.projectTitleFont
import cc.samlab.ticket.ui.railfan.VehicleNumberBadge

@Composable
internal fun TrainListItem(
    row: TrainListRow,
    vehicle: String? = null,
    onVehicleClick: (() -> Unit)? = null,
    highlighted: Boolean = false,
    enabled: Boolean = true,
    error: Boolean = false,
    strikeTrainNumber: Boolean = false,
    showStationCount: Boolean = true,
    showDetails: Boolean = true,
    showMetrics: Boolean = true,
    showNoAcIcon: Boolean = false,
    stationCountLabel: String? = null,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val emphasis = when {
        error -> colors.onErrorContainer
        highlighted -> colors.onPrimaryContainer
        else -> null
    }
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(24.dp),
        color = when {
            error -> colors.errorContainer
            highlighted -> colors.primaryContainer
            else -> colors.surfaceContainerLowest
        },
        contentColor = emphasis ?: colors.onSurface,
        modifier = Modifier.fillMaxWidth()
            .testTag("train-card:${row.train}")
            .semantics { selected = highlighted },
    ) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                val trainColor = emphasis ?: colors.primary
                val strike = cc.samlab.ticket.ui.components.rememberTrainCodeStrikeThrough(row.notRunning, trainColor)
                Text(
                    row.train,
                    modifier = Modifier.weight(1f).then(strike.modifier),
                    onTextLayout = strike.onTextLayout,
                    color = trainColor,
                    style = MaterialTheme.typography.headlineSmall,
                    textDecoration = if (strikeTrainNumber) TextDecoration.LineThrough else null,
                    fontFamily = projectTitleFont,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (vehicle != null) {
                    VehicleNumberBadge(vehicle, onVehicleClick ?: onClick)
                }
                if (showStationCount) {
                    Text(
                        stationCountLabel ?: stringResource(R.string.train_list_station_count, row.stations),
                        Modifier.background(
                            if (error) colors.error else colors.secondaryContainer,
                            RoundedCornerShape(12.dp),
                        )
                            .padding(horizontal = 12.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = if (error) colors.onError else colors.onSecondaryContainer,
                    )
                }
            }
            if (showDetails) TrainListDetails(row, emphasis, showMetrics, showNoAcIcon)
        }
    }
}

@Composable
private fun TrainListDetails(
    row: TrainListRow,
    emphasis: Color?,
    showMetrics: Boolean,
    showNoAcIcon: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val detailColor = emphasis ?: colors.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            row.from,
            Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
            color = emphasis ?: colors.onSurface,
        )
        Icon(Icons.AutoMirrored.Filled.ArrowForward, null, tint = detailColor)
        Text(
            row.to,
            Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.titleMedium,
            color = emphasis ?: colors.onSurface,
        )
    }
    if (!showMetrics) return
    val metrics = stringResource(R.string.train_list_metrics, row.duration, row.mileage, row.speed)
    Layout(
        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
        content = {
            Text(
                metrics,
                style = MaterialTheme.typography.bodySmall,
                color = detailColor,
                maxLines = 2,
            )
            if (showNoAcIcon) {
                NoAirConditioningIcon(Modifier.size(16.dp), tint = detailColor)
            }
        },
    ) { children, constraints ->
        // 保持原文字的换行和高度。长文本占满整行时，图标借用卡片末端的内边距。
        val loose = constraints.copy(minWidth = 0)
        val text = children.first().measure(loose)
        val icon = children.getOrNull(1)?.measure(loose)
        layout(constraints.maxWidth, text.height) {
            text.placeRelative(0, 0)
            if (icon != null) {
                val x = maxOf(constraints.maxWidth - icon.width, text.width)
                icon.placeRelative(x, text.height - icon.height)
            }
        }
    }
}
