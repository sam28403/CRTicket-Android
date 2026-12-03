package cc.samlab.ticket.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R

@Composable
internal fun StorageSettingsContent(controller: StorageController, visible: Boolean) {
    var pending by remember { mutableStateOf<Set<StorageKind>>(emptySet()) }
    var clearAll by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val resources = LocalResources.current
    val snapshot = controller.snapshot
    LaunchedEffect(controller.message) {
        if (clearAll && controller.message.isNotEmpty()) {
            Toast.makeText(context, controller.message, Toast.LENGTH_SHORT).show()
        }
    }
    LaunchedEffect(visible) {
        if (visible) controller.refresh()
        else pending = emptySet()
    }
    SettingsPanel(rememberScrollState(), "settings-storage") {
        StorageUsageContent(
            snapshot = snapshot.takeIf { controller.loaded },
            busy = controller.busy,
            visible = visible,
            onClearAll = {
                clearAll = true
                pending = snapshot.sizes.filter { (kind, bytes) ->
                    bytes > 0 || kind == StorageKind.TEST_ARTIFACTS ||
                        kind == StorageKind.VEHICLE_PHOTOS
                }.keys
            },
            onClearCategory = { kind ->
                clearAll = false
                pending = setOf(kind)
            },
        )
        if (!clearAll && controller.message.isNotEmpty()) Text(
            controller.message,
            Modifier.padding(12.dp).testTag("storage-result"),
            style = MaterialTheme.typography.bodyMedium,
        )
        Spacer(Modifier.height(24.dp))
    }
    if (visible && pending.isNotEmpty()) AlertDialog(
        onDismissRequest = { pending = emptySet() },
        icon = { Icon(Icons.Outlined.DeleteOutline, null) },
        title = { Text(stringResource(R.string.storage_confirm_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(pending.joinToString("、") { resources.getString(it.title) })
                Text(stringResource(
                    if (StorageKind.TIMETABLE in pending) R.string.storage_timetable_confirm
                    else R.string.storage_confirm_message,
                ))
            }
        },
        confirmButton = {
            TextButton(
                onClick = { controller.clear(pending); pending = emptySet() },
                modifier = Modifier.testTag("storage-confirm"),
            ) { Text(stringResource(R.string.storage_clear)) }
        },
        dismissButton = {
            TextButton(onClick = { pending = emptySet() }) {
                Text(stringResource(android.R.string.cancel))
            }
        },
    )
}
