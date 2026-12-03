package cc.samlab.ticket.ui.settings

import android.text.format.Formatter
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.ExpressiveEmptyState

@Composable
internal fun StorageUsageContent(
    snapshot: StorageSnapshot?,
    busy: Boolean,
    visible: Boolean,
    onClearAll: () -> Unit,
    onClearCategory: (StorageKind) -> Unit,
) {
    val context = LocalContext.current
    val format: (Long) -> String = { Formatter.formatShortFileSize(context, it) }
    val categories = snapshot?.sizes.orEmpty().filterValues { it > 0 }
    if (snapshot != null && categories.isEmpty()) {
        ExpressiveEmptyState(
            message = stringResource(R.string.storage_empty),
            visible = visible,
            modifier = Modifier.fillMaxWidth().testTag("storage-empty"),
            artworkIcon = Icons.Outlined.Storage,
        )
        return
    }

    StorageOverview(snapshot?.cleanable, busy, format, onClearAll)
    if (categories.isNotEmpty()) {
        SettingsGroup(stringResource(R.string.storage_categories)) {
            categories.entries.forEachIndexed { index, (kind, bytes) ->
                Box(Modifier.testTag("storage-category:${kind.name}")) {
                    SettingsRow(
                        stringResource(kind.title), format(bytes), index, categories.size,
                        !busy, { onClearCategory(kind) },
                    ) {
                        Icon(Icons.Outlined.DeleteOutline, stringResource(R.string.storage_clear))
                    }
                }
            }
        }
    }
    if (snapshot != null && snapshot.savedBytes > 0) {
        SettingsGroup(stringResource(R.string.storage_saved)) {
            SettingsRow(
                stringResource(R.string.storage_personal), format(snapshot.savedBytes),
                0, 1, false, {}, trailing = {},
            )
        }
    }
}

@Composable
private fun StorageOverview(
    cleanableBytes: Long?,
    busy: Boolean,
    format: (Long) -> String,
    onClear: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        shape = RoundedCornerShape(32.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
    ) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(Icons.Outlined.Storage, null)
                Text(stringResource(R.string.storage_cleanable), style = MaterialTheme.typography.titleMedium)
            }
            Text(
                cleanableBytes?.let(format) ?: stringResource(R.string.status_loading),
                Modifier.testTag("storage-total"),
                style = MaterialTheme.typography.displayMedium,
            )
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Button(
                onClick = onClear,
                enabled = cleanableBytes != null && !busy,
                modifier = Modifier.fillMaxWidth().testTag("storage-clear-all"),
                contentPadding = PaddingValues(16.dp),
            ) { Text(stringResource(R.string.storage_clear_all)) }
        }
    }
}
