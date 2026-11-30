package cc.samlab.ticket.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.selection.triStateToggleable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R

@Composable
internal fun TimetableBatchDelete(
    controller: TimetableSettingsController,
    enabled: Boolean,
    onDelete: (List<String>) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val title = stringResource(R.string.llt_delete_multiple)
    OutlinedButton(onClick = { open = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(title)
    }
    if (!open || !enabled) return

    val catalog = controller.catalog
    val byDate = remember(catalog) { catalog.groupBy { it.date } }
    var selected by remember(catalog) { mutableStateOf(emptySet<String>()) }
    var confirming by remember(catalog) { mutableStateOf(false) }
    if (confirming) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            shape = RoundedCornerShape(16.dp),
            title = { Text(title) },
            text = { Text(stringResource(R.string.llt_delete_warning, selected.size)) },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
            confirmButton = {
                TextButton(onClick = {
                    open = false
                    onDelete(selected.toList())
                }) { Text(stringResource(R.string.action_confirm), color = MaterialTheme.colorScheme.error) }
            },
        )
        return
    }
    AlertDialog(
        onDismissRequest = { open = false },
        title = { Text(title) },
        shape = RoundedCornerShape(16.dp),
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    SelectAllVersions(selected.size, catalog.size) {
                        selected = if (selected.size == catalog.size) emptySet()
                        else catalog.mapTo(mutableSetOf()) { it.id }
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLowest,
                ) {
                    LazyColumn(Modifier.testTag("llt-batch-list")) {
                        itemsIndexed(catalog, key = { _, entry -> entry.id }) { index, entry ->
                            val sameDate = byDate.getValue(entry.date)
                            val checked = entry.id in selected
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .testTag("llt-batch:${entry.id}")
                                    .toggleable(checked, role = Role.Checkbox) { value ->
                                        selected = if (value) selected + entry.id else selected - entry.id
                                    }
                                    .heightIn(min = 48.dp)
                                    .padding(horizontal = 12.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(entry.date, style = MaterialTheme.typography.bodyLarge)
                                    if (sameDate.size > 1) {
                                        Text(
                                            stringResource(R.string.llt_same_date_version, sameDate.indexOf(entry) + 1),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Checkbox(checked, onCheckedChange = null)
                            }
                            if (index < catalog.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty(), onClick = {
                confirming = true
            }) { Text(stringResource(R.string.action_delete)) }
        },
        dismissButton = {
            TextButton(onClick = { open = false }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun SelectAllVersions(selectedCount: Int, total: Int, onClick: () -> Unit) {
    val state = when (selectedCount) {
        0 -> ToggleableState.Off
        total -> ToggleableState.On
        else -> ToggleableState.Indeterminate
    }
    Row(
        modifier = Modifier.fillMaxWidth()
            .testTag("llt-batch-select-all")
            .triStateToggleable(state, role = Role.Checkbox, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(android.R.string.selectAll),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleSmall,
        )
        TriStateCheckbox(state, onClick = null)
    }
}
