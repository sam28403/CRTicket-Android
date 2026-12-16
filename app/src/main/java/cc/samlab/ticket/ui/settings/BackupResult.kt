package cc.samlab.ticket.ui.settings

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import cc.samlab.ticket.R
import org.json.JSONObject

internal class BackupResultModel : ViewModel() {
    var result by mutableStateOf<BackupResult?>(null)
}

internal data class BackupResultRow(val label: Int, val count: Int? = null)

internal data class BackupResult(
    val success: List<BackupResultRow>,
    val failed: List<BackupResultRow>,
    val skipped: List<BackupResultRow>,
    val newer: Boolean,
) {
    val allFailed get() = success.isEmpty() && skipped.isEmpty()
}

private fun JSONObject.keysIn(name: String): Set<String> {
    val values = optJSONArray(name) ?: return emptySet()
    return buildSet { repeat(values.length()) { add(values.optString(it)) } }
}

internal fun backupResult(report: JSONObject): BackupResult {
    val success = mutableListOf<BackupResultRow>()
    val failed = mutableListOf<BackupResultRow>()
    val skipped = mutableListOf<BackupResultRow>()
    val selected = report.keysIn("contents")
    val native = report.optJSONObject("native") ?: JSONObject()
    val omitted = native.keysIn("skipped")
    val applied = native.keysIn("applied")
    for (item in BackupContent.entries) {
        if (item.id !in selected) continue
        val row = BackupResultRow(item.label)
        when (item) {
            BackupContent.TICKETS, BackupContent.SPEED, BackupContent.VISITS -> {
                val source = if (item == BackupContent.TICKETS) report else native
                val counts = source.optJSONObject(item.id)
                if (counts == null) {
                    failed += row
                    continue
                }
                val imported = counts.optInt("imported")
                val invalid = counts.optInt("invalid")
                val ignored = counts.optInt("skipped")
                if (imported > 0) success += row.copy(count = imported)
                if (invalid > 0) failed += row.copy(count = invalid)
                if (ignored > 0) skipped += row.copy(count = ignored)
                if (imported + invalid + ignored == 0) skipped += row
            }
            BackupContent.SETTINGS -> {
                if (report.optBoolean("webSettings") || item.nativeKeys.any { it in applied }) {
                    success += row
                }
                if ("arrivalEnabled" in omitted) skipped += BackupResultRow(R.string.settings_arrival)
                if ("saleAlarmEnabled" in omitted) skipped += BackupResultRow(R.string.settings_sale_reminders)
            }
            BackupContent.MONITOR -> if ("monitorConfig" in omitted) skipped += row else success += row
            else -> success += row
        }
    }
    return BackupResult(success, failed, skipped, report.optBoolean("newer"))
}
