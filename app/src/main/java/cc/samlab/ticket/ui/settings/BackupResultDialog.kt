package cc.samlab.ticket.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import cc.samlab.ticket.R

@Composable
internal fun BackupResultDialog(report: BackupResult, dismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(stringResource(R.string.backup_result_title)) },
        text = {
            Column(
                Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ResultGroup(R.string.backup_success, report.success)
                ResultGroup(R.string.backup_failure, report.failed)
                ResultGroup(R.string.backup_skipped, report.skipped)
                if (report.newer) Text(stringResource(R.string.backup_update_recommended))
            }
        },
        confirmButton = {
            TextButton(onClick = dismiss, modifier = Modifier.testTag("backup-result-confirm")) {
                Text(stringResource(R.string.action_confirm))
            }
        },
    )
}

@Composable
private fun ResultGroup(title: Int, rows: List<BackupResultRow>) {
    if (rows.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.titleSmall,
            color = if (title == R.string.backup_failure) MaterialTheme.colorScheme.error
                else MaterialTheme.colorScheme.primary,
        )
        rows.forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(row.label), Modifier.weight(1f))
                row.count?.let { Text(it.toString()) }
            }
        }
    }
}
