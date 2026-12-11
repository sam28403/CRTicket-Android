package cc.samlab.ticket.ui.comparison

import androidx.compose.foundation.layout.Box
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import cc.samlab.ticket.R

internal enum class TrainComparisonFilter(val label: Int) {
    ALL(R.string.train_comparison_filter_all),
    OPERATING(R.string.train_comparison_filter_operating),
    STOPPED(R.string.train_comparison_filter_stopped);

    fun includes(status: TrainComparisonStatus?): Boolean = when (this) {
        ALL -> true
        OPERATING -> status?.missing != true
        STOPPED -> status?.missing == true
    }
}

@Composable
internal fun TrainComparisonFilterMenu(
    selected: TrainComparisonFilter,
    railfanEnabled: Boolean,
    onSelect: (TrainComparisonFilter) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }, modifier = Modifier.testTag("train-comparison-filter")) {
            Icon(Icons.Default.FilterList, stringResource(R.string.train_comparison_filter))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            TrainComparisonFilter.entries.forEach { filter ->
                if (filter != TrainComparisonFilter.STOPPED || railfanEnabled) {
                    DropdownMenuItem(
                        text = { Text(stringResource(filter.label)) },
                        leadingIcon = { RadioButton(selected = selected == filter, onClick = null) },
                        onClick = {
                            expanded = false
                            onSelect(filter)
                        },
                        modifier = Modifier.testTag("train-comparison-filter-${filter.name}"),
                    )
                }
            }
        }
    }
}
