package cc.samlab.ticket.diagnostics

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import cc.samlab.ticket.R

internal fun copyErrorReport(context: Context, report: String) {
    val markdown = buildString {
        appendLine("```")
        append(report)
        if (report.isNotEmpty() && !report.endsWith('\n')) appendLine()
        append("```")
    }
    context.getSystemService(ClipboardManager::class.java).setPrimaryClip(
        ClipData.newPlainText(context.getString(R.string.home_title), markdown),
    )
}

@Composable
internal fun ErrorReportText(report: String, modifier: Modifier = Modifier) {
    SelectionContainer(modifier) {
        Text(
            report,
            fontFamily = FontFamily.Monospace,
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
