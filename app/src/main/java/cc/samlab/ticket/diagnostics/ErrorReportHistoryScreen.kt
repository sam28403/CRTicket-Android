package cc.samlab.ticket.diagnostics

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import cc.samlab.ticket.R
import cc.samlab.ticket.ui.ExpressiveEmptyState
import cc.samlab.ticket.ui.help.HelpTopicHeader
import cc.samlab.ticket.ui.home.homeColorScheme
import cc.samlab.ticket.ui.settings.SettingsHeader
import cc.samlab.ticket.ui.settings.SettingsPanel
import cc.samlab.ticket.ui.settings.SettingsRow
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ErrorReportHistoryScreen(
    dark: Boolean,
    pureBlack: Boolean,
    embedded: Boolean,
    active: Boolean,
    onBack: () -> Unit,
    onOpen: (String) -> Unit,
) {
    val context = LocalContext.current
    val history = viewModel<ErrorReportHistoryState>()
    LaunchedEffect(context, active) {
        if (active) history.refresh(context)
    }
    val locale = LocalConfiguration.current.locales[0]
    val dateTime = remember(locale) { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.MEDIUM, locale) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(
        state = rememberTopAppBarState(), canScroll = { active },
    )
    MaterialExpressiveTheme(colorScheme = homeColorScheme(context, dark, pureBlack)) {
        Surface(
            Modifier.fillMaxSize().testTag("error-report-history")
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            color = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            Column {
                SettingsHeader(scrollBehavior, onBack, embedded, stringResource(R.string.failure_history_title))
                Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.TopCenter) {
                    LazyColumn(
                        modifier = (if (embedded) Modifier else Modifier.widthIn(max = 640.dp)).fillMaxWidth(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        val entries = history.reports
                        when {
                            entries == null -> item { ReportStatus(R.string.status_loading) }
                            entries.isEmpty() -> item(key = "empty") {
                                ExpressiveEmptyState(
                                    message = stringResource(R.string.failure_history_empty),
                                    visible = active,
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 320.dp)
                                        .testTag("error-report-history-empty"),
                                    artworkModifier = Modifier.testTag("error-report-history-empty-artwork"),
                                    artworkIcon = Icons.Outlined.Description,
                                )
                            }
                            else -> itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                                Box(Modifier.testTag("error-report:${entry.id}")) {
                                    SettingsRow(dateTime.format(Date(entry.timeMillis)), "", index, entries.size, true,
                                        onClick = { onOpen(entry.id) })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

internal class ErrorReportHistoryState : ViewModel() {
    var reports by mutableStateOf<List<ErrorReportEntry>?>(null)
        private set

    suspend fun refresh(context: Context) {
        reports = withContext(Dispatchers.IO) { ErrorReports.history(context) }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ErrorReportDetailScreen(id: String, dark: Boolean, pureBlack: Boolean, onBack: () -> Unit) {
    val context = LocalContext.current
    var report by remember(id) { mutableStateOf<String?>(null) }
    var loaded by remember(id) { mutableStateOf(false) }
    LaunchedEffect(context, id) {
        report = withContext(Dispatchers.IO) { ErrorReports.read(context, id) }
        loaded = true
    }
    MaterialExpressiveTheme(colorScheme = homeColorScheme(context, dark, pureBlack)) {
        Surface(Modifier.fillMaxSize().testTag("error-report-detail"), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column {
                HelpTopicHeader(stringResource(R.string.failure_title), onBack)
                SettingsPanel(rememberScrollState(), "error-report-detail-content") {
                    val text = report
                    if (text == null) {
                        ReportStatus(if (loaded) R.string.status_unavailable else R.string.status_loading)
                    } else {
                        Button(onClick = { copyErrorReport(context, text) }) {
                            Text(stringResource(R.string.failure_copy))
                        }
                        Surface(
                            Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
                            shape = MaterialTheme.shapes.extraLarge,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                        ) {
                            ErrorReportText(text, Modifier.padding(16.dp).testTag("error-report-body"))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportStatus(message: Int) {
    Text(
        stringResource(message),
        Modifier.padding(16.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodyMedium,
    )
}
